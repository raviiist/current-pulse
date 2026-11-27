#!/usr/bin/env python3
"""Test data for the emulator UI test (NOT shipped in the app). Facts are taken from real official
releases of 27 Nov 2026 seen while building; questions are simple and checkable."""
import json
from pathlib import Path

def item(i, cat, src, url, en_t, en_b, angle, facts, hi_t=None, hi_b=None, bg=None, exams=None, lic=None):
    it = {"id": i, "category": cat, "exams": exams or ["upsc", "ssc", "banking", "state_psc"], "importance": 0.9,
          "tags": [], "source": {"name": src, "url": url, "published": "2026-11-27"},
          "en": {"title": en_t, "bullets": en_b, "angle": angle, "facts": [{"k": k, "v": v} for k, v in facts],
                 "background": bg}}
    if lic:
        it["source"]["license"] = lic
    if hi_t:
        it["hi"] = {"title": hi_t, "bullets": hi_b, "angle": "परीक्षा: " + angle, "facts": [{"k": k, "v": v} for k, v in facts],
                    "background": None}
    return it

def q(i, item_id, text, opts, ans, explain, hi=None):
    d = {"id": i, "item": item_id, "answer": ans, "difficulty": "easy", "en": {"q": text, "options": opts, "explain": explain}}
    if hi:
        d["hi"] = {"q": hi, "options": opts, "explain": explain}
    return d

