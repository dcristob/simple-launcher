#!/usr/bin/env sh
# Fails if the merged manifest requests the INTERNET permission.
# Simple Launcher promises never to touch the network; CI enforces it.
set -eu
manifest="${1:-app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml}"
if [ ! -f "$manifest" ]; then
    echo "Merged manifest not found: $manifest (run ./gradlew assembleDebug first)" >&2
    exit 2
fi
if grep -q 'android.permission.INTERNET' "$manifest"; then
    echo "ERROR: android.permission.INTERNET found in $manifest" >&2
    exit 1
fi
echo "OK: no INTERNET permission in $manifest"
