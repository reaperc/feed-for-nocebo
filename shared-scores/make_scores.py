#!/usr/bin/env python3
"""Makes scores.json, the small file with results that Feed for Nocebo and Feed for Nova read.

It covers the sports that no free live source covers: the NFL, the NHL, MLB, college football, the PWHL, and Formula 1.
It needs Python and nothing else. Run it as: make_scores.py OLD NEW [all]
OLD and NEW are folders. OLD has the scores.json and pages.json of the last time, and NEW gets the next ones, but only
when there is something worth saving. With "all" nothing is taken from the last time.

It runs every 10 minutes, so it asks for as little as it can:
  - Wikipedia says in one answer which of 50 pages were edited, and only those are read. pages.json has what stood on
    the others. Now and then a few are read anyway, because a part of a page can change without an edit to the page.
  - nflverse is asked once an hour, and every time while a game that should be over has no result.
  - Jolpica is asked twice a day, and every half an hour after a race until its result is there.

Where the results come from, and what each source asks for:
  NFL              nflverse-data on GitHub, CC BY 4.0
  NHL, MLB, PWHL,  Wikipedia, CC BY-SA 4.0, read from the season pages of the teams
  college football
  Formula 1        Jolpica, CC BY-NC-SA 4.0
"""
import csv, gzip, html.parser, io, json, os, re, sys, time, unicodedata, urllib.parse, urllib.request
from collections import Counter
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

AGENT = "FeedScores/1.0 (https://github.com/reaperc/feed-for-nocebo; reads the pages that changed, every 10 minutes)"
EAST = ZoneInfo("America/New_York")
ZONES = {"central": "America/Chicago", "mountain": "America/Denver", "pacific": "America/Los_Angeles", "hawaii": "Pacific/Honolulu", "arizona": "America/Phoenix"}
WIKI = "https://en.wikipedia.org/w/api.php?"
NFLVERSE = "https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv"
F1 = "https://api.jolpi.ca/ergast/f1/"
BACK, AHEAD, TEAM_BACK = 9, 12, 45  # days
HOUR = 3_600_000
WAY = 4  # one more when this file reads better than before, and then every league is read again at once
MONTHS = "jan feb mar apr may jun jul aug sep oct nov dec".split()

NFL = dict(zip("ARI ATL BAL BUF CAR CHI CIN CLE DAL DEN DET GB HOU IND JAX KC LA LAC LV MIA MIN NE NO NYG NYJ PHI PIT SEA SF TB TEN WAS".split(),
    "Arizona Cardinals|Atlanta Falcons|Baltimore Ravens|Buffalo Bills|Carolina Panthers|Chicago Bears|Cincinnati Bengals|Cleveland Browns|Dallas Cowboys|Denver Broncos|Detroit Lions|Green Bay Packers|Houston Texans|Indianapolis Colts|Jacksonville Jaguars|Kansas City Chiefs|Los Angeles Rams|Los Angeles Chargers|Las Vegas Raiders|Miami Dolphins|Minnesota Vikings|New England Patriots|New Orleans Saints|New York Giants|New York Jets|Philadelphia Eagles|Pittsburgh Steelers|Seattle Seahawks|San Francisco 49ers|Tampa Bay Buccaneers|Tennessee Titans|Washington Commanders".split("|")))
