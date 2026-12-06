#!/usr/bin/env python3
"""Exercise the actual private Plan Flow APK without a ChatGPT account."""
import pathlib
import re
import sys
import time

from android_demo_smoke import adb, snapshot, wait_nodes

PACKAGE = "hu.macwulf.bullshitdetector.planflow"
REMOTE = "/sdcard/Download/bsd-diagnostics.txt"


def exact(node, name):
    return node.get("text") == name or node.get("content-desc") == name


def click(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"] if isinstance(node, dict) else node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def node(name):
    nodes = wait_nodes(name, lambda ns: any(exact(n, name) for n in ns))
    return next(n for n in nodes if exact(n, name))


def dismiss_keyboard():
    if re.search(r"(?:mInputShown|mIsInputViewShown)=true", adb("shell", "dumpsys", "input_method")):
        adb("shell", "input", "keyevent", "4")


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
    # Select Downloads explicitly through the Android picker; never use a network destination.
    dismiss_keyboard()
    ns = snapshot()
    if not any(exact(n, "Downloads") for n in ns):
        candidates = [n for n in ns if "roots" in (n.get("content-desc") or "").lower() or
                      (n.get("content-desc") or "") in ("Show roots", "Open navigation drawer")]
        if candidates:
            click(candidates[0])
            click(node("Downloads"))
    time.sleep(1)
    click(node("Save"))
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
    first = export(evidence, "plan-first")
    assert "detailed=false" in first and "|APP_STARTED|" in first, first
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
    click(node("Clear diagnostics"))
    click(node("Clear"))
    node("Local diagnostics cleared.")
    third=export(evidence,"plan-cleared")
    assert not re.search(r"^\d+\|",third,re.M), third
    print("PASS exact private APK: install, Settings without login, export, persistence, switch, and clear", flush=True)


if __name__=="__main__":
    main()
