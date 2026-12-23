"""The nightly job: collect → triage → read → write → check → blind verify → save the day's pack.

Content is saved in the repo:  data/days/YYYY-MM-DD.json   (the published history)
Run state (seen ids, source health) data/state/state.json
Admin data (errors, review, overrides) goes to the store (Firestore or data/state/admin.json).
"""
from __future__ import annotations

import traceback
from dataclasses import dataclass, field
from datetime import date, timedelta
from pathlib import Path

from .ai import AIError, KeyInvalid, ModelMissing, QuotaExhausted
from .sources import Candidate, Fetcher, collect, find_photo, image_ok, is_noise, read_full_text, wiki_image
from .util import iso, jaccard, now_utc, pack_date, read_json, write_json
from .verify import check_item, needs_review

SCHEMA = 1
BATCH = 4
MAX_BRIEFS = 320


@dataclass
class Stats:
    day: str = ""
    collected: int = 0
    new: int = 0
    noise: int = 0
    picked: int = 0
    written: int = 0
    published_items: int = 0
    published_questions: int = 0
    held_for_review: int = 0
    dropped: int = 0
    questions_dropped: int = 0
    duplicates: int = 0
    ai_calls: int = 0
    sources_failed: list = field(default_factory=list)
    notes: list = field(default_factory=list)


