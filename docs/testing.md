# What has been tested

[Back to the main page](../README.md)

- **On a real phone:** the app runs on one Samsung phone. The swipe, Discover, the tab bar, the weather, *My feed* with its stories and its row of icons, YouTube videos, and the Update button have been seen working there. So have dragging a widget, entering a style code, and My radio, which kept playing with the screen off. Version 35 also fixed two things on that phone: you can read the three-dot menu on News stories again, and the gray bars between the News sections are gone. Since version 37, the line around that menu is round at the corners too.
- **Only in tests so far:** the rest, such as the feed styles, the status bar looks, saving for offline, one card for the same news, the morning and night modes, My radio's buttons on the lock screen, what the widgets show (apart from the weather), the way links open, podcasts, alerts, swiping a story, groups, feed lists, and backups. They pass in a simulated Android, but nobody has confirmed them on a phone yet.
- **In a simulated Android 15:** version 37 passes 204 tests. They cover the connection to Nocebo, swiping, refusing other apps, every tab, the options, the widgets and moving them, what My radio plays and skips, style codes with typos and nonsense in them, matching the same news, the morning and night modes, opening a link and coming back, readable words on every feed style in every color, a readable clock on glass, broken or hostile feeds and files, and what happens when a site doesn't answer.
- **On sample pages:** 25 separate scripts check version 37's pages, such as layout, the row of icons, feed styles, readable menus and their corners, ads, and loading more stories.
- **In this repository:** the code is version 37's, with all of those tests and scripts.
- **Not seen yet:** a real ad card from Google, so the ad filter is based on how such cards are usually labeled. It's also not known whether My radio keeps going on every phone once the screen has been off for a while.

Reports from other phones are welcome. Please open an [issue](https://github.com/reaperc/feed-for-nocebo/issues).
