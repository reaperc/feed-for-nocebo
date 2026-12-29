# What has been tested

[Back to the main page](../README.md)

- **On a real phone:** the app runs on one Samsung phone. The swipe, Discover, the tab bar, the weather, *My feed* with its stories and its row of icons, YouTube videos, the reading view, the three-dot menu on News stories, and the Update button have been seen working there. So have dragging a widget, entering a style code, and My radio, which kept playing with the screen off.
- **Only in tests so far:** the rest, such as the briefing, following along with the voice, the home screen widget, *My feed* stories in Discover, having articles read aloud, the feed styles, the status bar looks, saving for offline, one card for the same news, the morning and night modes, My radio's buttons on the lock screen, what the widgets show (apart from the weather), the way links open, podcasts, alerts, swiping a story, groups, feed lists, and backups. They pass in a simulated Android, but nobody has confirmed them on a phone yet.
- **In a simulated Android 15:** version 4.1 passes 232 tests. They cover the connection to Nocebo, swiping, refusing other apps, every tab, the options, the widgets and moving them, what My radio plays and skips, style codes with typos and nonsense in them, matching the same news, the morning and night modes, opening a link and coming back, readable words on every feed style in every color, a readable clock on glass, broken or hostile feeds and files, and what happens when a site doesn't answer.
- **On sample pages:** 30 separate scripts check version 4.1's pages, such as layout, the row of icons, feed styles, readable menus and their corners, ads, loading more stories, and finding the article on pages that are built in different ways. One of them runs the reading view's code exactly the way the app does.
- **In this repository:** the code is version 4.1's, with all of those tests and scripts.
- **Not seen yet:** a real ad card from Google, so the ad filter is based on how such cards are usually labeled. It's also not known whether My radio keeps going on every phone once the screen has been off for a while.

Reports from other phones are welcome. Please open an [issue](https://github.com/reaperc/feed-for-nocebo/issues).
