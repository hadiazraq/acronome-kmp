#!/bin/bash
# Copies the data files from the main Acronome project (default: ../Acronome) into this app's resources.
# adam.json is GPL-licensed MEDLINE data: it is git-ignored here and must be built in the main project first
# (python3 scripts/fetch_data.py there).
set -euo pipefail
SRC="${1:-$(cd "$(dirname "$0")/.." && pwd)/../Acronome/Resources/data}"
DST="$(cd "$(dirname "$0")/.." && pwd)/shared/src/commonMain/composeResources/files"
for f in core.json hgnc.json adam.json; do
  [ -f "$SRC/$f" ] || { echo "missing $SRC/$f (build the MEDLINE layer in the Acronome project first)" >&2; exit 1; }
  cp "$SRC/$f" "$DST/$f"
done
echo "copied core.json, hgnc.json, adam.json from $SRC"
