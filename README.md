# Note

An offline plain-text note-taking app for Android. Notes are plain text files in a
folder you choose (Android Storage Access Framework tree); the files are the only
persistent copy of the content. Built with Kotlin Multiplatform, Compose
Multiplatform and the sibling [Glass](../glass) design system.

The app declares no `INTERNET` permission and has no network code.

## Sibling checkouts

The workspace must contain:

```
<workspace>/
  glass/      # https://github.com/rt-git-src/glass  (branch: master)  – modified in M2
  reminder/   # https://github.com/rt-git-src/reminder (branch: design-system-extraction) – READ-ONLY style reference
  note/       # this project
```

Glass is consumed as a Gradle composite build (`includeBuild("../glass")`) with a
version-less catalog entry `glass = { module = "com.github.rtgitsrc:glass" }`.

## Build and test

| Purpose                             | Command                                                           |
|-------------------------------------|-------------------------------------------------------------------|
| Domain + data unit tests            | `./gradlew :domain:jvmTest :data:jvmTest`                         |
| ViewModel / UI-logic tests          | `./gradlew :ui:testAndroidHostTest`                               |
| Everything JVM-side                 | `./gradlew :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest` |
| Debug APK                           | `./gradlew :androidApp:assembleDebug`                             |
| Lint                                | `./gradlew :androidApp:lintDebug`                                 |
| Instrumented test (device/emulator) | `./gradlew :androidApp:connectedDebugAndroidTest`                 |
| Glass (in `../glass`)               | `./gradlew :glass:allTests :sample:assembleDebug`                 |

## Fixed decisions

* **Plain text files are the only store** (D1–D4, D6): a note is a direct child
  file of the notes folder and its title is the full file name (`todo.txt`,
  extension-less names and `.hidden` files are all notes); subfolders and files
  that are not valid UTF-8 (optional BOM), contain a NUL byte in the first 8192
  bytes, or exceed 2 MiB are silently ignored. Line endings and BOM are
  preserved on save (LF/no BOM for new notes), and saves truncate the file
  directly with MIME `application/octet-stream`.
* **Explicit editing and deletion** (D5, D7, D11, D12): nothing is written
  until *Save*; *Cancel*/Back with unsaved edits asks to discard; delete is a
  hard delete after confirmation (editor button and list swipe-left). Note
  identity is the provider document id. Titles are trimmed, non-empty, ≤ 100
  chars, contain no `/ \ : * ? " < > |` or control characters, are not `.` or
  `..`, and are unique ignoring case; new notes default to `Untitled`,
  `Untitled 2`, …
* **List pipeline: filter → search → sort** (D8–D10): search is a trimmed,
  case-insensitive literal substring match on title and body; sort is by
  modified time (default, descending), name (case-insensitive natural order,
  `note 2` < `note 10`, ties by exact name) or size, ascending or descending;
  date filters are All, Today, Last 7 days and Last 30 days. Sort and filter
  persist, the search text does not.
* **Scale, storage and editor field** (D13–D15): decoded bodies are cached in
  memory keyed by `(id, lastModified, size)` and only new/changed files are
  re-read, with 4 parallel phase-2 reads (5 000-note scale target); only
  preferences (theme, sort, filter, folder handle) live in DataStore; the
  editor uses value-based `BasicTextField(TextFieldValue)` and find highlights
  via `VisualTransformation` with `OffsetMapping.Identity`.
* **Offline and accessible** (D16, §1.1): no `INTERNET` permission and no
  network code; every list row exposes a "Delete" custom accessibility action
  and every icon has a content description (decorative icons use `null`).

## Deviations

* **`BackHandler` opt-in:** `androidx.compose.ui.backhandler.BackHandler` is
  experimental in Compose Multiplatform 1.13.0, so `EditorScreen` and
  `SettingsScreen` carry `@OptIn(ExperimentalComposeUiApi::class)`.
* **`EditorViewModel.state`:** the spec's `combine(snapshotFlow { … }, flags)`
  returns a `Flow`; it is converted with
  `.stateIn(viewModelScope, SharingStarted.Eagerly, EditorUiState())` to expose
  the required `StateFlow<EditorUiState>`. `Snapshot.sendApplyNotifications()`
  is called after snapshot-state writes so `snapshotFlow` emits promptly (also
  in JVM host tests without a composition).
* **Editor title errors from a failed save:** `repository.save` rejections (`InvalidName`, `NameTaken`) set `TitleError`; that error is stored
  alongside
  the other flags (`f.titleError ?: computeTitleError(currentTitle)`) and
  cleared when the title is edited.
* **UI host-test dispatcher setup:** ViewModel tests set
  `Dispatchers.setMain(StandardTestDispatcher(testScheduler))` inside `runTest`
  and reset in `@AfterTest` rather than inside `runTest`, because resetting
  `Dispatchers.Main` while `WhileSubscribed` collectors are active throws.
* **M3 `modifiedSort` test expectation:** `NoteListing` reverses the whole
  comparator for descending order, so equal modified times tie-break by
  descending name (`b` before `a`); the test expects that order.
* **M13 scale test:** `advanceUntilIdle()` does not settle the 5 s polling loop
  running in `backgroundScope`, so the 600-file test uses `runCurrent()` and
  advances virtual time in 1 ms steps until `indexing == null` (final snapshot:
  600 notes, `indexing == null`).
* **Manual/emulator verification:** this environment has no KVM (`/dev/kvm` is
  absent) and no reachable adb device, so the instrumented
  `SafNoteFolderInstrumentedTest` and the M14 manual checklist on a device or
  emulator could not be run. `:androidApp:assembleDebugAndroidTest` compiles,
  and all JVM/host tests, `:androidApp:lintDebug` (no errors; two warnings),
  the APK build and the merged-manifest `INTERNET` check pass.