class Nightly:
    def __init__(self, store, cfg: dict, gem, data_dir: Path, run_url: str | None = None, fetcher=None):
        self.store = store
        self.cfg = cfg
        self.gem = gem
        self.data = Path(data_dir)
        self.run_url = run_url
        self.f = fetcher or Fetcher()
        self.stats = Stats()

    # ------------------------------------------------------------------ helpers
    def day_path(self, d: date) -> Path:
        return self.data / "days" / f"{d.isoformat()}.json"

    def recent_items(self, day: date, days: int = 14) -> list[dict]:
        out = []
        for i in range(1, days + 1):
            p = read_json(self.day_path(day - timedelta(days=i)))
            if p:
                out += p.get("items", [])
        return out

    def _ai_failed(self, e: Exception):
        code = getattr(e, "code", "AI_ERROR")
        hints = {
            "AI_KEY_INVALID": "GitHub repo › Settings › Secrets › GEMINI_API_KEY: paste a valid key from aistudio.google.com.",
            "AI_MODEL_NOT_FOUND": "Set the GEMINI_MODEL repository variable to the current Flash model names (comma-separated).",
            "AI_QUOTA": "Free daily AI limit reached. It resets tomorrow; lower items_per_day in Admin › Health if it repeats.",
        }
        self.store.flag(code, str(e), severity="critical" if code != "AI_QUOTA" else "error",
                        run_url=self.run_url, hint=hints.get(code, "See the run log."))

    # ------------------------------------------------------------------ main
    def run(self, day: date | None = None, force: bool = False, rewrite: bool = False) -> Stats:
        day = day or pack_date()
        st = self.stats
        st.day = day.isoformat()
        settings = self.store.get_settings()
        state = read_json(self.data / "state" / "state.json", {}) or {}
        seen: dict = state.setdefault("seen", {})
        src_state: dict = state.setdefault("sources", {})
        existing = read_json(self.day_path(day)) or {"schema": SCHEMA, "date": st.day, "items": [], "questions": []}
        self._previous = None
        if rewrite:
            for k in [k for k, v in seen.items() if v == st.day]:
                seen.pop(k)
        if rewrite and existing["items"]:
            # Write the day again with the current prompts (e.g. after adding photos / timelines). The old
            # version is kept and restored if the new run produces nothing.
            self._previous = existing
            for it in existing["items"]:
                seen.pop(it["id"], None)
            for k in [k for k, v in seen.items() if v == st.day]:
                seen.pop(k)
            existing = {"schema": SCHEMA, "date": st.day, "items": [], "questions": []}
            st.notes.append("rewrite: day written again with the current format")
        already = {it["id"] for it in existing["items"]}

        # 1. collect -----------------------------------------------------------
        cands: list[Candidate] = []
        for src in self.cfg["sources"]:
            if src.get("enabled") is False:
                continue
            items, err = collect(src, self.f, day)
            s = src_state.setdefault(src["id"], {"fail": 0})
            if err or not items:
                s["fail"] = s.get("fail", 0) + 1
                s["last_error"] = err or "no items"
                st.sources_failed.append(src["id"])
                if s["fail"] >= 2:
                    blocked = "403" in (err or "")
                    self.store.flag("SOURCE_FAILED", f"{src['name']}: {err or 'feed returned no items'} "
                                    f"({s['fail']} nights in a row)", severity="critical" if src["id"] == "pib" else "error",
                                    ref=src["id"], run_url=self.run_url,
                                    hint=("The site refuses this server (403). PIB only answers servers in India: check that "
                                          "the Oracle runner 'oracle-india-cp' is Idle on GitHub and the nightly ran on it."
                                          if blocked else "If the feed address changed, fix it in server/config/sources.yaml."))
            else:
                s.update(fail=0, last_ok=iso(now_utc()), last_count=len(items), last_error=None)
                self.store.resolve("SOURCE_FAILED", ref=src["id"])
            cands += items
        st.collected = len(cands)
        # Sources switched off in sources.yaml: close their old alerts, or Health would stay red forever.
        for sid in self.cfg.get("retired_sources", []) or []:
            self.store.resolve("SOURCE_FAILED", ref=sid)
        if len(st.sources_failed) == len([s for s in self.cfg["sources"] if s.get("enabled") is not False]):
            self.store.flag("ALL_SOURCES_FAILED", "No source could be read tonight (network problem on the "
                            "runner?).", severity="critical", run_url=self.run_url,
                            hint="Re-run the nightly job; if it repeats, switch runner (variable RUNNER).")
        else:
            self.store.resolve("ALL_SOURCES_FAILED")

        fresh, noise = [], 0
        uniq = {}
        for c in cands:
            if c.uid in seen or c.uid in already or c.uid in uniq:
                continue
            if is_noise(c.title, self.cfg["noise_title_patterns"]):
                noise += 1
                seen[c.uid] = st.day
                continue
            uniq[c.uid] = c
        fresh = list(uniq.values())
        st.new, st.noise = len(fresh), noise
        print(f"collected {st.collected}, new {st.new}, noise {noise}", flush=True)

        want = int(settings.get("items_per_day", 16)) - len(existing["items"])
        if not fresh or want <= 0 or self.gem is None:
            if self.gem is None:
                st.notes.append("AI disabled (--no-ai): nothing written")
            self._finish(state, existing, day, settings, ai_ok=self.gem is not None)
            return st

        # 2. triage ------------------------------------------------------------
        recent = self.recent_items(day)
        recent_titles = [it["en"]["title"] for it in recent] + [it["en"]["title"] for it in existing["items"]]
        briefs = sorted((c.brief() for c in fresh), key=lambda b: (b["lang"] != "en",))[:MAX_BRIEFS]
        try:
            picks = self.gem.triage(briefs, recent_titles, n=want + 4)   # a few spare: some fail checks
            self.store.resolve("AI_KEY_INVALID")
            self.store.resolve("AI_MODEL_NOT_FOUND")
        except AIError as e:
            self._ai_failed(e)
            self._finish(state, existing, day, settings, ai_ok=False)
            return st
        by_id = {c.uid: c for c in fresh}

        def match(pid: str):
            if pid in by_id:
                return by_id[pid]
            hit = [c for uid, c in by_id.items() if uid in pid or pid in uid]   # "id: pib-123" / "123"
            return hit[0] if len(hit) == 1 else None

        if not [p for p in picks if match(str(p.get("id")))]:
            # The editor picked nothing usable: ask once more, plainly, before giving up on the day.
            st.notes.append(f"triage returned {len(picks)} usable picks; asked again")
            try:
                picks = self.gem.triage(briefs, recent_titles[-20:], n=min(want, 10))
            except AIError as e:
                self._ai_failed(e)
        print(f"triage picks: {[p.get('id') for p in picks]}", flush=True)
        chosen: list[tuple[Candidate, dict]] = []
        for p in picks:
            c = match(str(p.get("id")))
            if c and all(c is not x for x, _ in chosen):
                chosen.append((c, p))
            for d in p.get("dupes") or []:
                seen[str(d)] = st.day
        st.picked = len(chosen)

        # 3. read full text ---------------------------------------------------------
        docs = []
        for c, p in chosen:
            try:
                read_full_text(c, self.f)
            except Exception as e:  # noqa: BLE001
                st.notes.append(f"{c.uid}: text not readable ({type(e).__name__})")
                continue
            min_len = 60 if c.source_id == "wiki" else 250
            if len(c.text) < min_len:
                st.notes.append(f"{c.uid}: text too short")
                continue
            if c.source_id == "wiki" and c.extra.get("articles") and "image" not in c.extra:
                img = wiki_image(c.extra["articles"], self.f)
                if img:
                    c.extra["image"] = img
            docs.append({"id": c.uid, "source": c.source_name, "ministry": c.ministry, "url": c.url,
                         "image": c.extra.get("image") if image_ok(c.extra.get("image")) else None,
                         "published": c.published or st.day, "text": c.text, "category": p.get("category"),
                         "exams": p.get("exams"), "importance": p.get("importance", 0.5),
                         "license": "CC BY-SA 4.0" if c.source_id == "wiki" else None})

        # 4-6. write → check → verify, in batches ----------------------------------------
        new_items, new_qs = [], []
        quota_hit = False
        for i in range(0, len(docs), BATCH):
            batch = docs[i:i + BATCH]
            if quota_hit or not self.gem.available:
                st.notes.append(f"AI budget/quota reached: {len(docs) - i} documents left for tomorrow")
                for d in docs[i:]:
                    by_id[d["id"]].extra["retry"] = True
                break
            try:
                written = self.gem.write(batch)
            except QuotaExhausted as e:
                self._ai_failed(e)
                quota_hit = True
                for d in docs[i:]:
                    by_id[d["id"]].extra["retry"] = True
                break
            except (KeyInvalid, ModelMissing) as e:
                self._ai_failed(e)
                for d in docs[i:]:
                    by_id[d["id"]].extra["retry"] = True
                break
            except AIError as e:
                # Usually a too-long or cut-off answer: try the documents one by one.
                written = []
                for d in batch:
                    try:
                        written += self.gem.write([d])
                    except QuotaExhausted as e2:
                        self._ai_failed(e2)
                        quota_hit = True
                        by_id[d["id"]].extra["retry"] = True
                        break
                    except AIError as e2:
                        st.notes.append(f"{d['id']}: write failed ({str(e2)[:80]})")
                        by_id[d["id"]].extra["retry"] = True
                got = {str(w.get("id")) for w in written if isinstance(w, dict)}
                for d in batch:
                    if d["id"] not in got:
                        by_id[d["id"]].extra["retry"] = True
                if not written:
                    st.notes.append(f"write batch failed: {str(e)[:120]}")
                    continue
            wmap = {str(w.get("id")): w for w in written if isinstance(w, dict)}
            checked = []
            for d in batch:
                w = wmap.get(d["id"])
                if not w:
                    st.notes.append(f"{d['id']}: AI returned nothing")
                    continue
                st.written += 1
                item, qs, probs = check_item(w, d)
                st.questions_dropped += sum(1 for p in probs if p.startswith("question"))
                if item is None:
                    st.dropped += 1
                    continue
                checked.append((d, item, qs, probs))
            if not checked:
                continue
            # blind verification
            try:
                v = self.gem.verify([d for d, *_ in checked], [it for _, it, _, _ in checked],
                                    [q for *_, qs, _ in checked for q in qs])
            except AIError as e:
                st.notes.append(f"verify failed ({e}); batch held for review")
                v = None
            answers = {str(a.get("qid")): a.get("answer") for a in (v or {}).get("answers", []) if isinstance(a, dict)}
            ichecks = {str(x.get("id")): x for x in (v or {}).get("items", []) if isinstance(x, dict)}
            for d, item, qs, probs in checked:
                good_qs = []
                for q in qs:
                    got = answers.get(q["id"])
                    try:
                        got = int(got) if got is not None else None
                    except (TypeError, ValueError):
                        got = None
                    if v is not None and got == q["answer"]:
                        good_qs.append(q)
                    else:
                        st.questions_dropped += 1
                        probs.append(f"question {q['id']} dropped: blind check answered {got}, expected {q['answer']}")
                ic = ichecks.get(item["id"], {})
                if v is None:
                    probs.append("REVIEW: blind verification did not run")
                elif ic.get("summary_ok") is False:
                    probs.append(f"REVIEW: fact-check: {ic.get('problem') or 'summary not supported by source'}")
                elif not ic:
                    probs.append("REVIEW: fact-check returned nothing for this item")
                # "How we got here" bullets: keep only those the fact-check did not doubt (same positions in Hindi).
                bad = set()
                for x in ic.get("context_bad") or []:
                    try:
                        bad.add(int(x))
                    except (TypeError, ValueError):
                        pass
                if v is None or not ic:
                    bad = set(range(len(item["en"]["context"])))
                if bad:
                    item["en"]["context"] = [c for i, c in enumerate(item["en"]["context"]) if i not in bad]
                    if "hi" in item:
                        item["hi"]["context"] = [c for i, c in enumerate(item["hi"]["context"]) if i not in bad]
                if "hi" in item and len(item["hi"]["context"]) != len(item["en"]["context"]):
                    item["hi"]["context"] = []          # Hindi out of step with English: show none rather than wrong ones
                if self._is_duplicate(item, recent + existing["items"] + new_items):
                    st.duplicates += 1
                    seen[item["id"]] = st.day
                    continue
                if needs_review(probs) or not settings.get("auto_publish", True):
                    self.store.add_review(item["id"], {"day": st.day, "item": item, "questions": good_qs,
                                                       "problems": probs[:12]})
                    st.held_for_review += 1
                else:
                    item["checks"] = [p for p in probs][:6]
                    new_items.append(item)
                    new_qs += good_qs

        if not quota_hit and self.gem.available:
            self.store.resolve("AI_QUOTA")
        # don't mark retry items as seen, so they're tried again tomorrow
        for c in fresh:
            if not c.extra.get("retry"):
                seen.setdefault(c.uid, st.day)

        # 7. save ------------------------------------------------------------------------
        self.add_photos(new_items)
        new_items.sort(key=lambda x: -x["importance"])
        existing["items"] += new_items
        existing["questions"] += new_qs
        st.published_items = len(new_items)
        st.published_questions = len(new_qs)
        self._finish(state, existing, day, settings, ai_ok=True)
        return st

    def add_photos(self, items: list[dict]) -> int:
        """Every item gets a photo link: its own (PIB/Wikipedia) or a free illustrative Wikimedia one."""
        cache: dict = {}
        n = 0
        for it in items:
            if it.get("image"):
                continue
            try:
                img = find_photo(it, self.f, cache)
            except Exception as e:  # noqa: BLE001 — a photo is never worth failing the night
                img = None
                self.stats.notes.append(f"photo lookup failed: {type(e).__name__}")
            if img and image_ok(img):
                it["image"] = img
                n += 1
        return n

    def backfill_photos(self, day: date, days: int = 14, redo: bool = False) -> int:
        """Add photo links to recent days written before photos existed (no AI needed). redo=True also
        replaces the illustrative (Wikimedia) ones, e.g. after the photo rules changed."""
        total = 0
        for i in range(days):
            p = self.day_path(day - timedelta(days=i))
            pack = read_json(p)
            if not pack:
                continue
            if redo:
                for it in pack["items"]:
                    if "wikimedia" in ((it.get("image") or {}).get("credit") or "").lower():
                        it.pop("image", None)
            if all(it.get("image") for it in pack["items"]):
                continue
            added = self.add_photos(pack["items"])
            if added:
                write_json(p, pack)
                total += added
        if total:
            self.stats.notes.append(f"photos added to {total} earlier item(s)")
        return total

    def _is_duplicate(self, item: dict, others: list[dict]) -> bool:
        t = item["en"]["title"] + " " + " ".join(item.get("tags", []))
        return any(jaccard(t, o["en"]["title"] + " " + " ".join(o.get("tags", []))) > 0.6 for o in others)

    def _finish(self, state, pack, day, settings, ai_ok: bool):
        st = self.stats
        try:
            if pack["items"]:
                self.add_photos(pack["items"])
            self.backfill_photos(day - timedelta(days=1))
        except Exception as e:  # noqa: BLE001
            st.notes.append(f"photo backfill skipped: {type(e).__name__}")
        st.ai_calls = getattr(self.gem, "calls", 0) if self.gem else 0
        # Forget seen ids older than 10 days (feeds don't go back that far).
        cutoff = (day - timedelta(days=10)).isoformat()
        state["seen"] = {k: v for k, v in state.get("seen", {}).items() if v >= cutoff}
        state["last_run"] = {k: v for k, v in st.__dict__.items()}
        write_json(self.data / "state" / "state.json", state)
        if not pack["items"] and getattr(self, "_previous", None):
            pack = self._previous            # rewrite produced nothing: keep the old version
            st.notes.append("rewrite produced nothing; previous version kept")
        if pack["items"]:
            pack["schema"] = SCHEMA
            pack["generated_at"] = iso(now_utc())
            write_json(self.day_path(day), pack)
        n = len(pack["items"])
        mins = int(settings.get("min_items", 4))
        if ai_ok and n == 0:
            self.store.flag("NO_CONTENT", f"No item for {st.day} passed the checks (collected {st.collected}, "
                            f"new {st.new}, picked {st.picked}, dropped {st.dropped}, review {st.held_for_review}).",
                            severity="error", ref=st.day, run_url=self.run_url,
                            hint="Look at Admin › Review; approve good items. Phones keep the previous day.")
        elif ai_ok and n < mins:
            self.store.flag("LOW_CONTENT", f"Only {n} item(s) for {st.day}.", severity="warning", ref=st.day,
                            run_url=self.run_url, hint="Normal on holidays. If frequent, check Review.")
        elif ai_ok:
            # A good night also closes an earlier "job failed" alert: the job clearly works again.
            self.store.resolve("WORKFLOW_FAILED", origin="workflow", ref="nightly")
            # A good day closes the content warnings of the past week (they were about quiet days).
            for i in range(0, 8):
                ref = (day - timedelta(days=i)).isoformat()
                if i or n >= mins:
                    self.store.resolve("LOW_CONTENT", ref=ref)
                    self.store.resolve("NO_CONTENT", ref=ref)
        self.store.set_status("nightly", {
            "last_run": iso(now_utc()), "state": ("ok" if n else "no_content") if ai_ok else "ai_failed", "day": st.day,
            "items": n, "questions": len(pack["questions"]), "stats": {k: v for k, v in st.__dict__.items()
                                                                        if k not in ("notes",)},
            "notes": st.notes[:20], "run_url": self.run_url,
            **({"last_success": iso(now_utc())} if ai_ok and n else {}),
        })
        self.store.flush()


def safe_run(nightly: Nightly, **kw) -> Stats:
    try:
        return nightly.run(**kw)
    except Exception as e:  # noqa: BLE001
        nightly.store.flag("NIGHTLY_CRASH", f"{type(e).__name__}: {e}\n{traceback.format_exc()[-1200:]}",
                           severity="critical", run_url=nightly.run_url, hint="Open the run log; send it to Claude.")
        nightly.store.flush()
        raise
