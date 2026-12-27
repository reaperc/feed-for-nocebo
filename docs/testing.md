# What has been tested

[Back to the main page](../README.md)

- **On a real phone:** the app runs on one Samsung phone. The swipe, Discover, the tab bar, the weather, *My feed* with its stories, YouTube videos, and the Update button have been seen working there. Version 35 also fixed two things on that phone: you can read the three-dot menu on News stories again, and the gray bars between the News sections are gone.
- **Only in tests so far:** the rest, such as the feed styles, the status bar looks, saving for offline, one card for the same news, the morning and night modes, My radio, style codes, dragging widgets, every widget except the weather, the way links open, podcasts, alerts, swiping a story, groups, feed lists, and backups. They pass in a simulated Android, but nobody has confirmed them on a phone yet.
- **In a simulated Android 15:** version 35 passes 204 tests. They cover the connection to Nocebo, swiping, refusing other apps, every tab, the options, the widgets and moving them, what My radio plays and skips, style codes with typos and nonsense in them, matching the same news, the morning and night modes, opening a link and coming back, readable words on every feed style in every color, a readable clock on glass, broken or hostile feeds and files, and what happens when a site doesn't answer.
- **On sample pages:** 24 separate scripts check version 35's pages, such as layout, feed styles, readable menus, ads, and loading more stories.
- **In this repository:** the code and tests are still version 27's, with 144 of those tests and 18 of the scripts.
- **Not seen yet:** a real ad card from Google, so the ad filter is based on how such cards are usually labeled. It's also not known whether My radio keeps going on every phone once the screen has been off for a while.

Reports from other phones are welcome. Please open an [issue](https://github.com/reaperc/feed-for-nocebo/issues).
