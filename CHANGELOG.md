# GLOBAL SOUQ — Release Notes

## Build 26 — Settings & notifications: a real control centre

The settings home was one long anonymous list of fourteen rows. It is now organized into six
titled sections, and the notifications, appearance and about pages were rebuilt with the
brand's identity. The last of the "null" leaks is closed too.

### 1. The settings home — six real sections

* The fourteen entries are grouped under `SouqSectionBar` headers, each with its own subtitle:
  **الحساب والأمان** (account, security, privacy) · **التنبيهات** (notifications) ·
  **التطبيق والمظهر** (appearance, language) · **المحتوى والتواصل** (messages, content, blocked) ·
  **التاجر والتوثيق** (merchant, verification) · **المساعدة والقوانين** (help, legal, about).
* Every row is a new `SettingsEntryRow`: a clipped icon badge, title, subtitle and chevron on
  a proper card, so the whole list reads like a premium control centre.
* The brand card now carries a version pill (`v19.1`) instead of a repeated subtitle.

### 2. Notifications — a notification centre, not a bare switch list

* A deep-emerald gradient hero with a gold bell introduces the page.
* A live summary strip counts the active categories ("الأنشطة المفعّلة: X من 4") and labels
  the state: كل شيء مفعّل / مفعّل جزئياً / الإشعارات صامتة.
* Each category is now `SettingsIconSwitch`: icon badge, title, description and switch —
  messages, follows, social activity, and commerce, each with its own icon.
* The honest note about device-local preferences and Push sync stays.

### 3. Appearance — tap a live preview

* The dark-mode switch became two tappable preview cards (light and dark) drawn in the brand
  palette, with the selected one outlined in the primary colour. Tapping one applies it at once.
* A note explains what dark mode saves on AMOLED screens.

### 4. About — a brand card with real facts

* Emerald gradient hero with the brand mark and tagline.
* A facts card lists version (name and code), language and API host in a labelled grid, with a
  full-width diagnostics copy button.

### 5. The last "null" leaks — closed

* Account fields (username, display name, bio, e-mail, phone) now pass through `souqCleanText`,
  and the birth date through `souqNormalizeBirthDate`, so "null" can never appear in settings.
* Blocked, muted and follow-request lists fall back to "مستخدم" when the server sends no name;
  store names fall back to "متجر"; session device names to "جهاز غير معروف".
* The verification status and saved-post summaries no longer print a raw "null" reviewer note.

## Build 25 — Profile screen: sections, identity, and the "null" fix

The profile screen was rebuilt from a loose stack of fields into a real, organized page,
and the bug that wrote "null" into the name and bio by itself is fixed at the root.

### 1. The "null" bug — fixed at the source

* Server strings now pass through a cleaner that turns `"null"` and blank values into
  real empty strings, everywhere the profile reads them: display name, bio, username,
  user id, captions and public-profile fields. "null" can no longer appear on screen.
* The birth date arrived as an unusable internal format (for example `[2000,284]`), which
  also blocked saving. It is now normalized to a proper `yyyy-MM-dd` date on load, so the
  field shows a real date and the save check passes.
* Saving with an empty birth date is allowed again and sends a proper empty value instead
  of a broken string.

### 2. The profile page — organized into real sections

* **Hero card** on the brand's deep-emerald gradient: avatar with a gold ring, name and
  @username, a gold "verified merchant" badge for merchants, the bio, and a stats strip
  (posts · Reels · followers · following) with Reels highlighted in gold.
* **Change photo** is now a full-width gold button on the card.
* **مساحتك الشخصية** — quick actions under a proper section bar.
* **طلبات المتابعة** — follow requests in their own titled card with a request counter.
* **تعديل الهوية** — username, name, bio, birth date, country and city grouped in one card
  with icons on every field.
* **روابط الحسابات** — all social links in one card, each with its own icon.
* **Save** is a prominent gold button with a save icon.
* **عرض صفحة عامة** — the public-profile lookup got its own section bar and subtitle.
* Status messages now show as a quiet pill at the top instead of loose text.

## Build 17 — Design & Quality Overhaul

This release focuses on three things the previous build got wrong: **the entry experience**
(login / registration), **the home page** (which was a social feed rather than a marketplace),
and **dark-mode / tri-lingual correctness** across the app.

### 1. Login & account creation — rebuilt as a production-grade flow

`AuthScreen` was rewritten from scratch on top of a new premium component library.

* Espresso-gradient hero with the brand mark, a rotating eyebrow label and a tri-lingual
  value proposition that changes between *Sign in* and *Create account* mode.
* Segmented **Sign in / Create account** switch with an animated sliding pill instead of two
  stacked buttons.
* Real form fields (`SouqTextField`) with leading icons, inline validation state, supporting
  error text, password visibility toggle and correct `ImeAction` chaining.
* A live **password strength meter** (`SouqPasswordMeter`) with tri-lingual captions.
* Inline, non-blocking error strip (`SouqStatusStrip`) instead of raw API payloads leaking into
  the UI — server errors are mapped through `authApiErrorMessage()`.
* Trust row (encrypted connection · verified sellers · buyer protection) and a clear
  "continue as guest" path.
