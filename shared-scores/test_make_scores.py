#!/usr/bin/env python3
"""Checks make_scores.py against small pieces of pages as Wikipedia makes them, without the internet."""
import json, unittest, urllib.parse
from datetime import datetime, timedelta
import make_scores as m

NOW = datetime(2027, 1, 2, 1, 0, tzinfo=m.EAST)


def row(*cells):
    return "<tr>" + "".join(f"<td>{c}</td>" for c in cells) + "</tr>"


def heads(*cells):
    return "<tr>" + "".join(f"<th>{c}</th>" for c in cells) + "</tr>"


NHL_HEADS = ("#", "Date", "Visitor", "Score", "Home", "OT", "Decision", "Attendance", "Record", "Pts", "Recap")
REF = '<sup id="cite_ref-7"><a href="#cite_note-7">[7]</a></sup>'


def season(log, title="December: 5–9–0 (Home: 3–5–0; Road: 2–4–0)"):
    return ('<h3 id="Preseason">Preseason</h3><table>' + heads(*NHL_HEADS) + row(1, "December 30", "Ottawa", "9–0", "Boston", "", "", "", "", "", "") + '</table><h3 id="Regular_season">Regular season</h3>'
            '<table class="toccolours"><tr><th colspan="11">2026–27 game log</th></tr><tr><td colspan="11"><table class="toccolours collapsible"><tr><th colspan="11">' + title + "</th></tr>" + heads(*NHL_HEADS) + log + "</table></td></tr></table>")


class Wikipedia:
    """Answers as its api.php does, and writes down what it was asked for."""

    def __init__(self):
        self.pages, self.links, self.edits, self.read, self.asked, self.broken = {}, {}, {}, [], 0, set()

    def __setitem__(self, title, text):
        title = title.replace("_", " ")
        self.pages[title] = text
        self.edits[title] = self.edits.get(title, 100) + 1

    def __getitem__(self, title):
        return self.pages[title.replace("_", " ")]

    def get(self, url):
        self.asked += 1
        what = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(url).query))
        if what["action"] == "parse":
            title = what["page"].replace("_", " ")
            if title in self.broken:
                raise OSError("no answer")
            if title not in self.pages:
                return json.dumps({"error": {"code": "missingtitle"}}).encode()
            self.read.append(title)
            return json.dumps({"parse": {"title": title, "revid": self.edits[title], "text": self.pages[title]}}).encode()
        asked = what["titles"].split("|")
        assert len(asked) <= 50, "Wikipedia takes 50 at a time"
        pages = []
        for title in dict.fromkeys(t.replace("_", " ") for t in asked):
            one = {"ns": 0, "title": title}
            if title in self.pages or title in self.links:
                one["lastrevid"] = self.edits.get(title, 100)
                if what["prop"] == "links":
                    one["links"] = [{"ns": 0, "title": t} for t in self.links.get(title, [])]
            else:
                one["missing"] = True
            pages.append(one)
        return json.dumps({"query": {"normalized": [{"from": t, "to": t.replace("_", " ")} for t in asked if "_" in t], "pages": pages}}).encode()


