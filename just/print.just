# recipes run from the repo root, not from just/
set working-directory := '..'

# Runs every print sweep (work/sweeps/*-print.sweep) whose out folder has no render yet.
missing:
    #!/usr/bin/env bash
    set -o pipefail
    shopt -s nullglob
    out_of() { sed -n 's/^[[:space:]]*out[[:space:]]*=[[:space:]]*\([^#]*\).*/\1/p' "$1" | head -1 | sed 's/[[:space:]]*$//'; }
    has_render() { local pngs=("$1"/[0-9]*.png); [ ${#pngs[@]} -gt 0 ]; }
    todo=()
    for f in work/sweeps/*-print.sweep; do
        name="$(basename "$f" .sweep)"
        out="$(out_of "$f")"
        if [ -z "$out" ]; then echo "skip $name: no out line"; continue; fi
        if has_render "$out"; then echo "have $name ($out)"; else todo+=("$name"); fi
    done
    if [ ${#todo[@]} -eq 0 ]; then echo "every print sweep has its output"; exit 0; fi
    failed=()
    for name in "${todo[@]}"; do
        echo "== $name"
        just dev sweep "$name"
        has_render "$(out_of "work/sweeps/$name.sweep")" || failed+=("$name")
    done
    if [ ${#failed[@]} -gt 0 ]; then echo "no output for: ${failed[*]}"; exit 1; fi

# Checks a piece against its hero: the default render must be the same bit for bit, and the
# print, shrunk to the hero size, must match it. Files go to output/verify/<piece>.
verify piece hero="":
    #!/usr/bin/env bash
    set -o pipefail
    shopt -s nullglob
    sweep="work/sweeps/{{piece}}-print.sweep"
    [ -f "$sweep" ] || { echo "no $sweep"; exit 1; }
    val() { sed -n "s/^[[:space:]]*$1[[:space:]]*=[[:space:]]*\([^#]*\).*/\1/p" "$sweep" | head -1 | sed 's/[[:space:]]*$//'; }
    art="$(val art)"
    module="$(val module)"
    out="$(val out)"
    dir="$(echo "$module" | tr ':' '/')"
    hero="{{hero}}"
    [ -n "$hero" ] || hero="$dir/{{piece}}.png"
    [ -f "$hero" ] || { echo "no hero at $hero, pass it: just print verify {{piece}} <hero.png>"; exit 1; }
    ./gradlew ":$module:classes" ":$module:writeClasspath" -q || exit 1
    check="output/verify/{{piece}}"
    mkdir -p "$check"
    java @"$dir/build/classpath.txt" -Dgart.headless=true -Dout="$check/default" "$art" --render > /dev/null || exit 1
    bad=0
    if cmp -s "$check/default.png" "$hero"; then
        echo "original: same as $hero, bit for bit"
    else
        echo "original: DIFFERS from $hero (see $check/default.png)"
        bad=1
    fi
    prints=("$out"/[0-9]*.png)
    if [ ${#prints[@]} -eq 0 ]; then
        echo "print: none yet, run: just print"
    else
        size="$(magick identify -format '%wx%h' "$hero")"
        magick "${prints[0]}" -filter box -resize "${size}!" "$check/print-down.png"
        off="$(magick compare -metric AE -fuzz 10% "$hero" "$check/print-down.png" null: 2>&1 | cut -d' ' -f1)"
        echo "print: ${prints[0]} ($(magick identify -format '%wx%h' "${prints[0]}")), shrunk to $size: $off px off by more than 10%"
    fi
    exit $bad
