"""Self-tests run before every nightly job (no network, no real AI)."""
import json
import sys
from datetime import date
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE.parent))

from cp.pipeline import Nightly  # noqa: E402
from cp.publish import build_days, publish  # noqa: E402
from cp.sources import is_noise, load_config, pib_prid  # noqa: E402
from cp.store import LocalStore  # noqa: E402
from cp.util import evidence_found, numbers_in, pack_date  # noqa: E402
from cp.verify import check_item, check_question  # noqa: E402

DAY = date(2026, 11, 27)

PIB_TEXT = """Prime Minister's Office
PM meets Foreign Ministers of IORA member states in New Delhi
Posted On: 27 NOV 2026 8:03PM by PIB Delhi
The Prime Minister met the Foreign Ministers and heads of delegations of the 23 member states of the
Indian Ocean Rim Association (IORA) in New Delhi today. India is the Chair of IORA for 2025-27.
The Prime Minister said that the Indian Ocean connects 2.7 billion people.
(Release ID: 2342836)"""

RSS = f"""<?xml version="1.0"?><rss><channel><title>PIB</title>
<item><title>PM meets Foreign Ministers of IORA member states in New Delhi</title>
<link>https://pib.gov.in/PressReleaseIframePage.aspx?PRID=2342836</link></item>
<item><title>Money Market Operations as on November 26, 2026</title>
<link>https://pib.gov.in/PressReleaseIframePage.aspx?PRID=2342999</link></item>
</channel></rss>"""


class Resp:
    def __init__(self, text, status=200):
        self.text, self.status_code = text, status
        self.content = text.encode()

    def json(self):
        return json.loads(self.text)


class FakeFetcher:
    def get(self, url, tries=3):
        if "RssMain" in url and "Lang=1" in url:
            return Resp(RSS)
        if "PressReleaseIframePage" in url and "2342836" in url:
            return Resp('<html><body><img src="/images/pib-logo.png"><img src="https://static.pib.gov.in/WriteReadData/'
                        'userfiles/image/image001ABCD.jpg" width="600">' + PIB_TEXT.replace("\n", "<br>\n") + "</body></html>")
        raise IOError(f"{url} -> HTTP 404")


GOOD_WRITE = {
    "id": "pib-2342836", "keep": True, "category": "international", "tags": ["IORA", "Indian Ocean"],
    "en": {"title": "PM meets IORA Foreign Ministers in New Delhi",
           "bullets": ["PM met Foreign Ministers of the 23 IORA member states in New Delhi.",
                       "India is the Chair of IORA for 2025-27.",
                       "The Indian Ocean connects 2.7 billion people, the PM said."],
           "angle": "GS-II: regional groupings.",
           "facts": [{"k": "IORA members", "v": "23",
                      "evidence": "heads of delegations of the 23 member states of the Indian Ocean Rim Association"},
                     {"k": "Made up", "v": "x", "evidence": "This sentence is not in the source at all"}],
           "context": ["IORA was set up in 1997.", "India took over as IORA Chair for 2025-27.", "Made-up step."]},
    "hi": {"title": "प्रधानमंत्री ने आईओआरए विदेश मंत्रियों से मुलाकात की",
           "bullets": ["प्रधानमंत्री ने 23 सदस्य देशों के विदेश मंत्रियों से मुलाकात की।",
                       "भारत 2025-27 के लिए आईओआरए का अध्यक्ष है।"],
           "angle": "जीएस-II", "facts": [{"k": "सदस्य", "v": "23"}, {"k": "x", "v": "y"}],
           "context": ["आईओआरए 1997 में बना।", "भारत 2025-27 के लिए अध्यक्ष बना।", "गलत।"]},
    "questions": [
        {"en": {"q": "In November 2026, India hosted Foreign Ministers of how many IORA member states?",
                "options": ["21", "23", "25", "27"], "explain": "IORA has 23 member states."},
         "hi": {"q": "नवंबर 2026 में भारत ने आईओआरए के कितने सदस्य देशों के विदेश मंत्रियों की मेजबानी की?",
                "options": ["21", "23", "25", "27"], "explain": "23"},
         "answer": 1, "difficulty": "easy",
         "evidence": "the 23 member states of the Indian Ocean Rim Association (IORA)"},
        {"en": {"q": "Which country is the Chair of IORA for 2025-27?",
                "options": ["India", "Australia", "None of the above", "South Africa"], "explain": "-"},
         "answer": 0, "evidence": "India is the Chair of IORA for 2025-27."},
    ],
    "confidence": 0.9,
}


