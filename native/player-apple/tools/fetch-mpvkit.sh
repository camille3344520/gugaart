#!/bin/zsh













set -euo pipefail

here="${0:A:h}"
lock="$here/../binaries.lock"
[[ -f "$lock" ]] || { print -u2 "missing $lock"; exit 2; }
verify_only=0
[[ "${1:-}" == "--verify" ]] && verify_only=1

version="$(grep -E '^mpvkit_version=' "$lock" | cut -d= -f2)"
build="$(grep -E '^build=' "$lock" | cut -d= -f2)"
total="$(grep -E '^total_bytes=' "$lock" | cut -d= -f2)"
[[ -n "$version" ]] || { print -u2 "the lock has no mpvkit_version"; exit 2; }
dest="${GUGU_MPVKIT_DIR:-$HOME/dev/gugu/third_party/mpvkit/$version}"
mkdir -p "$dest/zips" "$dest/xcframeworks"

print "MPVKit $version ($build build): $(grep -cvE '^(#|[a-z_]+=|$)' "$lock") files, $(( total / 1048576 )) MiB in all -> $dest"

sha_of() { shasum -a 256 "$1" | cut -d' ' -f1 }

ok=0
fetched=0
while IFS=$'\t' read -r name repo tag bytes sha url; do
  [[ -z "$name" || "$name" == \#* || "$name" == *=* ]] && continue
  case "$url" in
    https://github.com/mpvkit/*/releases/download/*) ;;
    *) print -u2 "refusing $name: not an official mpvkit release URL"; exit 3 ;;
  esac
  zip="$dest/zips/${url:t}"
  if [[ -f "$zip" && "$(sha_of "$zip")" == "$sha" ]]; then
    print "  ok       $name ($tag)"
  else
    if (( verify_only )); then
      print -u2 "  MISSING  $name ($tag): ${zip:t} is not there or does not match the lock"
      exit 4
    fi
    print "  fetching $name ($tag, $(( bytes / 1048576 )) MiB)"
    rm -f "$zip.part"
    curl --fail --location --silent --show-error --retry 3 --retry-delay 2 --connect-timeout 30 -o "$zip.part" "$url"
    got="$(sha_of "$zip.part")"
    if [[ "$got" != "$sha" ]]; then
      mv -f "$zip.part" "$zip.rejected"
      print -u2 "  CHECKSUM MISMATCH for $name: expected $sha, got $got (kept as ${zip:t}.rejected). Stopping."
      exit 5
    fi
    mv -f "$zip.part" "$zip"
    fetched=$(( fetched + 1 ))
  fi

  marker="$dest/xcframeworks/.$name.$sha"
  if (( ! verify_only )) && [[ ! -f "$marker" ]]; then
    unzip -q -o "$zip" -d "$dest/xcframeworks"
    : > "$marker"
  fi
  ok=$(( ok + 1 ))
done < "$lock"

print "done: $ok files verified ($fetched downloaded now). Unpacked under $dest/xcframeworks"
