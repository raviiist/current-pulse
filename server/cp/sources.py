"""Collect candidate news from official sources (RSS first, HTML list as fallback) and read the
full text of a release.

Every source in config/sources.yaml has: id, name, kind (pib | rss | wiki_current), url(s).
Collectors never raise for a single bad source: they return (items, error_text).
"""
from __future__ import annotations

import os
import re
import time
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from email.utils import parsedate_to_datetime
from urllib.parse import parse_qs, urljoin, urlparse

import requests
import yaml
from bs4 import BeautifulSoup

from .util import IST, devanagari_ratio, norm_space, sha

UA = ("Mozilla/5.0 (compatible; CurrentPulseBot/1.0; +https://github.com/raviiist/current-pulse) "
      "reads public press releases once a night")
TIMEOUT = 40


@dataclass
class Candidate:
    uid: str                 # stable id, e.g. "pib-2342836"
    source_id: str
    source_name: str
    title: str
    url: str
    published: str | None = None      # YYYY-MM-DD when known
    ministry: str | None = None
    lang: str = "en"
    summary: str = ""                  # RSS description, if any
    text: str = ""                     # full text (filled later for picked items)
    extra: dict = field(default_factory=dict)

    def brief(self) -> dict:
        return {"id": self.uid, "src": self.source_name, "ministry": self.ministry or "",
                "title": self.title[:220], "lang": self.lang}


def load_config(path) -> dict:
    with open(path, encoding="utf-8") as f:
        cfg = yaml.safe_load(f) or {}
    seen = set()
    for s in cfg.get("sources", []):
        for k in ("id", "name", "kind"):
            if not s.get(k):
                raise ValueError(f"source {s} is missing '{k}'")
        if s["id"] in seen:
            raise ValueError(f"duplicate source id {s['id']}")
        seen.add(s["id"])
        if s["kind"] not in ("pib", "rss", "wiki_current"):
            raise ValueError(f"source {s['id']}: unknown kind {s['kind']}")
    cfg.setdefault("noise_title_patterns", [])
    return cfg


class Fetcher:
    def __init__(self, sleep: float = 1.0):
        self.s = requests.Session()
        self.s.headers.update({"User-Agent": UA, "Accept-Language": "en-IN,en;q=0.8"})
        self.sleep = sleep
        self._last = 0.0

    def get(self, url: str, tries: int = 3) -> requests.Response:
        err = None
        for i in range(tries):
            wait = self.sleep - (time.time() - self._last)
            if wait > 0:
                time.sleep(wait)
            self._last = time.time()
            try:
                r = self.s.get(url, timeout=TIMEOUT)
                if r.status_code == 200:
                    return r
                err = f"HTTP {r.status_code}"
                if r.status_code in (403, 404, 410):
                    break
            except requests.RequestException as e:
                err = type(e).__name__
            time.sleep(3 * (i + 1))
        raise IOError(f"{url} -> {err}")


def _lang(text: str) -> str:
    return "hi" if devanagari_ratio(text) > 0.3 else "en"


def _rss_items(xml_bytes: bytes) -> list[dict]:
    # Some government feeds have stray bytes before the XML declaration.
    xml_bytes = xml_bytes.lstrip(b"\xef\xbb\xbf \r\n\t")
    root = ET.fromstring(xml_bytes)
    out = []
    for it in root.iter("item"):
        def g(tag):
            el = it.find(tag)
            return norm_space(el.text) if el is not None and el.text else ""
        # WordPress-style feeds carry the whole article in <content:encoded>: use it when present.
        enc = it.find("{http://purl.org/rss/1.0/modules/content/}encoded")
        full = BeautifulSoup(enc.text, "html.parser").get_text("\n") if enc is not None and enc.text else ""
        full = "\n".join(x for x in (norm_space(l) for l in full.split("\n")) if x)
        out.append({"title": g("title"), "link": g("link"), "pubDate": g("pubDate"),
                    "description": norm_space(BeautifulSoup(g("description"), "html.parser").get_text(" ")),
                    "content": full})
    # Atom fallback
    if not out:
        ns = {"a": "http://www.w3.org/2005/Atom"}
        for e in root.findall("a:entry", ns):
            link = e.find("a:link", ns)
            out.append({"title": norm_space(e.findtext("a:title", "", ns)),
                        "link": link.get("href") if link is not None else "",
                        "pubDate": e.findtext("a:updated", "", ns),
                        "description": norm_space(e.findtext("a:summary", "", ns))})
    return out


