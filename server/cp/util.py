"""Small shared helpers: time, hashing, text normalisation and matching."""
from __future__ import annotations

import hashlib
import json
import re
import unicodedata
from datetime import date, datetime, timedelta, timezone
from difflib import SequenceMatcher
from pathlib import Path

IST = timezone(timedelta(hours=5, minutes=30))


def now_utc() -> datetime:
    return datetime.now(timezone.utc)


def now_ist() -> datetime:
    return datetime.now(IST)


def pack_date(dt: datetime | None = None) -> date:
    """The day a nightly run belongs to. A run that starts late (up to 04:00 IST next morning)
    still produces the previous day's pack."""
    return ((dt or now_ist()).astimezone(IST) - timedelta(hours=4)).date()


def iso(dt: datetime | None) -> str | None:
    return dt.astimezone(timezone.utc).isoformat(timespec="seconds") if dt else None


def sha(text: str, n: int = 16) -> str:
    return hashlib.sha1(text.encode("utf-8", "ignore")).hexdigest()[:n]


def norm_space(s: str | None) -> str:
    return re.sub(r"\s+", " ", s or "").strip()


_KEEP = re.compile(r"[^0-9a-zऀ-ॿ]+")


def norm_for_match(s: str | None) -> str:
    """Lower-case, Unicode-normalised, punctuation and spaces removed. Used to check that
    AI 'evidence' really appears in the source text."""
    s = unicodedata.normalize("NFC", s or "").lower()
    s = s.replace("’", "'").replace("‘", "'").replace("“", '"').replace("”", '"')
    return _KEEP.sub("", s)


def evidence_found(evidence: str | None, source: str, threshold: float = 0.9) -> bool:
    """True if the evidence sentence is in the source (exactly after normalisation, or as a
    near-exact window match — AI sometimes drops a comma word or changes a quote mark)."""
    ev = norm_for_match(evidence)
    if len(ev) < 12:
        return False
    src = norm_for_match(source)
    if ev in src:
        return True
    # Sliding check around the best anchor: the first 12 normalised characters.
    best = 0.0
    n = len(ev)
    for anchor in (ev[:12], ev[n // 2: n // 2 + 12], ev[-12:]):
        start = 0
        while True:
            i = src.find(anchor, start)
            if i < 0:
                break
            off = {ev[:12]: 0, ev[n // 2: n // 2 + 12]: n // 2, ev[-12:]: n - 12}[anchor]
            lo = max(0, i - off - 10)
            window = src[lo: lo + n + 20]
            sm = SequenceMatcher(None, ev, window, autojunk=False)
            m = sum(b.size for b in sm.get_matching_blocks())
            best = max(best, m / n)
            if best >= threshold:
                return True
            start = i + 1
    return False


_NUM = re.compile(r"(?<![\w.])(\d[\d,]*(?:\.\d+)?)")


def numbers_in(text: str | None) -> set[str]:
    """Numbers written in a text, normalised (commas removed, trailing .0 removed).
    Single digits are ignored (too common: 'one of 3 options' etc.)."""
    out = set()
    for m in _NUM.finditer(text or ""):
        v = m.group(1).replace(",", "").rstrip(".")
        if v.endswith(".0"):
            v = v[:-2]
        if len(v.replace(".", "")) >= 2:
            out.add(v)
    return out


def jaccard(a: str, b: str) -> float:
    ta = set(re.findall(r"[a-z0-9]{3,}", (a or "").lower()))
    tb = set(re.findall(r"[a-z0-9]{3,}", (b or "").lower()))
    if not ta or not tb:
        return 0.0
    return len(ta & tb) / len(ta | tb)


def devanagari_ratio(s: str | None) -> float:
    letters = [c for c in (s or "") if c.isalpha()]
    if not letters:
        return 0.0
    return sum(1 for c in letters if "ऀ" <= c <= "ॿ") / len(letters)


def read_json(path: Path, default=None):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except (FileNotFoundError, json.JSONDecodeError):
        return default


def write_json(path: Path, data, compact: bool = False):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    if compact:
        tmp.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    else:
        tmp.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    tmp.replace(path)
