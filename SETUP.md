# Current Pulse — one-time setup (about 20 minutes, a computer is easier)

After this everything runs by itself every night. You never write or copy news by hand.

```
23:11 IST  Oracle cron starts GitHub "nightly": reads PIB / RBI / UN News / Wikipedia → AI writes the
           digest + questions → code checks + blind AI fact-check → data/days/<date>.json → publish
hourly     "publish": applies your Admin hides/approvals → GitHub Pages feed
~every 12 h phones download silently (and whenever the app is opened)
your time  phone reminder, only if the day's Pulse isn't done (Start · Later 1 h · Skip today)
```

The app already works without steps 3–4 (it only needs steps 1–2). Steps 3–4 switch on Admin, user
"report a mistake" sending and on-time scheduling.

---

## 1. GitHub Pages (1 minute) — needed for the feed

Repo **raviiist/current-pulse** → **Settings → Pages → Build and deployment → Source: GitHub Actions**.

## 2. Secrets (Settings → Secrets and variables → Actions → New repository secret)

| Name | Value | Needed for |
|---|---|---|
| `GEMINI_API_KEY` | https://aistudio.google.com → *Get API key* → *Create API key*. A **new key in a new project** is best (own free quota, separate from GovJob Radar), but the GovJob key also works. | nightly digest |
| `CP_SIGNING_PASSWORD` | the password in `KEY-DETAILS.txt` (sent to you with the signing key) | signed release APK + AAB for Play |
| `FIREBASE_SERVICE_ACCOUNT` | Firebase console → project **govjob-radar-bc884** → ⚙ Project settings → Service accounts → *Generate new private key* → open the file, copy **everything**, paste. Delete the file afterwards. | Admin tab, error flags (optional until step 3) |

Optional *variables* (same page, **Variables** tab): `GEMINI_MODEL` (only if Admin shows AI_MODEL_NOT_FOUND),
`AI_MAX_CALLS` (default 60), `RUNNER` = `self-hosted` (makes GitHub's late backup run use the India server too).

## 3. Firebase (same project as GovJob Radar)

1. Firebase console → **govjob-radar-bc884** → ⚙ Project settings → *Your apps* → **Add app → Android**
   - Package name: `com.dhruvaxtechnologies.currentpulse`
   - Debug signing SHA-1: `F8:52:96:45:0F:5F:7F:34:18:62:AC:81:3A:A9:70:FE:F4:F1:11:73` (Current Pulse upload key)
   - Register. You do **not** need google-services.json — just copy the **App ID** (`1:234462626564:android:…`).
2. Put that App ID into `android/app-config.properties` → `FIREBASE_APP_ID=` (GitHub: open file → pencil → Commit),
   or just send it to Claude.
3. **Firestore → Rules**: replace everything with the whole of `firebase/firestore.rules` from this repo → **Publish**.
   (It contains GovJob Radar's rules unchanged plus the new `cp_` collections.)
4. If Google sign-in or reports fail with "API key not valid / blocked": Google Cloud console → APIs & Services →
   Credentials → the Android key → *Android apps* → add `com.dhruvaxtechnologies.currentpulse` + the SHA-1 above.
5. After the first Play upload: Play Console → *Test and release → App integrity* → copy the **App signing key SHA-1**
   and add it to this Firebase Android app too (otherwise Developer sign-in fails on the Play version).

## 4. India server (the GovJob Oracle server, 5 minutes) — needed for PIB news

The Press Information Bureau (pib.gov.in, the main source) refuses servers outside India — tested: GitHub's own
servers get "Access Denied". So the nightly digest runs on the Oracle server in Mumbai you already have, as a
second, separate runner (GovJob Radar's runner is not touched). The same script makes the server start the jobs
on time (23:11 IST digest, hourly publish).
1. GitHub → your photo → Settings → Developer settings → Fine-grained tokens → open **govjob-scheduler** → *Edit* →
   Repository access → add **current-pulse** → Save. (Or create a new token with *Actions: Read and write* on current-pulse.)
2. GitHub → **raviiist/current-pulse** → Settings → Actions → Runners → **New self-hosted runner** → Linux →
   copy the value after `--token` (valid for 1 hour).
3. Oracle Cloud Shell → `ssh -i ssh-key-*.key ubuntu@PUBLIC_IP`, then:
   ```
   curl -fsSLO https://raw.githubusercontent.com/raviiist/current-pulse/main/server/oracle-setup.sh
   sudo bash oracle-setup.sh RUNNER_TOKEN            # add NEW_TOKEN at the end if you made a new token in 1.
   ```
   It must end with `HTTP 204`, and the Runners page must show **oracle-india-cp — Idle**.

Until this is done the app still gets news from RBI, UN News and Wikipedia (GitHub's backup run), just not PIB.

## 5. First run

1. Actions → **nightly** → *Run workflow* (leave "Run on the India server" ticked; 5–15 minutes). Then **publish**
   runs automatically.
   Feed: https://raviiist.github.io/current-pulse/feed/v1/meta.json
2. Actions → **android** → latest run → *Artifacts* → `CurrentPulse-builds.zip` → install the APK.
3. In the app: Settings → **Developer sign-in** → your Gmail → the Admin (shield) icon appears on Today.

---

## Rules the server follows (accuracy)

- Only official / public sources (`server/config/sources.yaml`); routine notices (auctions, money-market data,
  penalties…) are filtered out before the AI sees them.
- Every fact and every question carries an **exact evidence sentence** from the release; code checks it is really
  there. Numbers in the summary and in the correct answer must appear in the release.
- A second, **blind** AI pass answers each question from the release without knowing the answer; any disagreement
  → question dropped. Summary not supported by the release → item goes to Review (not published).
- "Background" general-knowledge lines are shown only if the fact-check agrees, and are labelled as not from the release.
- Stories already covered in the last 14 days are skipped.
- A publish that would lose more than 10% of days, or go back in time, is refused (phones keep the good feed).
- Problems → Admin › Problems with "What to do". Phones report failing downloads, old feed, crashes and users'
  "Report a mistake".

## Your routine (2 minutes a day at most — and nothing breaks if you skip it)

- Admin › **Problems**: users' mistake reports → check the source → hide in **Live** if wrong.
- Admin › **Review** (optional): approve good items that a check held back.
- Admin › **Health** weekly: both cards green.

## Updating the app later

Change code in `android/` → bump `versionCode`/`versionName` in `android/app/build.gradle.kts` → push → Actions builds
the signed AAB. Keep `currentpulse-upload.jks` + `KEY-DETAILS.txt` safe (the repo only has an encrypted copy).
