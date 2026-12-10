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


REPO = "MacWulf/BullShitDetector"
OWNER_SCOPE = "https://wolfprojects.atlassian.net/browse/BSD-45#comment-21476"
PRODUCT_ACCEPTANCE = "https://wolfprojects.atlassian.net/browse/BSD-25"


def is_phase_one_snapshot(key, event):
    """Recognize only the owner-approved, in-repo historical consolidation."""
    pr = (event or {}).get("pull_request") or {}
    head, base = pr.get("head") or {}, pr.get("base") or {}
    return (
        key == "BSD-1"
        and (event or {}).get("number") == 3
        and pr.get("number") == 3
        and ((event or {}).get("repository") or {}).get("full_name") == REPO
        and (head.get("repo") or {}).get("full_name") == REPO
        and (base.get("repo") or {}).get("full_name") == REPO
        and head.get("ref") == "develop/bsd-phase-1"
        and base.get("ref") == "main"
    )


def validate(title, body, root, *, event=None):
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
    if decision == "NO-GO" and is_phase_one_snapshot(key, event):
        for label, url in (("Owner scope", OWNER_SCOPE), ("Product acceptance", PRODUCT_ACCEPTANCE)):
            entries = re.findall(r"^" + re.escape(label) + r":[ \t]*(.*)$", body, re.M)
            if len(entries) != 1 or entries[0].strip() != url:
                errors.append("Historical snapshot requires one matching " + label + ": " + url)
        return errors
    for check in CHECKS:
        if not re.search(r"^- \[[xX]\] " + re.escape(check) + r"\s*$", body, re.M):
            errors.append("Missing checked item: " + check)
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
    event = json.loads(args.event.read_text(encoding="utf-8"))
    pr = event.get("pull_request")
    if not pr:
        parser.error("Expected pull_request event")
    errors = validate(pr.get("title", ""), pr.get("body") or "", args.root, event=event)
    for error in errors:
        print("FAIL:", error)
    if not errors:
        key = next(iter(KEY_RE.findall(pr.get("title", ""))), "")
        if is_phase_one_snapshot(key, event):
            print("NOTE: BSD-1 historical audit is not product acceptance. See BSD-25.")
        print("PASS: structural policy checks; substantive review still required")
    raise SystemExit(bool(errors))


if __name__ == "__main__":
    main()
