# Clock
*A Material 3 Expressive clock app*

![Alarms, the timer keypad, Stopwatch, World Clock, a running timer and the alarm editor, across several themes](docs/screenshots.png)

App #2 in the suite. A real Compose app, not a mockup: it builds, installs and runs.

It is a recreation of the M3 Expressive research-concept clock, meaning the unshipped one from
Google's 46-study programme rather than Google Clock 8.8. Source renders and the measurements taken
off them are in `../clock-mockups/reference/concept/`.

Four tabs: Alarms · World Clock · Timers · Stopwatch. The concept has three (Alarms, Map, Settings)
and no stopwatch, so two of these are extrapolated.

## Translations

The app is translated by volunteers on Crowdin: **<https://crowdin.com/project/REPLACE-WITH-PROJECT-SLUG>**.
Pick your language, translate the strings that are still in English, and a pull request with your
work is opened automatically. You do not need to touch the code or know Git.

- The source text is English (`app/src/main/res/values/strings.xml`). Most strings have a short note
  for translators; read it, because words like "Cao" or "Sắc" in the widget editor are short labels
  whose meaning depends on context.
- Keep placeholders such as `%1$d` and `%1$s` exactly as they are. Do not translate product, licence
  or Android permission names.
- Weekday names, "Today" / "Tomorrow" and "5 minutes" are not translated here; the app takes them from
  the phone's own language data.
- By contributing a translation you agree that it is released under the project's MIT licence.

Translators who prefer GitHub can edit `app/src/main/res/values-<code>/strings.xml` directly and
open a pull request. A language does not have to be complete: anything missing shows in English.

## Licence

This project's own code is MIT. See [`LICENSE`](LICENSE).

It bundles two font binaries which are not MIT: Google Sans Flex and a ten-glyph subset of Noto Sans
Arabic, both under the SIL Open Font License 1.1. Their copyright notices, what was modified and
why, and the full licence text are in [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md) and
[`licenses/OFL-1.1.txt`](licenses/OFL-1.1.txt).

Google, Google Sans, Material, Android and Pixel are trademarks of Google LLC. This project is not
affiliated with, sponsored by or endorsed by Google. It is an independent recreation of a published
Material 3 Expressive concept design. The concept renders it was measured against are Google's
copyright and are not included here.