class FakeGemini:
    calls = 0
    available = True
    calls_by_model = {}

    def __init__(self, verify_answer=1):
        self.verify_answer = verify_answer

    def triage(self, briefs, recent, n):
        assert all("Money Market" not in b["title"] for b in briefs), "noise must be filtered before AI"
        return [{"id": b["id"], "category": "international", "exams": ["upsc"], "importance": 0.8} for b in briefs]

    def write(self, docs, q_per_item="1 or 2"):
        assert "23 member states" in docs[0]["text"]
        return [json.loads(json.dumps(GOOD_WRITE))]

    def verify(self, docs, items, questions):
        return {"answers": [{"qid": q["id"], "answer": self.verify_answer} for q in questions],
                "items": [{"id": it["id"], "summary_ok": True, "context_bad": [2]} for it in items]}


def cfg():
    c = load_config(HERE.parent / "config" / "sources.yaml")
    # PIB is switched off in the live config (it blocks our server) but the code still supports it.
    c["sources"] = [{"id": "pib", "name": "Press Information Bureau (PIB)", "kind": "pib",
                     "urls": ["https://www.pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3"],
                     "html_list": "https://www.pib.gov.in/allRel.aspx"}]
    return c


def test_config_loads():
    c = load_config(HERE.parent / "config" / "sources.yaml")
    assert {s["id"] for s in c["sources"]} >= {"air", "rbi", "un"}
    assert is_noise("Result of the 3-day Variable Rate Repo (VRR) auction", c["noise_title_patterns"])
    assert not is_noise("Cabinet approves National Critical Mineral Mission", c["noise_title_patterns"])


def test_helpers():
    assert pib_prid("https://pib.gov.in/PressReleaseIframePage.aspx?PRID=2342918") == "2342918"
    assert evidence_found("India is the Chair of IORA for 2025–27", PIB_TEXT)   # en-dash vs hyphen
    assert not evidence_found("India is the Chair of SAARC for 2025-27", PIB_TEXT)
    assert numbers_in("₹1,200 crore and 2.7 billion, 5 items") == {"1200", "2.7"}
    # The pack day is India's date (minus 4 h); GitHub machines run on UTC, so compare in IST.
    from cp.util import now_ist
    assert pack_date() <= now_ist().date()


def test_check_item_and_questions():
    cand = {"id": "pib-2342836", "source": "PIB", "url": "u", "text": PIB_TEXT, "importance": 0.8}
    item, qs, probs = check_item(json.loads(json.dumps(GOOD_WRITE)), cand)
    assert item and item["en"]["facts"] == [{"k": "IORA members", "v": "23"}]
    assert len(item["hi"]["facts"]) == 1
    assert [q["answer"] for q in qs] == [1]          # 2nd question uses "None of the above"
    assert any("fact(s) removed" in p for p in probs)
    bad = dict(GOOD_WRITE["questions"][0], answer=0)  # "21" is not in the source
    q, why = check_question(bad, "x", 0, PIB_TEXT)
    assert q is None and "numbers" in why
    w = json.loads(json.dumps(GOOD_WRITE))
    w["en"]["bullets"][0] = "PM met ministers of 31 states."
    _, _, probs = check_item(w, cand)
    assert any(p.startswith("REVIEW: numbers") for p in probs)


