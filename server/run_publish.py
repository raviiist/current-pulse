#!/usr/bin/env python3
"""Builds the public feed into --out (deployed to GitHub Pages by .github/workflows/publish.yml)."""
import argparse
import os
import sys
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE))
from cp.publish import publish  # noqa: E402
from cp.store import open_store  # noqa: E402
from run_nightly import run_url  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="_site")
    ap.add_argument("--feed-base", default="https://raviiist.github.io/current-pulse")
    ap.add_argument("--force", action="store_true")
    a = ap.parse_args()
    store = open_store(HERE.parent / "data" / "state" / "admin.json")
    meta = publish(store, HERE.parent / "data", Path(a.out), HERE / "site", a.feed_base, force=a.force,
                   run_url=run_url())
    print(meta)


if __name__ == "__main__":
    main()
