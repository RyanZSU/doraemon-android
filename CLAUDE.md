# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Native Android client for 「叮当百宝箱」: Kotlin + Jetpack Compose, package
`com.doraemon.toolbox`, `minSdk 26`, `compileSdk`/`targetSdk 35`. The MVP has
register, login, home, profile, the **WIO Tracker** office-attendance calendar,
an encrypted **diary**, **每日打卡** (local-first kid task check-in with a cloud
backup), and **番茄钟** (a background Pomodoro timer with a cloud backup of
settings/history). The remaining home-screen tools are placeholders that only
show a toast. The app is distributed by side-loading (APK to family
and friends), not through an app store.

It talks to the sibling `../doraemon-be` API using **phone + password only**
(`/api/auth/register`, `/api/auth/password-login`, `/api/users/me`, plus the
attendance and diary endpoints). It does not use WeChat login, and there is no
SMS verification. Account creation requires a single-use invite code.

The backend's cross-repo contract and workspace layout are summarized in
`../CLAUDE.md`; backend rules are in `../doraemon-be/AGENTS.md`.

## Environment

- **JDK 21** — Gradle 8.13 / AGP 8.9 cannot run on JDK 25.
  `gradle.properties` pins `org.gradle.java.home=D:/Program Files/Java/jdk-21`;
  update that line on a different machine (or remove it and set `JAVA_HOME`).
- Android SDK platform `android-35`, build-tools `35.0.0`.
- `local.properties` holds the machine-specific `sdk.dir` (gitignored) and
  optionally `apiBaseUrl`.
- The diary requires an enrolled fingerprint or a device credential; without
  one `BiometricPrompt` cannot unlock it.

## Commands

```powershell
$env:JAVA_HOME = "D:\Program Files\Java\jdk-21"

.\gradlew.bat :app:testDebugUnitTest                                      # JVM unit tests
.\gradlew.bat :app:testDebugUnitTest --tests "com.doraemon.toolbox.ui.auth.AuthValidationTest"
.\gradlew.bat :app:assembleDebug                                          # debug APK
.\gradlew.bat :app:assembleRelease                                        # release APK (signed if keystore.properties exists)

adb install -r app\build\outputs\apk\release\app-release.apk
```

Tests live in `app/src/test/java/...` (JUnit + kotlinx-coroutines-test):
`ApiExecutorTest`, `AuthValidationTest`, `AuthViewModelTest`,
`Attendance*Test`, `Diary*Test`, `Checkin*Test`, `Pomodoro*Test`, and
`testutil/MainDispatcherRule.kt`.

## Build configuration

- `BuildConfig.API_BASE_URL` is generated in `app/build.gradle.kts` from the
  `apiBaseUrl` key in the **root** `local.properties`, defaulting to the dev App
  Service (`https://doraemon-be-dev-...azurewebsites.net/api`). The build fails
  via `require(...)` if it is not `https://`; the manifest also disables
  cleartext traffic. The value must end in `/api`.
- Dependency repositories prefer Aliyun mirrors, then Google/Maven Central.
  Do not add per-project repositories (`FAIL_ON_PROJECT_REPOS` is set).
- Dependencies: Retrofit + kotlinx.serialization, OkHttp, DataStore Preferences,
  Navigation Compose, Lifecycle ViewModel Compose, `androidx.biometric`,
  `androidx.fragment` (FragmentActivity), and material-icons-core. There is no
  Hilt and no Room/SQLCipher.
- Release signing reads `keystore.properties` at the repo root; without it
  `assembleRelease` produces an unsigned APK. Bump `versionCode` in
  `app/build.gradle.kts` for every release sent to users.

## Architecture

```
DoraemonApplication / MainActivity
  └─ AppContainer (manual DI: SessionStore, Retrofit ApiClient, Auth, Attendance,
     Check-in, Pomodoro, Diary)
       └─ DoraemonApp (SessionViewModel) ──► Loading / ConnectionError / LoggedOut / LoggedIn
                                              LoggedOut ► AuthNav (Login, Register)
                                              LoggedIn  ► MainNav (Home, Profile,
                                                          WIO Tracker, 每日打卡, 番茄钟, Diary)
```

