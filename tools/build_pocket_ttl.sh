#!/bin/sh
# pocket_ttl yardımcısını Android NDK ile her ABI için derler.
#
# Çıktı dosyaları jniLibs altına "libpocket_ttl.so" adıyla yazılır çünkü AGP
# yalnızca bu dizinden paketleme yapar. Dosyalar paylaşımlı kütüphane değil,
# PIE yürütülebilir dosyadır; uygulama bunları /data/adb/pocket-router/bin
# altına kopyalayıp çalıştırır.
#
# Kullanım:
#   ANDROID_NDK_ROOT=/path/to/ndk ./tools/build_pocket_ttl.sh
#   ./tools/build_pocket_ttl.sh --ndk /path/to/ndk --abi arm64-v8a
set -eu

REPO_ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
SOURCE="$REPO_ROOT/app/src/main/cpp/pocket_ttl.c"
OUTPUT_ROOT="$REPO_ROOT/app/src/main/jniLibs"
MIN_API=26

NDK_ROOT=${ANDROID_NDK_ROOT:-}
ONLY_ABI=

usage() {
    echo "Kullanım: $0 [--ndk <yol>] [--abi <abi>]" >&2
    echo "ABI seçenekleri: arm64-v8a, armeabi-v7a, x86_64 (varsayılan: hepsi)" >&2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --ndk) NDK_ROOT=${2:-}; shift 2 ;;
        --abi) ONLY_ABI=${2:-}; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) usage; exit 2 ;;
    esac
done

if [ -z "$NDK_ROOT" ] || [ ! -d "$NDK_ROOT" ]; then
    echo "Android NDK bulunamadı. ANDROID_NDK_ROOT ayarla veya --ndk ver." >&2
    exit 1
fi
if [ ! -r "$SOURCE" ]; then
    echo "Kaynak bulunamadı: $SOURCE" >&2
    exit 1
fi

HOST_TAG=
case "$(uname -s)-$(uname -m)" in
    Darwin-arm64) HOST_TAG=darwin-x86_64 ;;
    Darwin-*) HOST_TAG=darwin-x86_64 ;;
    Linux-x86_64) HOST_TAG=linux-x86_64 ;;
    *) echo "Desteklenmeyen derleme ortamı: $(uname -s)-$(uname -m)" >&2; exit 1 ;;
esac

TOOLCHAIN="$NDK_ROOT/toolchains/llvm/prebuilt/$HOST_TAG"
if [ ! -d "$TOOLCHAIN" ]; then
    echo "NDK araç zinciri bulunamadı: $TOOLCHAIN" >&2
    exit 1
fi

# ABI -> clang hedef üçlüsü
target_triple() {
    case "$1" in
        arm64-v8a) echo "aarch64-linux-android$MIN_API" ;;
        armeabi-v7a) echo "armv7a-linux-androideabi$MIN_API" ;;
        x86_64) echo "x86_64-linux-android$MIN_API" ;;
        *) return 1 ;;
    esac
}

build_abi() {
    abi=$1
    triple=$(target_triple "$abi") || { echo "Bilinmeyen ABI: $abi" >&2; return 1; }
    compiler="$TOOLCHAIN/bin/${triple}-clang"
    if [ ! -x "$compiler" ]; then
        echo "Derleyici bulunamadı: $compiler" >&2
        return 1
    fi
    out_dir="$OUTPUT_ROOT/$abi"
    mkdir -p "$out_dir"
    tmp_out="$out_dir/libpocket_ttl.so.tmp"
    echo "Derleniyor: $abi ($triple)"
    # _GNU_SOURCE: SO_RCVBUFFORCE sabiti için gerekli.
    # -pie/-fPIE: dosya kütüphane değil, çalıştırılabilir olarak paketleniyor.
    "$compiler" \
        -D_GNU_SOURCE \
        -O2 \
        -Wall -Wextra \
        -std=c11 \
        -fPIE -pie \
        -fno-exceptions \
        -o "$tmp_out" \
        "$SOURCE"
    chmod 755 "$tmp_out"
    mv "$tmp_out" "$out_dir/libpocket_ttl.so"
    echo "  -> $out_dir/libpocket_ttl.so"
}

if [ -n "$ONLY_ABI" ]; then
    build_abi "$ONLY_ABI"
else
    build_abi arm64-v8a
    build_abi armeabi-v7a
    build_abi x86_64
fi

echo "Tamam. Modülün bin/pocket_ttl kopyasını da güncellemeyi unutma:"
echo "  cp app/src/main/jniLibs/arm64-v8a/libpocket_ttl.so kernelsu/pocket-router-core/bin/pocket_ttl"