def test_nightly_and_publish(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")
    st = Nightly(store, cfg(), FakeGemini(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st.noise == 1 and st.published_items == 1 and st.published_questions == 1, st
    pack = json.loads((data / "days" / "2026-11-27.json").read_text())
    assert pack["items"][0]["en"]["context"] == ["IORA was set up in 1997.", "India took over as IORA Chair for 2025-27."]
    assert len(pack["items"][0]["hi"]["context"]) == 2
    assert pack["items"][0]["source"]["published"] == "2026-11-27"
    assert pack["items"][0]["image"] == {"url": "https://static.pib.gov.in/WriteReadData/userfiles/image/image001ABCD.jpg",
                                         "credit": "PIB"}
    assert pack["items"][0]["source"]["name"].endswith("Prime Minister's Office")
    # A second run the same night adds nothing (already seen).
    st2 = Nightly(store, cfg(), FakeGemini(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st2.new == 0
    # Admin hides the question -> publish drops it, item stays.
    store.overrides["pib-2342836-q1"] = {"hidden": True}
    out = tmp_path / "site"
    site = tmp_path / "pages"
    site.mkdir()
    (site / "index.html").write_text("hi")
    import cp.publish as pub
    pub.previous_index = lambda base: None
    meta = publish(store, data, out, site, "https://example.invalid")
    assert meta["latest"] == "2026-11-27" and meta["items"] == 1 and meta["questions"] == 0
    day = json.loads((out / "feed/v1/days/2026-11-27.json").read_text())
    assert "evidence" not in json.dumps(day) and day["items"][0]["rank"] == 1
    assert (out / "index.html").exists()


def test_blind_check_drops_wrong_question(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")
    st = Nightly(store, cfg(), FakeGemini(verify_answer=2), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st.published_items == 1 and st.published_questions == 0


def test_source_failure_flagged(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")

    class Dead:
        def get(self, url, tries=3):
            raise IOError("down")
    for _ in range(2):
        Nightly(store, cfg(), FakeGemini(), data, fetcher=Dead()).run(day=DAY)
    codes = {e["code"] for e in store.errors.values()}
    assert {"SOURCE_FAILED", "ALL_SOURCES_FAILED"} <= codes


def test_review_and_approve(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")

    class LowConf(FakeGemini):
        def write(self, docs, q_per_item="1 or 2"):
            w = json.loads(json.dumps(GOOD_WRITE))
            w["confidence"] = 0.3
            return [w]
    st = Nightly(store, cfg(), LowConf(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st.held_for_review == 1 and st.published_items == 0
    store.review["pib-2342836"]["status"] = "approved"
    days = build_days(data, {}, store.review_docs("approved"), set())
    assert days["2026-11-27"]["items"][0]["id"] == "pib-2342836"


def test_hindi_option_order_checked():
    q = json.loads(json.dumps(GOOD_WRITE["questions"][0]))
    q["hi"]["options"] = ["23", "21", "25", "27"]          # swapped -> Hindi dropped, English kept
    out, why = check_question(q, "x", 0, PIB_TEXT)
    assert out and "hi" not in out
    q["hi"]["options"] = ["21", "23", "25", "27"]
    out, _ = check_question(q, "x", 0, PIB_TEXT)
    assert out["hi"]["options"][1] == "23"


def test_hindi_numbers_checked():
    cand = {"id": "pib-2342836", "source": "PIB", "url": "u", "text": PIB_TEXT}
    w = json.loads(json.dumps(GOOD_WRITE))
    w["hi"]["bullets"][0] = "प्रधानमंत्री ने 32 सदस्य देशों के विदेश मंत्रियों से मुलाकात की।"
    item, _, probs = check_item(w, cand)
    assert "hi" not in item and any("Hindi version has numbers" in p for p in probs)


def test_pib_text_when_title_differs():
    from cp.sources import Candidate, read_full_text
    c = Candidate(uid="pib-2342836", source_id="pib", source_name="PIB", title="PM meets IORA ministers (different wording)",
                  url="https://www.pib.gov.in/PressReleasePage.aspx?PRID=2342836")
    read_full_text(c, FakeFetcher())
    assert c.published == "2026-11-27" and c.ministry == "Prime Minister's Office"
    assert c.text.startswith("Prime Minister's Office") and "Release ID" not in c.text


def test_broken_batch_retried_one_by_one(tmp_path):
    from cp.ai import AIError
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")

    class Flaky(FakeGemini):
        def write(self, docs, q_per_item="1 or 2"):
            if len(docs) > 1:
                raise AIError("AI returned broken JSON")
            return super().write(docs)
    st = Nightly(store, cfg(), Flaky(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st.published_items == 1


def test_rewrite_day(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")
    Nightly(store, cfg(), FakeGemini(), data, fetcher=FakeFetcher()).run(day=DAY)
    st = Nightly(store, cfg(), FakeGemini(), data, fetcher=FakeFetcher()).run(day=DAY, rewrite=True)
    assert st.published_items == 1          # written again, not skipped as "seen"
    pack = json.loads((data / "days" / "2026-11-27.json").read_text())
    assert len(pack["items"]) == 1

    class Dead:
        def get(self, url, tries=3):
            raise IOError("down")
    Nightly(store, cfg(), FakeGemini(), data, fetcher=Dead()).run(day=DAY, rewrite=True)
    assert len(json.loads((data / "days" / "2026-11-27.json").read_text())["items"]) == 1   # old kept


def test_wiki_image_choice():
    from cp.sources import image_ok, wiki_image

    class W:
        def get(self, url, tries=3):
            t = url.rsplit("/", 1)[1]
            thumbs = {"Israel": "https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d4/Flag_of_Israel.svg/330px-Flag_of_Israel.svg.png?utm_source=x",
                      "MSF": "https://thumb.wikimedia.org/wikipedia/commons/thumb/5/59/MSF.webm/3",
                      "Drone_warfare": "https://thumb.wikimedia.org/wikipedia/commons/thumb/b/ba/SBU_Alpha.jpg/330px-SBU_Alpha.jpg?utm_source=x"}
            return Resp(json.dumps({"type": "standard", "thumbnail": {"source": thumbs.get(t, "")}}))
    img = wiki_image(["MSF", "Israel", "Drone_warfare"], W())
    assert img["url"] == "https://thumb.wikimedia.org/wikipedia/commons/thumb/b/ba/SBU_Alpha.jpg/500px-SBU_Alpha.jpg"
    assert image_ok(img)


def test_empty_triage_retried_and_shapes_accepted(tmp_path):
    from cp.ai import Gemini
    assert Gemini.picks_from({"stories": ["pib-1", {"id": 2}]}) == [{"id": "pib-1"}, {"id": "2"}]
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")

    class Picky(FakeGemini):
        n = 0
        def triage(self, briefs, recent, n):
            Picky.n += 1
            return [] if Picky.n == 1 else [{"id": "2342836"}]     # first: nothing; then a bare PRID
    st = Nightly(store, cfg(), Picky(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert st.published_items == 1 and Picky.n == 2


def test_no_content_is_not_healthy(tmp_path):
    data = tmp_path / "data"
    store = LocalStore(data / "state" / "admin.json")

    class Nothing(FakeGemini):
        def triage(self, briefs, recent, n):
            return []
    Nightly(store, cfg(), Nothing(), data, fetcher=FakeFetcher()).run(day=DAY)
    assert store.status["nightly"]["state"] == "no_content" and "last_success" not in store.status["nightly"]


def test_rss_full_content_used():
    from cp.sources import _collect_rss
    body = "<p>" + "The Union Cabinet approved the mission today. " * 15 + "</p>"
    xml = ('<?xml version="1.0"?><rss xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><item>'
           '<title>Cabinet approves mission</title><link>https://newsonair.gov.in/x</link>'
           f'<description>short</description><content:encoded><![CDATA[{body}]]></content:encoded></item></channel></rss>')

    class F:
        def get(self, url, tries=3):
            return Resp(xml)
    c = _collect_rss({"id": "air", "name": "AIR", "url": "u"}, F(), DAY)[0]
    assert c.text.startswith("Cabinet approves mission\nThe Union Cabinet") and len(c.text) > 400


def test_every_item_gets_a_photo(tmp_path):
    from cp.sources import find_photo

    class W:
        def get(self, url, tries=3):
            if "list=search" in url:
                hits = [{"title": "Sanchi Stupa"}] if "Sanchi" in url else []
                return Resp(json.dumps({"query": {"search": hits}}))
            if "summary/Sanchi_Stupa" in url:
                return Resp(json.dumps({"thumbnail": {"source": "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Sanchi.jpg/330px-Sanchi.jpg"}}))
            if "summary/Reserve_Bank_of_India" in url:
                return Resp(json.dumps({"thumbnail": {"source": "https://upload.wikimedia.org/wikipedia/commons/thumb/c/cd/RBI.jpg/330px-RBI.jpg"}}))
            return Resp(json.dumps({}))
    a = find_photo({"image_query": "Sanchi Stupa", "category": "culture"}, W(), {})
    assert a["url"].endswith("/500px-Sanchi.jpg")
    b = find_photo({"image_query": "nothing matches", "tags": [], "category": "economy"}, W(), {})
    assert "RBI.jpg" in b["url"]          # subject fallback


def test_no_portraits():
    from cp.sources import is_person, wiki_image
    assert is_person({"description": "Indian diplomat", "extract": "X is an Indian diplomat."})
    assert is_person({"description": "", "extract": "Ravi X (born 4 May 1950) is ..."})
    assert not is_person({"description": "Regional organisation", "extract": "The Indian Ocean Rim Association is ..."})

    class W:
        def get(self, url, tries=3):
            if "Some_Person" in url:
                return Resp(json.dumps({"description": "Indian politician", "thumbnail": {"source": "https://upload.wikimedia.org/a/b/P.jpg/330px-P.jpg"}}))
            return Resp(json.dumps({"description": "Port city", "thumbnail": {"source": "https://upload.wikimedia.org/a/b/Port.jpg/330px-Port.jpg"}}))
    assert "Port.jpg" in wiki_image(["Some_Person", "Mundra_Port"], W())["url"]


def test_wikidata_human_skipped():
    from cp.sources import wiki_image

    class W:
        def get(self, url, tries=3):
            if "wikidata" in url:
                human = "Q1" in url
                return Resp(json.dumps({"claims": {"P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5" if human else "Q515"}}}}]}}))
            if "Criminal" in url:
                return Resp(json.dumps({"description": "Mexican criminal", "wikibase_item": "Q1",
                                        "thumbnail": {"source": "https://upload.wikimedia.org/a/b/C.jpg/330px-C.jpg"}}))
            return Resp(json.dumps({"description": "City", "wikibase_item": "Q2",
                                    "thumbnail": {"source": "https://upload.wikimedia.org/a/b/City.jpg/330px-City.jpg"}}))
    assert "City.jpg" in wiki_image(["Some_Criminal", "Mexico_City"], W())["url"]


def test_links_users_can_open():
    from cp.sources import clean_link
    assert clean_link("https://news.un.org/feed/view/en/story/2026/12/1169005") == "https://news.un.org/en/story/2026/12/1169005"
    assert clean_link("http://newsonair.gov.in/x/") == "https://newsonair.gov.in/x/"


def test_good_night_clears_old_alerts(tmp_path):
    store = LocalStore(tmp_path / "a.json")
    store.flag("SOURCE_FAILED", "x", ref="pib")
    store.flag("WORKFLOW_FAILED", "x", origin="workflow", ref="nightly")
    for sid in load_config(HERE.parent / "config" / "sources.yaml")["retired_sources"]:
        store.resolve("SOURCE_FAILED", ref=sid)
    store.resolve("WORKFLOW_FAILED", origin="workflow", ref="nightly")
    assert all(e["resolved"] for e in store.errors.values())
