"""Build the public feed (GitHub Pages) from data/days + admin decisions.

  feed/v1/meta.json          latest day, min app version, optional notice
  feed/v1/index.json         every day: counts + content hash (phones download only what changed)
  feed/v1/days/<date>.json   the day's items and questions
"""
from __future__ import annotations

import copy
import json
import shutil
from pathlib import Path

import requests

from .util import iso, now_utc, read_json, sha, write_json

FEED = "feed/v1"
MIN_VERSION_CODE = 1


def _apply_edits(obj: dict, edits: dict):
    """edits like {"en.title": "...", "en.bullets": [...], "answer": 2}"""
    for path, val in (edits or {}).items():
        cur = obj
        keys = path.split(".")
        for k in keys[:-1]:
            if not isinstance(cur.get(k), dict):
                cur = None
                break
            cur = cur[k]
        if cur is not None:
            cur[keys[-1]] = val


def build_days(data_dir: Path, overrides: dict, approved: dict, rejected: set) -> dict[str, dict]:
    days: dict[str, dict] = {}
    for p in sorted((data_dir / "days").glob("*.json")):
        pack = read_json(p)
        if pack and pack.get("date"):
            days[pack["date"]] = copy.deepcopy(pack)
    # Items the admin approved from Review join their day.
    for iid, doc in approved.items():
        d = doc.get("day")
        if not d:
            continue
        pack = days.setdefault(d, {"schema": 1, "date": d, "items": [], "questions": []})
        if any(it["id"] == iid for it in pack["items"]):
            continue
        item = copy.deepcopy(doc["item"])
        item["checks"] = ["approved by admin"]
        pack["items"].append(item)
        pack["questions"] += copy.deepcopy(doc.get("questions") or [])
    # Hides and edits
    for pack in days.values():
        items = []
        for it in pack["items"]:
            o = overrides.get(it["id"], {})
            if o.get("hidden") or it["id"] in rejected:
                continue
            _apply_edits(it, o.get("edits"))
            it.pop("checks", None)        # internal
            items.append(it)
        ids = {it["id"] for it in items}
        qs = []
        for q in pack["questions"]:
            o = overrides.get(q["id"], {})
            if o.get("hidden") or q["item"] not in ids:
                continue
            _apply_edits(q, o.get("edits"))
            q.pop("evidence", None)       # internal (keeps the feed small)
            qs.append(q)
        items.sort(key=lambda x: -x.get("importance", 0))
        for i, it in enumerate(items):
            it["rank"] = i + 1
        pack["items"], pack["questions"] = items, qs
    return {d: p for d, p in days.items() if p["items"]}


def previous_index(feed_base: str) -> dict | None:
    try:
        r = requests.get(f"{feed_base.rstrip('/')}/{FEED}/index.json", timeout=20)
        return r.json() if r.status_code == 200 else None
    except (requests.RequestException, ValueError):
        return None


def publish(store, data_dir: Path, out: Path, site_dir: Path, feed_base: str, force: bool = False,
            run_url: str | None = None) -> dict:
    settings = store.get_settings()
    overrides = store.get_overrides()
    approved = store.review_docs("approved")
    rejected = set(store.review_docs("rejected"))
    days = build_days(data_dir, overrides, approved, rejected)
    if not days:
        store.flag("PUBLISH_EMPTY", "There is no day with content yet — nothing to publish.", severity="warning",
                   run_url=run_url, hint="Normal before the first nightly run.")
    index = {"schema": 1, "generated_at": iso(now_utc()), "days": []}
    if out.exists():
        shutil.rmtree(out)
    (out / FEED / "days").mkdir(parents=True)
    total_items = total_q = 0
    for d in sorted(days, reverse=True):
        pack = days[d]
        body = json.dumps(pack, ensure_ascii=False, separators=(",", ":"), sort_keys=True)
        (out / FEED / "days" / f"{d}.json").write_text(body, encoding="utf-8")
        cats = sorted({it["category"] for it in pack["items"]})
        index["days"].append({"date": d, "items": len(pack["items"]), "questions": len(pack["questions"]),
                              "v": sha(body, 10), "cats": cats})
        total_items += len(pack["items"])
        total_q += len(pack["questions"])
    index["latest"] = index["days"][0]["date"] if index["days"] else None

    prev = previous_index(feed_base)
    if prev and not force:
        pd, nd = len(prev.get("days", [])), len(index["days"])
        if nd < pd * 0.9 or (prev.get("latest") and index["latest"] and index["latest"] < prev["latest"]):
            store.flag("PUBLISH_REFUSED", f"New feed has {nd} days (was {pd}), latest {index['latest']} "
                       f"(was {prev.get('latest')}). Not published so phones keep the good feed.",
                       severity="critical", run_url=run_url,
                       hint="If you removed days on purpose, run the publish workflow with 'force'.")
            store.set_status("publish", {"last_run": iso(now_utc()), "state": "refused", "run_url": run_url})
            store.flush()
            raise SystemExit(2)
    store.resolve("PUBLISH_REFUSED")
    store.resolve("PUBLISH_EMPTY") if days else None

    meta = {"schema": 1, "generated_at": index["generated_at"], "latest": index["latest"],
            "min_version_code": int(settings.get("min_version_code", MIN_VERSION_CODE)),
            "notice": ({"en": settings.get("notice_en"), "hi": settings.get("notice_hi") or settings.get("notice_en")}
                       if settings.get("notice_en") else None),
            "days": len(index["days"]), "items": total_items, "questions": total_q}
    write_json(out / FEED / "index.json", index, compact=True)
    write_json(out / FEED / "meta.json", meta, compact=True)
    for f in site_dir.glob("*"):
        if f.is_file():
            shutil.copy(f, out / f.name)
    (out / ".nojekyll").write_text("")
    store.set_status("publish", {"last_run": iso(now_utc()), "last_success": iso(now_utc()), "state": "ok",
                                 "latest": index["latest"], "days": len(index["days"]), "items": total_items,
                                 "questions": total_q, "run_url": run_url})
    store.flush()
    return meta
