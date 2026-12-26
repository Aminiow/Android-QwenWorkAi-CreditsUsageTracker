# Study Guide — QwenWork Credit Usage Tracker (English)

This guide explains how the code is organised so you can understand and present the project. It is
written for someone still learning Android: plain components, no heavy frameworks.

## 1. Big picture

```
User ──► MainActivity (tabs) ──► SyncEngine ──► WebView (logged-in page)
                                              │  injects Scraper.JS
                                              ▼
                                        QWBridge.onCredits(json)
                                              │  CreditsParser
                                              ▼
                                        CreditsStore (SQLite) ──► Fragments read it
```

The app never invents data. The only source of truth is the rendered, authenticated page.

## 2. Package layout (all in `com.aminio.creditstracker`)

| File | Role |
|------|------|
| `CreditsApp.kt` | `Application`. Applies saved theme + language on startup. |
| `Prefs.kt` | Thin wrapper over `SharedPreferences` (theme, language, interval, last sync, logged-in flag). |
| `Models.kt` | Data classes: `Bucket`, `Transaction`, `CreditSnapshot`. |
| `Scraper.kt` | The JavaScript injected into the WebView to read the page. |
| `CreditsParser.kt` | JSON → `CreditSnapshot` (numbers, timestamps, stable ids). |
| `SyncEngine.kt` | Creates a WebView, loads the page, injects JS, returns a result. |
| `AppState.kt` | Shared `LiveData` (sync status, last snapshot) + `Db` singleton. |
| `CreditsStore.kt` | SQLite: snapshots, buckets, de-duplicated transactions + queries. |
| `MainActivity.kt` | Host: toolbar, bottom navigation, owns the sync loop. |
| `LoginActivity.kt` | WebView of the real site for the official login flow. |
| `Dashboard/Statistics/History/AccountFragment.kt` | The four screens. |
| `SettingsActivity.kt` / `SettingsFragment.kt` | Preferences screen. |
| `SyncWorker.kt` / `SyncScheduler.kt` | Optional background refresh (WorkManager). |
| `HistoryAdapter / BucketAdapter / StatAdapter` | RecyclerView adapters. |
| `SparkLineView.kt` / `BarChartView.kt` | Custom `View`s that draw charts without a library. |

## 3. WebView authentication (the important part)

- Android keeps WebView cookies in the app's **private** data directory. Because of that, a login
  done once in `LoginActivity` is still valid the next time the app runs — no token is copied by
  hand and nothing sensitive is written to logs.
- `SyncEngine.run()` enables JavaScript + DOM storage, accepts third-party cookies, then loads the
  usage URL. If the page redirected to a login screen, the credits table simply will not be present
  and the scraper reports "not ready" → the app treats that as **not logged in**.
- Logout (`AccountFragment.doLogout`) calls `CookieManager.removeAllCookies()`. That ends the
  session; stored transactions are kept.
- The app never puts a password field in its own UI. Authentication is entirely on the official
  site, satisfying the security requirements.

## 4. Data extraction (`Scraper.kt`)

The page uses hashed/utility CSS and, importantly, a **CSS grid** for the history — there is **no
HTML `<table>`** — so the script avoids class selectors and reads the structure/attributes instead:

- Reads `document.body.innerText` and matches labels with regular expressions:
  - `Available\n<number>` → balance.
  - `Plan: <name>` → plan.
- **Buckets** come from the active tabpanel `<ul><li>` items: the first `<p>` is the name, the second
  `<p>` holds `Valid: <from> to <to>`, and the last `<p>` is `<number> remaining`.
- **History rows** are each a `div[class*="grid-cols-"][class*="minmax"]` containing a
  `span[class*="text-right"]` (the change), a `span[title]` with a date (time), a `span[title]`
  without a date (source), and the details text. This is read from the DOM, not from visible text, so
  it is unaffected by the phone's DPI or the responsive column collapse.
- Finds the "Used" / "Received" controls by their **visible text** and clicks them.
- **Pagination**: after reading a page it clicks "Next", waits, and repeats up to 6 pages, stopping
  when the first row stops changing. Rows are de-duplicated by a key before being sent to Kotlin.
- Everything is wrapped in try/catch; on any failure it posts `{ready:false}` and logs to logcat
  (tag `QWScraper`) so the app reports an extraction problem instead of guessing.

If QwenWork changes its layout, edit the selectors / text labels in `Scraper.kt` — that is the single
place that knows about the page's appearance.

## 5. Parsing (`CreditsParser.kt`)

- `parseNum()` cleans a numeric string (removes thousands separators, `+`, spaces, Persian `٫`) and
  extracts the number. A blank value returns `null` (unavailable), not `0`.
- `parseEpoch()` turns "2026-12-26 10:32" into milliseconds; unparseable → `0`.
- `makeUid()` builds a stable id by MD5-hashing `kind|time|source|details|change`. Two syncs of the
  same row produce the same uid → the database ignores the duplicate.

## 6. Local storage (`CreditsStore.kt`)

SQLite with three tables:

- `snapshots` (id, ts, username, plan, available) — one row per sync, powers the trend and "last sync".
- `buckets` — the credit buckets of each snapshot.
- `transactions` (uid UNIQUE, time, epoch, source, details, change, kind, balance_after, first_seen)
  — the de-duplicated ledger. `INSERT ... CONFLICT_IGNORE` on `uid` prevents duplicates.

Aggregate queries used by the UI: `totalReceived/totalConsumed`, `dailyConsumed`, `monthlyConsumed`,
`consumedBySource`, `receivedBySource`, `transactions(kind, query, from, to)`.

## 7. Synchronization

- **Foreground** (`MainActivity.startSync`) is the reliable path: it runs `SyncEngine` against a
  WebView attached to a hidden container, then persists and notifies `AppState`.
- **Background** (`SyncWorker`) uses the same engine with a detached WebView on the WorkManager
  schedule you pick in Settings. It is best-effort: Android and the site's risk-control may limit it.
- `SyncScheduler.update()` enqueues/cancels the periodic job based on the interval preference.

## 8. UI implementation

- `MainActivity` hosts a `BottomNavigationView` and swaps four fragments. It also owns the toolbar
  menu (Refresh, Settings) and the login prompt dialog.
- Fragments observe `AppState` (`LiveData`) and re-read the database in `onResume`, so after a sync
  every screen updates.
- Charts are hand-drawn `View`s (`onDraw` + `Canvas` + `Paint`) — good to explain in a report because
  there is no external chart dependency.
- Theming: `Theme.Material3.DayNight` + a `values-night` colour set. Language/RTL: `values-fa`
  strings + `AppCompatDelegate.setApplicationLocales`.

## 9. Data-accuracy rules (worth stating in the report)

- No fake credits, no sample transactions.
- Unavailable ≠ zero (kept as `null` / "—").
- De-duplication avoids double counting.
- Usage % is clearly labelled as **app-calculated**, because QwenWork does not show a grand total.
- Running balance per transaction is shown only if the site provides it (it currently does not).

## 10. Build & run

```
set JAVA_HOME=C:\Program Files\Java\jdk-17
gradlew.bat :app:assembleDebug
```

Install the generated `app-debug.apk`. On first run, sign in when asked.
