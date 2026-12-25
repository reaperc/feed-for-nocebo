# Feed for Nocebo (unofficial)

Swipe right on your [Nocebo Launcher](https://github.com/Nocebo-Launcher/NoceboLauncher) home screen and get your news feed back, with no root, Shizuku, or ADB.

A Google app update in December 2026 stopped the usual feed companion from working. This app takes its place and shows Google Discover or Google News from Google's own web pages.

It isn't made or approved by Nocebo, Nova, or Google. It is an adapted copy of [Nova Rediscovery Companion](https://github.com/FrontLines/nova-rediscovery-companion) by FrontLines and contributors, who did the original work.

## Features

- **Two feeds:** Discover and Google News, with tabs at the top. Google News works without signing in.
- **Two other ways to open Discover:** a swipe can open the Google app or your browser instead.
- **AMOLED black** by default, with light and system themes.
- **Short swipe** with three lengths to choose from.
- **More stories** load below the ones you have, without reloading the feed.
- **Share and hide buttons** on each story, and a list of words and sites you don't want to see.
- **Ads:** cards that Google labels as ads are left out. You can turn that off.
- **Options** for text size, pictures, spacing, full width, animations, and more.

## Install

You need Android 12 or newer and Nocebo Launcher.

1. Uninstall **Nocebo Google Companion**. This app uses the same app ID, so both can't be installed.
2. Download the APK from [Releases](../../releases) and install it.
3. Open **Feed for Nocebo** and tap **Allow** in step 1 (Display over other apps). If Android refuses, open the app's App info page, tap the three dots, choose **Allow restricted settings**, and try again.
4. In your phone's Settings > Apps, open **Nocebo Launcher** and tap **Force stop**, then press Home. Nocebo remembers the old companion until it restarts.
5. In Nocebo, turn on Settings > Home Screen > **Google Feed**, then swipe right on the home screen.

It starts on Google News. Step 5 in the app switches to Discover, which needs a Google sign-in.

**To update:** install the newest APK over the old one. Your settings stay. If the swipe stops working, force stop Nocebo Launcher once.

## Before you sign in to Google

Signing in is optional. Google News works without it.

If you do sign in, you type your password on Google's own page, but that page is shown inside this unofficial app. The code doesn't read the password, and the sign-in cookies stay in the app's private storage on your phone. Still, any app that shows a web page this way could read what you type in it, so signing in means trusting the build you installed. You can read the code here and build it yourself.

The app tells Google that it is Chrome, because Google limits sign-in inside other apps. Google could block that or send you a security alert. Doing this, leaving out ads, and loading extra stories in the background may also go against Google's terms, so decide whether you're comfortable with that on your account.

If you'd rather not sign in here, choose **Google app** or **Browser** in step 5. The swipe then opens Discover where you're already signed in.

## Permissions

| Permission | Why |
| --- | --- |
| Internet, network state | To load Google's pages |
| Display over other apps | To slide the feed over the home screen |

The app has no tracking, no analytics, and no server of its own. The feed loads from Google, and stories open in your browser. Your hidden words stay on your phone. Only Nocebo Launcher can connect to the feed.

## Known limits

- Google doesn't show Discover on its web page in every country or language. If it stays empty, look for "Show Discover on home page" in Google's settings (there's a button in step 5), or use Google News, the Google app, or Browser.
- Google gives about ten stories per load and often repeats them, so sometimes there are no new ones to add.
- Google's three-dot menu is missing on stories that were added later.
- The ad filter only knows cards that Google labels as ads in English or Japanese, or that link through Google's ad servers.
- The app depends on Google's page layout and on how Nocebo finds its companion. An update to either can break it.

## If it doesn't work

- **Step 3 says "Waiting for Nocebo":** force stop Nocebo again or restart the phone, then turn Google Feed off and on.
- **The feed stops after a while:** set the app's battery use to **Unrestricted**.
- **Anything else:** tap **Copy Diagnostics** in the app and add the text to an [issue](../../issues). It holds your phone model, versions, language, app settings, and connection times. It has no account details and doesn't list your hidden words.
- **To go back:** uninstall this app and force stop Nocebo.

## What has been tested

- **On a real phone:** earlier versions, up to 7, ran on one Samsung phone. The swipe works there, and so does Discover in the black feed. Version 8 hasn't been tried on a phone yet, so how its new motion feels is unknown.
- **In a simulated Android 15:** 30 tests cover connecting to Nocebo, swiping, refusing other apps, links, sharing, hiding, options, and the bounce at the ends of the feed.
- **On sample pages:** separate checks cover the page scripts, such as layout, ads, and loading more stories.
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

`test/FeedTest.java` holds the Android tests, written for JUnit 4 and Robolectric. There's no script for running them yet.

A build signed with your own key can't install over the APK from Releases. Uninstall that one first.

## Changes from the original project

- Connects to Nocebo Launcher instead of Nova, and refuses every other app.
- Release builds aren't debuggable, and web debugging, backup, and insecure (http) content are off.
- Built-in Android parts replace the AndroidX and Material libraries.
- New icon, black theme, tabs, share and hide buttons, ad filter, options, and a different way to load more stories.

## License

MIT. The original copyright notice is kept in [LICENSE](LICENSE). The APK also contains the Kotlin standard library, see [THIRD_PARTY.md](THIRD_PARTY.md).

Nocebo, Nova, Google, Discover, Google News, Chrome, and Android belong to their owners and are named here only to say what this app works with.
