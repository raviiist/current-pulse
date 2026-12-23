# Exam Pulse — Play Store upload sheet (v1.3, code 4)

Everything to copy into Play Console, in order. Graphics are in this folder:
`icon-512.png` (app icon), `feature-graphic-1024x500.png`, `screenshots/` (8 phone screenshots, 1080×1920, real content).

**Package:** `com.dhruvaxtechnologies.currentpulse` · **AAB:** Actions → android → latest run → Artifacts →
`ExamPulse-builds` → `ExamPulse-v1.3.aab` (on a phone: Chrome ⋮ → Desktop site to see Artifacts) (needs the `CP_SIGNING_PASSWORD` secret, see SETUP.md)
**Privacy policy URL:** https://raviiist.github.io/current-pulse/privacy.html (live after the first publish)
**In-app product:** `currentpulse_full_unlock` (one-time) · **Free trial:** 10 days, built into the app

---

## 1. Create app
- App name: **Exam Pulse: Current Affairs** (27 characters; the limit is 30)
- Default language: English (United Kingdom) — or English (India) if offered
- App or game: **App** · Free or paid: **Free** (the unlock is an in-app purchase)
- Declarations: Developer Program Policies ✓, US export laws ✓

## 2. Store listing
**Short description (≤80):**
Daily current affairs in 5 min: notes, quiz & tests. English & Hindi

**Full description:**
```
Exam Pulse gives you the day's exam-relevant current affairs in about 5 minutes — short notes, why each news matters for your exam, and a quick quiz to make it stick.

Made for UPSC, State PSC (KPSC, MPSC, BPSC, UPPSC…), SSC, Banking & Insurance, Railways and Defence exam preparation.

WHAT YOU GET EVERY DAY
• Only exam-relevant news, picked from public sources: All India Radio News (Prasar Bharati), Reserve Bank of India press releases, UN News and Wikipedia's Current events
• 3–4 bullet notes per news, an "Exam angle" line, key facts and a short "how we got here" background timeline
• A photo with every news (free Wikimedia Commons pictures, labelled as illustrative)
• A daily quiz with explanations (5, 10 or 15 questions — you choose)
• English and Hindi (हिंदी), switch any time
• Every news links to its original source

BUSY DAY? NO PROBLEM
• Your reminder comes only if the day isn't done — tap Start, "Later" or "Skip today"
• Skipped days wait for you in Catch up

REVISE SMARTLY
• Mistakes deck: questions you got wrong come back after 1, 3, 7 and 21 days
• Weekly and monthly timed tests with full review
• Practice by subject: Polity, Economy, International, Science & Tech, Environment, Defence, Schemes, Reports, Awards, Sports, States and more
• Bookmarks with your own notes, offline search, monthly notes as PDF

STAY MOTIVATED
• Streaks, accuracy by subject, badges, exam countdown, home-screen widget, dark theme, adjustable text size, read-aloud
• Revision tables: schemes, appointments, awards, reports & indices, sports — one line each, month-wise

PRIVATE AND OFFLINE
• No sign-up, no ads. Your progress stays on your phone (backup file available)
• Works offline after the night's download (a few KB a day)

FREE TRIAL
Everything is free for 10 days. After that the latest day's news stays free; quizzes, archive, revision and tests need a one-time purchase (no subscription).

IMPORTANT
Exam Pulse is an independent app by DhruvaX Technologies. It is NOT a government app and is NOT affiliated with, endorsed by or acting on behalf of the Government of India, Prasar Bharati / All India Radio, the Reserve Bank of India, the United Nations or any other organisation.

Summaries and questions are written with the help of AI from the sources below and checked automatically, but can contain mistakes. Always confirm with the original source — every news item in the app links to it.

SOURCES OF INFORMATION
• All India Radio News (Prasar Bharati, Government of India): https://newsonair.gov.in/
• Reserve Bank of India – press releases: https://www.rbi.org.in/Scripts/BS_PressReleaseDisplay.aspx
• UN News: https://news.un.org/en/
• Wikipedia – Current events (CC BY-SA 4.0): https://en.wikipedia.org/wiki/Portal:Current_events
Photos: Wikimedia Commons (free licences, credited in the app).
```
- App icon: `icon-512.png` · Feature graphic: `feature-graphic-1024x500.png`
- Phone screenshots: the 8 in `screenshots/`, in file-name order
- Category: **Education** · Tags: Education, Exam preparation, Study
- Contact email: sherlockadbone@gmail.com (or your support address) · Website: https://raviiist.github.io/current-pulse/