NHL = "Anaheim Ducks|Boston Bruins|Buffalo Sabres|Calgary Flames|Carolina Hurricanes|Chicago Blackhawks|Colorado Avalanche|Columbus Blue Jackets|Dallas Stars|Detroit Red Wings|Edmonton Oilers|Florida Panthers|Los Angeles Kings|Minnesota Wild|Montreal Canadiens|Nashville Predators|New Jersey Devils|New York Islanders|New York Rangers|Ottawa Senators|Philadelphia Flyers|Pittsburgh Penguins|San Jose Sharks|Seattle Kraken|St. Louis Blues|Tampa Bay Lightning|Toronto Maple Leafs|Utah Mammoth|Vancouver Canucks|Vegas Golden Knights|Washington Capitals|Winnipeg Jets".split("|")
MLB = "Arizona Diamondbacks|Athletics|Atlanta Braves|Baltimore Orioles|Boston Red Sox|Chicago Cubs|Chicago White Sox|Cincinnati Reds|Cleveland Guardians|Colorado Rockies|Detroit Tigers|Houston Astros|Kansas City Royals|Los Angeles Angels|Los Angeles Dodgers|Miami Marlins|Milwaukee Brewers|Minnesota Twins|New York Mets|New York Yankees|Philadelphia Phillies|Pittsburgh Pirates|San Diego Padres|San Francisco Giants|Seattle Mariners|St. Louis Cardinals|Tampa Bay Rays|Texas Rangers|Toronto Blue Jays|Washington Nationals".split("|")
CONFERENCES = ["Atlantic_Coast_Conference", "Big_12_Conference", "Big_Ten_Conference", "Southeastern_Conference",
               "American_Conference", "Mountain_West_Conference", "Sun_Belt_Conference", "Mid-American_Conference", "Conference_USA", "Pac-12_Conference"]


def get(url):
    """One address, with a few tries. Wikipedia asks programs to say who they are and not to hurry."""
    for turn in range(4):
        try:
            ask = urllib.request.Request(url, headers={"User-Agent": AGENT, "Accept-Encoding": "gzip"})
            with urllib.request.urlopen(ask, timeout=40) as answer:
                body = answer.read()
                return gzip.decompress(body) if answer.headers.get("Content-Encoding") == "gzip" else body
        except urllib.error.HTTPError as e:
            if e.code in (400, 404, 410):
                return None
            said = re.match(r"\d+", e.headers.get("Retry-After") or "")
            wait = min(int(said[0]) + 1 if said else 5 * (turn + 1), 60)
        except OSError:
            wait = 5 * (turn + 1)
        time.sleep(wait)
    raise OSError("no answer from " + url.split("?")[0])


def wiki(**what):
    time.sleep(0.5)
    answer = json.loads(get(WIKI + urllib.parse.urlencode({"format": "json", "formatversion": 2, "maxlag": 5, "redirects": 1, **what})))
    if answer.get("error", {}).get("code") == "maxlag":
        time.sleep(10)
        answer = json.loads(get(WIKI + urllib.parse.urlencode({"format": "json", "formatversion": 2, "redirects": 1, **what})))
    if answer.get("error", {}).get("code") in ("missingtitle", "invalidtitle"):
        return None
    if "error" in answer:
        raise OSError("Wikipedia says " + str(answer["error"].get("code")))
    return answer


def page(title):
    """What stands on it, and the number of its last edit."""
    answer = wiki(action="parse", page=title, prop="text|revid", disablelimitreport=1, disableeditsection=1)
    return (answer["parse"]["text"], answer["parse"]["revid"]) if answer else ("", 0)


def edits(titles):
    """The number of the last edit of each page, 50 pages with one question. 0 is a page that doesn't exist."""
    out = {}
    for i in range(0, len(titles), 50):
        some = titles[i:i + 50]
        answer = wiki(action="query", titles="|".join(some), prop="info")["query"]
        last = {p["title"]: p.get("lastrevid", 0) for p in answer.get("pages", [])}
        moved = {x["from"]: x["to"] for kind in ("normalized", "redirects") for x in answer.get(kind, [])}
        for title in some:
            at = title
            for _ in range(3):
                at = moved.get(at, at)
            out[title] = last.get(at, 0)
    return out


