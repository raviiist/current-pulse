#!/usr/bin/env python3
"""Nightly digest. Run by .github/workflows/nightly.yml at about 23:11 IST.

Local test without AI:   python server/run_nightly.py --no-ai
"""
import argparse
import os
import sys
from datetime import date, datetime, timezone
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE))
from cp.ai import Gemini  # noqa: E402
from cp.pipeline import Nightly, safe_run  # noqa: E402
from cp.sources import load_config  # noqa: E402
from cp.store import open_store  # noqa: E402
from cp.util import pack_date  # noqa: E402

DATA = HERE.parent / "data"


def run_url():
    if os.environ.get("GITHUB_RUN_ID"):
        return (f"{os.environ.get('GITHUB_SERVER_URL', 'https://github.com')}/{os.environ['GITHUB_REPOSITORY']}"
                f"/actions/runs/{os.environ['GITHUB_RUN_ID']}")
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--no-ai", action="store_true")
    ap.add_argument("--day", help="YYYY-MM-DD (default: today IST; before 04:00 = yesterday)")
    ap.add_argument("--rewrite", action="store_true", help="write the day again with the current format")
    a = ap.parse_args()
    cfg = load_config(HERE / "config" / "sources.yaml")
    store = open_store(DATA / "state" / "admin.json")
    day = date.fromisoformat(a.day) if a.day else pack_date()
    rewrite = a.rewrite
    req = {}
    # A push that changes server/rerun.txt asks for a re-write: lines "day=YYYY-MM-DD" (optional) and "rewrite=yes".
    if os.environ.get("RUN_EVENT") == "push":
        lines = [l.split("#", 1)[0].strip() for l in (HERE / "rerun.txt").read_text().splitlines()]
        req = dict(l.split("=", 1) for l in lines if "=" in l and " " not in l)   # comment lines ignored
        if req.get("day"):
            day = date.fromisoformat(req["day"])
        rewrite = rewrite or req.get("rewrite", "").lower() in ("yes", "true", "1")
    # GitHub's own timer is only a late backup for the Oracle cron: skip if tonight's run already happened.
    if os.environ.get("RUN_EVENT") == "schedule":
        last = store.get_status("nightly").get("last_success")
        try:
            hours = (datetime.now(timezone.utc) - datetime.fromisoformat(last)).total_seconds() / 3600
        except (TypeError, ValueError):
            hours = 999
        if hours < 12:
            print(f"Already ran {hours:.1f} h ago - skipping this late scheduled run.")
            return
    gem = None if a.no_ai else Gemini(max_calls=int(os.environ.get("AI_MAX_CALLS") or "60"))
    if os.environ.get("RUN_EVENT") == "push" and req.get("photos", "").lower() in ("yes", "true", "1") \
            and not rewrite:
        # Photos only (no AI): add photo links to recent days that lack them.
        n = Nightly(store, cfg, None, DATA, run_url=run_url()).backfill_photos(
            day, days=14, redo=req.get("redo", "").lower() in ("yes", "true", "1"))
        print(f"photos added: {n}")
        return
    st = safe_run(Nightly(store, cfg, gem, DATA, run_url=run_url()), day=day, rewrite=rewrite)
    print({k: v for k, v in st.__dict__.items()})
    if gem:
        print("AI calls by model:", gem.calls_by_model)


if __name__ == "__main__":
    main()
