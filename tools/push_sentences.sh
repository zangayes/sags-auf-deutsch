#!/bin/bash
# Publishes sentence changes: the app downloads them on next start (or "Check for updates").
# Usage: tools/push_sentences.sh "Add 20 sentences about travel"
set -euo pipefail
cd "$(dirname "$0")/.."
node tools/validate_cards.js app/src/main/assets/cards.json
git add app/src/main/assets/cards.json
git commit -m "${1:-Update sentences}" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
git push
echo "Pushed. Phones pick it up on next app start (or Settings > Check for updates); GitHub may cache the file for ~5 min."
