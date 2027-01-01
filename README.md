# Dreamy Reader

A Material 3 Expressive Android web novel reader built with Kotlin, Jetpack Compose, Navigation 3, and a modular **`NovelSource` Extension Framework**.

## Features

- **Material 3 Expressive UI** — `MaterialExpressiveTheme`, `MotionScheme.expressive()`, floating rounded navigation dock, `LoadingIndicator`, `LinearWavyProgressIndicator`, `HorizontalFloatingToolbar` reader controls, dynamic Material You colors, and per-story adaptive accents.
- **Modular Extensions & GitHub-Hosted Store** — Built-in extensions for **Dreamy Translations** (`dreamy-translations.com`) and **Konkon** (`www.konkon.ink`), plus an in-app **Extension Store** powered directly by [`extensions/index.json`](extensions/index.json) on this GitHub repo.
- **Tri-State Tag & Genre Filtering** — Tap once to include, twice to exclude, with AND/OR matching, status filters, sorting, and live search.
- **Blacklist & Content Filters** — Hide or dim/mark blacklisted tags, genres, authors, or specific stories.
- **Library & Free-Only Update Notifications** — Reading categories, persistent latest-first chapter sorting, long-press multi-select to mark chapters read/unread, offline chapter caching, and background WorkManager checks that notify **only when new free chapters release**.
- **Illustrations Gallery** — Dedicated **Illustrations** tab on story pages (when supported by the source) with a full-screen swipeable, pinch-to-zoom viewer.
- **Immersive Reader** — 5 themes (Dreamy Cream, Soft Rose, Paper, Midnight, OLED), Serif/Sans/Mono fonts, size/spacing/margin sliders, in-memory LRU cache, and background next-chapter prefetching.
- **Respects Paywalls** — Only free, accessible chapters are displayed or cached.

## Built-in Extensions

| Extension | Site | Capabilities |
|---|---|---|
| **Dreamy Translations** (`dreamy_translations`) | `https://dreamy-translations.com` | Schedules, Illustrations, Story Accents, Recommendations, Free-only Alerts |
| **Konkon** (`konkon_ink`) | `https://www.konkon.ink` | 950+ catalog via public API, Genres/Tags, Multi-page chapter lists, Free-only Alerts |

## Extension Store Manifest

The in-app **Settings → Extensions & Sources → Store** tab fetches:

```text
https://raw.githubusercontent.com/arianuri/DreamyReader/main/extensions/index.json
```

You can also add custom GitHub raw manifest URLs directly inside the app. See [`EXTENSIONS.md`](EXTENSIONS.md) for how to build and register new site extensions.

## Automated Releases (GitHub Actions)

- **CI** ([`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)): Runs `testDebugUnitTest` and `assembleDebug` on every push and pull request to `main`.
- **Auto-Release** ([`.github/workflows/release.yml`](.github/workflows/release.yml)): Automatically runs unit tests, builds `app-release.apk`, generates release notes, and publishes a GitHub Release whenever a `v*` tag is pushed (or when triggered manually from **Actions → Release APK → Run workflow**).

## Building Locally

Requires **JDK 17+** (JDK 21 works) and Android SDK 37.

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```
