#!/bin/sh
# Emulator runner spawns one shell per input line, so keep the workflow command atomic.
set -eu
case "${1-}" in
  true) test -s plan-apk/app-planPreview.apk ;;
  false) ;;
  *) echo "Invalid Plan Flow selection" >&2; exit 2 ;;
esac
python3 scripts/android_demo_smoke.py demo-apk/app-debug.apk smoke-evidence
if [ "$1" = true ]; then
  python3 scripts/android_plan_flow_smoke.py plan-apk/app-planPreview.apk smoke-evidence
fi
