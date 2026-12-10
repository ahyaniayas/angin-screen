#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME to your Android SDK directory}"
: "${ANGIN_KEYSTORE:?Set ANGIN_KEYSTORE to your release keystore}"
: "${ANGIN_KEYSTORE_PASSWORD:?Set ANGIN_KEYSTORE_PASSWORD to your keystore password}"

input="$project/app/build/outputs/apk/release/app-release-unsigned.apk"
output="${1:-$project/dist/angin-screen.apk}"
tools_dir="$sdk/build-tools/36.0.0"
mkdir -p "$(dirname "$output")"

"$tools_dir/apksigner" sign --ks "$ANGIN_KEYSTORE" \
    --ks-key-alias angin-screen --ks-pass env:ANGIN_KEYSTORE_PASSWORD \
    --v4-signing-enabled false --out "$output" "$input"
"$tools_dir/apksigner" verify --print-certs "$output"
