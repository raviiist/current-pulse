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


def probe_pib():
    """Which address / identification does PIB answer from this runner? (diagnostics)"""
    import requests
    uas = {
        "bot": "Mozilla/5.0 (compatible; CurrentPulseBot/1.0; +https://github.com/raviiist/current-pulse)",
        "browser+bot": ("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile "
                        "Safari/537.36 CurrentPulseBot/1.0 (+https://github.com/raviiist/current-pulse)"),
    }
    for host in ("https://www.pib.gov.in", "https://pib.gov.in"):
        for name, ua in uas.items():
            url = f"{host}/RssMain.aspx?ModId=6&Lang=1&Regid=3"
            try:
                r = requests.get(url, headers={"User-Agent": ua, "Accept-Language": "en-IN,en;q=0.8"}, timeout=30)
                print(f"   probe {host} [{name}] -> {r.status_code} {len(r.content)} bytes {r.text[:80]!r}")
            except Exception as e:  # noqa: BLE001
                print(f"   probe {host} [{name}] -> {type(e).__name__}")


def probe_candidates():
    """Plain, honest HTTP check of feeds being considered (status, size, looks-like-RSS, newest title)."""
    import re
    import requests
    from cp.sources import UA
    path = HERE / "config" / "candidates.txt"
    if not path.exists():
        return
    print("Candidate feeds:")
    for url in [l.strip() for l in path.read_text().splitlines() if l.strip() and not l.startswith("#")]:
        try:
            r = requests.get(url, headers={"User-Agent": UA}, timeout=30)
            rss = "<rss" in r.text[:2000] or "<feed" in r.text[:2000]
            t = re.search(r"<item>.*?<title>(?:<!\[CDATA\[)?(.*?)(?:\]\]>)?</title>", r.text, re.S)
            print(f"   {r.status_code} rss={rss} {len(r.content)}B {url}  | {(t.group(1).strip()[:80] if t else '')}")
        except Exception as e:  # noqa: BLE001
            print(f"   ERR {type(e).__name__} {url}")


def main():
    probe_candidates()
    print("PIB probe:")
    probe_pib()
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
        if src["kind"] == "wiki_current":
            from cp.sources import wiki_image
            for c in items[:4]:
                arts = c.extra.get("articles")
                try:
                    img = wiki_image(arts or [], f)
                except Exception as e:  # noqa: BLE001
                    img = f"ERROR {type(e).__name__}: {e}"
                print(f"   photo for {arts}: {img}")
        if not ok:
            bad += 1
    print(f"\nSources with problems: {bad}")


if __name__ == "__main__":
    main()
