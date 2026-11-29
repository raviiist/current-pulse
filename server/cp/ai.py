"""Gemini API (free tier) client and the three prompts: triage, write, verify.

Only public official press releases are sent. Model names are configurable (GEMINI_MODEL,
comma-separated) because Google renames models; a wrong name shows up in Admin › Errors.
"""
from __future__ import annotations

import json
import os
import re
import time

import requests

API = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
# Tried in order; each model has its own free daily allowance.
FALLBACK_MODELS = ["gemini-flash-latest", "gemini-flash-lite-latest", "gemini-3.5-flash", "gemini-3.5-flash-lite"]

CATEGORIES = {
    "polity": "Polity & Governance",
    "economy": "Economy & Banking",
    "international": "International Relations",
    "science_tech": "Science, Tech & Space",
    "environment": "Environment & Ecology",
    "defence": "Defence & Security",
    "schemes": "Government Schemes",
    "social": "Health, Education & Society",
    "reports": "Reports & Indices",
    "appointments": "Appointments & Persons",
    "awards": "Awards & Honours",
    "sports": "Sports",
    "states": "States in News",
    "culture": "Art, Culture & Days",
}
EXAMS = ["upsc", "state_psc", "ssc", "banking", "railways", "defence"]


class AIError(Exception):
    code = "AI_ERROR"


class QuotaExhausted(AIError):
    code = "AI_QUOTA"


class ModelMissing(AIError):
    code = "AI_MODEL_NOT_FOUND"


class KeyInvalid(AIError):
    code = "AI_KEY_INVALID"


TRIAGE_PROMPT = """You are the editor of a daily current-affairs digest for Indian competitive-exam students
(UPSC, State PSC, SSC, Banking, Railways, Defence). Below are today's official press releases and news
headlines (id | source | ministry | title). Some are in Hindi; some stories appear twice (English and Hindi,
or from two sources).

Pick the {n} MOST exam-relevant DIFFERENT stories. Indian exams ask mostly about INDIA, so:
- At least two thirds of the picks must be about India: Union/State government decisions, new schemes and
  missions, bills/acts/ordinances, Cabinet approvals, appointments to constitutional/important posts, India's
  MoUs/agreements/visits/summits, defence exercises, ISRO/DRDO/science milestones, RBI/SEBI policy decisions,
  reports & indices with India's rank, awards to Indians, national sports achievements, GI tags, heritage,
  environment & wildlife, important days and their themes, first-ever / largest records.
- Foreign stories only if exam-worthy worldwide: major summits and treaties, UN/WHO/IMF/World Bank reports,
  global indices, elections or leadership changes in major countries, big disasters, Nobel-level awards,
  Olympics/World Cups. Skip foreign domestic news, companies, crimes and celebrity/minor sports results.
- Skip routine items: meetings with no decision, greetings, speeches without a new fact, minor inaugurations,
  district events, statistics bulletins, auctions, penalties on banks, repeated stories.

Return up to {n} picks, and never fewer than {min_picks} when the list has that many usable stories. Do not
pad with trivia (club football, foreign local banks or local referendums, celebrity news): if fewer good
stories exist, return fewer (but at least {min_picks}). The India share is a preference: on a day with few
Indian stories, the best world stories may fill the gap.

Already covered in the last days (do NOT pick the same story again unless there is a NEW decision):
{recent}

For a story that appears more than once, pick ONE id (prefer English) and list the other ids in "dupes".
Return ONLY JSON: {{"picked": [{{"id": str, "category": one of {cats}, "exams": subset of {exams},
"importance": 0..1, "dupes": [ids]}}]}} ordered by importance (highest first).

Items:
{items}"""

