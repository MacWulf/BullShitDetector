import tempfile
import unittest
from pathlib import Path
from scripts.check_policy import CHECKS, FIELDS, OWNER_SCOPE, PRODUCT_ACCEPTANCE, REPO, validate


class PolicyTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.path = self.root / "docs/reuse/BSD-45.md"
        self.path.parent.mkdir(parents=True)
        self.fields = dict.fromkeys(FIELDS, "documented value")
        self.fields.update(Ticket="BSD-45", Decision="REUSE", Approval="N/A")
        self.body = ("Jira: https://wolfprojects.atlassian.net/browse/BSD-45\n"
                     "Reuse record: docs/reuse/BSD-45.md\n" +
                     "\n".join("- [x] " + x for x in CHECKS))
        self.write_record()

    def write_record(self):
        self.path.write_text("\n".join(k + ": " + v for k, v in self.fields.items()), encoding="utf-8")

    def errors(self, title="BSD-45 policy", body=None):
        return validate(title, self.body if body is None else body, self.root)

    def test_valid(self):
        self.assertEqual(self.errors(), [])

    def test_missing_key(self):
        self.assertTrue(self.errors("No ticket"))

    def test_multiple_keys(self):
        self.assertTrue(self.errors("BSD-45 BSD-46"))

    def test_wrong_jira_link(self):
        self.assertTrue(self.errors(body=self.body.replace("browse/BSD-45", "browse/BSD-46")))

    def test_unchecked_item(self):
        self.assertTrue(self.errors(body=self.body.replace("[x]", "[ ]", 1)))

    def test_missing_record(self):
        self.path.unlink()
        self.assertTrue(self.errors())

    def test_wrong_record_ticket(self):
        self.fields["Ticket"] = "BSD-46"
        self.write_record()
        self.assertTrue(self.errors())

    def test_no_go(self):
        self.fields["Decision"] = "NO-GO"
        self.write_record()
        self.assertTrue(self.errors())

    def test_build_without_approval(self):
        self.fields["Decision"] = "BUILD"
        self.write_record()
        self.assertTrue(self.errors())

    def test_build_with_approval_reference(self):
        self.fields.update(Decision="BUILD", Approval="https://wolfprojects.atlassian.net/browse/BSD-45")
        self.write_record()
        self.assertEqual(self.errors(), [])

    def test_placeholder(self):
        self.fields["License"] = "[fill in]"
        self.write_record()
        self.assertTrue(self.errors())


class SnapshotPolicyTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.path = self.root / "docs" / "reuse" / "BSD-1.md"
        self.path.parent.mkdir(parents=True)
        self.record = dict.fromkeys(FIELDS, "documented value")
        self.record.update(Ticket="BSD-1", Decision="NO-GO", Approval="Historical audit")
        self.path.write_text("\n".join(f"{key}: {value}" for key, value in self.record.items()), encoding="utf-8")
        self.body = (
            "Jira: https://wolfprojects.atlassian.net/browse/BSD-1\n"
            "Reuse record: docs/reuse/BSD-1.md\n"
            f"Owner scope: {OWNER_SCOPE}\n"
            f"Product acceptance: {PRODUCT_ACCEPTANCE}\n"
            + "\n".join("- [ ] " + check for check in CHECKS)
        )
        self.event = {"number": 3, "repository": {"full_name": REPO}, "pull_request": {
            "number": 3, "head": {"ref": "develop/bsd-phase-1", "repo": {"full_name": REPO}},
            "base": {"ref": "main", "repo": {"full_name": REPO}},
        }}

    def errors(self, body=None, event=True):
        return validate("BSD-1 snapshot", self.body if body is None else body, self.root,
                        event=self.event if event is True else event)

    def test_owner_approved_snapshot_does_not_claim_acceptance(self):
        self.assertEqual(self.errors(), [])

    def test_pr_text_alone_cannot_opt_in(self):
        self.assertTrue(any("NO-GO" in error for error in self.errors(event=None)))

    def test_other_pr_cannot_opt_in(self):
        self.event["number"] = self.event["pull_request"]["number"] = 4
        self.assertTrue(any("NO-GO" in error for error in self.errors()))

    def test_other_branch_cannot_opt_in(self):
        self.event["pull_request"]["head"]["ref"] = "develop/something-else"
        self.assertTrue(any("NO-GO" in error for error in self.errors()))

    def test_other_target_cannot_opt_in(self):
        self.event["pull_request"]["base"]["ref"] = "release"
        self.assertTrue(any("NO-GO" in error for error in self.errors()))

    def test_fork_with_same_branch_cannot_opt_in(self):
        self.event["pull_request"]["head"]["repo"]["full_name"] = "fork/BullShitDetector"
        self.assertTrue(any("NO-GO" in error for error in self.errors()))

    def test_copied_workflow_cannot_opt_in(self):
        self.event["repository"]["full_name"] = "other/BullShitDetector"
        self.assertTrue(any("NO-GO" in error for error in self.errors()))

    def test_bad_owner_scope_is_rejected(self):
        self.assertTrue(any("Owner scope" in error for error in self.errors(
            body=self.body.replace(OWNER_SCOPE, PRODUCT_ACCEPTANCE))))

    def test_duplicate_owner_scope_is_rejected(self):
        self.assertTrue(any("Owner scope" in error for error in self.errors(
            body=self.body + f"\nOwner scope: {OWNER_SCOPE}")))

    def test_product_acceptance_link_is_required(self):
        self.assertTrue(any("Product acceptance" in error for error in self.errors(
            body=self.body.replace(f"Product acceptance: {PRODUCT_ACCEPTANCE}", ""))))

    def test_historical_audit_still_has_required_fields(self):
        self.path.write_text("Ticket: BSD-1\nDecision: NO-GO", encoding="utf-8")
        self.assertTrue(any("Sources" in error for error in self.errors()))


if __name__ == "__main__":
    unittest.main()