d1_items = [
    item("pib-2342836", "international", "Press Information Bureau (PIB) · Prime Minister's Office",
         "https://www.pib.gov.in/PressReleasePage.aspx?PRID=2342836",
         "PM meets Foreign Ministers of IORA member states in New Delhi",
         ["The Prime Minister met Foreign Ministers and heads of delegations of IORA member states in New Delhi.",
          "IORA is the Indian Ocean Rim Association, a regional grouping of countries on the Indian Ocean."],
         "GS-II: regional groupings and India's maritime diplomacy.", [("Grouping", "Indian Ocean Rim Association (IORA)"), ("Venue", "New Delhi")],
         "प्रधानमंत्री ने नई दिल्ली में आईओआरए सदस्य देशों के विदेश मंत्रियों से मुलाकात की",
         ["प्रधानमंत्री ने नई दिल्ली में आईओआरए सदस्य देशों के विदेश मंत्रियों और प्रतिनिधिमंडल प्रमुखों से मुलाकात की।",
          "आईओआरए हिंद महासागर रिम एसोसिएशन है।"]),
    item("rbi-60ddd54971a1", "economy", "Reserve Bank of India", "https://www.rbi.org.in/",
         "RBI issues amendment directions on 'suspected money mule accounts'",
         ["RBI issued amendment directions on 'Suspected Money Mule Accounts' to prevent cyber-enabled financial frauds.",
          "The draft KYC Amendment Directions, 2026 had been issued on September 11, 2026 for feedback."],
         "Banking awareness: KYC rules and cyber fraud.", [("Issued by", "Reserve Bank of India"), ("Draft issued", "11 Sep 2026")],
         "आरबीआई ने 'संदिग्ध मनी म्यूल खातों' पर संशोधन निर्देश जारी किए",
         ["आरबीआई ने साइबर वित्तीय धोखाधड़ी रोकने के लिए 'संदिग्ध मनी म्यूल खातों' पर संशोधन निर्देश जारी किए।",
          "केवाईसी संशोधन निर्देश, 2026 का मसौदा 11 सितंबर 2026 को जारी हुआ था।"], exams=["banking", "ssc", "upsc"]),
    item("rbi-5e9db5424282", "economy", "Reserve Bank of India", "https://www.rbi.org.in/",
         "31st meeting of RBI's Standing Advisory Committee on MSME credit held in Kolkata",
         ["The 31st meeting of the Standing Advisory Committee (SAC) reviewed the flow of credit to the MSME sector.",
          "The meeting was held in Kolkata on November 27, 2026."],
         "Economy: MSME credit and RBI committees.", [("Meeting", "31st SAC meeting"), ("Place", "Kolkata")],
         bg="MSME stands for Micro, Small and Medium Enterprises.", exams=["banking"]),
    item("pib-2342839", "social", "Press Information Bureau (PIB) · Ministry of Health and Family Welfare",
         "https://www.pib.gov.in/PressReleasePage.aspx?PRID=2342839",
         "Union Health Secretary inaugurates advanced spectral CT facility at NIMHANS, Bengaluru",
         ["An advanced spectral CT facility was inaugurated at NIMHANS, Bengaluru.",
          "Mental health and brain health initiatives were also reviewed."],
         "GS-II: health infrastructure.", [("Institute", "NIMHANS, Bengaluru")], exams=["upsc", "state_psc"]),
    item("un-2117cc9140c3", "international", "UN News", "https://news.un.org/",
         "UNHCR warns deep funding cuts are weakening protection work",
         ["UNHCR warned that serious funding cuts are weakening protection for refugee and stateless women and girls.",
          "The warning came during the 16 Days of Activism against gender-based violence."],
         "GS-II: international organisations (UNHCR).", [("Agency", "UNHCR"), ("Campaign", "16 Days of Activism")]),
    item("wiki-4308a821efca", "international", "Wikipedia – Current events (CC BY-SA)", "https://en.wikipedia.org/wiki/Portal:Current_events",
         "Indonesia ends search for 14 missing miners in Bogor Regency, West Java",
         ["Indonesia's National Search and Rescue Agency ended the search for 14 missing miners.",
          "Flooding at an unauthorised gold mine in Bogor Regency, West Java killed 13 people."],
         "Disaster management: mining safety.", [("Place", "Bogor Regency, West Java")], lic="CC BY-SA 4.0"),
]
d1_q = [
    q("pib-2342836-q1", "pib-2342836", "In November 2026, the Prime Minister met Foreign Ministers of which grouping's member states in New Delhi?",
      ["IORA", "SAARC", "BIMSTEC", "ASEAN"], 0, "They were Foreign Ministers of IORA (Indian Ocean Rim Association) member states.",
      "नवंबर 2026 में प्रधानमंत्री ने नई दिल्ली में किस समूह के सदस्य देशों के विदेश मंत्रियों से मुलाकात की?"),
    q("rbi-60ddd54971a1-q1", "rbi-60ddd54971a1", "RBI's November 2026 amendment directions on 'money mule accounts' aim to prevent what?",
      ["Cyber-enabled financial frauds", "Inflation", "Currency counterfeiting", "Gold smuggling"], 0,
      "The directions are meant to prevent cyber-enabled financial frauds."),
    q("rbi-5e9db5424282-q1", "rbi-5e9db5424282", "Where was the 31st meeting of RBI's Standing Advisory Committee on MSME credit held?",
      ["Mumbai", "Kolkata", "Chennai", "New Delhi"], 1, "It was held in Kolkata on November 27, 2026."),
    q("pib-2342839-q1", "pib-2342839", "An advanced spectral CT facility was inaugurated in November 2026 at which institute?",
      ["AIIMS New Delhi", "PGIMER Chandigarh", "NIMHANS Bengaluru", "JIPMER Puducherry"], 2, "The facility is at NIMHANS, Bengaluru."),
    q("un-2117cc9140c3-q1", "un-2117cc9140c3", "Which UN agency warned in November 2026 that funding cuts are weakening protection work for refugee women and girls?",
      ["UNICEF", "UNHCR", "WHO", "UNDP"], 1, "UNHCR is the UN Refugee Agency."),
    q("wiki-4308a821efca-q1", "wiki-4308a821efca", "The November 2026 gold-mine flooding that killed 13 people happened in which country?",
      ["Philippines", "Malaysia", "Indonesia", "Vietnam"], 2, "It happened in Bogor Regency, West Java, Indonesia."),
]
d0_items = [
    item("pib-2342918", "schemes", "Press Information Bureau (PIB) · Ministry of Women and Child Development",
         "https://www.pib.gov.in/PressReleasePage.aspx?PRID=2342918",
         "'Navya 2.0' to be launched jointly in Haridwar",
         ["The Ministries of Women and Child Development and Skill Development and Entrepreneurship will launch 'Navya 2.0'.",
          "The launch is planned in Haridwar on November 28, 2026."],
         "Schemes: skilling for adolescent girls and women.", [("Launch place", "Haridwar")]),
    item("un-ed44740c0a37", "social", "UN News", "https://news.un.org/",
         "UN: put survivors at the centre of gender-based violence services",
         ["UN News highlights how support services can shape survivors' recovery from gender-based violence.",
          "Reaching out for help can be an enormous step for survivors."],
         "GS-I/II: social issues, women.", [("Theme", "Survivor-centred GBV services")]),
]
d0_q = [
    q("pib-2342918-q1", "pib-2342918", "'Navya 2.0' is a joint initiative of the Ministry of Women and Child Development and which other ministry?",
      ["Ministry of Education", "Ministry of Skill Development and Entrepreneurship", "Ministry of Home Affairs", "Ministry of Culture"], 1,
      "It is a joint initiative with the Ministry of Skill Development and Entrepreneurship."),
]

out = Path(__file__).parent / "days"
for date, items, qs in [("2026-11-27", d1_items, d1_q), ("2026-11-26", d0_items, d0_q)]:
    for r, it in enumerate(items):
        it["rank"] = r + 1
    (out / f"{date}.json").write_text(json.dumps({"schema": 1, "date": date, "items": items, "questions": qs},
                                                 ensure_ascii=False, indent=1), encoding="utf-8")
print("ok")