class Reading(unittest.TestCase):
    def setUp(self):
        self.pages = Wikipedia()
        m.get = self.pages.get
        m.time.sleep = lambda s: None

    def test_hockey(self):
        self.pages["2026–27_Boston Bruins_season"] = season(
            row(33, "December 15", '<a href="/wiki/X" title="2026–27 Florida Panthers season">Florida</a>', "3–4", "Boston", "OT", "Swayman", "17,850", "19–13–1", 39, REF)
            + row(37, "December 22", "Boston", "2-5", "NY Islanders", "", "Swayman", "17,345", "19–17–1", 39, REF)
            + row(41, "January 1", "Boston", "–", "Chicago", "", "", "", "0–0–0", "", REF))
        self.pages["2026–27_New York Islanders_season"] = season(row(36, "December 22", "Boston", "2–5", "NY Islanders", "", "", "", "", "", ""))
        # Here the games before the season have no heading of their own, only a name inside the table
        self.pages["2026–27_Chicago Blackhawks_season"] = season(row(1, "December 20", "Chicago", "8–1", "Dallas", "", "", "", "", "", ""), "2026 preseason game log: 2–1–1") + season(row(41, "January 1", "Boston", "1–2", "Chicago", "SO", "", "", "", "", "")).split("</h3>")[-1]
        found, teams = m.nhl(NOW, {})
        by = {(g["a"], g["b"]): g for g in found}
        self.assertEqual(len(teams), 32)
        self.assertEqual(set(by), {("Florida Panthers", "Boston Bruins"), ("Boston Bruins", "New York Islanders"), ("Boston Bruins", "Chicago Blackhawks")})
        self.assertEqual((by["Florida Panthers", "Boston Bruins"]["x"], by["Florida Panthers", "Boston Bruins"]["y"], by["Florida Panthers", "Boston Bruins"]["e"]), (3, 4, "OT"))
        self.assertEqual(by["Boston Bruins", "New York Islanders"]["day"], "2026-12-22")
        self.assertEqual(by["Boston Bruins", "Chicago Blackhawks"]["e"], "SO", "the page that has the result already")
        self.assertEqual(by["Boston Bruins", "Chicago Blackhawks"]["day"], "2027-01-01", "a day after New Year")

    def test_the_record_says_who_won(self):
        # Both pages wrote the winner's points first, and the visitor won one and the home team the other
        self.pages["2026–27_Montreal Canadiens_season"] = season(row(1, "December 22", "Montreal", "3–4", "Columbus", "OT", "", "", "0–0–1", "", "") + row(2, "December 26", "Toronto", "3–2", "Montreal", "OT", "", "", "1–0–1", "", ""))
        self.pages["2026–27_Toronto Maple Leafs_season"] = season(row(1, "December 26", "Toronto", "2–3", "Montreal", "OT", "", "", "0–0–1", "", ""))
        self.pages["2026–27_Winnipeg Jets_season"] = season(row(1, "December 26", "Winnipeg", "3–2", "Minnesota", "", "", "", "", "", ""))
        self.pages["2026–27_Minnesota Wild_season"] = season(row(1, "December 26", "Winnipeg", "2–3", "Minnesota", "", "", "", "", "", ""))
        by = {g["b"]: g for g in m.nhl(NOW, {})[0]}
        self.assertEqual((by["Montreal Canadiens"]["x"], by["Montreal Canadiens"]["y"], by["Montreal Canadiens"]["e"]), (2, 3, "OT"))
        self.assertNotIn("x", by["Minnesota Wild"], "no result is better than a wrong one")
        self.pages["2026–27_Winnipeg Jets_season"] = season(row(1, "December 26", "Winnipeg", "3–2", "Minnesota", "", "", "", "1–0–0", "", ""))
        by = {g["b"]: g for g in m.nhl(NOW, {})[0]}
        self.assertEqual((by["Minnesota Wild"]["x"], by["Minnesota Wild"]["y"]), (3, 2))

    def test_names_of_opponents(self):
        for text, name in {"vs. (FBS) Alabama": "Alabama", "at No. 9 (FCS) Tennessee Tech*": "Tennessee Tech", "vs. (3)/11 No. 3/11 TBD": "", "Miami (OH)": "Miami (OH)", "at Miami (FL)": "Miami", "No. 4 Texas (rivalry)": "Texas", "vs. (3) No. 3 South Dakota State*": "South Dakota State"}.items():
            self.assertEqual(m.opponent(text)[0], name)
        self.assertEqual(m.tables('<table><tr><td>W 35–33<sup>2OT</sup><sup class="reference">[3]</sup></td></tr></table>'), [[[("W 35–33 2OT", "")]]])

    def test_baseball(self):
        h = heads("#", "Date", "Opponent", "Score", "Win", "Loss", "Save", "Attendance", "Record")
        at = datetime(2026, 7, 20, 9, tzinfo=m.EAST)
        self.pages["2026_Los Angeles Dodgers_season"] = '<h2 id="Game_log">Game log</h2><table>' + h + row(92, "July 6", "Rockies", "W 8–7 (11)", "a", "b", "—", "48,245", "60–32") + row("–", "July 18", "@ Yankees", "Postponed (rain); Makeup: July 19", "", "", "", "", "") + row(98, "July 19 (1)", "@ Yankees", "W 8–2", "a", "b", "", "", "") + row(99, "July 19 (2)", "@ Yankees", "L 1–3", "a", "b", "", "", "") + "</table>"
        self.pages["2026_New York Yankees_season"] = "<table>" + h + row(98, "July 19 (1)", "Dodgers", "2–8", "a", "b", "", "", "") + row(99, "July 19 (2)", "Dodgers", "3–1", "a", "b", "", "", "") + row(100, "July 21", "@ White Sox", "–", "", "", "", "", "") + "</table>"
        found, _ = m.mlb(at, {})
        self.assertEqual([(g["a"], g["b"], g.get("x"), g.get("y")) for g in sorted(found, key=lambda g: g["d"])],
                         [("Colorado Rockies", "Los Angeles Dodgers", 7, 8), ("Los Angeles Dodgers", "New York Yankees", 8, 2), ("Los Angeles Dodgers", "New York Yankees", 1, 3), ("New York Yankees", "Chicago White Sox", None, None)])
        self.assertEqual(found[0]["e"], "11 innings")

    def test_college(self):
        def line(date, time, other, title, result):
            return row(date, time, other.replace("@@", f'<a href="/wiki/x" title="{title}">') + "</a>" + '<span class="CFB-schedule-ncgame">*</span>', "No. 1", "<style>.x{}</style><div>Ohio Stadium</div>", "BTN", f'<span style="font-weight:bold">{result[:1]}</span>{result[1:]}', "101,120")
        h = heads("Date", "Time", "Opponent", "Rank", "Site", "TV", "Result", "Attendance")
        osu, tex = "2026 Ohio State Buckeyes football team", "2026 Texas Longhorns football team"
        self.pages.links["2026 Big Ten Conference football season"] = [osu, tex, "2025 Texas Longhorns football team"]
        self.pages[osu] = "<table>" + h + line("September 12", "7:30 p.m.", "at No.&#160;4 @@Texas", tex, "L 23–24") + line("January 1", "5:00 p.m.", "vs. (CFP No. 5) No. 6 @@Texas", tex, "W 31–28 2OT") + "</table>"
        self.pages[tex] = "<table>" + h + line("September 12", "7:30 p.m.", "No.&#160;1 @@Ohio State", osu, "W 24–23").replace("7:30", "6:30") + "</table><small>All times are in <a>Central time</a></small>"
        found, teams = m.college(NOW, {})
        self.assertEqual(teams, ["Ohio State", "Texas"])
        one, two = sorted(found, key=lambda g: g["d"])
        self.assertEqual((one["a"], one["b"], one["x"], one["y"]), ("Ohio State", "Texas", 23, 24))
        self.assertEqual(datetime.fromtimestamp(one["d"] / 1000, m.EAST).strftime("%Y-%m-%d %H:%M"), "2026-09-12 19:30")
        self.assertEqual((two["a"], two["x"], two["y"], two["e"]), ("Texas", 28, 31, "2OT"))
        self.assertNotIn("day", one)

    def test_cells_that_reach_down_and_across(self):
        text = "<table>" + heads("Date", "Visitor", "Score", "Home") + '<tr><td rowspan="2">December 5</td><td>Seattle</td><td>2–3</td><td>Vancouver</td></tr>' + row("Hamilton", "0–1", "Montreal") + '<tr><td colspan="4">Break</td></tr></table>'
        self.assertEqual([r["date"][0] for r in m.games(text)], ["December 5"] * 2)

    def test_names(self):
        for short, whole in {"NY Rangers": "New York Rangers", "N.Y. Islanders": "New York Islanders", "Montréal": "Montreal Canadiens", "St. Louis": "St. Louis Blues", "New York": None, "Utah": "Utah Mammoth"}.items():
            self.assertEqual(m.full(short, m.NHL), whole)
        for short, whole in {"Red Sox": "Boston Red Sox", "D-backs": "Arizona Diamondbacks", "Athletics": "Athletics", "Sox": None}.items():
            self.assertEqual(m.full(short, m.MLB), whole)

    def test_one_broken_league(self):
        good = {"n": "NHL", "from": "Wikipedia", "at": 1, "m": [m.game("A", "B", datetime(2027, 1, 1, tzinfo=m.EAST), False, (1, 2))], "teams": ["A", "B"]}
        m.get = lambda url: (_ for _ in ()).throw(OSError("down"))
        out, _, troubles = m.make({"leagues": {"nhl": good}}, {}, NOW, {"nhl", "nfl", "f1"})
        self.assertEqual(out["leagues"], {"nhl": good}, "what was there stays, with its age")
        self.assertEqual(troubles, 3)

    def hockey_pages(self):
        for team in m.NHL:
            self.pages[f"2026–27_{team}_season"] = season(row(1, "December 10", "Ottawa", "1–2", "Boston", "", "", "", "", "", "") if team in ("Ottawa Senators", "Boston Bruins") else "")

    def test_only_changed_pages_are_read_again(self):
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        self.assertEqual(len(self.pages.read), 32)
        out, book = json.loads(json.dumps([out, book]))
        self.pages.read, self.pages.asked = [], 0
        later = NOW + timedelta(minutes=10)
        again, kept, _ = m.make(out, book, later, {"nhl"})
        self.assertEqual((self.pages.read, self.pages.asked), ([], 1), "one question when no page changed")
        self.assertEqual(again["leagues"]["nhl"]["m"], out["leagues"]["nhl"]["m"])
        self.assertEqual(again["leagues"]["nhl"]["at"], int(later.timestamp() * 1000), "it was looked at now")
        self.pages["2026–27_Ottawa Senators_season"] = season(row(1, "December 10", "Ottawa", "1–2", "Boston", "", "", "", "", "", "") + row(2, "January 1", "Ottawa", "5–4", "Dallas", "OT", "", "", "", "", ""))
        cheap, _, _ = m.make(again, kept, later, {"nhl"})
        self.assertEqual(self.pages.read, ["2026–27 Ottawa Senators season"])
        whole, _, _ = m.make({}, {}, later, {"nhl"})
        self.assertEqual(cheap, whole, "a short look finds what a whole one does")
        self.assertEqual(len(cheap["leagues"]["nhl"]["m"]), 2)

    def test_old_pages_are_read_again_a_few_at_a_time(self):
        # A table can come from a template, and then the page itself doesn't change
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        self.pages.read = []
        m.make(out, book, NOW + timedelta(hours=13), {"nhl"})
        self.assertEqual(len(self.pages.read), 4)
        self.assertEqual(len(set(self.pages.read)), 4)

    def test_a_page_that_gives_no_answer(self):
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        boston = "2026–27 Boston Bruins season"
        self.pages[boston] = self.pages[boston]
        self.pages.broken.add(boston)
        again, kept, troubles = m.make(out, book, NOW + timedelta(minutes=10), {"nhl"})
        self.assertEqual((troubles, len(again["leagues"]["nhl"]["m"])), (0, 1), "what was read before still counts")
        self.pages.broken.clear()
        self.pages.read = []
        m.make(again, kept, NOW + timedelta(minutes=20), {"nhl"})
        self.assertEqual(self.pages.read, [boston], "and it is asked for again")

    def test_wikipedia_down(self):
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        m.get = lambda url: (_ for _ in ()).throw(OSError("down"))
        again, kept, troubles = m.make(out, json.loads(json.dumps(book)), NOW + timedelta(minutes=10), {"nhl"})
        self.assertEqual((again["leagues"], kept["leagues"], troubles), (out["leagues"], book["leagues"], 1))

    def test_what_is_remembered_stays_small(self):
        self.pages["2026–27_Boston Bruins_season"] = season("".join(row(i, d, "Ottawa", "1–2", "Boston", "", "", "", "", "", "") for i, d in enumerate(["October 10", "December 10"])) + "".join(row(i, d, "Ottawa", "–", "Boston", "", "", "", "", "", "") for i, d in enumerate(["January 5", "March 3", "March 9"])))
        _, book, _ = m.make({}, {}, NOW, {"nhl"})
        self.assertEqual([g["day"] for g in book["leagues"]["nhl"]["pages"]["2026–27 Boston Bruins season"]["g"]], ["2026-12-10", "2027-01-05", "2027-03-03"])

    def test_college_again(self):
        h = heads("Date", "Time", "Opponent", "Result")
        osu, tex = "2026 Ohio State Buckeyes football team", "2026 Texas Longhorns football team"
        big = "2026 Big Ten Conference football season"
        self.pages.links[big] = [osu, tex]
        line = lambda other, title, result: row("January 1", "5:00 p.m.", f'vs. <a href="/wiki/x" title="{title}">{other}</a>', result)
        self.pages[osu] = "<table>" + h + line("Texas", tex, "–") + "</table>"
        self.pages[tex] = "<table>" + h + line("Ohio State", osu, "–") + "</table>"
        out, book, _ = m.make({}, {}, NOW, {"cfb"})
        out, book = json.loads(json.dumps([out, book]))
        self.pages.read, self.pages.asked = [], 0
        self.pages[osu] = "<table>" + h + line("Texas", tex, "W 31–28") + "</table>"
        cheap, kept, _ = m.make(out, book, NOW, {"cfb"})
        self.assertEqual(self.pages.read, [osu])
        self.assertEqual(self.pages.asked, 3, "the pages of the conferences, those of the teams, and the one that changed")
        self.assertEqual(cheap, m.make({}, {}, NOW, {"cfb"})[0])
        self.assertEqual([(g["a"], g["b"], g["x"], g["y"]) for g in cheap["leagues"]["cfb"]["m"]], [("Texas", "Ohio State", 28, 31)])
        # A team that comes later
        new = "2026 Utah Utes football team"
        self.pages.links[big], self.pages.edits[big], self.pages.read = [osu, tex, new], 500, []
        self.pages[new] = "<table>" + h + line("Texas", tex, "L 1–2") + "</table>"
        more = m.make(cheap, kept, NOW, {"cfb"})[0]
        self.assertEqual((self.pages.read, more["leagues"]["cfb"]["teams"]), ([new], ["Ohio State", "Texas", "Utah Utes"]))

    def test_when_the_nfl_is_asked(self):
        ago = lambda **t: int((NOW - timedelta(**t)).timestamp() * 1000)
        game = lambda **t: m.game("A", "B", NOW - timedelta(**t), True)
        had = lambda minutes, *games: {"at": ago(minutes=minutes), "m": list(games)}
        self.assertFalse(m.nfl_due(had(10), {}, NOW))
        self.assertTrue(m.nfl_due(had(56), {}, NOW), "about once an hour")
        self.assertFalse(m.nfl_due(had(10, game(hours=1)), {}, NOW), "it is still on")
        self.assertTrue(m.nfl_due(had(10, game(hours=3)), {}, NOW), "the result is due")
        self.assertFalse(m.nfl_due(had(10, {**game(hours=3), "x": 1, "y": 2}), {}, NOW))
        self.assertFalse(m.nfl_due(had(10, game(hours=30)), {}, NOW), "it was probably called off")

    def test_when_the_races_are_asked(self):
        ago = lambda **t: int((NOW - timedelta(**t)).timestamp() * 1000)
        had = lambda **t: {"at": ago(**t), "races": []}
        self.assertFalse(m.f1_due(had(hours=3), {"starts": [ago(days=9)], "shown": ago(days=9)}, NOW))
        self.assertTrue(m.f1_due(had(hours=12), {"starts": [], "shown": 0}, NOW))
        waits = lambda **t: {"starts": [ago(days=9), ago(**t), ago(days=-9)], "shown": ago(days=9)}
        self.assertFalse(m.f1_due(had(hours=3), waits(hours=1), NOW), "nobody has finished")
        self.assertTrue(m.f1_due(had(minutes=30), waits(hours=2), NOW))
        self.assertFalse(m.f1_due(had(minutes=10), waits(hours=2), NOW), "volunteers run that service")
        self.assertFalse(m.f1_due(had(hours=3), waits(hours=50), NOW))

    def test_what_is_worth_saving(self):
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        look = lambda **t: m.make(out, json.loads(json.dumps(book)), NOW + timedelta(**t), {"nhl"})[:2]
        self.assertFalse(m.worth_saving(out, book, *look(minutes=10)))
        self.assertTrue(m.worth_saving(out, book, *look(minutes=60)), "the times in the file stay true to an hour")
        self.pages["2026–27_Boston Bruins_season"] = season("")
        self.assertTrue(m.worth_saving(out, book, *look(minutes=10)))
        self.assertTrue(m.worth_saving({}, {}, out, book))

    def test_an_older_way_of_reading(self):
        self.hockey_pages()
        out, book, _ = m.make({}, {}, NOW, {"nhl"})
        self.pages.read = []
        m.make(out, {**book, "way": m.WAY - 1}, NOW, {"nhl"})
        self.assertEqual(len(self.pages.read), 32)

    def test_races(self):
        last = {"MRData": {"RaceTable": {"Races": [{"season": "2026", "raceName": "Abu Dhabi Grand Prix", "date": "2026-12-06", "time": "13:00:00Z", "Results": [{"position": "1", "Driver": {"givenName": "Max", "familyName": "Verstappen"}, "Constructor": {"name": "Red Bull"}, "Time": {"time": "1:27:36.635"}, "status": "Finished"}, {"position": "2", "Driver": {"givenName": "Oscar", "familyName": "Piastri"}, "Constructor": {"name": "McLaren"}, "status": "Lapped"}]}]}}}
        m.get = lambda url: json.dumps(last).encode() if "2026/last" in url else None
        self.assertEqual(m.formula1(NOW, {}), [{"n": "Abu Dhabi Grand Prix", "d": 1796562000000, "f": True, "y": 2026, "top": [["Max Verstappen", "Red Bull", "1:27:36.635"], ["Oscar Piastri", "McLaren", "Lapped"]]}])

    def test_what_stays(self):
        g = lambda day, month, done=True: m.game("A", "B", datetime(2026 if month > 6 else 2027, month, day, 12, tzinfo=m.EAST), False, (1, 2) if done else None)
        kept = m.trim([g(1, 10), g(1, 12), g(2, 12), g(30, 12), g(5, 1, False), g(20, 1, False), g(9, 1)], NOW)
        self.assertEqual([x["day"] for x in kept], ["2026-12-30", "2027-01-05"], "a result from the future is a mistake")


if __name__ == "__main__":
    unittest.main(buffer=True)  # the warnings of the broken leagues in here are no news
