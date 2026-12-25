#!/bin/sh
# Builds the tiny pocket_tether.dex helper used by pocketd to start/stop
# Android Wi-Fi tethering without modifying the Android app.
#
# Usage:
#   ./tools/build_pocket_tether.sh
#   ./tools/build_pocket_tether.sh --sdk /path/to/sdk --java-home /path/to/jdk
set -eu

REPO_ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
SRC="$REPO_ROOT/kernelsu/pocket-router-core/tether-src/PocketTether.java"
OUT_DEX="$REPO_ROOT/kernelsu/pocket-router-core/bin/pocket_tether.dex"

SDK_DIR=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
JAVA_DIR=${JAVA_HOME:-}

usage() {
    echo "Usage: $0 [--sdk <path>] [--java-home <path>]" >&2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --sdk) SDK_DIR=${2:-}; shift 2 ;;
        --java-home) JAVA_DIR=${2:-}; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) usage; exit 2 ;;
    esac
done

if [ ! -r "$SRC" ]; then
    echo "Source not found: $SRC" >&2
    exit 1
fi

if [ -n "$JAVA_DIR" ] && [ "$JAVA_DIR" != "/usr" ] && [ -x "$JAVA_DIR/bin/javac" ]; then
    :
else
    JAVA_DIR=
    if [ "$(uname -s)" = "Darwin" ] && [ -x /usr/libexec/java_home ]; then
        CANDIDATE=$(/usr/libexec/java_home 2>/dev/null || true)
        if [ -n "$CANDIDATE" ] && [ "$CANDIDATE" != "/usr" ] && [ -x "$CANDIDATE/bin/javac" ]; then
            JAVA_DIR="$CANDIDATE"
        fi
    fi
    if [ -z "$JAVA_DIR" ] && [ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/javac" ]; then
        JAVA_DIR="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    fi
    if [ -z "$JAVA_DIR" ] && command -v javac >/dev/null 2>&1; then
        JAVAC_BIN=$(command -v javac)
        if [ "$(uname -s)" != "Darwin" ] || [ "$JAVAC_BIN" != "/usr/bin/javac" ]; then
            JAVA_DIR=$(CDPATH= cd -- "$(dirname -- "$JAVAC_BIN")/.." && pwd)
        fi
    fi
    if [ -z "$JAVA_DIR" ] || [ ! -x "$JAVA_DIR/bin/javac" ]; then
        echo "javac not found. Set JAVA_HOME or pass --java-home." >&2
        exit 1
    fi
fi

export JAVA_HOME="$JAVA_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
JAVAC="$JAVA_HOME/bin/javac"

if [ -z "$SDK_DIR" ] || [ ! -d "$SDK_DIR" ]; then
    if [ -d "$HOME/Library/Android/sdk" ]; then
        SDK_DIR="$HOME/Library/Android/sdk"
    elif [ -d "/usr/local/lib/android/sdk" ]; then
        SDK_DIR="/usr/local/lib/android/sdk"
    else
        echo "Android SDK not found. Set ANDROID_HOME or pass --sdk." >&2
        exit 1
    fi
fi

ANDROID_JAR=$(find "$SDK_DIR/platforms" -mindepth 2 -maxdepth 2 -name android.jar 2>/dev/null | sort -V | tail -n 1 || true)
if [ -z "$ANDROID_JAR" ] || [ ! -r "$ANDROID_JAR" ]; then
    echo "android.jar not found under $SDK_DIR/platforms" >&2
    exit 1
fi

D8_BIN=$(find "$SDK_DIR/build-tools" -mindepth 2 -maxdepth 2 -name d8 2>/dev/null | sort -V | tail -n 1 || true)
if [ -z "$D8_BIN" ] || [ ! -x "$D8_BIN" ]; then
    echo "d8 not found under $SDK_DIR/build-tools" >&2
    exit 1
fi

TMP_DIR=$(mktemp -d "${TMPDIR:-/tmp}/pocket_tether.XXXXXX")
trap 'rm -rf "$TMP_DIR"' EXIT INT TERM

mkdir -p "$TMP_DIR/classes" "$(dirname -- "$OUT_DEX")"

echo "javac: $("$JAVAC" -version 2>&1)"
echo "android.jar: $ANDROID_JAR"
echo "d8: $D8_BIN"

"$JAVAC" --release 11 -cp "$ANDROID_JAR" -d "$TMP_DIR/classes" "$SRC"
"$D8_BIN" --min-api 26 --output "$TMP_DIR" "$TMP_DIR/classes"/*.class

if [ ! -s "$TMP_DIR/classes.dex" ]; then
    echo "d8 did not produce classes.dex" >&2
    exit 1
fi

cp "$TMP_DIR/classes.dex" "$OUT_DEX"
chmod 644 "$OUT_DEX"
printf 'pocket_tether.dex: %s bytes -> %s\n' "$(wc -c < "$OUT_DEX" | tr -d ' ')" "$OUT_DEX"