- **Manual DI**: `di/AppContainer.kt` creates the singletons. ViewModels are
  built in Compose via `viewModelFactory { initializer { … } }`.
- **Network**: `data/api/ApiClient` builds a Retrofit client (connect 15 s,
  read/write 30 s to tolerate App Service F1 cold starts; BASIC logging in
  debug). `DoraemonApi` declares all client API endpoints.
- **Envelope handling**: `data/api/ApiExecutor` unwraps `ApiEnvelope<T>`.
  Success is `HTTP 2xx && code == 0 && data != null`; anything else throws
  `ApiException(code, message)`, preferring the server envelope and falling
  back to a generic message when the body cannot be parsed. UI displays these
  messages verbatim.
- **Session**: `SessionStore` persists `access_token` and the last
  `UserProfile` in app-private DataStore. `AuthRepository.restoreSession()`
  always re-validates with `GET /users/me`: `401/403/404` or `status !=
  "active"` clears the session; network errors and `5xx` keep the token and
  produce `ConnectionError` (retry screen), so offline users are not logged out.
  Sign-out clears local state only — the backend JWT is stateless and expires
  after 7 days.
- **Auth UI**: `AuthViewModel` guards against double submits, validates locally
  (`AuthValidation`: `^1[3-9]\d{9}$` phone, password ≥ 8, invite ≥ 4 chars,
  nickname ≤ 64), trims input, uppercases the invite code, and sends blank
  nicknames as `null`. `AuthComponents`/`LoginScreen`/`RegisterScreen` are the
  Compose UI.
