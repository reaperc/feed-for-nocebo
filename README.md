# Feed for Nocebo (unofficial)

Swipe right on your [Nocebo Launcher](https://github.com/Nocebo-Launcher/NoceboLauncher) home screen and get your news feed back, with no root, Shizuku, or ADB.

A Google app update in December 2026 stopped the usual feed companion from working. This app takes its place. It shows Google Discover or Google News from Google's own web pages, and a feed of your own with the sites, YouTube channels, podcasts, and topics you pick.

It isn't made or approved by Nocebo, Nova, or Google. It is an adapted copy of [Nova Rediscovery Companion](https://github.com/FrontLines/nova-rediscovery-companion) by FrontLines and contributors, who did the original work.

## Features

**The feed**

- **Four tabs:** Discover, News (Google News), My feed, and Read later. You choose their order, and they hide while you scroll. Only Discover needs a Google sign-in.
- **Two other ways to open Discover:** a swipe can open the Google app or your browser instead.
- **More stories** load below the ones you have. If Google sends none, Discover shows the ones it kept.
- **Share, save, and hide buttons** on each story, and a list of words and sites you don't want to see. You can also swipe a story to the right: a short swipe saves it, and a longer one hides it.
- **Ads:** cards that Google labels as ads are left out. You can turn that off.

**My feed, with no sign-in**

- **Up to 100 websites, YouTube channels, podcasts, and topics,** in groups if you like. You can bring in a list from another feed reader (OPML) and save yours the same way.
- **YouTube videos** play in the feed, in YouTube's own player. On Wi-Fi they start by themselves without sound, and you can change that.
- **Podcasts** have a player at the bottom of the feed, which goes on when the feed closes.
- **Alerts** for new videos and episodes. They're off until you turn one on.
- **On top, if you want it:** a card of the day from NASA and Wikipedia, countdowns, and a monthly recap that stays on your phone.

**Reading**

- **Read later** keeps a story and its text for when you have no connection.
- **A reading view** shows an article as plain text and pictures, and can read it aloud with your phone's own voice.
- **Search** looks through My feed and Read later. Stories you've opened are dimmed.

**Look**

- **AMOLED black** by default, with 25 other styles. Some use your phone's own colors, and you can also pick your own. The app adjusts them so that text stays readable.
- **Weather** for a town you type, with snow or rain behind the stories when it falls there.
- **Options** for the swipe length, text size, letters, pictures, spacing, and animations, with a search box to find them.

**And also**

- **Backup** of your sites, options, and saved stories, to a file you choose.
- **Surprise me:** shake the phone for a story you haven't opened.
- **One small secret,** which this page won't give away.

## Install

You need Android 12 or newer and Nocebo Launcher.

1. Uninstall **Nocebo Google Companion**. This app uses the same app ID, so both can't be installed.
2. Download the APK from [Releases](../../releases) and install it.
3. Open **Feed for Nocebo** and tap **Allow** at "Display over other apps", at the top. If Android refuses, open the app's App info page, tap the three dots, choose **Allow restricted settings**, and try again.
4. In your phone's Settings > Apps, open **Nocebo Launcher** and tap **Force stop**, then press Home. Nocebo remembers the old companion until it restarts.
5. In Nocebo, turn on Settings > Home Screen > **Google Feed**, then swipe right on the home screen.

It starts on Google News. Tap **Discover** at the top of the feed to switch, which needs a Google sign-in. Tap **My feed** and then **+ Add a site or topic** to build your own.

The app's settings are a short list of pages. What a swipe opens is under **Tabs and swipes**.

**To update:** install the newest APK over the old one. Your settings stay. If the swipe stops working, force stop Nocebo Launcher once. From version 17 on, the app shows a line when a newer version is here. It never downloads or installs anything by itself.

**Versions 10 to 13:** My feed can't show its stories there. Please update.

## Before you sign in to Google

Signing in is optional. Google News works without it.

If you do sign in, you type your password on Google's own page, but that page is shown inside this unofficial app. The code doesn't read the password, and the sign-in cookies stay in the app's private storage on your phone. Still, any app that shows a web page this way could read what you type in it, so signing in means trusting the build you installed. You can read the code here and build it yourself.

The app tells Google that it is Chrome, because Google limits sign-in inside other apps. Google could block that or send you a security alert. Doing this, leaving out ads, and loading extra stories in the background may also go against Google's terms, so decide whether you're comfortable with that on your account.

If you'd rather not sign in here, choose **Google app** or **Browser** under **Tabs and swipes**. The swipe then opens Discover where you're already signed in.

## Permissions

| Permission | Why |
| --- | --- |
| Internet, network state | To load the feeds, and to know when you're on Wi-Fi |
| Display over other apps | To slide the feed over the home screen |
| Notifications | For alerts. Android only asks when you turn one on. |
| Foreground service (also for media), wake lock | For a podcast that goes on while the feed is closed or the screen is off |

The app doesn't ask for your location. Only Nocebo Launcher can connect to the feed.

## What the app connects to

The app has no tracking, no analytics, and no server of its own. Your lists, hidden words, and reading recap stay on your phone. Any site it loads from sees your phone's internet address, like in a browser.

| What you use | Where it connects |
| --- | --- |
| Discover and News | Google |
| Sites, comics, and podcasts in My feed | The sites you add, and wherever they keep their pictures and episodes |
| YouTube channels and videos | YouTube. On Wi-Fi that includes videos that start by themselves. While you add a channel, the app may open its page out of sight, and YouTube can set cookies then. |
| Topics | Bing News gets the topic you typed |
| Looking for a podcast | Apple gets the name you typed |
| Weather, once you type a town | Open-Meteo gets the town and its place on the map |
| Card of the day, once a day | NASA and Wikipedia |
| Reading view and Read later | The article's own site |
| Notice about new versions, about once a week | GitHub |

You can turn off the card of the day and the notice about new versions. With an alert on, the app also asks those channels and shows every few hours in the background.

A backup file holds your lists in plain text, without your Google sign-in. Anyone who opens it can read them.

## Known limits

- Google doesn't show Discover on its web page in every country or language. If it stays empty, look for "Show Discover on home page" in Google's settings (there's a button under **Tabs and swipes**), or use News, the Google app, or Browser.
- Google gives about ten stories per load and often repeats them, so sometimes there are no new ones to add. The app also limits how often it asks.
- Google's three-dot menu is missing on stories that were added later.
- The ad filter only knows cards that Google labels as ads in English or Japanese, or that link through Google's ad servers.
- Some websites have no feed of their own (RSS or Atom), and then they can't be added. Reddit can't be added either.
- Some videos only play on YouTube itself, because their owner chose that. YouTube's ads stay in its player.
- The reading view doesn't get around paywalls or sites that refuse it.
- Keep a backup of your lists. In an earlier version, one phone lost its sites and options once, and the cause was never found. Since version 18 the app keeps a spare copy of the site list.
- Android decides when the app may look for new videos and episodes, so an alert can come hours late.
- The app depends on Google's page layout and on how Nocebo finds its companion. An update to either can break it.

## If it doesn't work

- **The app says "Waiting for Nocebo":** force stop Nocebo again or restart the phone, then turn Google Feed off and on.
- **The feed stops after a while:** set the app's battery use to **Unrestricted**.
- **Anything else:** open **Backup and help** in the app, tap **Copy Diagnostics**, and add the text to an [issue](../../issues). It holds your phone model, versions, app settings, counts, errors, and times. It has no account details and doesn't list your sites or hidden words.
- **Before you uninstall:** save a backup under **Backup and help** if you want to keep your lists.
- **To go back:** uninstall this app and force stop Nocebo.

## What has been tested

- **On a real phone:** the app runs on one Samsung phone. The swipe, Discover, the tab bar, the weather, My feed with its stories, and YouTube videos have been seen working there.
- **Only in tests so far:** the rest, such as podcasts, alerts, swiping a story, groups, feed lists, and backups. They pass in a simulated Android, but nobody has confirmed them on a phone yet.
- **In a simulated Android 15:** 135 tests cover the connection to Nocebo, swiping, refusing other apps, every tab, the options, broken or hostile feeds and files, and what happens when a site doesn't answer.
- **On sample pages:** 16 separate scripts check the pages, such as layout, ads, and loading more stories.
- **Not seen yet:** a real ad card from Google, so the ad filter is based on how such cards are usually labeled.

Reports from other phones are welcome.

## How it connects to Nocebo

This was read from Nocebo Launcher 1.0.7.7 and Nocebo Google Companion 1.0.2:

- Nocebo binds a service with the action `com.android.launcher3.WINDOW_OVERLAY` in the package `boo.noce.companion`.
- The service answers with the `amirz.aidlbridge.IBridge` interface, which hands over an `ILauncherOverlay`.
- Nocebo accepts a companion signed by someone else.

## Build

There is no Gradle project. `build.sh` builds the APK with Ubuntu's Android tools and the Kotlin compiler, and the top of the file lists what it needs.

```bash
TC=/path/to/jars KEYSTORE=/path/key.p12 KEYPASS_FILE=/path/pass ./build.sh /path/to/build out.apk
```

The page checks in `test` run with Node.js and the `jsdom` package:

```bash
npm install jsdom
node test/story-tools-check.js
```

Each one runs the same way and ends with "all passed", apart from `discover-cleanup-check.js` and `google-settings-check.js`, which only print what they find.

`test/FeedTest.java` holds the Android tests, written for JUnit 4 and Robolectric. There's no script for running them yet.

A build signed with your own key can't install over the APK from Releases. Uninstall that one first.

## Changes from the original project

- Connects to Nocebo Launcher instead of Nova, and refuses every other app.
- Release builds aren't debuggable, and web debugging, Android's own app backup, and insecure (http) content are off.
- Built-in Android parts replace the AndroidX and Material libraries.
- New icon, styles, tabs, story buttons, ad filter, options, and a different way to load more stories.
- My feed, Read later, the reading view, videos, podcasts, weather, alerts, and backups are new.

## License

MIT. The original copyright notice is kept in [LICENSE](LICENSE). The APK also contains the Kotlin standard library, see [THIRD_PARTY.md](THIRD_PARTY.md), which also names the services that the app takes its data from.

Nocebo, Nova, Google, Discover, Google News, YouTube, Chrome, Android, Bing, Apple Podcasts, NASA, Wikipedia, and the other names here belong to their owners and are named here only to say what this app works with.
