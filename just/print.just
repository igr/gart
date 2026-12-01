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
    # the other keys of the sweep pick a variant (rule = star), every render here gets them too
    keys=()
    while IFS= read -r line; do
        line="${line%%#*}"
        [[ "$line" =~ ^[[:space:]]*([A-Za-z0-9_.]+)[[:space:]]*=[[:space:]]*(.*[^[:space:]]) ]] || continue
        case "${BASH_REMATCH[1]}" in
            art|module|out|par|name|thumb|sheet|sample|limit|timeout|yes|dry|continue|vary|spread|steps|fixed|size) ;;
            *) keys+=("-D${BASH_REMATCH[1]}=${BASH_REMATCH[2]}") ;;
        esac
    done < "$sweep"
    ./gradlew ":$module:classes" ":$module:writeClasspath" -q || exit 1
    check="output/verify/{{piece}}"
    mkdir -p "$check"
    java @"$dir/build/classpath.txt" -Dgart.headless=true "${keys[@]}" -Dout="$check/default" "$art" --render > /dev/null || exit 1
    bad=0
    pixels() { magick "$1" rgba:- | shasum; }
    if cmp -s "$check/default.png" "$hero"; then
        echo "original: same as $hero, bit for bit"
    elif [ "$(pixels "$check/default.png")" = "$(pixels "$hero")" ]; then
        # an old hero was saved by an older encoder: same pixels, other bytes
        echo "original: same pixels as $hero, bit for bit (the png is packed another way)"
    else
        echo "original: DIFFERS from $hero (see $check/default.png)"
        bad=1
    fi
    # pixels where a channel differs by more than 25%. edge antialiasing stays under that, an
    # unscaled 4.5 px rim in tiles was 80k px over it
    off() { magick "$1" "$2" -compose difference -composite -separate -evaluate-sequence max -threshold 25% -format '%[fx:round(mean*w*h)]' info:; }
    prints=("$out"/[0-9]*.png)
    if [ ${#prints[@]} -eq 0 ]; then
        echo "print: none yet, run: just print"
    else
        print="${prints[0]}"
        size="$(magick identify -format '%wx%h' "$hero")"
        triple="$(( $(magick identify -format '%[fx:max(w,h)]' "$hero") * 3 ))"
        magick "$print" -filter box -resize "${size}!" "$check/print-down.png"
        # a render at 3x the default, shrunk the same way, has the same smooth edges as the print
        java @"$dir/build/classpath.txt" -Dgart.headless=true "${keys[@]}" -Dsize="$triple" -Dout="$check/triple" "$art" --render > /dev/null || exit 1
        magick "$check/triple.png" -filter box -resize "${size}!" "$check/triple-down.png"
        echo "print: $print ($(magick identify -format '%wx%h' "$print")), shrunk to $size:"
        echo "  against a $triple px render, shrunk: $(off "$check/triple-down.png" "$check/print-down.png") px off"
        echo "  against the hero: $(off "$hero" "$check/print-down.png") px off"
    fi
    exit $bad
