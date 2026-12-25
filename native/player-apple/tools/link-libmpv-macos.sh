#!/bin/zsh











set -euo pipefail

here="${0:A:h}"
lock="$here/../binaries.lock"
version="$(grep -E '^mpvkit_version=' "$lock" | cut -d= -f2)"
root="${GUGU_MPVKIT_DIR:-$HOME/dev/gugu/third_party/mpvkit/$version}"
arch="${1:-$(uname -m)}"
[[ "$arch" == arm64 || "$arch" == x86_64 ]] || { print -u2 "architecture must be arm64 or x86_64"; exit 2; }
frameworks="$root/xcframeworks"
[[ -d "$frameworks/Libmpv.xcframework" ]] || { print -u2 "no MPVKit frameworks under $frameworks: run fetch-mpvkit.sh first"; exit 2; }
out="$root/macos/$arch"
mkdir -p "$out"


libs=()
mpv=""
for x in "$frameworks"/*.xcframework; do
  slice=("$x"/macos-*(N[1]))
  [[ -n "${slice:-}" ]] || { print -u2 "no macOS slice in ${x:t}"; exit 3; }
  name="${x:t:r}"
  if [[ -f "$slice/$name.framework/$name" ]]; then lib="$slice/$name.framework/$name"
  else lib=("$slice"/*.a(N[1])); fi
  [[ -f "$lib" ]] || { print -u2 "no static library in $slice"; exit 3; }
  lipo -archs "$lib" | grep -qw "$arch" || { print -u2 "${x:t} has no $arch slice"; exit 3; }
  if [[ "$name" == Libmpv ]]; then mpv="$lib"; else libs+=("$lib"); fi
done
[[ -n "$mpv" ]] || { print -u2 "Libmpv.xcframework not found"; exit 3; }


nm -arch "$arch" -gU "$mpv" 2>/dev/null | awk '$2 == "T" && $3 ~ /^_mpv_/ { print $3 }' | sort -u > "$out/libmpv.exports.txt"
[[ -s "$out/libmpv.exports.txt" ]] || { print -u2 "no mpv_* symbols found in $mpv"; exit 4; }

sdk="$(xcrun --sdk macosx --show-sdk-path)"
toolchain="$(dirname "$(dirname "$(xcrun --find clang)")")"
minos="${GUGU_MACOS_MIN:-12.0}"



syslibs=(-lbz2 -lc++ -lexpat -liconv -lresolv -lxml2 -lz)
sysframeworks=(AudioToolbox AVFoundation CoreAudio CoreFoundation CoreMedia CoreVideo Metal VideoToolbox
  AppKit Cocoa Foundation QuartzCore IOKit IOSurface CoreGraphics CoreText CoreServices Security SystemConfiguration
  MediaPlayer AudioUnit OpenGL Carbon CoreImage UniformTypeIdentifiers)
fw=()
for f in $sysframeworks; do fw+=(-framework $f); done

print "linking libmpv.dylib ($arch, macOS >= $minos) from ${#libs} static libraries + Libmpv"



xcrun clang -dynamiclib -arch "$arch" -isysroot "$sdk" -mmacosx-version-min="$minos" \
  -o "$out/libmpv.dylib" \
  -install_name @rpath/libmpv.dylib -Wl,-rpath,/usr/lib/swift \
  -Wl,-force_load,"$mpv" "${libs[@]}" \
  -Wl,-exported_symbols_list,"$out/libmpv.exports.txt" -Wl,-dead_strip -Wl,-S \
  -L"$sdk/usr/lib/swift" -L"$toolchain/lib/swift/macosx" \
  "${syslibs[@]}" "${fw[@]}" > "$out/link.log" 2>&1 || { tail -40 "$out/link.log" >&2; print -u2 "link failed (full log: $out/link.log)"; exit 5; }

print "ok: $out/libmpv.dylib ($(( $(stat -f %z "$out/libmpv.dylib") / 1048576 )) MiB)"
print "exported mpv_* symbols: $(nm -gU "$out/libmpv.dylib" | grep -c ' T _mpv_') (asked for $(wc -l < "$out/libmpv.exports.txt" | tr -d ' '))"
print "links against:"
otool -L "$out/libmpv.dylib" | tail -n +2 | sed 's/ (compat.*//'
