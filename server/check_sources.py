#!/usr/bin/env python3
"""Live check of every source in config/sources.yaml (no AI, nothing saved).
Run by .github/workflows/sources-check.yml whenever sources.yaml or the reader code changes.
Prints, per source: items found, how many are routine noise, sample titles, and whether the
full text of two releases can be read (with the date and ministry found)."""
import sys
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE))
from cp.sources import Fetcher, collect, is_noise, load_config, read_full_text  # noqa: E402
from cp.util import pack_date  # noqa: E402


def main():
    cfg = load_config(HERE / "config" / "sources.yaml")
    f = Fetcher(sleep=0.5)
    day = pack_date()
    bad = 0
    for src in cfg["sources"]:
        items, err = collect(src, f, day)
        noise = [c for c in items if is_noise(c.title, cfg["noise_title_patterns"])]
        print(f"\n=== {src['id']} ({src['name']}): {len(items)} items, {len(noise)} noise"
              + (f"  ERROR: {err}" if err else ""))
        if err or not items:
            bad += 1
            continue
        langs = {}
        for c in items:
            langs[c.lang] = langs.get(c.lang, 0) + 1
        print(f"   languages: {langs}")
        for c in items[:4]:
            print(f"   - [{c.lang}] {c.title[:110]}")
        ok = 0
        for c in [c for c in items if c not in noise][:2]:
            try:
                read_full_text(c, f)
                print(f"   text {c.uid}: {len(c.text)} chars, published={c.published}, ministry={c.ministry!r}")
                print("     | " + c.text[:260].replace("\n", " / "))
                ok += len(c.text) > 200 or src["kind"] == "wiki_current"
            except Exception as e:  # noqa: BLE001
                print(f"   text {c.uid}: FAILED {type(e).__name__}: {e}")
        if not ok:
            bad += 1
    print(f"\nSources with problems: {bad}")


if __name__ == "__main__":
    main()
