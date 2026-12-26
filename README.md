# QwenWork AI — Credits Usage Tracker (Android)

**🌐 English · [فارسی](README_FA.md)**

A native **Android** app (Kotlin + Material 3) that reads **your real QwenWork account's** credit
balance, received credits, consumed credits and full usage history — by signing in to
`qwenwork.ai` **inside the app** and reusing that authenticated session.

It is **not** a static HTML wrapper and **not** a fake dashboard: every number on screen is scraped
live from the logged-in usage page and stored locally for trends.

![Platform](https://img.shields.io/badge/platform-Android-green)
![minSdk](https://img.shields.io/badge/minSdk-26-orange)
![targetSdk](https://img.shields.io/badge/targetSdk-34-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-purple)
![License](https://img.shields.io/badge/license-MIT-lightgrey)
[![Build & Release APK](https://github.com/Aminiow/Android-QwenWorkAi-Credits-Usage-Tracker/actions/workflows/build-release.yml/badge.svg)](https://github.com/Aminiow/Android-QwenWorkAi-Credits-Usage-Tracker/actions/workflows/build-release.yml)

---

## Download

Grab the latest signed-debug APK from the **[Releases](../../releases)** page
(current release: **v3**). Requires **Android 8.0 (API 26)** or newer.

> The APK is a *debug* build (auto-signed with the Android debug key) so it installs directly.
> CI rebuilds and re-publishes it automatically on every `v*` tag — see [CI / automated release](#ci--automated-release).

---

## Why a WebView (and not a direct API call)

The usage page (`https://qwenwork.ai/app/settings/usage`) is a JavaScript single-page app guarded by
Alibaba risk-control scripts (baxia / fireye / Sufei). A plain HTTP request to its data API is almost
always blocked or returns an empty shell. The resilient approach — the one this app uses — is:

1. Open the page in a `WebView` with cookies + DOM storage enabled.
2. You sign in once through the **official** website flow (Google / email / verification code).
3. After the page renders, a small injected script reads the **visible** values from the DOM.
4. The numbers are parsed, de-duplicated and saved locally; the native UI shows them.

The app never asks for your password, never stores it, and never bypasses login, CAPTCHA or any
security step.

---

## Features

| Area | What you get |
|------|--------------|
| **Login** | Real QwenWork site in a WebView, Google account chooser support, automatic login detection, session persists across launches, logout. |
| **Dashboard** | **Available** balance (live, authoritative) as the hero number, **Used today** and **Used last 7 days** (accurate), **Received / Spent** from the captured history (clearly labelled), plan, last sync, credit buckets and recent activity — plus an honest reconciliation note (QwenWork's daily credits expire unused, so `Received − Spent` need not equal `Available`). |
| **Statistics** | Balance-over-time trend, daily & monthly consumed bars, breakdown by source — drawn with custom `Canvas` views (no chart library). |
| **History** | Searchable + filterable ledger (All / Received / Used chips, text search, From/To date range) over a **de-duplicated** store. |
| **Account** | Account info, login status, stored record count, refresh, open settings, logout, clear stored data. |
| **Settings** | Light / Dark / System theme, English / Persian (RTL), auto-refresh interval, refresh-on-startup, clear cache. |
| **Refresh** | Pull-to-refresh, manual refresh, refresh on open, plus optional WorkManager background sync. |

### Data-accuracy rules
- No fake credits, no sample transactions.
- Missing / unavailable values are shown as *unavailable*, never silently zeroed.
- **Available** is derived as the sum of your active credit buckets (the site's own headline figure
  equals that sum), so a momentary scrape miss can never make your balance wrongly flash to `0`.
- Transactions are de-duplicated across syncs via a stable hash, so repeated reads never double-count.
- Lifetime totals and usage % are **computed by the app** from captured transactions and labelled as such
  (the website does not expose grand totals or a per-row running balance, so none are invented).

---

## UI languages

- **English** (default)
- **Persian / Farsi** with full right-to-left mirroring and Persian numerals — switch it in **Settings → Language**.

---

## Install & first run

1. Download the APK from [Releases](../../releases) and copy it to your phone.
2. Enable *Install unknown apps* for your file manager / browser if prompted, then install and open.
3. The app opens the Dashboard and tries to read your credits.
4. If you are not signed in (or the session expired) it prompts **Sign in** — tap it and complete the
   normal QwenWork login in the WebView. When the credits page renders, the app returns automatically.
5. Your balance, buckets and history are shown and saved. The session is kept on-device, so the next
   launch usually reads data without logging in again.

> **Tip:** On the **Account** tab there are always-reachable **Refresh** and **Settings** buttons.
> (On some MIUI / Android 15–16 devices the top toolbar icons can sit under the status bar; the
> Account tab is the reliable path to those actions.)

---

## Build from source

```bash
# JDK 17 required
export JAVA_HOME=/path/to/jdk-17        # Windows: set JAVA_HOME=C:\Program Files\Java\jdk-17
./gradlew :app:assembleDebug            # Windows: gradlew.bat :app:assembleDebug
# output: app/build/outputs/apk/debug/app-debug.apk
```

**Toolchain:** AGP 8.13.2 · Gradle 8.13 · Kotlin 2.0.21 · compileSdk 36 · minSdk 26 · targetSdk 34.
**Maven repos:** `google()` + `mavenCentral()` (+ MyKet mirror as a fallback).

---

## CI / automated release

GitHub Actions builds the APK and publishes it to a Release — no manual packaging needed.

- Workflow: [`.github/workflows/build-release.yml`](.github/workflows/build-release.yml)
- Triggers:
  - **Push a tag** matching `v*` (e.g. `v3`, `v3.0.14`) → builds the debug APK and creates/updates a
    GitHub Release for that tag with the APK attached.
  - **Run workflow** button (`workflow_dispatch`) → build on demand.
- Steps: checkout → JDK 17 → Android SDK (platform 36 / build-tools 36) → Gradle cache →
  `:app:assembleDebug` → upload artifact → `softprops/action-gh-release` publishes the APK.

To cut a new release from your machine:

```bash
git tag v3.0.15 && git push origin v3.0.15   # CI then builds + releases automatically
```

---

## Project structure

```
app/src/main/java/com/aminio/creditstracker/
  Models.kt            # data models (CreditSnapshot, Transaction, Bucket…)
  CreditsParser.kt     # JSON payload -> models
  Scraper.kt           # injected JS that reads the live usage page (the single place to tweak selectors)
  SyncEngine.kt        # WebView scrape driver + login-vs-slow-render classification
  CreditsStore.kt      # SQLite persistence, de-dup, aggregates
  AppState.kt          # observable shared state
  Browser.kt           # shared Chrome user-agent for login + scrape
  InsetHelper.kt       # status / nav bar insets
  LoginActivity.kt     # WebView sign-in
  MainActivity.kt      # bottom-nav host + sync orchestration
  DashboardFragment.kt / StatisticsFragment.kt / HistoryFragment.kt / AccountFragment.kt
  SettingsActivity.kt / SettingsFragment.kt
  SyncWorker.kt / SyncScheduler.kt   # WorkManager background sync
  *Adapter.kt, SparkLineView.kt, BarChartView.kt   # list adapters + custom chart views
app/src/main/res/       # layouts, drawables, themes, EN + FA (RTL) strings
.github/workflows/      # build-release.yml
```

---

## Data & privacy

- All data stays **on your device** (SQLite + WebView cookies). Nothing is uploaded anywhere by the app.
- The app only reads the page you are already logged into; it adds no analytics or third-party servers.
- **Logout** clears the WebView cookies; **Clear data** wipes the local database.

---

## Honest status

- ✅ **Verified on a real device (Xiaomi / Poco, Android 16):** launches, logs in through the official
  QwenWork Google flow, the session persists across launches, and Dashboard / Statistics / History show
  the account's real numbers. A 1500-event `monkey` stress run produced **no crashes / ANRs**.
- ✅ **Scraping approach:** the usage page is a CSS **grid**, not an HTML `<table>`. The scraper reads the
  grid rows and bucket list by DOM structure / attributes (not class names), so it survives DPI changes
  and responsive column collapse.
- ⚠️ **Background (WorkManager) sync** is best-effort: a detached WebView can be limited by Android and
  the site's risk-control, so **foreground refresh / pull-to-refresh remain the reliable paths**.
- ⚠️ **If QwenWork changes its page layout**, the only file to adjust is `Scraper.kt`.

---

## Troubleshooting

| Symptom | Likely cause / fix |
|---------|--------------------|
| "Sign in required" keeps appearing | Session expired or login didn't finish. Re-open login and let the credits page fully render. |
| Numbers wrong / history empty | Page layout may have changed — update selectors in `Scraper.kt`. |
| Background sync doesn't run | Android / risk-control limits detached WebView. Use pull-to-refresh instead. |
| Persian not applied | Settings → Language → Persian (UI mirrors automatically). |

---

## License

Released under the **MIT License** — see [LICENSE](LICENSE).
