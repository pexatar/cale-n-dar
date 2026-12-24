<p align="center">
  <img src="docs/images/cover.png" width="100%" alt="cale(N)dar: a dot-matrix calendar for Android">
</p>

<p align="center">
  <a href="https://github.com/pexatar/cale-n-dar/releases/latest"><img src="https://img.shields.io/badge/Download-APK-D71920?style=for-the-badge&logo=android&logoColor=white&labelColor=000000" alt="Download the APK"></a>
</p>

<p align="center">
  <a href="https://github.com/pexatar/cale-n-dar/releases"><img src="https://img.shields.io/github/v/release/pexatar/cale-n-dar?style=flat-square&label=release&labelColor=000000&color=3D3D42" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-14%2B-3D3D42?style=flat-square&labelColor=000000" alt="Android 14 or later">
  <img src="https://img.shields.io/badge/Kotlin-2.5-3D3D42?style=flat-square&labelColor=000000" alt="Kotlin 2.5">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-3D3D42?style=flat-square&labelColor=000000" alt="Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT--0-3D3D42?style=flat-square&labelColor=000000" alt="License: MIT-0"></a>
  <img src="https://img.shields.io/badge/languages-EN%20%C2%B7%20IT-3D3D42?style=flat-square&labelColor=000000" alt="English and Italian">
</p>

<p align="center">
  Monochrome, one red accent, no clutter. Inspired by Nothing OS, built on the calendars already on your phone.<br>
  <b>No account to create, no backend, no analytics, no <code>INTERNET</code> permission.</b>
</p>

<p align="center">
  <a href="#features">Features</a> &nbsp;·&nbsp; <a href="#widgets">Widgets</a> &nbsp;·&nbsp; <a href="#under-the-hood">Under the hood</a> &nbsp;·&nbsp; <a href="#building">Building</a> &nbsp;·&nbsp; <a href="#privacy">Privacy</a> &nbsp;·&nbsp; <a href="#license">License</a>
</p>

<br>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="docs/images/phone-month.png" alt="Month view"><br><b>Month</b><br><sub>Titles in the grid</sub></td>
    <td align="center" width="33%"><img src="docs/images/phone-month-day.png" alt="Collapsed month with the day summary"><br><b>Day summary</b><br><sub>Swipe up to collapse the month</sub></td>
    <td align="center" width="33%"><img src="docs/images/phone-week.png" alt="Week view"><br><b>Week</b><br><sub>Pinch to zoom the hours</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/phone-agenda.png" alt="Agenda"><br><b>Agenda</b><br><sub>Only the days that matter</sub></td>
    <td align="center"><img src="docs/images/phone-editor.png" alt="Event editor"><br><b>Editor</b><br><sub>Times you can read at a glance</sub></td>
    <td align="center"><img src="docs/images/phone-week-light.png" alt="Week view in the light theme"><br><b>Light theme</b><br><sub>Follows the system</sub></td>
  </tr>
</table>

## Features

<table>
  <tr><td nowrap><b>Five views</b></td><td width="100%">Month, week, day, agenda and year, plus full-text search</td></tr>
  <tr><td nowrap><b>Pinch to zoom</b></td><td width="100%">On the hour grid, with the hour under your fingers held in place</td></tr>
  <tr><td nowrap><b>Recurring events, done right</b></td><td width="100%">Edit or delete <i>this one</i>, <i>this and following</i> or <i>all</i>, even in series with modified or deleted occurrences</td></tr>
  <tr><td nowrap><b>Rich events</b></td><td width="100%">Multiple reminders, colours from the account palette, location suggestions, duplicate</td></tr>
  <tr><td nowrap><b>Undo</b></td><td width="100%">A dot-matrix countdown after every deletion</td></tr>
  <tr><td nowrap><b>Accessible</b></td><td width="100%">TalkBack labels and custom actions for every gesture, text up to 200%, contrast checked by tests</td></tr>
  <tr><td nowrap><b>At home on your phone</b></td><td width="100%">Dark and light themes, 12/24-hour clock and first day of the week follow the device</td></tr>
  <tr><td nowrap><b>One more thing</b></td><td width="100%"><i>Some days are worth holding on to. Today, for instance.</i></td></tr>
</table>

## Widgets

<p align="center">
  <img src="docs/images/widgets.png" width="100%" alt="Agenda and month widgets, dark and light">
</p>

Agenda and month, resizable, in both themes. On Android 15 and later the widget picker shows a live preview.

## Under the hood

