#!/bin/sh
# Builds Pocket Router Core end-to-end: Go tests, ARM64 daemon binary,
# pocket_ttl helper (NDK), and distributable KernelSU module zip.
#
# Works on macOS or Linux. Go and Android NDK must be installed on the host;
# run this script on the developer machine rather than inside a sandbox.
#
# Usage:
#   ./tools/build_core.sh
#   ANDROID_NDK_ROOT=/path/to/ndk ./tools/build_core.sh
#   ./tools/build_core.sh --skip-tests --no-package
set -eu

REPO_ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
MODULE_DIR="$REPO_ROOT/kernelsu/pocket-router-core"
SRC_DIR="$MODULE_DIR/pocketd-src"
HELPER_SRC="$REPO_ROOT/app/src/main/cpp/pocket_ttl.c"
JNI_ARM64="$REPO_ROOT/app/src/main/jniLibs/arm64-v8a/libpocket_ttl.so"
DIST_DIR="$REPO_ROOT/kernelsu/dist"
ZIP_PATH="$DIST_DIR/pocket-router-core.zip"

SKIP_TESTS=0
PACKAGE=1

usage() {
    echo "Usage: $0 [--skip-tests] [--no-package] [--ndk <path>]" >&2
}

NDK_ARG=
while [ $# -gt 0 ]; do
    case "$1" in
        --skip-tests) SKIP_TESTS=1; shift ;;
        --no-package) PACKAGE=0; shift ;;
        --ndk) NDK_ARG=${2:-}; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) usage; exit 2 ;;
    esac
done

step() { printf '\n==> %s\n' "$1"; }

if ! command -v go >/dev/null 2>&1; then
    echo "Go not found. macOS: brew install go (or go.dev/dl)." >&2
    exit 1
fi
printf 'go: %s\n' "$(go version)"

if [ "$SKIP_TESTS" -eq 0 ]; then
    step "Go tests"
    go -C "$SRC_DIR" test ./...
fi

step "Building pocketd (linux/arm64)"
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 \
    go -C "$SRC_DIR" build -trimpath -ldflags='-s -w' -o ../bin/pocketd .

step "Building pocket_ttl (NDK)"
if [ -n "$NDK_ARG" ]; then
    "$REPO_ROOT/tools/build_pocket_ttl.sh" --ndk "$NDK_ARG" --abi arm64-v8a
else
    "$REPO_ROOT/tools/build_pocket_ttl.sh" --abi arm64-v8a
fi
cp "$JNI_ARM64" "$MODULE_DIR/bin/pocket_ttl"

step "Building pocket_tether.dex"
"$REPO_ROOT/tools/build_pocket_tether.sh"

chmod 755 "$MODULE_DIR/bin/pocketd" "$MODULE_DIR/bin/pocket_ttl" \
    "$MODULE_DIR/service.sh" "$MODULE_DIR/pocketd.sh" \
    "$MODULE_DIR/action.sh" "$MODULE_DIR/uninstall.sh" \
    "$MODULE_DIR/open.sh" "$MODULE_DIR/META-INF/com/google/android/update-binary"
chmod 644 "$MODULE_DIR/bin/pocket_tether.dex"

# Version check: confirm the helper binary exposes the expected usage line.
if command -v strings >/dev/null 2>&1; then
    printf 'pocket_ttl: %s\n' "$(strings "$MODULE_DIR/bin/pocket_ttl" | grep -m1 '^Usage: ' || true)"
fi
printf 'pocketd: %s bytes, %s\n' \
    "$(wc -c < "$MODULE_DIR/bin/pocketd" | tr -d ' ')" \
    "$(file -b "$MODULE_DIR/bin/pocketd" 2>/dev/null | cut -c1-40 || echo '')"

if [ "$PACKAGE" -eq 1 ]; then
    step "Packaging module zip"
    mkdir -p "$DIST_DIR"
    rm -f "$ZIP_PATH"
    ( cd "$MODULE_DIR" && zip -q -r -X "$ZIP_PATH" \
        META-INF module.prop service.sh customize.sh action.sh uninstall.sh open.sh pocketd.sh \
        bin webroot pocketd-src tether-src )
    printf '%s\n' "-> $ZIP_PATH"
    if command -v md5sum >/dev/null 2>&1; then
        md5sum "$ZIP_PATH"
    elif command -v md5 >/dev/null 2>&1; then
        md5 "$ZIP_PATH"
    fi
fi

step "Done"
echo "Before flashing: module requires Core 0.8.0+ and arm64 for KernelSU / Magisk / APatch; reboot after updating."