def season_pages(book, titles, read, now, whole=False):
    """What read(title, text) found on each page. Only the pages that were edited are asked for, and the rest is in the book."""
    ms = int(now.timestamp() * 1000)
    has = book.setdefault("pages", {})
    last = edits(titles)
    for gone in set(has) - set(titles):
        del has[gone]
    changed = [t for t in titles if has.get(t, {}).get("r") != last[t]]
    # Within 12 hours every page gets its turn, a few each hour
    some = []
    if ms - book.get("turn", 0) > HOUR - 600_000:
        book["turn"] = ms
        old = sorted((t for t in has if last[t] and t not in changed and ms - has[t]["t"] > 12 * HOUR), key=lambda t: has[t]["t"])
        some = old[:len(titles) // 12 + 2]
    missed = 0
    for title in changed + some:
        try:
            text, number = page(title) if last[title] else ("", 0)
        except OSError:
            missed += 1
            if title not in has or missed > 2:
                raise
            continue  # what stood there before still counts, and next time it is asked for again
        has[title] = {"r": number, "t": ms, "g": list(read(title, text)) if whole else near(read(title, text), ms)}
    if changed or some:
        print(f"  read {len(changed)} changed pages and {len(some)} others of {len(titles)}")
    return {t: has[t]["g"] for t in titles}


def near(found, ms):
    """What trim() can need of a page until it is read again."""
    found = list(found)
    after = min((g["d"] for g in found if g["d"] > ms + (AHEAD + 8) * 24 * HOUR), default=0)
    return [g for g in found if -(TEAM_BACK + 3) * 24 * HOUR < g["d"] - ms <= (AHEAD + 8) * 24 * HOUR or g["d"] == after]


# ---- reading tables ---------------------------------------------------------------------------

class Tables(html.parser.HTMLParser):
    """Every table of a page as rows of cells, a table inside another one apart. A cell is its text and its first link."""
    SKIP = {"style", "script"}

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.done, self.open, self.skip, self.small = [], [], 0, []

    def handle_starttag(self, tag, attrs):
        at = dict(attrs)
        if tag == "sup":  # a footnote isn't part of the cell, but a small 2OT is
            self.small.append((at.get("id") or "").startswith("cite") or "reference" in (at.get("class") or ""))
            self.skip += self.small[-1]
            self.handle_data(" ")
        elif tag in self.SKIP:
            self.skip += 1
        elif tag == "table":
            self.open.append({"rows": [], "row": None, "cell": None, "down": {}})
        elif self.open:
            t = self.open[-1]
            if tag == "tr":
                self.end_row(t)
                t["row"] = []
            elif tag in ("td", "th"):
                self.end_cell(t)
                if t["row"] is None:
                    t["row"] = []
                number = lambda k: min(max(int(re.sub(r"\D", "", at.get(k) or "") or 1), 1), 60)
                t["cell"] = {"text": [], "link": "", "across": number("colspan"), "down": number("rowspan")}
            elif tag == "br" and t["cell"]:
                t["cell"]["text"].append(" ")
            elif tag == "a" and t["cell"] and not t["cell"]["link"] and not self.skip:
                t["cell"]["link"] = at.get("title") or ""

    def handle_endtag(self, tag):
        if tag == "sup":
            self.skip -= self.small.pop() if self.small else 0
        elif tag in self.SKIP:
            self.skip = max(0, self.skip - 1)
        elif self.open:
            t = self.open[-1]
            if tag in ("td", "th"):
                self.end_cell(t)
            elif tag == "tr":
                self.end_row(t)
            elif tag == "table":
                self.end_row(t)
                self.done.append(t["rows"])
                self.open.pop()

    def handle_data(self, text):
        if self.open and self.open[-1]["cell"] and not self.skip:
            self.open[-1]["cell"]["text"].append(text)

    def end_cell(self, t):
        c = t["cell"]
        if c is None:
            return
        t["cell"] = None
        self.place(t)
        done = (" ".join("".join(c["text"]).split()), c["link"])
        for _ in range(c["across"]):
            if c["down"] > 1:
                t["down"][len(t["row"])] = [c["down"] - 1, done]
            t["row"].append(done)

    def place(self, t):
        """A cell that reaches down from a row above takes its place first."""
        while t["down"].get(len(t["row"]), [0])[0] > 0:
            held = t["down"][len(t["row"])]
            held[0] -= 1
            t["row"].append(held[1])

    def end_row(self, t):
        self.end_cell(t)
        if t["row"]:
            self.place(t)
            t["rows"].append(t["row"])
        t["row"] = None


def tables(text):
    reader = Tables()
    reader.feed(text)
    reader.close()
    return reader.done


HEADS = {"date": "date", "time": "time", "time (est)": "time", "visitor": "away", "visiting team": "away", "away": "away", "road team": "away", "home": "home", "home team": "home",
         "opponent": "other", "opponent/event": "other", "score": "score", "result": "score", "ot": "ot", "ot/so": "ot", "record": "record"}


def games(text):
    """The rows of every table that has a date, a score, and either two teams or an opponent."""
    for table in tables(text):
        where = None
        for row in table:
            if not where and re.search(r"pre-?season|exhibition|spring training", row[0][0][:80], re.I):
                break  # games that don't count have a table of the same kind
            names = [HEADS.get(re.sub(r"\[.*?\]", "", c[0]).strip().lower()) for c in row]
            if "date" in names and "score" in names and ("other" in names or "away" in names and "home" in names):
                where = {n: i for i, n in reversed(list(enumerate(names))) if n}
                continue
            if where and len(row) > max(where["date"], where["score"]) and len({c[0] for c in row}) > 2 and not re.search(r"postponed|cancel|suspended", row[where["score"]][0], re.I):
                yield {n: row[i] if i < len(row) else ("", "") for n, i in where.items()}


def day(text, first_year, first_month):
    """A day without its year. The season says which year it is."""
    found = re.search(r"\b([A-Z][a-z]{2})[a-z]*\.?\s+(\d{1,2})\b", text)
    if not found or found[1].lower() not in MONTHS:
        return None
    month = MONTHS.index(found[1].lower()) + 1
    try:
        return datetime(first_year + (month < first_month), month, int(found[2]), 12, tzinfo=EAST)
    except ValueError:
        return None


def clock(text, at):
    found = re.search(r"\b(\d{1,2}):(\d{2})\s*([ap])\.?\s?m", text, re.I)
    if not found or not 1 <= int(found[1]) <= 12 or int(found[2]) > 59:
        return None
    return at.replace(hour=int(found[1]) % 12 + 12 * (found[3].lower() == "p"), minute=int(found[2]))


def score(text):
    found = re.search(r"(?:\b([WLT])\b[\s,]*)?\b(\d{1,3})\s*[\u2013\u2212\u2014-]\s*(\d{1,3})\b(.*)", text)
    return found and (found[1], int(found[2]), int(found[3]), found[4])


def plain(name):
    name = "".join(c for c in unicodedata.normalize("NFKD", name) if not unicodedata.combining(c))
    return " ".join(re.sub(r"[^a-z0-9 ]", " ", re.sub(r"\bn\.?\s?y\.?(?=\s)", "new york", re.sub(r"\bl\.?\s?a\.?(?=\s)", "los angeles", name.lower()))).split())


OTHERS = {"d backs": "Arizona Diamondbacks", "dbacks": "Arizona Diamondbacks", "as": "Athletics", "a s": "Athletics", "nyr": "New York Rangers", "nyi": "New York Islanders"}


def full(name, teams):
    """The whole name of a team that a page calls by its city or its nickname."""
    short = plain(name)
    if not short:
        return None
    if OTHERS.get(short) in teams:
        return OTHERS[short]
    fits = [t for t in teams if plain(t) == short] or [t for t in teams if plain(t).startswith(short + " ") or plain(t).endswith(" " + short)]
    return fits[0] if len(fits) == 1 else None


def opponent(text):
    """What a team's own page says about the other one: its name, and whether the game was away."""
    away = bool(re.match(r"(@|at\b)", text.strip(), re.I))
    name = re.sub(r"^\s*(@|at\b|vs?\b\.?)\s*", "", text.strip(), flags=re.I)
    if re.search(r"\bTB[AD]\b", name):
        return "", away  # nobody knows yet who it is
    name = re.sub(r"\((FBS|FCS)\)\s*|^\(\d+\)\s*", "", name)
    name = re.sub(r"^(\((CFP|AP)?\s*No\.?\s*\d+\)|(CFP |AP )?No\.?\s*\d+)\s*(\((CFP|AP)?\s*No\.?\s*\d+\)\s*)?", "", name, flags=re.I)
    return re.sub(r"[\s*\u2020\u2021#^%~]+$|\s*\((?!OH\))[^)]*\)\s*$", "", name).strip(), away


def extra(text, words):
    """OT, 2OT, SO, or the number of innings."""
    text = text + " " + words
    found = re.search(r"\b(\d?)\s?(OT|SO)\b", text)
    if found:
        return (found[1] if found[1] not in ("", "1") else "") + found[2]
    found = re.search(r"\((\d{1,2})\)", text)
    return found[1] + " innings" if found and int(found[1]) != 9 else ""


def game(away, home, at, timed, result=None, more="", about=""):
    out = {"a": away, "b": home, "d": int(at.timestamp() * 1000)}
    if not timed:
        out["day"] = at.strftime("%Y-%m-%d")  # only the day is known, as it was there
    if result:
        out.update(f=True, x=result[0], y=result[1])
        if more:
            out["e"] = more
    if about:
        out["r"] = about
    return out


def merge(pages):
    """The same game stands on the pages of both teams, and a page can have the points the wrong way around."""
    seen = {}
    for own, found in pages:
        times = Counter()
        for g in found:
            pair = (datetime.fromtimestamp(g["d"] / 1000, EAST).date(), *sorted((g["a"], g["b"])))
            times[pair] += 1  # two games on one day
            seen.setdefault((pair, times[pair]), []).append((g, own == g["b"]))
    return [one_of(all_) for all_ in seen.values()]


def one_of(all_):
    """The one with a result, and of two results the sure one, and then the one on the page of the home team."""
    g = max(all_, key=lambda x: ("x" in x[0], x[0].get("sure", False), x[1]))[0]
    out = {k: v for k, v in g.items() if k != "sure"}
    if "x" in g:
        won = lambda o: o["a"] if o["x"] > o["y"] else o["b"] if o["x"] < o["y"] else ""
        others = [o for o, _ in all_ if "x" in o and o.get("sure", False) == g.get("sure", False)]
        if len({won(o) for o in others}) > 1:  # no result is better than a wrong one
            print(f"  left out, the pages don't agree who won: {g['a']} at {g['b']}, {datetime.fromtimestamp(g['d'] / 1000, EAST).date()}")
            return {k: v for k, v in out.items() if k not in ("f", "x", "y", "e")}
        more = [o["e"] for o, _ in all_ if "e" in o and sorted((o["x"], o["y"])) == sorted((g["x"], g["y"]))]
        if more and "e" not in out:
            out["e"] = more[0]
    return out


# ---- the leagues ------------------------------------------------------------------------------

def two_teams(text, year, month, name, own=None):
    """Pages with a visitor and a home team in each row. The page of one team also has its record after each game, and that says who won."""
    before = (0, 0, 0)
    for row in games(text):
        if "away" not in row:
            continue
        mark = re.fullmatch(r"(\d+)\D(\d+)\D(\d+)", row.get("record", ("",))[0].strip())
        after = mark and tuple(map(int, mark.groups()))
        won = after[0] > before[0] if after and before and sum(after) == sum(before) + 1 and all(a >= b for a, b in zip(after, before)) else None
        before = after
        at, away, home = day(row["date"][0], year, month), name(row["away"]), name(row["home"])
        if not at or not away or not home or away == home:
            continue
        when, s = clock(row.get("time", ("",))[0], at), score(row["score"][0])
        result, sure = s and s[1:3], bool(s) and won is not None and own in (away, home) and s[1] != s[2]
        if sure and ((result[0] > result[1]) == (own == away)) != won:
            result = result[::-1]
        found = game(away, home, when or at, bool(when), result, s and extra(s[3], row.get("ot", ("",))[0]))
        yield {**found, "sure": True} if sure else found


def zone(text):
    """College teams write the times of their own zone, and say so under the table."""
    found = re.search(r"All times are in\s+(\w+)", re.sub(r"<[^>]*>", "", text))
    return ZoneInfo(ZONES[found[1].lower()]) if found and found[1].lower() in ZONES else EAST


def own_page(text, own, year, month, name):
    """Pages that only name the opponent, and write their own points first."""
    there = zone(text)
    for row in games(text):
        if "other" not in row:
            continue
        other, away = opponent(row["other"][0])
        at, other = day(row["date"][0], year, month), name((other, row["other"][1]))
        if not at or not other or other == own:
            continue
        when, s = clock(row.get("time", ("",))[0], at), score(row["score"][0])
        when = when and when.replace(tzinfo=there).astimezone(EAST)
        mine = s and s[1:3]
        # A few pages write the winner's points first, and the letter says who that was
        if mine and (s[0] == "W" and mine[0] < mine[1] or s[0] == "L" and mine[0] > mine[1]):
            mine = mine[::-1]
        result = mine and (mine if away else mine[::-1])
        found = game(own if away else other, other if away else own, when or at, bool(when), result, s and extra(s[3], row.get("ot", ("",))[0]))
        yield {**found, "sure": True} if s and s[0] else found


def nhl(now, book):
    year = now.year - (now.month < 8)

    def read(title, text):
        # The games before the season stand in tables of the same kind, and don't count
        text = re.split(r'id="Regular[ _]season"', text, maxsplit=1)[-1]
        return two_teams(text, year, 8, lambda c: full(c[0], NHL), teams[title])

    teams = {f"{year}\u2013{(year + 1) % 100:02d} {team} season": team for team in NHL}
    pages = season_pages(book, list(teams), read, now)
    return merge([(teams[t], g) for t, g in pages.items()]), NHL


def mlb(now, book):
    def read(title, text):
        text = re.split(r'id="Game[ _]log"|id="Regular[ _]season[ _]game[ _]log"', text, maxsplit=1)[-1]
        return own_page(text, teams[title], now.year, 1, lambda c: full(c[0], MLB))

    teams = {f"{now.year} {team} season": team for team in MLB}
    pages = season_pages(book, list(teams), read, now)
    return merge([(teams[t], g) for t, g in pages.items()]), MLB


def pwhl(now, book):
    year = now.year - (now.month < 8)

    def read(title, text):
        return two_teams(re.split(r'id="Regular[ _]season"', text, maxsplit=1)[-1], year, 8, lambda c: c[0])

    pages = season_pages(book, [f"{year}\u2013{(year + 1) % 100:02d} PWHL season"], read, now)
    found = merge([("", g) for g in pages.values()])
    return found, sorted({t for g in found for t in (g["a"], g["b"])})


def college_titles(year, book):
    """The pages of the teams, from the links on the pages of their conferences."""
    has = book.setdefault("conferences", {})
    for title, number in edits([f"{year} {c.replace('_', ' ')} football season" for c in CONFERENCES]).items():
        if has.get(title, {}).get("r") == number:
            continue
        links, more = set(), {}
        while number:
            answer = wiki(action="query", titles=title, prop="links", pllimit="max", plnamespace=0, **more) or {}
            for p in answer.get("query", {}).get("pages", []):
                links.update(l["title"] for l in p.get("links", []) if re.fullmatch(rf"{year} (?!All-).+ football team", l["title"]))
            more = answer.get("continue")
            if not more:
                break
        has[title] = {"r": number, "links": sorted(links)}
    return sorted({l for title, one in has.items() if title.startswith(f"{year} ") for l in one["links"]})


def college(now, book):
    year = now.year - (now.month < 7)
    # Some pages link a team by another way of writing its title
    titles = {plain(t): t for t in college_titles(year, book)}
    titles = {t: titles[t] for t in sorted(titles)[:300]}

    def read(title, text):
        # The names are settled later, with all pages at hand. Here the team itself is "=", and another one its link and its name
        return own_page(text, "=", year, 7, lambda c: c[0] and plain(c[1]) + "|" + c[0])

    found = season_pages(book, list(titles.values()), read, now, whole=True)  # the names come from all games
    texts = {t: found[title] for t, title in titles.items()}
    # A team is called what the other pages call it
    calls = {}
    for g in (g for page_ in texts.values() for g in page_):
        link, name = next(x for x in (g["a"], g["b"]) if x != "=").split("|", 1)
        if link in titles:
            calls.setdefault(link, Counter())[name] += 1
    short = {t: calls[t].most_common(1)[0][0] if t in calls else re.sub(r"^\d+ | football team$", "", titles[t]) for t in titles}

    def named(own, x):
        link, name = ("", own) if x == "=" else x.split("|", 1)
        return short.get(link) or name

    pages = [(short[t], [{**g, "a": named(short[t], g["a"]), "b": named(short[t], g["b"])} for g in page_]) for t, page_ in texts.items()]
    merged = merge([(own, [g for g in page_ if g["a"] != g["b"]]) for own, page_ in pages])
    # The apps take 250 names, so the ones with the fewest games here go first
    most = Counter(t for g in merged for t in (g["a"], g["b"]))
    return merged, sorted(sorted({short[t] for t, title in titles.items() if book["pages"][title]["r"]}, key=lambda t: (-most[t], t))[:250])


def nfl(now, book):
    year = now.year - (now.month < 3)
    found = []
    names = {"WC": "Wild card", "DIV": "Divisional round", "CON": "Conference championship", "SB": "Super Bowl"}
    for g in csv.DictReader(io.StringIO(get(NFLVERSE).decode())):
        if g["season"] != str(year) or g["home_team"] not in NFL or g["away_team"] not in NFL:
            continue
        at = datetime.fromisoformat(g["gameday"]).replace(hour=12, tzinfo=EAST)
        timed = bool(re.fullmatch(r"\d\d:\d\d", g["gametime"]))
        if timed:
            at = at.replace(hour=int(g["gametime"][:2]), minute=int(g["gametime"][3:]))
        over = g["home_score"].isdigit() and g["away_score"].isdigit()
        found.append(game(NFL[g["away_team"]], NFL[g["home_team"]], at, timed, over and (int(g["away_score"]), int(g["home_score"])), "OT" if over and g["overtime"] == "1" else "", names.get(g["game_type"]) or "Week " + g["week"]))
    return found, sorted(NFL.values())


def formula1(now, book):
    def races(path):
        return json.loads(get(F1 + path) or b"{}").get("MRData", {}).get("RaceTable", {}).get("Races", [])

    def begins(r):
        return int(datetime.fromisoformat(f"{r['date']}T{r.get('time') or '12:00:00Z'}".replace("Z", "+00:00")).timestamp() * 1000)

    out = []
    for year in (now.year, now.year - 1):
        last = races(f"{year}/last/results.json")
        if last and last[0].get("Results"):
            r = last[0]
            book["shown"] = begins(r)
            out.append({"n": r["raceName"], "d": begins(r), "f": True, "y": int(r["season"]),
                        "top": [[f"{x['Driver']['givenName']} {x['Driver']['familyName']}", x["Constructor"]["name"], (x.get("Time") or {}).get("time") or x.get("status", "")] for x in r["Results"][:10]]})
            break
    all_ = [r for year in (now.year, now.year + 1) for r in races(f"{year}/races.json?limit=40")]
    book["starts"] = [begins(r) for r in all_]
    coming = [r for r in all_ if begins(r) > now.timestamp() * 1000]
    out += [{"n": r["raceName"], "d": begins(r), "y": int(r["season"])} for r in coming[:3]]
    return out


def trim(found, now):
    """The last days and the next ones, and for each team at least its last game and its next."""
    ms = now.timestamp() * 1000
    found = sorted((g for g in found if not ("x" in g and g["d"] > ms + 86_400_000)), key=lambda g: (g["d"], g["a"]))
    keep = {i for i, g in enumerate(found) if -BACK * 86_400_000 <= g["d"] - ms <= AHEAD * 86_400_000}
    last, following = {}, {}
    for i, g in enumerate(found):
        for team in (g["a"], g["b"]):
            if "x" in g and g["d"] > ms - TEAM_BACK * 86_400_000:
                last[team] = i
            elif "x" not in g and g["d"] > ms:
                following.setdefault(team, i)
    return [found[i] for i in sorted(keep | set(last.values()) | set(following.values()))]


def nfl_due(had, book, now):
    """About once an hour, and every time while a game that should be over has no result."""
    ms = now.timestamp() * 1000
    return ms - had["at"] > HOUR - 600_000 or any("x" not in g and 2.5 * HOUR < ms - g["d"] < 14 * HOUR for g in had.get("m", []))


def f1_due(had, book, now):
    """Twice a day, and after a race every half an hour until its result is there, for two days at most."""
    ms = now.timestamp() * 1000
    raced = max((s for s in book.get("starts", []) if s < ms), default=0)
    waits = raced > book.get("shown", 0) and 1.3 * HOUR < ms - raced < 48 * HOUR
    return ms - had["at"] > (HOUR / 2 if waits else 12 * HOUR) - 600_000


# What to read, in which months, and whether it's time to. Wikipedia is looked at every time, because that is one question or a few
LEAGUES = {
    "nfl": ("NFL", "nflverse", nfl, {9, 10, 11, 12, 1, 2}, nfl_due),
    "nhl": ("NHL", "Wikipedia", nhl, {10, 11, 12, 1, 2, 3, 4, 5, 6}, None),
    "mlb": ("MLB", "Wikipedia", mlb, {3, 4, 5, 6, 7, 8, 9, 10, 11}, None),
    "cfb": ("College football", "Wikipedia", college, {8, 9, 10, 11, 12, 1}, None),
    "pwhl": ("PWHL", "Wikipedia", pwhl, {11, 12, 1, 2, 3, 4, 5}, None),
    "f1": ("Formula 1", "Jolpica", formula1, set(range(1, 13)), f1_due),
}


def make(old, book, now, only=None):
    """Each league by itself: when one can't be read, what was there stays, with its age. Gives the scores, the book, and how many had trouble."""
    ms = int(now.timestamp() * 1000)
    book = json.loads(json.dumps(book)) if book.get("way") == WAY else {"way": WAY, "leagues": {}}
    out, troubles = {"v": 1, "way": WAY, "at": ms, "leagues": {}}, 0
    for key, (name, source, read, months, due) in LEAGUES.items():
        had = old.get("leagues", {}).get(key)
        list_ = "races" if key == "f1" else "m"
        own = book["leagues"].setdefault(key, {})
        new = None
        if (only is None or key in only) and now.month in months and (not had or not due or old.get("way") != WAY or due(had, own, now)):
            try:
                if key == "f1":
                    new = {"n": name, "from": source, "at": ms, "races": read(now, own)}
                else:
                    found, teams = read(now, own)
                    new = {"n": name, "from": source, "at": ms, "m": trim(found, now), "teams": teams}
                results = lambda l: sum("x" in g or "top" in g for g in l.get(list_, []))
                print(f"{key}: {len(new[list_])} to show, {results(new)} with a result")
                # Nothing at all where there was something means that the page looks different now
                if not new[list_] and had and had.get(list_):
                    raise ValueError("nothing could be read any more")
                # A league between two seasons may be empty
            except Exception as e:  # one broken league must not take the others with it
                troubles += 1
                new = None
                print(f"::warning::{key}: {type(e).__name__}: {e}")
        if new is None and had:
            new = had if key == "f1" else {**had, "m": trim(had.get("m", []), now)}
        if new:
            out["leagues"][key] = new
    return out, book, troubles


def worth_saving(old, old_book, new, book):
    """Not when only the minute is another one. But the times in the file stay true to an hour, and a service that is asked seldom isn't asked again too soon."""
    def content(scores):
        return {k: {**l, "at": 0} for k, l in scores.get("leagues", {}).items()}

    def waited(key):
        return new["leagues"][key]["at"] - old["leagues"][key]["at"]

    return old_book != book or content(old) != content(new) or any(waited(k) > (0 if k == "f1" else HOUR - 600_000) for k in new["leagues"])


def last_time(path):
    try:
        with open(path) as f:
            return json.load(f)
    except FileNotFoundError:
        return {}


if __name__ == "__main__":
    fresh = "all" in sys.argv[3:]
    before, known = ({} if fresh else last_time(os.path.join(sys.argv[1], name)) for name in ("scores.json", "pages.json"))
    start = datetime.now(timezone.utc).astimezone(EAST)
    result, learned, bad = make(before, known, start)
    print("troubles:", bad)
    if worth_saving(before, known, result, learned):
        for name, what in {"scores.json": result, "pages.json": learned}.items():
            with open(os.path.join(sys.argv[2], name), "w") as f:
                json.dump(what, f, ensure_ascii=False, separators=(",", ":"))
    else:
        print("nothing new")
    # Red only when nothing at all came for three hours, so that a mail from GitHub means something
    newest = max((l["at"] for l in result["leagues"].values()), default=0)
    sys.exit(1 if bad and start.timestamp() * 1000 - newest > 3 * HOUR else 0)
