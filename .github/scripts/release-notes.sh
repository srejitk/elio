#!/usr/bin/env bash
# Checks the hand-written notes for a release and prints them.
#
#   .github/scripts/release-notes.sh v1.2.0
set -euo pipefail

tag="${1:?give the tag, such as v1.2.0}"
fail() { echo "::error::$1" >&2; exit 1; }

[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "The tag $tag is not of the form v1.2.0"

notes="$(dirname "$0")/../../docs/releases/$tag.md"
[ -f "$notes" ] || fail "Write docs/releases/$tag.md first, from docs/releases/TEMPLATE.md"

for heading in "## What's new" "## Before you update"; do
  grep -qxF "$heading" "$notes" || fail "docs/releases/$tag.md needs the heading: $heading"
done
if grep -qE '<!--|TODO' "$notes"; then
  fail "docs/releases/$tag.md still holds text from the template"
fi

cat "$notes"
