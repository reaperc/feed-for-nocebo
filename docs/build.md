# Build it yourself

[Back to the main page](../README.md)

The code here is still version 27's, so an app you build from it won't have what newer versions added.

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
