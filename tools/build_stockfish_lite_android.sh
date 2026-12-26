#!/usr/bin/env bash
# Builds Stockfish 11 for Luft's Lite flavour: app/src/lite/jniLibs/<abi>/libstockfish.so.
#
# Stockfish 11 (2020) is the last release with no neural network, so the binary is tiny, needs
# little memory and also runs on 32-bit phones. Its Makefile predates the current NDK, so the
# sources are compiled directly, with the defines the Makefile would have set.
#
#   ANDROID_NDK_HOME=/path/to/ndk tools/build_stockfish_lite_android.sh [out-dir]
#
# SF_SRC_DIR may point at an existing checkout; it must still be the pinned commit.
# Stockfish is GPL-3.0. Its source for this exact build is the pinned commit below.
set -euo pipefail

SF_TAG=sf_11
SF_COMMIT=c3483fa9a7d7c0ffa9fcc32b467ca844cfb63790
ANDROID_API="${ANDROID_API:-24}"
ABIS="${ABIS:-armeabi-v7a arm64-v8a}"
JOBS="${JOBS:-$(nproc)}"
OUT_DIR="$(realpath -m "${1:-app/src/lite/jniLibs}")"

NDK="${ANDROID_NDK_HOME:-}"
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
[ -n "$NDK" ] && [ -d "$BIN" ] || { echo "error: set ANDROID_NDK_HOME to an Android NDK (r27c or newer)" >&2; exit 1; }

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

SF="${SF_SRC_DIR:-}"
if [ -z "$SF" ]; then
  SF="$WORK/sf"
  git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$SF_TAG" https://github.com/official-stockfish/Stockfish.git "$SF"
fi
ACTUAL="$(git -C "$SF" rev-parse HEAD)"
[ "$ACTUAL" = "$SF_COMMIT" ] || { echo "error: $SF_TAG is $ACTUAL, expected $SF_COMMIT. Refusing to build." >&2; exit 1; }
[ -z "$(git -C "$SF" status --porcelain --untracked-files=no)" ] || { echo "error: the Stockfish checkout has local changes" >&2; exit 1; }

for abi in $ABIS; do
  case "$abi" in
    arm64-v8a) triple=aarch64-linux-android; flags="-DIS_64BIT -DUSE_POPCNT" ;;
    armeabi-v7a) triple=armv7a-linux-androideabi; flags="-mthumb" ;;
    *) echo "error: unsupported ABI $abi" >&2; exit 1 ;;
  esac
  cxx="$BIN/${triple}${ANDROID_API}-clang++"
  obj="$WORK/$abi"; mkdir -p "$obj" "$OUT_DIR/$abi"
  (cd "$SF/src" && printf '%s\0' *.cpp syzygy/*.cpp | xargs -0 -P "$JOBS" -I{} sh -c \
    '"$1" -std=c++11 -O3 -flto -fno-exceptions -fPIE -DNDEBUG $2 -c "$3" -o "$4/$(basename "$3" .cpp).o"' _ "$cxx" "$flags" {} "$obj")
  out="$OUT_DIR/$abi/libstockfish.so"
  # 16 KB pages: Android 15+ on newer phones needs them; older ones do not mind.
  "$cxx" -O3 -flto -pie -static-libstdc++ -Wl,-z,max-page-size=16384 "$obj"/*.o -o "$out"
  "$BIN/llvm-strip" "$out"

  for align in $("$BIN/llvm-readelf" -lW "$out" | awk '$1=="LOAD" { print $NF }'); do
    [ $((align)) -ge 16384 ] || { echo "error: $abi has a LOAD segment aligned to $align" >&2; exit 1; }
  done
  needed="$("$BIN/llvm-readelf" -dW "$out" | awk '/NEEDED/ { gsub(/[\[\]]/, "", $NF); print $NF }' | sort | tr '\n' ' ')"
  for lib in $needed; do
    case "$lib" in libc.so|libm.so|libdl.so) ;; *) echo "error: $abi depends on $lib" >&2; exit 1 ;; esac
  done
  echo "$abi: $(( $(stat -c %s "$out") / 1024 )) KB, needs: $needed sha256 $(sha256sum "$out" | cut -d' ' -f1)"
done

# The Full build takes the 64-bit one along, to explain moves (Stockfish 19 cannot name its reasons).
full="$(dirname "$0")/../app/src/full/jniLibs/arm64-v8a"
if [ $# -eq 0 ] && [ -f "$OUT_DIR/arm64-v8a/libstockfish.so" ]; then
  mkdir -p "$full"
  cp "$OUT_DIR/arm64-v8a/libstockfish.so" "$full/libstockfish11.so"
fi
