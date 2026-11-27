# Current Pulse — Daily Current Affairs (Android)

Exam-relevant current affairs every day in ~5 minutes: short notes from official releases (PIB, RBI, UN News,
Wikipedia Current events), a daily quiz, mistakes revision, weekly/monthly tests. English & Hindi, offline.
By DhruvaX Technologies · package `com.dhruvaxtechnologies.currentpulse`.

| Folder | What |
|---|---|
| `server/` | Nightly digest (Python): collect → AI triage → AI write → code checks → blind AI verify → `data/days/` · publish to GitHub Pages |
| `server/config/sources.yaml` | News sources (edit on GitHub to add one; Actions › sources-check tests it) |
| `data/` | Published history (one JSON per day) and run state — written by the nightly job |
| `android/` | The app (Kotlin, Jetpack Compose). `app-config.properties` holds non-secret settings |
| `android/ui-test/` | Emulator smoke test with test data (Actions › ui-test → screenshots on branch `ci-logs`) |
| `firebase/firestore.rules` | Rules for GovJob Radar + Current Pulse (same Firebase project) |
| `store/` | Play Store upload sheet, icon, feature graphic, screenshots |

**Setup:** [SETUP.md](SETUP.md) · **Play upload:** [store/PLAY-STORE-UPLOAD.md](store/PLAY-STORE-UPLOAD.md) ·
**Privacy:** https://raviiist.github.io/current-pulse/privacy.html

Not affiliated with the Government of India or any organisation whose releases are summarised.
