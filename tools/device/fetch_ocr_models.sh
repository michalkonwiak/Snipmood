#!/usr/bin/env bash
# Download the OCR benchmark models listed in ocrbench/models.lock and verify their SHA-256.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT="$ROOT/ocrbench/models"
mkdir -p "$OUT"
grep -v '^#' "$ROOT/ocrbench/models.lock" | while read -r name sha url; do
	[ -n "$name" ] || continue
	if [ ! -f "$OUT/$name" ] || [ "$(sha256sum "$OUT/$name" | cut -d' ' -f1)" != "$sha" ]; then
		curl -sfL -o "$OUT/$name.part" "$url"
		mv "$OUT/$name.part" "$OUT/$name"
	fi
	actual=$(sha256sum "$OUT/$name" | cut -d' ' -f1)
	[ "$actual" = "$sha" ] || { echo "checksum mismatch for $name: $actual"; rm -f "$OUT/$name"; exit 1; }
	echo "ok $name"
done
