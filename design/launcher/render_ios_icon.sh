#!/bin/sh
# Rasterises icon_ios.svg (written by icon.py) into the iOS app icon: 1024 × 1024, no alpha.
set -e
cd "$(dirname "$0")"
tmp=$(mktemp -d)
qlmanage -t -s 1024 -o "$tmp" icon_ios.svg >/dev/null
out=../../ios/Geryon/Resources/Assets.xcassets/AppIcon.appiconset/icon.png
# Through JPEG and back, which drops the alpha channel App Store icons may not have.
sips -s format jpeg -s formatOptions 100 "$tmp/icon_ios.svg.png" --out "$tmp/icon.jpg" >/dev/null
sips -s format png "$tmp/icon.jpg" --out "$out" >/dev/null
rm -r "$tmp"
echo "wrote $out"
