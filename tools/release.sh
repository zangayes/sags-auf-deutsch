#!/bin/bash
# Publishes a new app version: bumps versionCode, builds the signed APK, tags it and creates a GitHub release.
# The app's "Update now" button then installs it.
# Usage: tools/release.sh "Short description of what changed"
set -euo pipefail
cd "$(dirname "$0")/.."
GH="${GH:-gh}"
command -v "$GH" >/dev/null 2>&1 || GH="/c/Program Files/GitHub CLI/gh.exe"
[ -f app/sags-release.jks ] || { echo "Signing key app/sags-release.jks is missing - updates must be signed with the same key." >&2; exit 1; }
node tools/validate_cards.js app/src/main/assets/cards.json
code=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | grep -o '[0-9]*')
new=$((code + 1))
sed -i "s/versionCode = $code/versionCode = $new/; s/versionName = \"[^\"]*\"/versionName = \"$new\"/" app/build.gradle.kts
./gradlew assembleRelease testReleaseUnitTest -q --console=plain
mkdir -p build && cp app/build/outputs/apk/release/app-release.apk "build/sags-v$new.apk"
git add -A
git commit -m "Release v$new: ${1:-update}" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
git tag "v$new"
git push && git push origin "v$new"
"$GH" release create "v$new" "build/sags-v$new.apk" --title "Version $new" --notes "${1:-}"
echo "Released v$new."
