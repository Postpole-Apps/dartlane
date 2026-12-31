# Play Data safety: draft answers

Draft answers derived from the code, `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts` and `gradle/libs.versions.toml`. Review them in Play Console before submitting; nothing here has been entered in Play Console.

## What the app contains

| Item | Evidence |
| --- | --- |
| Permissions: `INTERNET`, `com.google.android.gms.permission.AD_ID` (kept on) | `AndroidManifest.xml` |
| Firebase Analytics (GA4), Crashlytics, Remote Config (Firebase BoM 34.5.0) | `build.gradle.kts`, `analytics/` |
| Google Mobile Ads (AdMob) and User Messaging Platform (UMP 3.2.0) | `ads/`, `ConsentManager.kt` |
| Play Billing 9.1.0: `lifetime_full_access` (Pro), `remove_ads` | `billing/` |
| Play In-App Review and In-App Update | `review/`, `update/` |
| Auto Backup off; device transfer excluded | `allowBackup="false"`, `data_extraction_rules.xml` |
| No account, no own server, no location, camera, microphone, contacts or storage permissions | manifest, code |
| Backup/restore through the system file picker (Storage Access Framework) | `SettingsScreen.kt`, `BackupRepository.kt` |

## Top-level questions

- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes** (Firebase, AdMob and Play use HTTPS/TLS)
- Do you provide a way for users to request that their data is deleted? **Yes.** There is no account. Progress is on the device and is erased with "Erase progress" in Settings or by uninstalling. Email admin@postpole.com for anything held by Google services.
- Privacy policy URL: https://pocket-ledger-postpole.web.app/dartlane/privacy

## Data types

"Collected" = sent off the device to us or a service provider. "Shared" = transferred to a third party. Data handled only by Google as our service provider (Firebase, Crashlytics, Play Billing) is treated as collected, not shared; AdMob data is treated as shared, because it is used by Google for advertising.

| Category | Data type | Collected | Shared | Purpose | Optional? | Source |
| --- | --- | --- | --- | --- | --- | --- |
| Device or other IDs | Device or other IDs (Advertising ID, app-set ID, Firebase installation ID, Crashlytics installation ID) | Yes | Yes (AdMob / Google advertising partners) | Analytics, Advertising or marketing, Fraud prevention, security and compliance | No for analytics and crash IDs. Ads can be removed by purchase. | Firebase, AdMob |
| App activity | App interactions (level start/complete/restart, hint use, screen views, Pro screen and purchase events) | Yes | No | Analytics | No | `analytics/Analytics.kt` |
| App activity | Other user-generated content / in-app search / installed apps | No | No | | | |
| App info and performance | Crash logs | Yes | No | Analytics (app stability) | No | Crashlytics |
| App info and performance | Diagnostics (ads SDK and app performance) | Yes | Yes (AdMob) | Analytics, Advertising or marketing, Fraud prevention | No | Firebase, AdMob |
| App info and performance | Other app performance data | Yes | No | Analytics | No | Firebase |
| Financial info | Purchase history (product, status; Google handles payment details) | Yes | No | App functionality | Yes, only if the user buys | Play Billing |
| Location | Approximate location (inferred by Google from the IP address, not GPS) | Yes | Yes (AdMob) | Analytics, Advertising or marketing | No | Firebase, AdMob |
| Personal info (name, email, address, phone, user IDs, race, political, etc.) | — | No | No | | | No account |
| Photos and videos, Audio, Files and docs, Contacts, Calendar, Messages, Health and fitness, Web browsing | — | No | No | | | |

IP addresses are processed by Firebase and AdMob as part of these requests. Play Console has no separate IP-address type; the approximate-location and device-ID answers above cover it.

Notes:

- Level progress, the saved board, settings and the backup file stay on the device or in a file the user picks. They are never sent to us, so they are not declared as collected.
- Purchases: Google Play handles payment. Declare purchase history only if Play Console treats the purchase confirmation the app reads back as collected. This draft declares it to be conservative.
- User interaction analytics parameters carry only numbers, flags or fixed categories. They contain no free text.

## Advertising ID declaration (App content)

- Does the app use the Advertising ID? **Yes.**
- Purposes: **Advertising or marketing**, **Analytics**, **Fraud prevention, security and compliance**.
- The manifest keeps `com.google.android.gms.permission.AD_ID`. Do not add `tools:node="remove"`.

## Ads declaration

- Contains ads: **Yes** (banner on the Levels screen, interstitial after a cleared level, optional rewarded video for a hint when enabled in Remote Config).
- Ads can be removed with the one-time `remove_ads` purchase or with Pro.

## Consent and regions

- Google UMP shows a consent message in the EEA, UK and Switzerland and a US state regulations message where it applies. "Privacy options" in Settings reopens it.
- Ads are requested only after UMP says ads may be requested.

## Children

- Target audience: not directed to children under 13. Do not select the Families program.
