#!/usr/bin/env python3
"""Exercise the actual private Plan Flow APK without a ChatGPT account."""
import hashlib
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from android_demo_smoke import adb, scroll_find, snapshot, wait_nodes

PACKAGE = "hu.macwulf.bullshitdetector.planflow"
DOWNLOAD_DIR = "/sdcard/Download"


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
    return (
        picker_node(n) and n.get("enabled") == "true"
        and n.get("class") == "android.widget.Button"
        and (n.get("resource-id") in {"android:id/button1", "com.google.android.documentsui:id/action_menu_save"}
             or (n.get("text") or "").strip().casefold() == "save")
    )


def in_downloads(ns):
    crumbs = [
        n.get("text") for n in ns
        if picker_node(n) and (n.get("resource-id") or "").endswith(":id/breadcrumb_text")
    ]
    return crumbs == ["Downloads"]


def roots_button(n):
    desc = (n.get("content-desc") or "").lower()
    return picker_node(n) and ("roots" in desc or desc == "open navigation drawer")


def downloads_root(n):
    return picker_node(n) and exact(n, "Downloads") and (
        (n.get("resource-id") or "").endswith(":id/root_name") or n.get("resource-id") == "android:id/title"
    )


def wait_node(label, pred):
    ns = wait_nodes(label, lambda ns: any(pred(n) for n in ns))
    return next(n for n in ns if pred(n))


def is_detail_toggle(n):
    return (
        n.get("package") == PACKAGE
        and (n.get("resource-id") or "").split("/")[-1] == "bsd_diagnostics_detail"
        and n.get("checkable") == "true"
        and n.get("enabled") == "true"
    )


def detail_control(state):
    ns = wait_nodes("Detailed events control checked=" + state, lambda ns: any(
        is_detail_toggle(n) and n.get("checked") == state for n in ns
    ))
    matches = [n for n in ns if is_detail_toggle(n)]
    assert len(matches) == 1, f"Expected one diagnostics switch, found {len(matches)}"
    assert matches[0].get("checked") == state
    return matches[0]


def settings():
    assert "Status: ok" in adb("shell", "am", "start", "-W", "-n", PACKAGE + "/bsd.app.MainActivity")
    click(node("Settings"))
    for _ in range(3):
        if any(exact(n, "Export diagnostics") for n in snapshot()):
            break
        adb("shell", "input", "swipe", "550", "1650", "550", "750", "420")
    node("Export diagnostics")


def exported_paths():
    # Android can append a numeric suffix when the same suggested name is saved again.
    paths = adb("shell", "find /sdcard/Download -maxdepth 1 -type f -name 'bsd-diagnostics*.txt'").splitlines()
    return {p for p in paths if re.fullmatch(re.escape(DOWNLOAD_DIR) + r"/bsd-diagnostics(?: \(\d+\))?\.txt", p)}


def export(evidence, name):
    before = exported_paths()
    click(scroll_find("Export diagnostics", lambda n: exact(n, "Export diagnostics"), direction="up"))
    # Wait for the system picker itself. BACK can cancel it, even when IME state looks stale.
    ns = wait_nodes("DocumentsUI with Save", lambda ns: any(save_button(n) for n in ns))
    if not in_downloads(ns):
        click(wait_node("DocumentsUI roots", roots_button))
        click(wait_node("Downloads root entry", downloads_root))
        ns = wait_nodes("Downloads root with Save", lambda ns: in_downloads(ns) and any(save_button(n) for n in ns))
    click(next(n for n in ns if save_button(n)))
    # Document creation may precede the app callback and write. Verify the new file itself.
    deadline = time.monotonic() + 20
    value = ""
    new_paths = set()
    while time.monotonic() < deadline:
        new_paths = exported_paths() - before
        assert len(new_paths) <= 1, f"Expected one new diagnostic file, found {len(new_paths)}"
        if new_paths:
            remote = next(iter(new_paths))
            value = adb("exec-out", "cat '" + remote + "'")
            if value.startswith("BSD diagnostics v") and "epoch_ms|event|" in value:
                break
        time.sleep(0.5)
    else:
        raise AssertionError(f"Diagnostics file missing or invalid after Save; new files: {len(new_paths)}")
    scroll_find("Diagnostic report saved.", lambda n: exact(n, "Diagnostic report saved."))
    (evidence / f"{name}.txt").write_text(value + "\n", encoding="utf-8")
    return value


def main():
    apk, evidence = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    evidence.mkdir(parents=True, exist_ok=True)
    assert adb("get-serialno").startswith("emulator-"), "Refusing physical device"
    assert adb("shell", "getprop", "sys.boot_completed") == "1"
    adb("shell", "wm", "size", "1080x2160")
    adb("shell", "wm", "density", "360")
    print("Plan Flow APK SHA-256: " + hashlib.sha256(apk.read_bytes()).hexdigest(), flush=True)
    assert "Success" in adb("install", str(apk), timeout=120)
    assert adb("shell", "pm", "path", PACKAGE).startswith("package:")
    adb("shell", "input", "keyevent", "82")
    settings()
    print("PASS exact private APK: install and Settings without login", flush=True)
    detail_control("true")
    first = export(evidence, "plan-first")
    assert "detailed=true" in first and "|APP_STARTED|" in first, first
    print("PASS exact private APK: Downloads export (detailed by default)", flush=True)
    scroll_find("Detailed events", lambda n: is_detail_toggle(n), direction="up")
    click(detail_control("true"))
    detail_control("false")
    adb("shell", "am", "force-stop", PACKAGE)
    settings()
    detail_control("false")
    disabled = export(evidence, "plan-disabled")
    assert "detailed=false" in disabled, disabled
    scroll_find("Detailed events", lambda n: is_detail_toggle(n), direction="up")
    click(detail_control("false"))
    detail_control("true")
    adb("shell", "am", "force-stop", PACKAGE)
    settings()
    detail_control("true")
    second = export(evidence, "plan-reopened")
    assert "detailed=true" in second and "|SESSION_MISSING|" in second, second
    assert {line for line in first.splitlines() if "|APP_STARTED|" in line}.issubset(second.splitlines())
    assert second.count("|APP_STARTED|")>=2, second
    print("PASS exact private APK: persisted events and explicit switch changes after restart", flush=True)
    click(node("Clear diagnostics"))
    node("Clear local diagnostics?")
    click(node("Clear"))
    scroll_find("Local diagnostics cleared.", lambda n: exact(n, "Local diagnostics cleared."))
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
                    "\n".join(ET.tostring(ET.Element("node", n.attrib), encoding="unicode") for n in snapshot()),
                    encoding="utf-8",
                )
        except (subprocess.SubprocessError, ET.ParseError, OSError):
            pass
        raise
