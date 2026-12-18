#!/usr/bin/env bash
# Runs the client tests of one loader in a virtual display with software rendering.
# Usage: tools/clienttest.sh fabric|neoforge
# Needs xvfb-run. The report is <loader>/build/clienttest/clienttest-report.txt, screenshots are in
# <loader>/build/clienttest/screenshots. See docs/DEVELOPMENT.md, "Client tests".
set -euo pipefail
loader=${1:?usage: tools/clienttest.sh fabric|neoforge}
cd "$(dirname "$0")/.."
LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x800x24" ./gradlew ":${loader}:runClientTest"