def _rss_date(s: str) -> str | None:
    if not s:
        return None
    try:
        return parsedate_to_datetime(s).astimezone(IST).date().isoformat()
    except (TypeError, ValueError):
        pass
    try:
        return datetime.fromisoformat(s.replace("Z", "+00:00")).astimezone(IST).date().isoformat()
    except ValueError:
        return None


def pib_prid(url: str) -> str | None:
    q = parse_qs(urlparse(url).query)
    for k in ("PRID", "prid", "NoteId"):
        if q.get(k):
            return q[k][0]
    m = re.search(r"PRID=(\d+)", url, re.I)
    return m.group(1) if m else None


def clean_link(url: str) -> str:
    """The plain article address users (and Play reviewers) can open: https, and UN News
    feed links (news.un.org/feed/view/en/story/...) turned into the normal story page."""
    url = (url or "").strip()
    if url.startswith("http://"):
        url = "https://" + url[7:]
    return re.sub(r"^https://news\.un\.org/feed/view/(\w+)/story/", r"https://news.un.org/\1/story/", url)


def collect(src: dict, fetcher: Fetcher, day: date) -> tuple[list[Candidate], str | None]:
    try:
        if src["kind"] == "pib":
            return _collect_pib(src, fetcher), None
        if src["kind"] == "rss":
            return _collect_rss(src, fetcher, day), None
        if src["kind"] == "wiki_current":
            return _collect_wiki(src, fetcher, day), None
    except Exception as e:  # noqa: BLE001 — one bad source must never stop the night
        return [], f"{type(e).__name__}: {str(e)[:300]}"
    return [], "unknown kind"


def _collect_pib(src: dict, f: Fetcher) -> list[Candidate]:
    out: dict[str, Candidate] = {}
    errors = []
    for url in src.get("urls") or [src.get("url")]:
        try:
            for it in _rss_items(f.get(url).content):
                prid = pib_prid(it["link"])
                if not prid or not it["title"]:
                    continue
                out[prid] = Candidate(uid=f"pib-{prid}", source_id=src["id"], source_name=src["name"],
                                      title=it["title"], url=_pib_url(prid), lang=_lang(it["title"]),
                                      summary=it["description"][:400])
        except Exception as e:  # noqa: BLE001
            errors.append(f"{url}: {type(e).__name__} {str(e)[:120]}")
    # HTML fallback: the "All releases" page (only if every feed failed or returned nothing)
    if not out and src.get("html_list"):
        try:
            soup = BeautifulSoup(f.get(src["html_list"]).text, "html.parser")
            for a in soup.select("a[href*='PRID']"):
                prid = pib_prid(a.get("href", ""))
                t = norm_space(a.get_text(" "))
                if prid and len(t) > 15:
                    out[prid] = Candidate(uid=f"pib-{prid}", source_id=src["id"], source_name=src["name"],
                                          title=t, url=_pib_url(prid), lang=_lang(t))
        except Exception as e:  # noqa: BLE001
            errors.append(f"html list: {type(e).__name__}")
    if not out and errors:
        raise IOError("; ".join(errors))
    return list(out.values())


def _pib_url(prid: str) -> str:
    return f"https://www.pib.gov.in/PressReleasePage.aspx?PRID={prid}"


def _collect_rss(src: dict, f: Fetcher, day: date) -> list[Candidate]:
    out = []
    oldest = day - timedelta(days=int(src.get("max_age_days", 2)))
    for it in _rss_items(f.get(src["url"]).content):
        if not it["title"] or not it["link"]:
            continue
        d = _rss_date(it["pubDate"])
        if d and d < oldest.isoformat():
            continue
        body = it.get("content") or ""
        out.append(Candidate(uid=f"{src['id']}-{sha(it['link'], 12)}", source_id=src["id"],
                             source_name=src["name"], title=it["title"], url=clean_link(it["link"]), published=d,
                             lang=_lang(it["title"]), summary=it["description"][:600],
                             # full article from the feed itself → no need to open the page
                             text=(it["title"] + "\n" + body)[:9000] if len(body) > 400 else ""))
    return out