* Registration validates username, e-mail, phone, birth date and password **before** the network
  call (`isValidRegistrationUsername/Email/Phone/BirthDate/Password`).

### 2. Home page — now an actual marketplace

`HomeMarketplace` previously rendered only the community feed. It is now a full storefront:

* Gradient hero with a greeting that adapts to the time of day, an embedded search bar and
  three trust chips.
* Quick-action row: Cart, Orders, Chats, Reels, Stores.
* Category rail loaded from `GET /api/v1/marketplace/categories`, with a tri-lingual fallback
  list and keyword-based icon mapping. Tapping a category runs a live filtered search.
* **Best sellers** and **New arrivals** product rails (`smartSearch` with `best_selling` /
  `newest` sorting), each with a skeleton loading state.
* Store reels rail with thumbnail, scrim, play badge and caption.
* Merchant call-to-action banner that changes copy for existing merchants.
* The community feed is preserved but demoted below the shopping content, behind a
  *Following / For you* segmented control.

### 3. Search — rebuilt and fully tri-lingual

`SmartSearchExperience` was rewritten:

* Premium search field, debounced suggestions, recent-search history with clear action.
* Collapsible advanced filters (min/max price, min rating, in-stock only, country, city) with a
  one-tap **Reset**.
* Sort chips (newest, price ascending/descending, best selling, top rated).
* Results rendered as a two-column `SouqProductCard` grid plus a store list with verification
  badges, and a proper empty state.
* Every string is tri-lingual; validation errors are human-readable instead of raw JSON.

### 4. Reels & store reels — fully tri-lingual

All hard-coded Arabic strings in `ReelsExperience`, the publish composer, the comments dialog and
`StoreReelsDialog` were replaced with `uiText(language, ar, en, ku)` — including upload progress,
duration validation, follow state, share sheet, price alerts, linked-product actions and every
error message.

### 5. Commerce tools — fully tri-lingual

`CommerceToolsScreen` (nearby discovery, product comparison, price alerts, verified seller
reviews) had ~90 hard-coded Arabic strings. All of them are now tri-lingual, including the
comparison insight cards and the review attribute labels.

### 6. Password change — rebuilt

`PasswordChangeScreen` went from a 22-line Arabic-only form to a full screen with hero, three
validated fields, strength meter, status strip, trust row and a tri-lingual success path.

### 7. Dark-mode fixes

Several components painted light-only colours and became unreadable in dark mode:

* `QuickActionCard` — now `surface` card + `primaryContainer` icon badge + `onSurface` label.
* `PremiumCategoryCard` — icon badge uses `primaryContainer` / `onPrimaryContainer`.
* `SouqBottomBar`, `SouqTile`, `SouqShortcut`, `SouqEmptyState` — all migrated to
  `MaterialTheme.colorScheme` roles.
* `HomeMarketplace` feed cards — hard-coded `Muted` / `Petrol` / `Charcoal` replaced with
  `onSurfaceVariant` / `primary` / `secondary`.

### 8. New design system file

`SouqPremium.kt` (823 lines) adds the shared premium component set used by the screens above:

| Component | Purpose |
| --- | --- |
| `SouqGradientHero` | Espresso gradient hero with eyebrow, title, subtitle, logo and content slot |
| `SouqHeroIconButton` | Translucent circular icon button for hero corners |
| `SouqSegmented` | Animated two-way segmented control |
| `SouqStepRail` | Multi-step progress rail |
| `SouqTextField` | Themed text field with validation state and password toggle |
| `SouqPrimaryButton` | 56 dp accent-gradient primary action with loading state |
| `SouqGhostButton` | Outlined secondary action |
| `SouqPasswordMeter` | Animated strength meter |
| `SouqTrustRow` | Row of reassurance bullets |
| `SouqSectionBar` | Section header with optional "see all" |
| `SouqProductCard` | Product card with image, badge, price and rating |
| `SouqQuickAction` | Compact square shortcut with badge |
| `SouqCategoryChip` | Selectable category pill |
| `SouqStatusStrip` | Inline success / error strip |
| `SouqHintCard` | Informational card |

### 9. Build / CI fixes

* `.github/workflows/build.yml` no longer silently bakes the placeholder
  `https://api.example.com` into the APK. A dedicated **Resolve API base URL** step reads the
  `GSQ_API_BASE_URL` repository variable, warns when it is missing, and falls back to
  `http://10.0.2.2:8000` (the Android emulator loopback) before invoking Gradle.
* Added the missing `CircleShape` and `TextOverflow` imports that broke compilation of the new
  home page.

### Verification

The project compiles cleanly:

```
./gradlew :app:compileDebugKotlin -PGSQ_API_BASE_URL="https://api.example.com"
BUILD SUCCESSFUL
```

Only deprecation warnings remain (e.g. `Icons.Filled.ReceiptLong` → AutoMirrored variants).

## Build 27 — Profile screen, Instagram-style grid (versionCode 192)

* **Profile content tabs**: the old "مساحتك الشخصية" quick-action cards are replaced by a
  segmented Posts / Reels tab bar with live counts and a copper underline on the active tab,
  in the app's emerald + gold identity.
