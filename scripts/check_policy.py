"""BSD PR policy: structural checks only; review verifies the actual decision."""
import argparse
import json
import re
from pathlib import Path

KEY_RE = re.compile(r"\bBSD-[1-9]\d*\b")
FIELDS = ("Ticket", "Decision", "Sources", "Candidates", "Applicability", "Security",
          "License", "Maintenance", "Compatibility", "Cost", "Rationale", "Approval")
CHECKS = ("Existing solutions researched and documented",
          "Reuse decision and approvals documented",
          "Acceptance criteria and tests verified",
          "Documentation and Jira updated")


def validate(title, body, root):
    errors = []
    keys = set(KEY_RE.findall(title))
    if len(keys) != 1:
        return ["PR title must contain exactly one distinct BSD issue key"]
    key = keys.pop()
    jira = "https://wolfprojects.atlassian.net/browse/" + key
    record = "docs/reuse/" + key + ".md"
    if not re.search(r"^Jira:\s*" + re.escape(jira) + r"\s*$", body, re.M):
        errors.append("PR body requires matching Jira: " + jira)
    if not re.search(r"^Reuse record:\s*" + re.escape(record) + r"\s*$", body, re.M):
        errors.append("PR body requires matching Reuse record: " + record)
    for check in CHECKS:
        if not re.search(r"^- \[[xX]\] " + re.escape(check) + r"\s*$", body, re.M):
            errors.append("Missing checked item: " + check)
    path = root / record
    if not path.is_file() or path.is_symlink() or not path.resolve().is_relative_to(root.resolve()):
        return errors + ["Missing or unsafe reuse record: " + record]
    content = path.read_text(encoding="utf-8")
    fields = {}
    for field in FIELDS:
        matches = re.findall(r"^" + re.escape(field) + r":[ \t]*(.*)$", content, re.M)
        if len(matches) != 1 or not matches[0].strip() or matches[0].strip().startswith("["):
            errors.append("Missing, duplicate or placeholder field: " + field)
        else:
            fields[field] = matches[0].strip()
    if fields.get("Ticket") != key:
        errors.append("Reuse record ticket mismatch")
    decision = fields.get("Decision")
    if decision not in ("REUSE", "INTEGRATE", "BUILD"):
        errors.append("Decision must be REUSE, INTEGRATE or approved BUILD; NO-GO blocks merge")
    if decision == "BUILD" and not re.fullmatch(r"https://[^\s]+", fields.get("Approval", "")):
        errors.append("BUILD requires documented approval URL (review verifies it)")
    return errors


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--event", type=Path, required=True)
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args()
    pr = json.loads(args.event.read_text(encoding="utf-8")).get("pull_request")
    if not pr:
        parser.error("Expected pull_request event")
    errors = validate(pr.get("title", ""), pr.get("body") or "", args.root)
    for error in errors:
        print("FAIL:", error)
    if not errors:
        print("PASS: structural policy checks; substantive review still required")
    raise SystemExit(bool(errors))


if __name__ == "__main__":
    main()