def _collect_wiki(src: dict, f: Fetcher, day: date) -> list[Candidate]:
    """Wikipedia 'Portal:Current events/<date>' — international headlines (CC BY-SA, attributed).
    Each top-level bullet becomes a candidate; the bullet text itself is the source text."""
    out = []
    for d in (day, day - timedelta(days=1)):
        page = f"Portal:Current_events/{d.year}_{d.strftime('%B')}_{d.day}"
        api = ("https://en.wikipedia.org/w/api.php?action=parse&format=json&prop=text&formatversion=2"
               f"&page={page}")
        try:
            html = f.get(api).json().get("parse", {}).get("text", "")
        except Exception:  # noqa: BLE001 — today's page may not exist yet
            continue
        soup = BeautifulSoup(html, "html.parser")
        for li in soup.select("div.current-events-content li"):
            if li.find("ul"):
                continue           # category heading bullets; their children are the stories
            text = norm_space(li.get_text(" "))
            text = re.sub(r"\s*\(\s*[^()]{2,40}\s*\)\s*$", "", text)   # trailing "(Reuters)" refs
            if len(text) < 60:
                continue
            ext = [a.get("href") for a in li.select("a.external") if a.get("href")]
            arts = [a.get("href")[6:] for a in li.select("a[href^='/wiki/']")
                    if a.get("href") and ":" not in a.get("href")[6:]]
            out.append(Candidate(uid=f"wiki-{sha(text, 12)}", source_id=src["id"], source_name=src["name"],
                                 title=text[:200], url=f"https://en.wikipedia.org/wiki/{page}",
                                 published=d.isoformat(), lang="en", summary=text, text=text,
                                 extra={"refs": ext[:3], "articles": arts[:3]}))
    return out


# ---------------------------------------------------------------- full text
_END_MARKERS = ["(Release ID", "(रिलीज़ आईडी", "(Release Id", "*****", "Follow us on social media"]
_DATE_LINE = re.compile(r"(Posted On|प्रविष्टि तिथि)\s*:\s*(\d{1,2}\s+[A-Za-z]{3}\s+\d{4})", re.I)


def read_full_text(c: Candidate, f: Fetcher, max_chars: int = 9000) -> None:
    """Fill c.text (and c.published / c.ministry for PIB). Leaves c.text empty on failure."""
    if c.text:
        return
    if c.source_id.startswith("pib") or "pib.gov.in" in c.url:
        prid = c.uid.split("-", 1)[1]
        r = f.get(f"https://www.pib.gov.in/PressReleaseIframePage.aspx?PRID={prid}")
        soup = BeautifulSoup(r.text, "html.parser")
        img = pib_image(soup)
        if img:
            c.extra["image"] = {"url": img, "credit": "PIB"}
        for t in soup(["script", "style", "noscript"]):
            t.decompose()
        raw = soup.get_text("\n")
        lines = [norm_space(x) for x in raw.split("\n")]
        lines = [x for x in lines if x]
        full = "\n".join(lines)
        m = _DATE_LINE.search(full)
        if m:
            try:
                c.published = datetime.strptime(m.group(2).title(), "%d %b %Y").date().isoformat()
            except ValueError:
                pass
        # Ministry = the line just above the title (PIB layout), when we can find the title.
        key = norm_space(c.title)[:40]
        start = None
        for i, ln in enumerate(lines):
            if key and key in ln:
                start = i
                if i > 0 and len(lines[i - 1]) < 90:
                    c.ministry = lines[i - 1]
                break
        if start is None:
            # Title written differently on the page: start just above the "Posted On" line instead.
            start = 0
            for i, ln in enumerate(lines):
                if _DATE_LINE.search(ln):
                    start = max(0, i - 2)
                    if i >= 2 and len(lines[i - 2]) < 90:
                        c.ministry = lines[i - 2]
                    break
        body = "\n".join(lines[start:])
        for mk in _END_MARKERS:
            j = body.find(mk)
            if j > 200:
                body = body[:j]
                break
        c.text = body[:max_chars]
        return
    # Generic article page (RSS sources): main text = paragraphs.
    try:
        r = f.get(c.url)
        soup = BeautifulSoup(r.text, "html.parser")
        for t in soup(["script", "style", "noscript", "nav", "footer", "header", "aside"]):
            t.decompose()
        paras = [norm_space(p.get_text(" ")) for p in soup.find_all("p")]
        body = "\n".join(p for p in paras if len(p) > 40)
        c.text = (c.title + "\n" + body)[:max_chars] if len(body) > len(c.summary) else (c.title + "\n" + c.summary)
    except Exception:  # noqa: BLE001 — fall back to the RSS description
        c.text = c.title + "\n" + c.summary


