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
