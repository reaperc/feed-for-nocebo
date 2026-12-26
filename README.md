<p align="center">
  <a href="../../releases/latest"><img src="docs/pictures/swipe.svg" width="100%" alt="Feed for Nocebo. Swipe right on your home screen, and a black news feed slides in."></a>
</p>

<h1 align="center">Feed for Nocebo</h1>

<p align="center">
  <b>The swipe-right news feed for <a href="https://github.com/Nocebo-Launcher/NoceboLauncher">Nocebo Launcher</a>.</b><br>
  Unofficial. Android 12 or newer. No root, Shizuku, or ADB.
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download</b></a> &nbsp;&nbsp; <a href="#install">Install</a> &nbsp;&nbsp; <a href="#before-you-sign-in-to-google">Before you sign in</a>
</p>

A Google app update in December 2026 took the feed away. This app brings it back, with room for your own sites too.

It's an adapted copy of [Nova Rediscovery Companion](https://github.com/FrontLines/nova-rediscovery-companion) by FrontLines and contributors, who did the original work. It isn't made or approved by Nocebo, Nova, or Google.

<br>

## Four tabs. One swipe.

**Discover** and **News** come from Google. **My feed** is yours. **Read later** waits for you.

<p align="center">
  <img src="docs/pictures/feed.svg" width="100%" alt="Two sample screens. Left: My feed with snow, a video, and a podcast. Right: an article in the reading view, read aloud.">
</p>

Fill My feed with up to 100 websites, YouTube channels, podcasts, and topics. It needs no sign-in.

Tap a story to read it on its own site, or in a clean reading view that can read it aloud. Swipe a story to the right to save it, or further to hide it.

Cards that Google labels as ads are left out. You can turn that off.

<br>

## Press play.

<p align="center">
  <img src="docs/pictures/play.svg" width="100%" alt="A sample video in the feed, and the podcast player under it.">
</p>

YouTube videos play right in the feed. Podcasts go on when you leave it.

<br>

## Black. Or 25 other ways.

<p align="center">
  <img src="docs/pictures/styles.svg" width="100%" alt="Twenty-one small sample feeds, each in the colors of one of the app's styles.">
</p>

AMOLED black from the start. These are 21 of the 26 color styles, and the other five take their colors from your wallpaper. Or pick your own.

<br>

## Glass. Or six other shapes.

<p align="center">
  <img src="docs/pictures/shapes.svg" width="100%" alt="One sample feed that changes through seven feed styles: Cards, Outlined, Bubbles, Glass, Big pictures, Tight list, and Lines between.">
</p>

Seven feed styles change the shape of your stories, and each one goes with every color. Switch them in the quick settings, right in the feed.

Glass goes to the edges of the screen. Your stories blur behind the tabs, the clock, and the bar at the bottom.

<br>

## The small things.

- **Links open from the feed.** It stays in view until the page is there, so your home screen shouldn't flash by.
- **A soft touch.** Buttons glow under your finger, and pictures and panels fade.
- **Snow and rain** fall behind the stories when they fall in your town.
- **Shake the phone** for a story you haven't opened.
- **Countdowns,** a picture of the day from NASA, and a monthly recap that stays on your phone.
- **Alerts** for new videos and episodes, only where you ask for them.
- **A backup file** that you keep, and lists from other feed readers (OPML).
- **One secret.** It rewards the impatient.

<sub>The pictures on this page are drawings of the app with made-up stories, not screenshots.</sub>

<br>

## Install

1. Uninstall **Nocebo Google Companion**. This app uses the same app ID, so both can't be installed.
2. Download the APK from [Releases](../../releases/latest) and install it.
3. Open **Feed for Nocebo** and tap **Allow** at "Display over other apps", at the top. If Android refuses, open the app's App info page, tap the three dots, choose **Allow restricted settings**, and try again.
4. In your phone's Settings > Apps, open **Nocebo Launcher** and tap **Force stop**, then press Home. Nocebo remembers the old companion until it restarts.
5. In Nocebo, turn on Settings > Home Screen > **Google Feed**, then swipe right on the home screen.

It starts on Google News. Tap **My feed** and then **+ Add a site or topic** to build your own.

**To update,** install the newest APK over the old one. Your settings stay. If the swipe stops working, force stop Nocebo Launcher once.

> [!IMPORTANT]
> **On version 10, 11, 12, or 13?** Please update. My feed can't show its stories in those versions.

## Before you sign in to Google

Signing in is optional. Only Discover needs it.

If you do sign in, you type your password on Google's own page, but that page is shown inside this unofficial app. The code doesn't read the password, and the sign-in cookies stay in the app's private storage on your phone. Still, any app that shows a web page this way could read what you type in it, so signing in means trusting the build you installed. You can read the code here and build it yourself.

The app tells Google that it is Chrome, because Google limits sign-in inside other apps. Google could block that or send you a security alert. Doing this, leaving out ads, and loading extra stories in the background may also go against Google's terms, so decide whether you're comfortable with that on your account.

If you'd rather not sign in here, choose **Google app** or **Browser** under **Tabs and swipes**. The swipe then opens Discover where you're already signed in.

## If something's off

- **The app says "Waiting for Nocebo":** force stop Nocebo again or restart the phone, then turn Google Feed off and on.
- **The feed stops after a while:** set the app's battery use to **Unrestricted**.
- **Discover stays empty:** see [Known limits](docs/limits.md).
- **Anything else:** open **Backup and help** in the app, tap **Copy Diagnostics**, and add the text to an [issue](../../issues). It has no account details and doesn't list your sites or hidden words.
- **To go back:** save a backup if you want to keep your lists, uninstall this app, and force stop Nocebo.

## What's been tested

It runs on one Samsung phone. The swipe, Discover, the tab bar, the weather, My feed with its stories, and YouTube videos have been seen working there.

The rest has only passed tests in a simulated Android. That includes what's new in versions 26 and 27, the feed styles, Glass at the edges, and the way links open, and also podcasts, alerts, story swipes, groups, and backups. [More about the tests](docs/testing.md). Reports from other phones are welcome.

## More

- [Privacy](docs/privacy.md): the permissions, and every place the app connects to. There's no tracking and no server of its own.
- [Known limits](docs/limits.md)
- [Tests](docs/testing.md)
- [Build it yourself](docs/build.md), and how it connects to Nocebo

## License

MIT. The original copyright notice is kept in [LICENSE](LICENSE). The APK also contains the Kotlin standard library, see [THIRD_PARTY.md](THIRD_PARTY.md), which also names the services that the app takes its data from.

Nocebo, Nova, Google, Discover, Google News, YouTube, Chrome, Android, Bing, Apple Podcasts, NASA, Wikipedia, and the other names here belong to their owners and are named here only to say what this app works with.