def is_noise(title: str, patterns: list[str]) -> bool:
    t = title.lower()
    return any(re.search(p, t, re.I) for p in patterns)


# ---------------------------------------------------------------- images (links only, nothing stored)
IMAGE_HOSTS = ("static.pib.gov.in", "pib.gov.in", "www.pib.gov.in", "upload.wikimedia.org", "thumb.wikimedia.org")


def pib_image(soup) -> str | None:
    """First real photo of a PIB release (photos are public government content, credited 'PIB')."""
    for im in soup.find_all("img"):
        src = (im.get("src") or "").strip()
        low = src.lower()
        if not src or "writereaddata" not in low or any(x in low for x in ("logo", "icon", ".gif", "emblem", "banner")):
            continue
        try:
            w = int(str(im.get("width") or "0").replace("px", "") or 0)
        except ValueError:
            w = 0
        if 0 < w < 200:
            continue
        url = urljoin("https://static.pib.gov.in/", src)
        return url.replace("http://", "https://", 1)
    return None


_PERSON = re.compile(
    r"\b(born|politician|diplomat|minister|president|prime minister|governor|actor|actress|singer|cricketer|"
    r"footballer|player|athlete|boxer|wrestler|shooter|writer|author|poet|journalist|businessman|businesswoman|"
    r"entrepreneur|economist|scientist|engineer|judge|lawyer|officer|activist|director|composer|musician|"
    r"chief minister|civil servant|bureaucrat|monarch|king|queen|prince|princess|saint|guru|chess)\b", re.I)


def is_person(summary: dict) -> bool:
    """Wikipedia page about a person (photo would be a portrait)."""
    desc = summary.get("description") or ""
    extract = (summary.get("extract") or "")[:250]
    return bool(_PERSON.search(desc)) or "(born " in extract or "; born " in extract


_HUMAN_CACHE: dict = {}


def is_human_entity(qid: str | None, f: "Fetcher") -> bool:
    """Wikidata says the article is about a human (P31 = Q5)."""
    if not qid:
        return False
    if qid not in _HUMAN_CACHE:
        url = f"https://www.wikidata.org/w/api.php?action=wbgetclaims&entity={qid}&property=P31&format=json"
        try:
            claims = f.get(url, tries=2).json().get("claims", {}).get("P31", [])
            ids = {((c.get("mainsnak") or {}).get("datavalue") or {}).get("value", {}).get("id") for c in claims}
            _HUMAN_CACHE[qid] = "Q5" in ids
        except Exception:  # noqa: BLE001 — unknown: be safe and treat as a person
            _HUMAN_CACHE[qid] = True
    return _HUMAN_CACHE[qid]


