#!/usr/bin/env bash
# Reproducibly builds the two classic wallpaper assets (005 research.md §R4).
#
#   iOS 6: iPad @2x "100" still, 2048 × 2048 (highest resolution of the same artwork)
#   iOS 4: iPhone 3.5" @2x "100" still, 640 × 960, upscaled 3× to 1920 × 2880
#
# Source: https://github.com/SniperGER/iOS-Wallpapers (master). Output: JPEG q90 in
# app/src/main/res/drawable-nodpi/. Requires macOS `sips` and `curl`.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/res/drawable-nodpi"
BASE="https://raw.githubusercontent.com/SniperGER/iOS-Wallpapers/master"
IOS6_SRC='iPad/9.7" @2x/iOS 6/Stills/100_iPad@2x~ipad.png'
IOS4_SRC='iPhone/3.5" @2x/iOS 4/Stills/100@2x~iphone.png'

command -v sips >/dev/null || { echo "sips (macOS) is required" >&2; exit 1; }

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$OUT"

urlencode() { python3 -I -c 'import sys,urllib.parse;print(urllib.parse.quote(sys.argv[1]))' "$1"; }

fetch() { # $1 = repo path, $2 = local file
  curl -sSfL --max-time 120 -o "$2" "$BASE/$(urlencode "$1")"
  echo "fetched $1"
  echo "  sha256 $(shasum -a 256 "$2" | cut -d' ' -f1)"
}

dims() { sips -g pixelWidth -g pixelHeight "$1" | awk '/pixel/{print $2}' | xargs; }

fetch "$IOS6_SRC" "$WORK/ios6.png"
fetch "$IOS4_SRC" "$WORK/ios4.png"

[ "$(dims "$WORK/ios6.png")" = "2048 2048" ] || { echo "unexpected iOS 6 size: $(dims "$WORK/ios6.png")" >&2; exit 1; }
[ "$(dims "$WORK/ios4.png")" = "640 960" ] || { echo "unexpected iOS 4 size: $(dims "$WORK/ios4.png")" >&2; exit 1; }

# iOS 6: keep native resolution, re-encode.
sips -s format jpeg -s formatOptions 90 "$WORK/ios6.png" --out "$OUT/wallpaper_ios6.jpg" >/dev/null

# iOS 4: 3× upscale (sips uses high-quality resampling), then encode.
sips -z 2880 1920 "$WORK/ios4.png" --out "$WORK/ios4_3x.png" >/dev/null
sips -s format jpeg -s formatOptions 90 "$WORK/ios4_3x.png" --out "$OUT/wallpaper_ios4.jpg" >/dev/null

echo "wallpaper_ios6.jpg $(dims "$OUT/wallpaper_ios6.jpg") $(du -h "$OUT/wallpaper_ios6.jpg" | cut -f1)"
echo "wallpaper_ios4.jpg $(dims "$OUT/wallpaper_ios4.jpg") $(du -h "$OUT/wallpaper_ios4.jpg" | cut -f1)"