* **3-column media grid**: own posts and Reels now render as a square Instagram-style grid
  (6 dp gutters). Post cells sign their first media attachment and crop-fill the cell; posts
  without media fall back to an emerald gradient with the post text. Reel cells show the
  thumbnail, a centered play glyph and the view count. Cells open the Social / Reels section.
* **Empty states**: a dedicated `ProfileGridEmpty` card (gold icon badge, title, subtitle and a
  gold "create" button) when there are no posts or no Reels yet.
* New composables: `ProfileGridEmpty`, `ProfilePostCell`, `ProfileReelCell` in MainActivity.kt.

## Build 28 — Internal fixes: encrypted session + auto sign-in (versionCode 193)

* **Session now survives app restarts**: the session cookie and user id were memory-only,
  so every app start forced a fresh sign-in. They are now stored with
  `EncryptedSharedPreferences` (AES-256-GCM master key, AES-256-SIV keys, AES-256-GCM values)
  in a dedicated `gsq_session` store. Restore happens lazily on the first API or WebSocket
  call; any failure falls back to memory-only, exactly as before.
* **Auto sign-in on launch**: with a saved session the app opens straight into the home
  screen instead of the welcome flow (`ApiClient.hasSession`).
* **Logout wipes everything**: `logout` and `clearLocalSession` now clear the encrypted
  store too; changing the API base URL also wipes the saved session (it belongs to the old
  server).
* **Manifest**: declared camera, location and microphone as optional hardware features so
  the app stays installable on devices without them.
* New dependency: `androidx.security:security-crypto:1.1.0-alpha06`.

## Build 32 — Local data layer + full audit (versionCode 197)

* **New local data layer (`SouqCache.kt`)**: a tiny, safe, file-backed cache that stores
  the home feed (trending, fresh, featured stores, reels, categories) on the device.
  The home screen now opens instantly with the last known data and refreshes in the
  background, and it still shows content on a weak or absent connection. Writes are
  atomic (no half-written files), every read is failure-proof, nothing sensitive is
  ever cached, and the cache is wiped on logout.
* **Smarter error handling**: the "could not load" card now only appears when there is
  no data at all to show — cached content counts as content, so a failed refresh on a
  weak network no longer blanks the home screen.
* **Full audit**: every Kotlin file was syntax-checked with the Kotlin 2.0 compiler
  (no syntax errors found), all helper signatures used by the new home grid and store
  circles were verified against their definitions, and the whole tree was brace/paren
  balanced.
* Bumped to versionCode 197 / versionName "19.7": the APK installs as
  `GLOBAL_SOUQ_v19.7_b197.apk`.

## Build 31 — APK naming fix (versionCode 196)

* **The APK file now carries its version in its name**: the build produces
  `GLOBAL_SOUQ_v19.6_b196.apk` instead of a generic `app-debug.apk`, so an old download
  can never be mistaken for a new build when installing.
* **The Actions artifact name is unique per run** (`GLOBAL_SOUQ_apk_r<run number>`), so
  the newest artifact is always identifiable in the Actions tab.
* Bumped to versionCode 196 / versionName "19.6": after installing, Android's app info
  should show 19.6 — that is the quick check that the new build actually landed.

## Build 30 — Home + Profile redesign (versionCode 195)

* **Profile is now true Instagram style** (in the app's own emerald + gold identity):
  the big emerald hero card is gone. New flat header: story-ring avatar (tap to change
  photo, gold camera badge), tappable stats row (posts / followers / following — tapping
  followers or following opens the list, replacing the old two buttons), name with
  merchant badge, @username, bio, then a "change photo / share profile" button pair.
  Tabs are now icon-only (grid / reels) with a full-width underline, exactly like
  Instagram.
* **Home matches the reference design**: a new "متاجر مميزة" row of circular store
  icons (gold ring, logo or initial, verified check) sits under the quick actions, and a
  new "مختارات لك" 2-column product grid shows the best sellers in a grid instead of
  only horizontal rails.
* **Featured stores come from the existing search API**: the home loader now parses the
  `stores` array from the trending and newest search responses, so no new endpoint is
  needed; the section hides itself gracefully when no stores are returned.
* The promo carousel keeps auto-rotating every 4.2 seconds, unchanged.

## Build 29 — Internal fixes round 2: uploads and network resilience (versionCode 194)

* **Stale upload sessions restart themselves (fixes the 409)**: when a saved resumable
  upload session no longer matches (server restart, expired session, changed file), the
  client now drops it and starts a fresh upload in the same tap instead of surfacing
  "The selected file no longer matches the resumable upload session".
* **Chunk retries**: a chunk that fails on a flaky connection (network error, 5xx, 429) is
  retried up to twice with a short backoff instead of aborting the whole upload.
* **GET retry**: read-only API calls that fail on a dropped connection are retried once
  automatically; non-GET calls are never retried to avoid duplicate side effects.
* **`ApiClient.mediaDownloadUrl` helper**: replaces the duplicated
  "prefix with base URL unless already absolute" logic in MainActivity.
