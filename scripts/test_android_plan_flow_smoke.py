"""Selectors replay the UI nodes captured from API 35 run 47685348483."""
import pathlib
import tempfile
import unittest
from unittest.mock import patch

import android_demo_smoke as demo
from xml.etree import ElementTree as ET

import android_plan_flow_smoke as smoke

DOCS = "com.google.android.documentsui"
SAVE = '<node text="SAVE" resource-id="android:id/button1" class="android.widget.Button" package="com.google.android.documentsui" content-desc="" clickable="true" enabled="true" bounds="[850,1758][1048,1866]" />'
DOWNLOADS = '<node text="Downloads" resource-id="com.google.android.documentsui:id/breadcrumb_text" class="android.widget.TextView" package="com.google.android.documentsui" />'


class PickerTest(unittest.TestCase):
    def test_detail_identity_is_not_the_android_class_name(self):
        node = ET.Element("node", {
            "package": smoke.PACKAGE, "class": "android.view.View",
            "resource-id": "bsd_diagnostics_detail", "checkable": "true", "enabled": "true", "checked": "false",
        })
        self.assertTrue(smoke.is_detail_toggle(node))
        node.set("checked", "true")
        self.assertTrue(smoke.is_detail_toggle(node))
        node.set("resource-id", "")
        self.assertFalse(smoke.is_detail_toggle(node))

    def test_api35_capture(self):
        save = ET.fromstring(SAVE)
        root = ET.fromstring(DOWNLOADS)
        self.assertTrue(smoke.save_button(save))
        self.assertTrue(smoke.in_downloads([save, root]))
        self.assertFalse(smoke.downloads_root(root))
        self.assertFalse(smoke.in_downloads([save, root, ET.Element("node", {"text": "Other", "package": DOCS, "resource-id": DOCS + ":id/breadcrumb_text"})]))

    def test_unrelated_or_disabled_buttons_fail(self):
        for key, value in [("package", smoke.PACKAGE), ("enabled", "false"), ("class", "android.widget.TextView")]:
            node = ET.fromstring(SAVE)
            node.set(key, value)
            self.assertFalse(smoke.save_button(node))

    def test_root_entry_not_another_breadcrumb(self):
        for resource_id in ("android:id/title", DOCS + ":id/root_name"):
            n = ET.Element("node", {"text": "Downloads", "resource-id": resource_id, "package": DOCS})
            self.assertTrue(smoke.downloads_root(n))
        self.assertFalse(smoke.downloads_root(ET.fromstring(DOWNLOADS)))

    def test_export_uses_new_suffixed_file_and_does_not_close_picker(self):
        export_button = ET.Element("node", text="Export diagnostics")
        receipt = ET.Element("node", text="Diagnostic report saved.")
        save, downloads = ET.fromstring(SAVE), ET.fromstring(DOWNLOADS)
        first = "/sdcard/Download/bsd-diagnostics.txt"
        second = "/sdcard/Download/bsd-diagnostics (1).txt"
        output = "BSD diagnostics v5\ndetailed=true\nepoch_ms|event|a|b|c|run|claim\n1|APP_STARTED|0|0|0|0|0"

        def find_visible(label, predicate, **kwargs):
            node = {"Export diagnostics": export_button, "Diagnostic report saved.": receipt}[label]
            self.assertTrue(predicate(node))
            return node
        with tempfile.TemporaryDirectory() as home:
            with (
                patch.object(smoke, "scroll_find", side_effect=find_visible) as visible,
                patch.object(smoke, "click") as clicks,
                patch.object(smoke, "wait_nodes", return_value=[save, downloads]),
                patch.object(smoke.time, "sleep"),
                patch.object(smoke, "adb", side_effect=[first, first, first + "\n" + second, output]) as adb,
            ):
                self.assertEqual(smoke.export(pathlib.Path(home), "export"), output)
                self.assertEqual((pathlib.Path(home) / "export.txt").read_text().strip(), output)
                self.assertEqual([x.args[0] for x in clicks.call_args_list], [export_button, save])
                adb.assert_called_with("exec-out", "cat '" + second + "'")
                self.assertEqual([x.args[0] for x in visible.call_args_list], ["Export diagnostics", "Diagnostic report saved."])

    def test_report_claim_below_the_fold_and_missing_node(self):
        view = ET.Element("node", scrollable="true", bounds="[0,198][1080,1686]")
        claim = ET.Element("node", text="50% more protein", bounds="[80,800][600,850]")
        with patch.object(demo, "snapshot", side_effect=[[view], [view, claim]]), patch.object(demo, "adb") as adb:
            demo.tap("50% more protein", scroll="down")
            first, second = [x.args for x in adb.call_args_list]
            self.assertEqual(first[:3], ("shell", "input", "swipe"))
            self.assertGreater(int(first[4]), int(first[6]))
            self.assertEqual(second, ("shell", "input", "tap", "340", "825"))
        with patch.object(demo, "snapshot", return_value=[view]), patch.object(demo, "adb") as adb:
            with self.assertRaisesRegex(AssertionError, "after 2 swipes"):
                demo.scroll_find("missing", lambda n: False, max_swipes=2)
            self.assertEqual(adb.call_count, 2)


if __name__ == "__main__":
    unittest.main()
