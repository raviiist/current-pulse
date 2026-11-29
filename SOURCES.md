# Where Current Pulse gets its news

The list the server reads every night is **`server/config/sources.yaml`** (edit it on GitHub to add or
remove a source; the next nightly run uses it, problems show in Admin › Problems).

| Source | What it gives students | Weight |
|---|---|---|
| **Press Information Bureau (pib.gov.in)** — English + Hindi feeds of all ministries | The single most-used source for UPSC/State PSC/SSC current affairs: Cabinet decisions, schemes and missions, bills, appointments, MoUs and visits, defence exercises, ISRO/DRDO, awards, sports, days and themes | Main source **when reachable** — PIB's bot shield currently refuses automated readers (GitHub and the Oracle India server alike); we do not try to get around it |
| **All India Radio News (newsonair.gov.in)** | Public broadcaster's national news: Indian government, states, economy, sports — the main Indian source while PIB is unavailable | **High** |
| **SEBI press releases** | Market-regulator decisions for banking/finance exams (enforcement orders are filtered out) | Low |
| **Reserve Bank of India press releases** | Monetary policy, regulations, committees — banking-exam must-haves (routine auctions/penalties are filtered out) | Medium |
| **UN News** | UN reports, agencies, global indices, summits | Low (only big stories pass) |
| **Wikipedia – Current events** | Major world events (elections, disasters, treaties); free images | Low (only big stories pass) |

How relevance is enforced every night:
1. **Rules** drop routine notices before the AI sees them (auctions, market/price updates, penalties, tenders, condolences…).
2. **AI editor (triage)** picks 12–18 stories with the rule *at least two thirds about India*; foreign stories only if
   exam-worthy worldwide (summits, treaties, UN/IMF/World Bank reports, global indices, major elections, Olympics…).
3. Each item is tagged with exams (UPSC, State PSC, SSC, Banking, Railways, Defence) — students' chosen exams come first.

Only official/public sources are used (no private newspapers — their text is copyrighted). Every item links to its
original release. Images are shown only from PIB (government photos, credited "PIB") and Wikimedia Commons (free
licences); the app loads them from the source when the student reads — nothing is stored on our server.
