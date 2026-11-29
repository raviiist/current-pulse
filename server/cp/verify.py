"""Code checks on what the AI wrote. Nothing reaches users unless it passes these AND the
blind AI verification (see pipeline.py).

check_item() returns (clean_item, questions, problems). Problems that make the item unusable
start with "DROP:"; others send it to Review (held back, admin may approve).
"""
from __future__ import annotations

import re

from .ai import CATEGORIES, EXAMS
from .util import devanagari_ratio, evidence_found, norm_for_match, norm_space, numbers_in

BANNED_OPTIONS = re.compile(r"\b(all|none|both|neither) (of )?(the )?(above|these)\b|^both\b|^all of\b", re.I)
MAX = {"title": 110, "bullet": 220, "angle": 260, "background": 260, "context": 200, "q": 320, "option": 120, "explain": 420}


def _s(x, n: int) -> str:
    return norm_space(str(x or ""))[:n]


def _lang_block(b: dict | None, hindi: bool) -> dict | None:
    if not isinstance(b, dict):
        return None
    out = {
        "title": _s(b.get("title"), MAX["title"]),
        "bullets": [_s(x, MAX["bullet"]) for x in (b.get("bullets") or []) if norm_space(str(x or ""))][:4],
        "angle": _s(b.get("angle"), MAX["angle"]),
        "facts": [{"k": _s(f.get("k"), 40), "v": _s(f.get("v"), 120)}
                  for f in (b.get("facts") or []) if isinstance(f, dict) and f.get("k") and f.get("v")][:4],
        "context": [_s(x, MAX["context"]) for x in (b.get("context") or []) if norm_space(str(x or ""))][:4],
    }
    if not out["title"] or len(out["bullets"]) < 2:
        return None
    if hindi and devanagari_ratio(out["title"] + " ".join(out["bullets"])) < 0.4:
        return None
    return out


def _numbers_ok(text: str, source: str) -> list[str]:
    """Numbers in our text that are not in the source (ignores years 2000-2100 when the year
    is the current context, e.g. 'In November 2026')."""
    src = numbers_in(source)
    missing = []
    for n in numbers_in(text):
        if n in src:
            continue
        if re.fullmatch(r"20\d\d", n):
            continue
        # 12.5 vs 12.50, 1200 vs 1,200 handled by numbers_in; percent written '12.5%' ok.
        if n.rstrip("0").rstrip(".") in {s.rstrip("0").rstrip(".") for s in src}:
            continue
        missing.append(n)
    return missing


def check_question(q: dict, item_id: str, idx: int, source: str) -> tuple[dict | None, str | None]:
    if not isinstance(q, dict):
        return None, "question not an object"
    en, hi = q.get("en") or {}, q.get("hi") or {}
    opts = [_s(o, MAX["option"]) for o in (en.get("options") or [])]
    try:
        ans = int(q.get("answer"))
    except (TypeError, ValueError):
        return None, "answer index missing"
    if len(opts) != 4 or not all(opts):
        return None, "needs exactly 4 options"
    if len({norm_for_match(o) for o in opts}) != 4:
        return None, "options repeat"
    if not 0 <= ans <= 3:
        return None, "answer index out of range"
    if any(BANNED_OPTIONS.search(o) for o in opts):
        return None, "uses 'all/none of the above'"
    qtext = _s(en.get("q"), MAX["q"])
    if len(qtext) < 15:
        return None, "question too short"
    if not evidence_found(q.get("evidence"), source):
        return None, "evidence sentence not found in the source"
    # The correct option must be backed by the evidence/source: its numbers must be in the source,
    # and (for text answers) most of its words must appear in the source.
    correct = opts[ans]
    if _numbers_ok(correct, source):
        return None, f"correct option '{correct}' has numbers not in the source"
    words = [w for w in re.findall(r"[a-z]{4,}", correct.lower())]
    if words:
        src_l = source.lower()
        hit = sum(1 for w in words if w in src_l)
        if hit / len(words) < 0.5 and not evidence_found(correct, source, 0.85):
            return None, f"correct option '{correct}' not supported by the source text"
    out = {
        "id": f"{item_id}-q{idx + 1}",
        "item": item_id,
        "answer": ans,
        "difficulty": q.get("difficulty") if q.get("difficulty") in ("easy", "medium", "hard") else "medium",
        "en": {"q": qtext, "options": opts, "explain": _s(en.get("explain"), MAX["explain"])},
        "evidence": _s(q.get("evidence"), 500),
    }
    hopts = [_s(o, MAX["option"]) for o in (hi.get("options") or [])]
    if hi.get("q") and len(hopts) == 4 and all(hopts) and devanagari_ratio(hi.get("q")) > 0.4:
        # The Hindi options must be in the SAME order as English: numbers in each pair must match.
        same_order = all(numbers_in(e) == numbers_in(h) for e, h in zip(opts, hopts))
        if same_order and len({norm_for_match(o) for o in hopts}) == 4:
            out["hi"] = {"q": _s(hi.get("q"), MAX["q"]), "options": hopts, "explain": _s(hi.get("explain"), MAX["explain"])}
    return out, None


