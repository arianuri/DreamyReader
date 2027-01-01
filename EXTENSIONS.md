# Independent Over-the-Air (OTA) Extensions Guide

Starting with **Dreamy Reader v1.3.0**, extensions can be **installed and updated independently of the Android APK** directly from GitHub!

## How It Works

1. **`extensions/index.json`** — The store catalog listing every extension, its latest `version`, and a `schemaUrl` pointing to its JSON definition.
2. **`extensions/sites/<id>.json`** — The declarative site definition (`RemoteExtensionDef`).
3. **In-App Hot Reload** — When you open **Settings → Extensions & Sources → Store** and tap **Update** or **Install**:
   - The app downloads the JSON definition directly from GitHub (no APK download, no reinstall, no Android Unknown Sources prompt!).
   - Persists it to `filesDir/remote_extensions/<id>.json`.
   - Hot-registers it in `SourceRegistry` immediately, overriding older built-in versions when `remote.version >= builtin.version`.
   - You can revert any built-in extension back to its compiled version (or uninstall a remote-only extension) with **Reset/Remove**.

## Supported Engine Types

### 1. `type: "json_api"` (Generic REST JSON Sites)
Add **any** new REST JSON novel site by creating `extensions/sites/<id>.json` and adding it to `extensions/index.json` — **zero Kotlin / zero APK rebuild required**!
See [`extensions/sites/konkon_ink.json`](extensions/sites/konkon_ink.json) for a complete real-world example with:
- Parallel `latestUpdatesMapping` enrichment
- Base64 media URL templates (`{key_b64}`, `{key}`, `{width}`)
- Multi-volume paginated chapter lists
- Strict `is_locked` / `user_has_access` enforcement
- Deep-link host & path matching

### 2. `type: "html_ssr"` (Generic Server-Rendered HTML Sites)
Add **any** SSR HTML novel site (Laravel/Livewire, WordPress, custom Blade/Jinja/Rails templates) using declarative CSS selectors in `extensions/sites/<id>.json` — **zero Kotlin / zero APK rebuild required** once Dreamy Reader v1.5.0+ is installed!
See [`extensions/sites/novelroll.json`](extensions/sites/novelroll.json) for a complete real-world example with:
- Parallel paginated catalog scraping (`maxPages`, `concurrency`)
- Paginated table of contents with `chaptersReverseOrder`
- Clean `<article>` content extraction with `removeSelectors`
- Automatic filtering of unreleased/locked chapters (`lockedAttr`, `chapterLockedSelector`)
- Deep-link host & path matching

### 3. `type: "nextjs_rsc"` (Configurable Next.js RSC Sites)
Allows updating base URLs, paths, headers, User-Agent, and capabilities over the air for Dreamy Translations (see [`extensions/sites/dreamy_translations.json`](extensions/sites/dreamy_translations.json)) or compatible sites.

### 4. Custom Compiled Kotlin Extensions (`NovelSource`)
For sites with completely custom HTML/crypto protocols, you can still implement [`NovelSource`](app/src/main/kotlin/com/dreamyreader/app/extensions/NovelSource.kt) and register it in [`SourceRegistry.defaultRegistry()`](app/src/main/kotlin/com/dreamyreader/app/extensions/SourceRegistry.kt).

## Updating an Extension Without Updating the App

1. Edit `extensions/sites/<id>.json` on GitHub and bump `"version"` (e.g., `"1.1.0"` → `"1.2.0"`).
2. Bump the matching `"version"` in `extensions/index.json`.
3. In Dreamy Reader, go to **Settings → Extensions & Sources → Store**, tap **Refresh**, then tap **Update**. Done in under 1 second!