def wiki_image(articles: list[str], f: "Fetcher") -> dict | None:
    """Lead photo of the first linked Wikipedia article that has one (Wikipedia's page summary uses the
    article's free 'page image' from Wikimedia Commons). Maps, flags and logos are skipped (not photos)."""
    for title in articles[:3]:
        api = f"https://en.wikipedia.org/api/rest_v1/page/summary/{title}"
        try:
            data = f.get(api, tries=2).json()
        except Exception as e:  # noqa: BLE001
            print(f"wiki image lookup failed for {title}: {type(e).__name__} {str(e)[:120]}", flush=True)
            continue
        if is_person(data) or is_human_entity(data.get("wikibase_item"), f):
            continue                           # never a portrait: it could be the wrong person for the news
        src = (data.get("thumbnail") or {}).get("source") or ""
        low = src.lower()
        if os.environ.get("CP_DEBUG"):
            print(f"   wiki summary {title}: type={data.get('type')} thumb={src[:140]!r}", flush=True)
        src = src.split("?", 1)[0]            # drop tracking parameters
        low = src.lower()
        if not (src.startswith("https://upload.wikimedia.org/") or src.startswith("https://thumb.wikimedia.org/")):
            continue
        if not re.search(r"\.(jpe?g|png|webp)$", low) or ".svg" in low:
            continue                           # photos only (no videos, no drawn maps/flags)
        if any(x in low for x in ("flag_of", "map_of", "_map", "locator", "logo", "coat_of_arms", "emblem", "seal_of")):
            continue
        src = re.sub(r"/(\d+)px-", "/500px-", src)   # 500 = one of Wikimedia's standard thumbnail widths
        return {"url": src, "credit": "Wikimedia Commons", "page": f"https://en.wikipedia.org/wiki/{title}"}
    return None


def image_ok(img) -> bool:
    if not isinstance(img, dict) or not isinstance(img.get("url"), str):
        return False
    u = urlparse(img["url"])
    return u.scheme == "https" and u.hostname in IMAGE_HOSTS and len(img["url"]) < 400


# Fallback photo topics per subject (Wikipedia article titles; the server takes each article's free lead photo).
CATEGORY_PHOTO_TOPICS = {
    "polity": ["New_Parliament_House,_New_Delhi", "Supreme_Court_of_India", "Rashtrapati_Bhavan"],
    "economy": ["Reserve_Bank_of_India", "Bombay_Stock_Exchange", "Indian_rupee"],
    "international": ["United_Nations_headquarters", "Hyderabad_House", "Diplomacy"],
    "science_tech": ["Satish_Dhawan_Space_Centre", "Polar_Satellite_Launch_Vehicle", "Giant_Metrewave_Radio_Telescope"],
    "environment": ["Western_Ghats", "Sundarbans", "Kaziranga_National_Park"],
    "defence": ["Indian_Army", "INS_Vikrant_(2013)", "HAL_Tejas"],
    "schemes": ["Rural_India", "Agriculture_in_India", "Women_in_India"],
    "social": ["All_India_Institute_of_Medical_Sciences,_New_Delhi", "Education_in_India", "Primary_health_care"],
    "reports": ["NITI_Aayog", "Statistics", "Economy_of_India"],
    "appointments": ["North_Block", "Secretariat_Building,_New_Delhi", "Rashtrapati_Bhavan"],
    "awards": ["Rashtrapati_Bhavan", "Trophy", "Medal"],
    "sports": ["Jawaharlal_Nehru_Stadium,_Delhi", "Narendra_Modi_Stadium", "Field_hockey"],
    "states": ["Indian_Railways", "Golden_Quadrilateral", "Villages_of_India"],
    "culture": ["Sanchi", "Hampi", "Konark_Sun_Temple"],
}


def wiki_search_titles(query: str, f: "Fetcher", n: int = 3) -> list[str]:
    from urllib.parse import quote
    api = ("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&formatversion=2"
           f"&srlimit={n}&srsearch={quote(query)}")
    try:
        hits = f.get(api, tries=2).json().get("query", {}).get("search", [])
    except Exception:  # noqa: BLE001
        return []
    return [quote(h["title"].replace(" ", "_")) for h in hits if h.get("title")]


def find_photo(item: dict, f: "Fetcher", cache: dict) -> dict | None:
    """A free illustrative photo for a news item: AI's photo subject → title words → subject fallback.
    Returns {url, credit, page} (a link only; the phone loads it)."""
    queries = [q for q in (item.get("image_query"), " ".join(item.get("tags") or [])[:80]) if q]
    for q in queries:
        key = "q:" + q.lower()
        if key not in cache:
            titles = wiki_search_titles(q, f)
            cache[key] = wiki_image(titles, f) if titles else None
        if cache[key]:
            return cache[key]
    cat = item.get("category", "")
    key = "c:" + cat
    if key not in cache or not cache[key]:
        cache[key] = wiki_image(CATEGORY_PHOTO_TOPICS.get(cat, []), f)
    return cache[key]
