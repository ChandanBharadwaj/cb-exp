#!/usr/bin/env bash
# Compiles scene/src/main/materials/*.mat into the .filamat files the app loads.
# Usage: MATC=/path/to/filament/bin/matc tools/build-materials.sh [output-dir] [matc options]
#
# matc must come from the same Filament release as gradle/libs.versions.toml:
# https://github.com/google/filament/releases
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source="$root/scene/src/main/materials"
output="${1:-$root/scene/src/main/assets/materials}"
shift || true
options=("$@")
[ ${#options[@]} -gt 0 ] || options=(-p mobile -a opengl -a vulkan)
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$output"
for material in "$source"/*.mat; do
    name="$(basename "$material" .mat)"
    # matc reads one self-contained file, so paste the shared GLSL in first.
    while IFS= read -r line || [ -n "$line" ]; do
        if [[ "$line" =~ ^#include\ \"(.+)\"$ ]]; then cat "$source/${BASH_REMATCH[1]}"; else printf '%s\n' "$line"; fi
    done < "$material" > "$work/$name.mat"
    "${MATC:-matc}" "${options[@]}" -o "$output/$name.filamat" "$work/$name.mat"
done
