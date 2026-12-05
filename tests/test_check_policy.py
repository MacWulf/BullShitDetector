import tempfile
import unittest
from pathlib import Path
from scripts.check_policy import CHECKS, FIELDS, validate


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


if __name__ == "__main__":
    unittest.main()
