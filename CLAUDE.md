# Sag's auf Deutsch – Android app

Personal app for practising spoken German at C1 level: English prompt → say/type the natural German version,
gap-fill exercises, daily streak. Kotlin + Jetpack Compose, single module (`app/`).

## Adding sentences (most common request)

All built-in sentences live in `app/src/main/assets/cards.json`. Phones download this file from the GitHub repo
(`main` branch) on app start (at most every 6 h) or via Settings → "Check for updates", so **sentence changes need
no new app release** – just validate, commit and push.

Card format:

```json
{"id":"fr46","cat":"friends","en":"English prompt","ctx":"optional situation hint",
 "de":["most natural German","alternative","alternative"],
 "note":"optional short English note: key phrase or typical learner trap",
 "gap":"Wort","wrong":["three","wrong","options"]}
```

Rules:
- `cat` is one of `friends` (friends, flatmates, texting), `errands` (doctor, offices, landlord, shops, phone),
  `opinions` (discussing, explaining, telling stories) – the three the user actually needs and on by default –
  plus `idioms` and `work` (off by default). `mine` = the user's own "I wanted to say" phrases (stored on the phone,
  never in cards.json). New ids: `fr`/`er`/`op` + next free number; old ids (`e`, `c`, `w`, `i`) keep their numbers.
  **Never change or reuse an existing id** – learning progress is stored per id. Append new cards.
- The learner is C1: no textbook sentences. Use what natives actually say (particles, colloquial forms).
  **Only phrases he would use at least weekly** in those three areas – he stopped using the app once because the deck
  was full of rare idioms and formal work phrases.
  Give 2–3 natural variants in `de` – answers are matched against all of them.
- `gap` must be a whole word in `de[0]`, ideally the idiomatic key word. `wrong` = exactly 3 words that clearly do
  **not** fit (no valid synonyms – check this carefully), ideally typical learner mistakes / false friends.
- Context (`ctx`) whenever register or meaning depends on the situation.

Workflow:
1. Edit `app/src/main/assets/cards.json` (append).
2. `node tools/validate_cards.js` – must print `OK`.
3. `bash tools/push_sentences.sh "Add N sentences about X"` (commits only cards.json and pushes).

## Releasing a new app version (code changes)

`bash tools/release.sh "What changed"` – bumps `versionCode`, builds the signed APK, runs unit tests, tags `vN`,
pushes and creates the GitHub release. In the app, Settings → "Check for updates" → "Update now" downloads it and
opens Android's install confirmation. Ask the user before releasing.

- Signing key: `app/sags-release.jks` + passwords in `local.properties` – both git-ignored and **only on this PC**.
  Without them, updates can't be installed over the existing app. Never commit them.
- Version naming: the user sees 1.x (1.0, 1.1, 1.2 …) as `versionName` and in the release title; internally
  `versionCode` counts 1, 2, 3 and tags must stay `v<versionCode>` – installed apps compare that number.
  `release.sh` handles both (override the shown name with `VERSION_NAME=1.5`).
- Update repo is configured in `gradle.properties` (`sags.repo=owner/name`).

## Build & test

- `./gradlew assembleRelease testReleaseUnitTest` (JDK 17, Android SDK 34). APK: `app/build/outputs/apk/release/`.
- Windows sometimes locks `mergeDexRelease` files (antivirus); just retry the build.
- Emulator AVD `padelnotify` exists for manual testing; `adb` is in `%LOCALAPPDATA%\Android\Sdk\platform-tools`.

## Code map

- `data/` – `Card` + JSON loading, `Store` (SharedPreferences: settings, streak, spaced repetition)
- `logic/` – `Matcher` (lenient answer checking, unit-tested), `SessionBuilder`, `Speaker` (phone TTS, or Azure neural
  voices via `AzureVoice`, cached as mp3 in the app cache)
- `ai/` – optional AI tutor: `Tutor` (prompts + parsing) over an `AiBackend`: `GeminiBackend` (free key, OpenAI-compatible
  endpoint, default `gemini-flash-latest`; wrapped in `FallbackBackend` so Azure takes over when the free limit is hit),
  `ClaudeBackend` (Anthropic Java SDK) or
  `AzureOpenAiBackend` (REST, the user's Azure for Students credit, Foundry resource "sags", deployment gpt-4.1-mini;
  one endpoint + key in Settings serve both the AI and the voices at <resource>/tts/cognitiveservices/v1;
  allowed regions: swedencentral, belgiumcentral,
  italynorth, denmarkeast, austriaeast). Keys are entered in Settings, never in code (the repo is public).
- `update/Updater` – downloads sentences and app releases from GitHub
- `notify/` – `Nudges`: quiz notifications at random times inside the user's waking-hours window (no fixed times –
  his free time varies), answerable in the notification (Show answer → Knew it / Again; Later = 1 h; swiping away =
  back in 1.5 h). `Stars`: starred sentences 2 h → 1 d → 3 d → 7 d → 14 d, unstarred after 3 correct in a row,
  shown through the same nudge notification. `Reminder` only hands old alarms over to Nudges. All AlarmManager.
- Repetition rules (`Store.record`, `SessionBuilder`): a new sentence known on first sight jumps to 7 days,
  "I know this" to months, reviews take at most a third of a round; the day counts once `dailyGoal` answers are
  given anywhere (rounds or nudges).
- `ui/` – Compose screens; paper/notebook style: serif headings, hairlines, line icons in `Icons.kt`, no emoji.
  Light + warm dark theme in `Theme.kt`. Keep layouts symmetric.