def check_item(ai: dict, cand: dict) -> tuple[dict | None, list[dict], list[str]]:
    """ai = one object from the WRITE step; cand = {"id","source","url","published","ministry","text",...}."""
    problems: list[str] = []
    source = cand["text"]
    if not ai.get("keep", True):
        return None, [], ["DROP: AI said no exam-worthy fact"]
    en = _lang_block(ai.get("en"), hindi=False)
    if not en:
        return None, [], ["DROP: English text missing or too short"]
    hi = _lang_block(ai.get("hi"), hindi=True)
    if not hi:
        problems.append("Hindi version missing (shown in English only)")
    elif _numbers_ok(" ".join([hi["title"]] + hi["bullets"] + [x["v"] for x in hi["facts"]]), source):
        problems.append("Hindi version has numbers not in the source (shown in English only)")
        hi = None
    cat = ai.get("category") if ai.get("category") in CATEGORIES else None
    if not cat:
        problems.append(f"unknown category {ai.get('category')!r} (set to 'polity')")
        cat = "polity"

    # Facts: every fact needs its evidence sentence in the source; facts without it are removed.
    facts_en = []
    raw_facts = (ai.get("en") or {}).get("facts") or []
    for f, clean in zip([f for f in raw_facts if isinstance(f, dict) and f.get("k") and f.get("v")], en["facts"]):
        if evidence_found(f.get("evidence"), source):
            facts_en.append(clean)
    removed = len(en["facts"]) - len(facts_en)
    if removed:
        problems.append(f"{removed} fact(s) removed: evidence not found in source")
        if hi:
            keep_keys = {norm_for_match(x["k"]) for x in facts_en}
            # Hindi facts are matched by position: keep the same positions as English.
            kept_idx = [i for i, c in enumerate(en["facts"]) if norm_for_match(c["k"]) in keep_keys]
            hi["facts"] = [hi["facts"][i] for i in kept_idx if i < len(hi["facts"])]
    en["facts"] = facts_en

    # Numbers in the English summary must all be in the source.
    miss = _numbers_ok(" ".join([en["title"]] + en["bullets"] + [x["v"] for x in en["facts"]]), source)
    if miss:
        problems.append(f"REVIEW: numbers not found in source: {', '.join(sorted(miss)[:6])}")

    try:
        conf = float(ai.get("confidence", 0))
    except (TypeError, ValueError):
        conf = 0.0
    if conf < 0.6:
        problems.append(f"REVIEW: low AI confidence {conf:.2f}")

    questions, qprob = [], []
    for i, q in enumerate((ai.get("questions") or [])[:3]):
        cq, why = check_question(q, cand["id"], i, source)
        if cq:
            questions.append(cq)
        else:
            qprob.append(f"question {i + 1} dropped: {why}")
    problems += qprob

    item = {
        "id": cand["id"],
        "category": cat,
        "exams": [e for e in (cand.get("exams") or EXAMS) if e in EXAMS] or EXAMS,
        "importance": round(float(cand.get("importance") or 0.5), 2),
        "tags": [_s(t, 30) for t in (ai.get("tags") or [])][:5],
        "image_query": _s(ai.get("image_query"), 80) or None,
        "source": {"name": cand["source"] + (f" · {cand['ministry']}" if cand.get("ministry") else ""),
                   "url": cand["url"], "published": cand.get("published")},
        "en": en,
    }
    if hi:
        item["hi"] = hi
    if cand.get("license"):
        item["source"]["license"] = cand["license"]
    if cand.get("image"):
        item["image"] = cand["image"]
    return item, questions, problems


def needs_review(problems: list[str]) -> bool:
    return any(p.startswith("REVIEW:") for p in problems)
