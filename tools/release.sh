#!/bin/bash
# Publishes a new app version: bumps versionCode, builds the signed APK, tags it and creates a GitHub release.
# The app's "Update now" button then installs it.
# Usage: tools/release.sh "Short description of what changed"
# Versions: the user sees 1.x (1.1, 1.2, ...); internally versionCode counts 1, 2, 3 and tags are v<versionCode>,
# because installed apps compare that number. Override the shown name with VERSION_NAME=1.5 if needed.
set -euo pipefail
cd "$(dirname "$0")/.."
GH="${GH:-gh}"
command -v "$GH" >/dev/null 2>&1 || GH="/c/Program Files/GitHub CLI/gh.exe"
[ -f app/sags-release.jks ] || { echo "Signing key app/sags-release.jks is missing - updates must be signed with the same key." >&2; exit 1; }
node tools/validate_cards.js app/src/main/assets/cards.json
code=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | grep -o '[0-9]*')
new=$((code + 1))
name="${VERSION_NAME:-1.$((new - 1))}"
sed -i "s/versionCode = $code/versionCode = $new/; s/versionName = \"[^\"]*\"/versionName = \"$name\"/" app/build.gradle.kts
# Windows antivirus sometimes locks dex files mid-build: retry a few times
ok=0
for attempt in 1 2 3; do
  if ./gradlew assembleRelease testReleaseUnitTest -q --console=plain; then ok=1; break; fi
  echo "Build attempt $attempt failed, retrying..."; sleep 5
done
if [ $ok != 1 ]; then git checkout -- app/build.gradle.kts; echo "Build failed - version bump reverted." >&2; exit 1; fi
mkdir -p build && cp app/build/outputs/apk/release/app-release.apk "build/sags-$name.apk"
git add -A
git commit -m "Release $name (v$new): ${1:-update}" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
git tag "v$new"
git push && git push origin "v$new"
"$GH" release create "v$new" "build/sags-$name.apk" --title "Version $name" --notes "${1:-}"
echo "Released version $name (v$new)."