## 3. App content (Policy → App content)
| Item | Answer |
|---|---|
| Privacy policy | https://raviiist.github.io/current-pulse/privacy.html |
| App access | All functionality available without special access (Developer sign-in is only for the developer; not needed for review) |
| Ads | **No ads** |
| Content rating | IARC questionnaire: category **Reference, News, or Educational**; no violence, sexual content, profanity, drugs, gambling; users do **not** interact/share content with each other; no location sharing; **Digital purchases: Yes**. Expected: Everyone / 3+ (PEGI 3, IARC 3+) |
| Target audience | **16–17 and 18+** (exam students). Not for children; does not appeal to children under 13 |
| News app | **No** (Education app; it does not publish original journalism) |
| Government apps | **Not a government app.** Disclaimer is in the first lines of the in-app onboarding and at the end of the description, with source links |
| Financial features | None |
| Health apps | None |
| Data safety | see below |
| AI-generated content | Content is generated by the developer (not by user prompts). Users can report any item or question from inside the app ("Report a mistake"), reports reach the developer's admin screen |

### Data safety form
- **Does your app collect or share user data?** Yes (collects; does not share)
- **Encrypted in transit:** Yes · **Users can request deletion:** Yes (email; reports auto-delete after 90 days)
- Data types collected:
  - **App info and performance → Crash logs**: collected, not shared, optional? *No (automatic)*; purpose **App functionality / Analytics (diagnostics)**; not linked to identity
  - **App info and performance → Diagnostics** (download failures, app version, Android version, phone model): same as above
  - **Device or other IDs**: Firebase anonymous user ID — collected, not shared; purpose **App functionality** (to accept anonymous reports); not linked to a person
  - **App activity → Other user-generated content**: the optional note in "Report a mistake" — collected only when the user sends it; purpose **App functionality**
- Not collected: name, email, phone, location, contacts, photos, financial info (Google Play handles the purchase), health, messages, web history.
- Progress/settings stay on the device (not "collected").

## 4. In-app product
Monetize → Products → **One-time products** → Create:
- Product ID: `currentpulse_full_unlock` (exactly)
- Name: Exam Pulse full version · Description: Daily quiz, archive, mistakes deck, weekly/monthly tests, search and PDF notes. One-time purchase.
- Price: your choice (suggestion ₹149–₹199) → **Activate**
- Licence testing (Settings → Licence testing): add your Gmail → test Buy / Restore without being charged.

## 5. Testing track (personal account rule)
1. Internal testing → upload `ExamPulse-v1.3.aab` → accept **Play App Signing**. Release name `1.3 (4)`.
   Release notes: `Now called Exam Pulse. Source list corrected (All India Radio, RBI, UN News, Wikipedia) with working links. Daily exam-relevant current affairs with photos, background timelines, daily quiz, mistakes revision, weekly/monthly tests and revision tables. English & Hindi.`
2. After the first upload: Test and release → App integrity → copy the **App signing key SHA-1** → add it to the Firebase Android app (SETUP.md 3.5).
3. **Closed testing** with at least **12 testers opted in for 14 consecutive days**, then apply for production.

## 6. Before you press "Publish"
- [ ] SETUP.md steps 1–4 done; Admin › Health both green for 3 nights
- [ ] Read 2–3 days of real digests yourself (Admin › Live), hide anything wrong
- [ ] Privacy policy URL opens
- [ ] Buy / restore tested with a licence tester
- [ ] Never upload the owner edition (`…-owner.apk`): it is for your phone only
