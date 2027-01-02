# Build it yourself

[Back to the main page](../README.md)

The code here is version 4.9's. If Releases has a newer version, its code may not be here yet.

There is no Gradle project. `build.sh` builds the APK with Ubuntu's Android tools and the Kotlin compiler, and the top of the file lists what it needs.

```bash
TC=/path/to/jars KEYSTORE=/path/key.p12 KEYPASS_FILE=/path/pass ./build.sh /path/to/build out.apk
```

The page checks in `test` run with Node.js and the `jsdom` package:

```bash
npm install jsdom
node test/story-tools-check.js
```

Each one runs the same way and ends with "all passed", apart from `discover-cleanup-check.js`, `google-settings-check.js`, and `radio-button-check.js`, which only print what they find.

`test/FeedTest.java` holds the Android tests, written for JUnit 4 and Robolectric. `test/DownloadTest.java` is a small program of its own that checks how the app downloads files. There's no script for running either of them yet.

`shared-scores` holds the small program that makes the file with scores. A GitHub job runs it every 10 minutes, or as often as GitHub lets it start, and puts the file on the `scores` branch, where both apps read it.

A build signed with your own key can't install over the APK from Releases. Uninstall that one first.

## How it connects to Nocebo

This was read from Nocebo Launcher 1.0.7.7 and Nocebo Google Companion 1.0.2:

- Nocebo binds a service with the action `com.android.launcher3.WINDOW_OVERLAY` in the package `boo.noce.companion`.
- The service answers with the `amirz.aidlbridge.IBridge` interface, which hands over an `ILauncherOverlay`.
- Nocebo accepts a companion signed by someone else.

## Changes from the original project

- Connects to Nocebo Launcher instead of Nova, and refuses every other app.
- Release builds aren't debuggable, and web debugging, Android's own app backup, and insecure (http) content are off.
- Built-in Android parts replace the AndroidX and Material libraries.
- New icon, color styles, feed styles, tabs, story buttons, ad filter, options, and a different way to load more stories.
- *My feed*, Read later, the reading view, videos, podcasts, weather, alerts, and backups are new.