<table>
  <tr><td nowrap><b>Language and build</b></td><td width="100%">Kotlin 2.5, Android Gradle Plugin 9.5, version catalog, configuration cache</td></tr>
  <tr><td nowrap><b>UI</b></td><td width="100%">Jetpack Compose, with a custom design system on top of Material 3</td></tr>
  <tr><td nowrap><b>Widgets</b></td><td width="100%">Glance</td></tr>
  <tr><td nowrap><b>Background work</b></td><td width="100%">WorkManager with content URI triggers</td></tr>
  <tr><td nowrap><b>Data</b></td><td width="100%"><code>CalendarContract</code>, the Android calendar provider; no local database</td></tr>
  <tr><td nowrap><b>Tests</b></td><td width="100%">JUnit 4, Robolectric with native graphics, Compose UI tests</td></tr>
  <tr><td nowrap><b>SDK</b></td><td width="100%"><code>minSdk</code> 34 (Android 14), <code>targetSdk</code> 37</td></tr>
</table>

Single module, single activity, one `ViewModel`, unidirectional data flow. Screens are split into a stateful entry point and a stateless
composable, so that every state can be rendered in a test.

```
app/src/main/java/it/progetti/calendario/
├── data/       provider access, recurrence rules, preferences
├── ui/         one package per screen, shared components, theme and design tokens
├── widget/     Glance widgets, updates and previews
└── game/       a small easter egg
```

<details>
<summary><b>Design decisions worth knowing about</b></summary>
<br>

- **The provider is the single source of truth.** The repository exposes `Flow`s driven by a `ContentObserver`; nothing is cached, so
  changes made elsewhere show up on their own.
- **Writes are atomic and minimal.** Each edit is one `applyBatch` that touches only the columns that changed since the form was opened,
  and returns an explicit result (`DONE`, `FAILED`, `GONE`).
- **Series with touched occurrences are rebuilt.** Exceptions are bound to their original start time, so moving the series under them
  would orphan them. `SeriesMove` computes the new series, its `EXDATE`s and the detached events in wall-clock time.
- **Deletion is deferred.** The event disappears at once, but the provider is only written when the undo window closes, so undo never has
  to recreate anything.
- **Zoom does not recompose.** The hour height is read only in the layout and draw phases, and scroll and height change in the same forced
  remeasure, before the frame is drawn.
- **Design tokens** (`ui/theme/Tokens.kt`) hold every colour, size and radius used by the app and the widgets.

</details>

<details>
<summary><b>How it is tested</b></summary>
<br>

The suite runs entirely on the JVM, no device needed. Besides unit tests for recurrence and layout logic, it includes:

- **Flow tests** that drive the real UI against an in-memory calendar provider with transactional batches and failure injection
- **An inventory of rendered screens** in both themes, at 12 and 24 hours and at several font scales, for before/after pixel comparison
- **Accessibility tests**: spoken labels, no unnamed clickable element in any screen, contrast ratios, no clipped numbers at 200% text

Even the artwork on this page is rendered by the test suite, with the app's own typeface and palette: see `ReadmeScreenshotsTest` and
`ReadmeArtTest`.

</details>

## Building

Requires JDK 17 and the Android SDK (platform 37.2, build tools 37.0.0). Android Studio is optional.

```sh
./gradlew assembleDebug        # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # full test suite
./gradlew lintRelease
```

Release builds need your own signing key: see [`keystore/README.txt`](keystore/README.txt). `tools/release.ps1` is the author's release
script and pins the author's certificate fingerprint; change it if you use it.

## Privacy

Events never leave the calendar provider, which syncs them with your account as usual. The only data handed to another service is the text
typed in the location field, sent to Android's `Geocoder` to suggest addresses.

The app requests `READ_CALENDAR` and `WRITE_CALENDAR`. The other manifest entries (`WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`,
`ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`) are merged in by WorkManager.

## License

[MIT No Attribution](LICENSE) (MIT-0): use, change, sell or redistribute the code for any purpose, with no conditions and no credit required.

Third-party assets keep their own licenses: the [Doto](https://github.com/oliverlalan/Doto) typeface is under the SIL Open Font License 1.1
(see [`licenses/`](licenses)), and the "duplicate" icon comes from Google's Material Icons, Apache License 2.0.

## Notes

- Code comments and test names are in Italian. Some refer to `docs/piano.md` and `docs/bibbia-grafica.md`, internal notes that are not
  published.
- This is a snapshot of a personal project, updated release by release in spare time. Feedback is welcome; support is not guaranteed.
- Not affiliated with or endorsed by Nothing Technology or Google. All trademarks belong to their owners.
- Built with the help of [Claude Code](https://claude.com/claude-code).