WRITE_PROMPT = """You write a current-affairs digest for Indian competitive-exam students. For EACH source
document below write one digest item. Use ONLY facts stated in that document. Never add numbers, names,
dates or claims that are not in the document. If a document has no clear exam-worthy fact, set "keep": false.

For every item return:
"id": the document id
"keep": true|false
"category": one of {cats}
"tags": 2-5 short keywords (English)
"image_query": 2-5 English words naming ONE concrete, photographable subject of this news that has a Wikipedia
               article: a place, monument, building, institution, species, vehicle, sport or event — e.g.
               "Sanchi Stupa", "Sikkim railway", "Field hockey", "Reserve Bank of India". Not a private person.
"en": {{
  "title": clear headline, max 90 characters,
  "bullets": 3 or 4 short bullet points (each max 160 characters) with the key facts,
  "angle": one sentence "why it matters for exams" (which subject / paper it links to),
  "facts": 2-4 objects {{"k": short label, "v": short value, "evidence": the EXACT sentence copied from the
           document (in the document's own language) that states it}},
  "context": 2 to 4 short bullets (each max 160 characters) titled "How we got here": the earlier steps and
           background that LED TO this news, in time order — e.g. when the scheme/law/mission started and what it
           does, earlier phases or decisions, the problem it addresses, India's earlier rank or target. Prefer facts
           stated in the document; otherwise only well-established facts you are completely sure of. Generic facts
           about an organisation (founding year, headquarters) only if they help understand THIS news. Use [] if
           you are not sure of anything.
}}
"hi": the same "title", "bullets", "angle", "facts" (k and v only) and "context" in simple, correct Hindi
      (Devanagari). Keep names of schemes, organisations and places recognisable.
"questions": {q_per_item} multiple-choice questions that test a fact of THIS document, each:
  {{"en": {{"q": question, "options": [4 options], "explain": one or two sentences}},
    "hi": {{"q": ..., "options": [same 4 options in the same order], "explain": ...}},
    "answer": index 0-3 of the correct option,
    "difficulty": "easy" | "medium" | "hard",
    "evidence": the EXACT sentence copied from the document that proves the answer}}
  Rules: exactly one correct option; the 3 wrong options must be plausible and of the same type
  (all states, all years, all ministries…); never "All of the above", "None of the above" or "Both";
  do not ask about the date of the press release itself; the question must make sense on its own a
  month later (write "In November 2026, …" instead of "today").
"confidence": 0..1 — how sure you are that everything you wrote is supported by the document.

Return ONLY JSON: {{"items": [ ... ]}}

Documents:
{docs}"""

VERIFY_PROMPT = """You are a strict fact-checker. Use ONLY the source documents below.

Part A — answer each question using only the document it refers to. If the document does not clearly
support exactly one option, answer null.
Part B — for each digest item, check its English bullets: "summary_ok" is false if any bullet states
something the document does not say (wrong number, wrong name, wrong ministry, invented claim). Also check
each "context" bullet (numbered from 0): list in "context_bad" the numbers of bullets that are wrong, doubtful,
or unrelated to this news. Context bullets may use well-known facts not in the document.

Return ONLY JSON: {{"answers": [{{"qid": str, "answer": 0-3 | null}}],
                   "items": [{{"id": str, "summary_ok": bool, "context_bad": [int], "problem": str|null}}]}}

Questions:
{questions}

Digest items:
{items}

Source documents:
{docs}"""