- **WIO Tracker**: `data/attendance/AttendanceRepository` (`AttendanceGateway`)
  calls `GET /attendance/{month}` and `PUT|DELETE /attendance/{date}`.
  `ui/attendance` renders a Monday-first calendar from `buildMonthCells`, opens a
  per-day status dialog and saves immediately. Weekdays default to home (blue),
  weekends to holiday (gray); half-day leave also records the other half's
  location. Calendar cells show 司/家/休/假 and a yellow cell is always a
  half-day leave (the label is the worked half's location).
  The backend's returned `summary` (workdays, office-equivalent days, ratio) is
  authoritative — the client only formats it (`AttendanceFormat`). The UI calls
  office-equivalent days **WIO**: `WIO比例` and `WIO X / 工作日 Y 天`.
  Successful responses are also written to `FileAttendanceCache`
  (`filesDir/attendance-cache.json`), keyed by `userId|YYYY-MM` and capped at 24
  months. On open the ViewModel shows the cached month immediately and then
  refreshes from the network; if the refresh fails it keeps the cache and
  labels the error as local data. A save cancels an in-flight refresh so the
  older GET cannot overwrite it. Cache read/write failures are swallowed, never
  blocking the request. Because cached JSON is decoded with the same models,
  give any new `AttendanceMonth` field a Kotlin default so old cache files still
  decode.
- **Diary (zero-knowledge)**: `data/diary` owns the key lifecycle
  (`DiarySessionManager`, `DiaryKeyStorage`, `DiaryKeystore`,
  `DiaryBiometricPrompt`), encrypted local files (`FileDiaryStore`:
  `filesDir/diary/<userId>/entries.enc` + `drafts.enc`), sync
  (`DiaryRepository`/`DiaryRemoteRepository`) and old-app import
  (`OldDiaryBackup`). The key is a random 256-bit AES-GCM key wrapped by an
  auth-required Keystore key; the UI must make the user back it up, and
  settings can reveal/import it. Saves are local-first; sync uploads only
  Base64 `iv`/`payload`, and a keyCheck mismatch blocks writes. `PUT
  /diary/vault` is create-once. Drafts debounce 600ms and flush on `ON_STOP` or
  back. Locking is wired through `MainActivity.onStop` and
  `DiaryFlow`'s dispose; `MainActivity` is a `FragmentActivity` and the
  manifest handles config changes. Migration is the old app's plaintext JSON
  export → settings import; the old SQLCipher DB cannot be read directly.
  Tags stay in the model, encrypted files and uploads for migration/future use,
  but the editor and list no longer display or edit them. Long-pressing a row
  enters multi-select mode (tap toggles, header has batch delete).
- **Daily check-in (local-first)**: `data/checkin` stores one account document
  in `filesDir/checkin-data.json` (keyed by userId): kids, tasks, today's
  check-ins, the points ledger, redemptions and the points↔minutes rule.
  Mutations persist locally first, then upload a whole-account snapshot through
  `CheckinRemoteRepository` (`GET|PUT /checkin`); `CheckinSyncStatus` drives the
  backup line in the manage tab. The cloud copy is restored only when local
  storage is empty — otherwise local wins. A seed created while the first
  launch was offline is stored with `pendingRemoteRestore` and is not uploaded
  until a fetch confirms whether a real backup exists, so it cannot clobber one.
  The four tabs (今日打卡 / 换游戏 / 记录 / 管理) mirror the old mini program, and
  clipboard import/export uses the same `kid-checkin` JSON shape. On the today
  tab, tapping the date inside the hero card opens a Material date picker and
  swiping the hero card horizontally moves between days, so the user can go
  back to any past day to backfill a missed task or revoke a record;
  `CheckinFormat.buildDayView` merges current tasks with historical rows for
  deleted tasks, and backfilled rows are detected by comparing the recording
  day with the record's date. Redemptions remain same-day only.
- **Pomodoro (background timer)**: `data/pomodoro` persists settings, completed
  focus sessions and the active countdown in `filesDir/pomodoro-data.json`
  (keyed by userId). Settings + completed sessions sync through
  `GET|PUT /api/pomodoro`; the active countdown is device-local and never
  uploaded. `PomodoroController` is an app-scoped, deadline-based state machine;
  `PomodoroAlarmScheduler` uses an exact `AlarmManager` alarm and
  `PomodoroAlarmReceiver` completes a phase even when the process was killed.
  A normal low-importance notification with a system chronometer shows the live
  countdown (no foreground service). Completion uses a high-importance channel,
  with direct sound/vibration fallback when notifications are blocked;
  `POST_NOTIFICATIONS`, `VIBRATE`, `SCHEDULE_EXACT_ALARM` and `USE_EXACT_ALARM`
  are declared. Phase completion is idempotent via `ActiveTimer.sessionId`.
  Missing alarms are reconciled when the app opens; a focus more than 2 hours
  overdue is discarded instead of recorded. Sign-out pauses the active timer
  and cancels its alarm/notification. There is no BOOT_COMPLETED receiver yet.
  Tests cover the pure engine, repository merge/pending behavior, store,
  controller transitions and formatters.
- **Profile**: `ProfileViewModel` refreshes `GET /users/me` and updates the
  nickname via `PATCH /users/me`; `ProfileScreen` shows the profile, nickname
  edit dialog, copy-account-ID action and sign-out. Nickname changes are passed
  back to `SessionViewModel.updateUser` so the home greeting stays in sync.
  `ui/Formatters.kt` (`maskPhone`) masks phone numbers for display.
- **Theme**: `ui/theme/Theme.kt` mirrors the mini program's color palette.

## Don't

- Don't add WeChat or SMS login to this client — phone + password is the
  deliberate client-agnostic path, and the invite code is the trust gate.
  Never treat the self-asserted phone as verified.
- Don't change `apiBaseUrl` handling to allow HTTP or a URL without `/api`.
- Don't commit `build/`, `local.properties`, `.secrets/`, `keystore.properties`
  or APKs, and don't lose the contents of `.secrets/` — the release key is
  needed for in-place upgrades.
- Don't ship debug APKs to other people; use `assembleRelease` with the
  configured keystore.
- Don't log or upload the diary key, send diary plaintext to the backend, replace
  an existing server vault, or let the user finish diary setup without the key
  backup confirmation. The old app's export JSON is plaintext — warn the user
  to delete it after migration.
- Don't upload the active Pomodoro countdown, replace its exact alarm with a
  foreground service, or drop the direct sound/vibration fallback when
  notifications are denied. The notification channel IDs are a shipped
  contract once a release goes out.