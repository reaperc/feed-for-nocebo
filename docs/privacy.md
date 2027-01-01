# Privacy

[Back to the main page](../README.md)

## Permissions

| Permission | Why |
| --- | --- |
| Internet, network state | To load the feeds, and to know when you're on Wi-Fi |
| Display over other apps | To slide the feed over the home screen |
| Notifications | For alerts. Android only asks when you turn one on. |
| Read calendar | To show your next events in the Calendar widget, and to read today's out in the briefing. Android only asks when you turn on one of the two. Once you allow it, both can use it, and each has its own switch. The app doesn't save your events or send them anywhere. |
| Foreground service (also for media), wake lock | To keep a podcast, My radio, or the briefing playing while the feed is closed or the screen is off |
| Install unknown apps | To hand a new version to Android's installer when you tap **Update**. Android asks you to allow it the first time. You can leave it off and install new versions by hand. |

The app never asks for your location. Only Nocebo Launcher can connect to the feed.

While a link opens, the app shows a picture of the feed so that your home screen doesn't flash by. The picture is only kept in memory, and it's gone once you're back.

## What the app connects to

The app has no tracking, no analytics, and no server of its own. Your lists, notes, hidden words, calendar events, and reading recap stay on your phone. Any site it loads from sees your phone's internet address, like in a browser.

| What you use | Where it connects |
| --- | --- |
| Discover and News | Google |
| Sites, comics, and podcasts in *My feed* | The sites you add, and wherever they keep their pictures and episodes |
| YouTube channels and videos | YouTube. On Wi-Fi that includes videos that start by themselves. While you add a channel, the app may open its page out of sight, and YouTube can set cookies then. |
| Topics | Bing News gets the topic you typed |
| Learn my interests, if you turn it on | Bing News gets the topics it finds, like the ones you type yourself |
| Sharing a story to the app | The story's own site, to get its title and picture and to look for a feed. For a short link from Google, Google comes first. For a YouTube video, it's YouTube. |
| Looking for a podcast | Apple gets the name you typed |
| Following someone on Bluesky or Mastodon | Bluesky, or the Mastodon server that person is on. When you look for a name, Bluesky gets what you typed. Pictures come from wherever the service keeps them. |
| Following a project on GitHub | GitHub. When you look for a project, it gets what you typed. |
| Weather, once you type a town | Open-Meteo gets the town and its place on the map |
| Card of the day, once a day | NASA and Wikipedia |
| Sun and air widget | Open-Meteo gets your town's place on the map |
| Exchange rates widget | Frankfurter gets the currencies you picked |
| Word of the day widget, once a day | Wiktionary |
| Sports scores widget | SportScore gets the leagues you picked, the teams you follow there, and the name you type when you look for a team. OpenLigaDB gets the leagues it's asked for, which are some of the soccer ones. |
| Scores for the NFL, the NHL, MLB, college football, the PWHL, and Formula 1 | GitHub, for one small file on this project's page. It's the same file for everyone, so GitHub can't tell which leagues or teams you picked. |
| A notification with the final score, if you turn it on | The same places, in the background, around the time your team's game should be over |
| The button for a sport like golf or the UFC | Nothing until you tap it. Then Google gets the name of that sport. |
| TV shows widget | TVmaze gets which shows you picked, and the name you type when you look for one |
| A notification about a new episode, if you turn it on | TVmaze, in the background, about once a day and around the time an episode comes on |
| Earthquakes widget | The US Geological Survey. It sends the same list to everyone, and your phone picks out the ones near you, so it never learns your town. |
| Adding a city to World clocks | Nothing if what you typed is on your phone's own list of cities. Otherwise, Open-Meteo gets it. |
| Reading view and Read later | The article's own site. For a story from News, Google comes first, because only Google knows where the article is. |
| Looking up a word in the reading view | Wiktionary gets the word you held, or the word it comes from, like "run" for "running". It gets nothing about the story. |
| Translating a story or headlines, only when you download a language | Mozilla's public storage at Google Cloud (storage.googleapis.com). It sees your phone's internet address, the app's name, and which language files you download. It gets nothing about what you read. |
| A better voice, in the settings | Nothing until you tap it. Then your browser opens F-Droid. |
| My radio | The same places as when you open a saved article or play an episode yourself |
| Making an e-book | The sites of saved stories that aren't on your phone yet, and of their pictures. Nothing if you have them all. |
| Saving for offline, on Wi-Fi only | The same sites and podcasts that you added |
| Briefing | Open-Meteo for the weather, and the sites that you added |
| Home screen widget | The sites that you added, every hour or as often as you choose |
| Looking for a new version, once a day | GitHub |
| Updating, when you tap **Update** | GitHub, which sends the app file |

Sun and air, Exchange rates, Word of the day, Sports scores, TV shows, and Earthquakes only connect while you have them turned on. The app keeps each one's last answer on your phone, so there's something to show if the service doesn't answer.

You can turn off the card of the day, saving for offline, and the notice about new versions. With an alert on, the app also asks that website, topic, channel, or podcast every few hours in the background.

When the app reads something out loud, in the reading view, on My radio, or in the briefing, it uses a voice that works on your phone itself. The text isn't sent to a voice service.

A style code holds your colors, feed style, font, status bar, and a few other choices about the look, and nothing else. Your phone makes the code, and it only goes where you send it.

The home screen widget shows your stories to anyone who can see your home screen. It doesn't show your calendar. The briefing is put together on your phone each time, and nothing of it is kept.

**Learn my interests** counts the names in your Discover headlines and in the stories you open. Those counts stay on your phone, and **Start over** deletes them. They aren't in the backup, but the topics it found are, and so are the ones you removed.

To know where you stopped last time, the app remembers which stories were in *My feed*. To show the lock, it remembers for 45 days which stories were for subscribers. Both are only numbers made from the addresses, not the addresses themselves, and they stay on your phone.

Your highlights stay on your phone, with the title and address of their story, until you remove them. They only leave it when you share or copy them, save them as a file, or make a backup. Search only looks through what's already on your phone, so what you type isn't sent anywhere.

To help you pick a source to block, the app keeps the names and websites of up to 150 sources that were in your feed in the last 30 days. That list stays on your phone, and it isn't in the backup. The sources you block or give a break are, along with your hidden words and how each website opens.

Your phone translates stories and headlines by itself. The translator is part of the app, and it runs on a hidden page that has no way to reach the internet, so no text is sent anywhere. The languages you download stay on your phone until you delete them. The translation of a story is only kept in memory, and it's gone once you close the story. Translated headlines stay on your phone, 4,000 at most, so that each one is only done once. They go when you turn **Headlines in English** off. To find out what language a story is in, the app asks Android, which works that out on the phone too.

The e-book is a normal file in your Downloads. It stays there until you delete it, and it only goes somewhere else if you send it.

The reading view remembers where you stopped in a story. That stays on your phone, without the story's address, and it's forgotten after 60 days. Turning off **Keep your place** forgets it right away.

A backup file holds your settings, lists, folders, profiles, alerts, what you've lined up to play, highlights, notes, countdowns, clocks, currencies, leagues, teams, TV shows, and town in plain text, so anyone who opens it can read them. Your Google sign-in and your calendar events aren't in it.

## What Copy diagnostics holds

Your phone model, versions, app settings, counts, errors, times, which languages you last translated between, and how long the last headlines took. It has no account details, and it doesn't list your sites, notes, calendar events, or hidden words. It only goes to your clipboard, and you decide where to paste it.