class Gemini:
    """Uses the first model in the list; when it is busy (503) or its free daily limit is used up
    (429), moves on to the next model, which has its own free allowance."""

    def __init__(self, api_key: str | None = None, model: str | None = None, max_calls: int = 60,
                 min_interval: float = 6.5):
        self.key = api_key or os.environ.get("GEMINI_API_KEY", "")
        names = model or os.environ.get("GEMINI_MODEL") or ",".join(FALLBACK_MODELS)
        self.models = [m.strip() for m in names.split(",") if m.strip()]
        self.idx = 0
        self.max_calls = max_calls
        self.min_interval = min_interval   # stay under free-tier requests-per-minute
        self.calls = 0
        self.calls_by_model: dict[str, int] = {}
        self._last = 0.0
        self.exhausted = False

    @property
    def model(self) -> str:
        return self.models[min(self.idx, len(self.models) - 1)]

    @property
    def available(self) -> bool:
        return bool(self.key) and not self.exhausted and self.calls < self.max_calls

    def _next_model(self) -> bool:
        if self.idx + 1 < len(self.models):
            self.idx += 1
            return True
        return False

    @staticmethod
    def _err(r) -> str:
        try:
            e = r.json().get("error", {})
            return f"{e.get('status', '')}: {e.get('message', '')}".replace("\n", " ")[:300]
        except ValueError:
            return r.text.replace("\n", " ")[:300]

    def call(self, prompt: str, temperature: float = 0.2) -> dict:
        if not self.key:
            raise KeyInvalid("GEMINI_API_KEY is not set")
        if self.exhausted or self.calls >= self.max_calls:
            raise QuotaExhausted("nightly AI call budget used up")
        body = {"contents": [{"role": "user", "parts": [{"text": prompt}]}],
                "generationConfig": {"temperature": temperature, "responseMimeType": "application/json",
                                     "maxOutputTokens": 32768}}
        busy = 0
        missing = []
        for _ in range(3 * len(self.models) + 2):
            wait = self.min_interval - (time.time() - self._last)
            if wait > 0:
                time.sleep(wait)
            self._last = time.time()
            self.calls += 1
            self.calls_by_model[self.model] = self.calls_by_model.get(self.model, 0) + 1
            try:
                r = requests.post(API.format(model=self.model), params={"key": self.key},
                                  json=body, timeout=180)
            except requests.RequestException as e:
                busy += 1
                if busy >= 2 and not self._next_model():
                    raise AIError(f"Gemini request failed: {type(e).__name__}")
                continue
            if r.status_code == 200:
                return self.parse(r.json())
            msg = self._err(r)
            if r.status_code == 404:
                missing.append(self.model)
                if self._next_model():
                    continue
                if len(missing) < len(self.models):
                    self.exhausted = True
                    raise QuotaExhausted(f"daily limit reached; fallback model(s) {missing} no longer exist ({msg})")
                raise ModelMissing(f"model(s) {missing} not found — set the GEMINI_MODEL repository variable "
                                   f"to current model names (comma-separated). {msg}")
            if r.status_code in (400, 401, 403) and ("API key" in msg or "API_KEY" in msg or "PERMISSION" in msg):
                raise KeyInvalid(f"Gemini rejected the API key: {msg}")
            if r.status_code == 429:
                if "PerDay" in msg or "per day" in msg.lower() or "PerDay" in r.text:
                    if self._next_model():
                        busy = 0
                        continue
                    self.exhausted = True
                    raise QuotaExhausted(f"free daily limit reached on all models {self.models}: {msg}")
                time.sleep(40)   # per-minute limit: wait and retry same model
                continue
            if r.status_code >= 500:
                busy += 1
                if busy >= 2:
                    busy = 0
                    if not self._next_model():
                        self.idx = 0
                        time.sleep(30)
                else:
                    time.sleep(10)
                continue
            raise AIError(f"Gemini HTTP {r.status_code}: {msg}")
        raise AIError(f"Gemini busy on all models {self.models}, gave up")

    @staticmethod
    def parse(resp: dict) -> dict:
        try:
            text = "".join(p.get("text", "") for p in resp["candidates"][0]["content"]["parts"])
        except (KeyError, IndexError, TypeError):
            raise AIError(f"unexpected Gemini response: {json.dumps(resp)[:300]}")
        text = re.sub(r"^```(?:json)?|```$", "", text.strip()).strip()
        try:
            data = json.loads(text)
        except json.JSONDecodeError:
            m = re.search(r"\{.*\}", text, re.S)
            if not m:
                raise AIError(f"AI did not return JSON: {text[:200]}")
            try:
                data = json.loads(m.group(0))
            except json.JSONDecodeError:
                raise AIError(f"AI returned broken JSON: {text[:200]}")
        if isinstance(data, list):
            data = {"items": data}
        return data

    # ---- the three steps ---------------------------------------------------
    def triage(self, briefs: list[dict], recent_titles: list[str], n: int) -> list[dict]:
        items = "\n".join(f"{b['id']} | {b['src']} | {b['ministry']} | {b['title']}" for b in briefs)
        recent = "\n".join(f"- {t}" for t in recent_titles[-80:]) or "(none)"
        data = self.call(TRIAGE_PROMPT.format(n=n, min_picks=min(n, 6), recent=recent, cats=list(CATEGORIES),
                                              exams=EXAMS, items=items), temperature=0.1)
        return self.picks_from(data)

    @staticmethod
    def picks_from(data) -> list[dict]:
        """Accept the shapes models actually return: {"picked": [...]}, another key, or ids as plain strings."""
        lst = None
        if isinstance(data, dict):
            lst = data.get("picked")
            if not isinstance(lst, list):
                lst = next((v for v in data.values() if isinstance(v, list)), None)
        elif isinstance(data, list):
            lst = data
        out = []
        for p in lst or []:
            if isinstance(p, str):
                p = {"id": p}
            if isinstance(p, dict) and p.get("id") is not None:
                p["id"] = str(p["id"]).strip()
                out.append(p)
        return out

    def write(self, docs: list[dict], q_per_item: str = "1 or 2") -> list[dict]:
        text = "\n\n".join(f"=== DOCUMENT id={d['id']} | source: {d['source']} | {d.get('ministry') or ''}"
                           f" | date: {d.get('published') or 'unknown'}\n{d['text']}" for d in docs)
        data = self.call(WRITE_PROMPT.format(cats=list(CATEGORIES), q_per_item=q_per_item, docs=text),
                         temperature=0.3)
        return data.get("items") or []

    def verify(self, docs: list[dict], items: list[dict], questions: list[dict]) -> dict:
        qtext = "\n".join(
            f"qid={q['id']} (document {q['item']}): {q['en']['q']} | options: "
            + " | ".join(f"{i}) {o}" for i, o in enumerate(q["en"]["options"])) for q in questions) or "(none)"
        itext = "\n".join(
            f"id={it['id']}: " + " / ".join(it["en"]["bullets"]) + " || context: "
            + " ".join(f"[{i}] {c}" for i, c in enumerate(it["en"].get("context") or []))
            for it in items)
        dtext = "\n\n".join(f"=== DOCUMENT {d['id']}\n{d['text']}" for d in docs)
        # The verifier starts on a different model than the writer when possible (independence).
        saved = self.idx
        if len(self.models) > 1 and self.idx == 0:
            self.idx = 1
        try:
            return self.call(VERIFY_PROMPT.format(questions=qtext, items=itext, docs=dtext), temperature=0.0)
        finally:
            if not self.exhausted:
                self.idx = saved
