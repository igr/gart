#!/bin/sh
set -eu

count=${1:?missing digit count}
output=${2:?missing output file}
source_dir=$(dirname "$0")
cache=$(dirname "$output")

# build next to the cache so the final move is atomic
mkdir -p "$cache"
tmp=$(mktemp -d "$cache/.pi.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
trap 'exit 1' HUP INT TERM

flags=$(pkg-config --cflags --libs mpfr gmp)
printf '%s\n' "$flags" | xargs cc -O3 "$source_dir/pi.c" -o "$tmp/pi" -lm
"$tmp/pi" "$count" > "$tmp/digits"

if ! [ "$(wc -c < "$tmp/digits")" -eq "$count" ]; then
    echo "expected $count digits of pi" >&2
    exit 1
fi
mv "$tmp/digits" "$output"
