#!/usr/bin/env python3
"""Exercise the actual private Plan Flow APK without a ChatGPT account."""
import pathlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

from android_demo_smoke import adb, snapshot, wait_nodes

PACKAGE = "hu.macwulf.bullshitdetector.planflow"
REMOTE = "/sdcard/Download/bsd-diagnostics.txt"


def exact(node, name):
    return node.get("text") == name or node.get("content-desc") == name


def click(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def node(name):
    nodes = wait_nodes(name, lambda ns: any(exact(n, name) for n in ns))
    return next(n for n in nodes if exact(n, name))


def picker_node(n):
    return (n.get("package") or "").endswith(".documentsui")


def save_button(n):
    return picker_node(n) and (exact(n, "Save") or (n.get("resource-id") or "").endswith(":id/action_menu_save"))


def roots_button(n):
    desc = (n.get("content-desc") or "").lower()
    return picker_node(n) and ("roots" in desc or desc == "open navigation drawer")


def downloads_root(n):
    return picker_node(n) and exact(n, "Downloads") and ((n.get("resource-id") or "").endswith(":id/root_name") or n.get("resource-id") == "android:id/title")


def wait_node(label, pred):
    ns = wait_nodes(label, lambda ns: any(pred(n) for n in ns))
    return next(n for n in ns if pred(n))


def settings():
    assert "Status: ok" in adb("shell", "am", "start", "-W", "-n", PACKAGE + "/bsd.app.MainActivity")
    click(node("Settings"))
    for _ in range(3):
        if any(exact(n, "Export diagnostics") for n in snapshot()):
            break
        adb("shell", "input", "swipe", "550", "1650", "550", "750", "420")
    node("Export diagnostics")


def export(evidence, name):
    click(node("Export diagnostics"))
    # Wait for the system picker itself. BACK can cancel it, even when IME state looks stale.
    wait_node("DocumentsUI Save", save_button)
    click(wait_node("DocumentsUI roots", roots_button))
    click(wait_node("Downloads root entry", downloads_root))
    click(wait_node("Save in DocumentsUI", save_button))
    node("Diagnostic report saved.")
    value = adb("exec-out", "cat", REMOTE)
    (evidence / f"{name}.txt").write_text(value + "\n", encoding="utf-8")
    adb("shell", "rm", REMOTE)
    return value


def main():
    apk, evidence = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    evidence.mkdir(parents=True, exist_ok=True)
    assert adb("get-serialno").startswith("emulator-"), "Refusing physical device"
    assert adb("shell", "getprop", "sys.boot_completed") == "1"
    assert "Success" in adb("install", str(apk), timeout=120)
    adb("shell", "input", "keyevent", "82")
    settings()
    print("PASS exact private APK: install and Settings without login", flush=True)
    first = export(evidence, "plan-first")
    assert "detailed=false" in first and "|APP_STARTED|" in first, first
    print("PASS exact private APK: Downloads export", flush=True)
    ns = snapshot()
    switches = [n for n in ns if n.get("class")=="android.widget.Switch"]
    assert len(switches)==1, [n.get("text") for n in ns]
    click(switches[0])
    adb("shell", "am", "force-stop", PACKAGE)
    settings()
    second = export(evidence, "plan-reopened")
    assert "detailed=true" in second and "|SESSION_MISSING|" in second, second
    assert {line for line in first.splitlines() if "|APP_STARTED|" in line}.issubset(second.splitlines())
    assert second.count("|APP_STARTED|")>=2, second
    print("PASS exact private APK: persisted events and opt-in after restart", flush=True)
    click(node("Clear diagnostics"))
    click(node("Clear"))
    node("Local diagnostics cleared.")
    third=export(evidence,"plan-cleared")
    assert not re.search(r"^\d+\|",third,re.M), third
    print("PASS exact private APK: install, Settings without login, export, persistence, switch, and clear", flush=True)


if __name__=="__main__":
    try:
        main()
    except Exception:
        # Capture only the simulator that ran with no account and no user content.
        try:
            if adb("get-serialno").startswith("emulator-"):
                output = pathlib.Path(sys.argv[2])
                output.mkdir(parents=True, exist_ok=True)
                (output / "plan-failure.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
                (output / "plan-failure-ui.txt").write_text(
                    "\n".join(ET.tostring(n, encoding="unicode", method="xml").split("><", 1)[0] for n in snapshot()),
                    encoding="utf-8",
                )
        except (subprocess.SubprocessError, ET.ParseError, OSError):
            pass
        raise
