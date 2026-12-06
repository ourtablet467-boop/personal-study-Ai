#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
  (cd app/build/outputs/apk/debug && sha256sum app-debug.apk > SHA256SUMS.txt)
  echo "Wrote app/build/outputs/apk/debug/SHA256SUMS.txt"
fi

mkdir -p release-checksums
find integrations/chrome-extension -maxdepth 2 -type f ! -path "*/tests/*" | sort | xargs sha256sum > release-checksums/chrome-extension.sha256
find integrations/windows-agent -maxdepth 1 -type f | sort | xargs sha256sum > release-checksums/windows-agent-source.sha256

if [ -d "integrations/nova-desk/dist" ]; then
  find integrations/nova-desk/dist -type f | sort | xargs sha256sum > release-checksums/nova-desk-dist.sha256
fi

echo "Checksums generated cleanly in release-checksums/"
