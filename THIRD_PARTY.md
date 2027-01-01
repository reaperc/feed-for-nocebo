# Third-party code and data

## Code

- **Nova Rediscovery Companion** ([FrontLines/nova-rediscovery-companion](https://github.com/FrontLines/nova-rediscovery-companion), v1.0.3). This app is an adapted copy. MIT License, Copyright (c) 2026 Nova Rediscovery Companion Contributors. Full text: [LICENSE](LICENSE).
- **Kotlin standard library** 1.9.24, by JetBrains s.r.o. and the Kotlin Programming Language contributors. It isn't in this source tree, but the APK files contain it. Apache License 2.0. Full text: [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).
- **Bergamot translator** 0.4.9 ([browsermt/bergamot-translator](https://github.com/browsermt/bergamot-translator)), by the Bergamot project, Mozilla, and the makers of Marian. It translates stories in the reading view and headlines on *My feed*. `app/src/main/assets/translate/engine.js` and `engine.wasm` are the unchanged files `bergamot-translator-worker.js` and `bergamot-translator-worker.wasm` from the npm package `@browsermt/bergamot-translator`. Mozilla Public License 2.0. Full text: [licenses/MPL-2.0.txt](licenses/MPL-2.0.txt).

The files under `app/src/main/aidl` only declare the names and calls that Nocebo Launcher uses to talk to a feed app.

`app/src/std` holds one small class that was written for this app. It takes the place of a class with the same name in Kotlin's library, which this build can't turn into Android code.

## Data and pictures

None of this is in the source code or the APK. The app loads it while you use it.

- **Weather, sunrise, sunset, UV, and city search:** [Open-Meteo](https://open-meteo.com/), under CC BY 4.0.
- **Air quality:** the [Copernicus Atmosphere Monitoring Service](https://atmosphere.copernicus.eu/), through Open-Meteo.
- **Exchange rates:** [Frankfurter](https://frankfurter.dev/).
- **Word of the day, and what a word means in the reading view:** [Wiktionary](https://en.wiktionary.org/), under CC BY-SA 4.0. The app shortens the meanings.
- **Languages for the translator:** [Mozilla's translation models](https://github.com/mozilla/translations), under the Mozilla Public License 2.0. `app/src/main/assets/translate/languages.json` lists their addresses, sizes, and checksums.
- **Sports scores:** [SportScore](https://sportscore.com/), linked wherever its scores show, and [OpenLigaDB](https://www.openligadb.de/), under the [Open Database License 1.0](https://opendatacommons.org/licenses/odbl/1-0/). The NFL, the NHL, MLB, college football, the PWHL, and Formula 1 come from a small file that [a job in this project](.github/workflows/scores.yml) puts together every hour. In it, NFL games are from [nflverse](https://github.com/nflverse/nflverse-data), under CC BY 4.0, Formula 1 is from [Jolpica](https://github.com/jolpica/jolpica-f1), under CC BY-NC-SA 4.0, and the others are from [Wikipedia](https://en.wikipedia.org/), under CC BY-SA 4.0.
- **TV shows, their pictures, and when episodes come:** [TVmaze](https://www.tvmaze.com/), under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The widget names it and links to it.
- **Posts:** the public feeds that [Bluesky](https://bsky.app/) and [Mastodon](https://joinmastodon.org/) servers offer for each public profile.
- **New releases:** the public feed that [GitHub](https://github.com/) offers for each project.
- **Earthquakes:** the [US Geological Survey](https://earthquake.usgs.gov/).
- **On this day:** [Wikipedia](https://en.wikipedia.org/), under CC BY-SA 4.0.
- **Picture of the day:** [NASA](https://science.nasa.gov/). Many of these pictures belong to their photographers. The card names the owner and links to NASA's page.
- **Topics:** [Bing News](https://www.bing.com/news), whose feeds are for personal, non-commercial reading. Each story names its publisher.
- **Finding podcasts:** Apple's podcast search.
- **Videos:** YouTube's own player, unchanged.

Stories, videos, and episodes belong to the people who published them.

The pictures in `docs/pictures` were drawn for this project. Their letters are drawn from [Inter](https://rsms.me/inter/), under the SIL Open Font License 1.1.
