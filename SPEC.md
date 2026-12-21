# Note — Build Specification

An offline plain-text note-taking app for Android, built as a sibling of the `reminder` and `glass` projects.
This document is written so that a smaller coding model can build the app **milestone by milestone**.
Read sections 0–3 once, then work on exactly one milestone at a time (section 4 onwards).

---

## 0. How to use this spec (read first)

1. Work **in order**: M1 → M14. Do not start a milestone before the previous milestone's *Acceptance* command passes.
2. Each milestone lists: **Goal**, **Files**, **Details** (signatures, rules, source), **Tests** (concrete cases) and **Acceptance** (commands that must pass).
3. Where this spec gives source code, copy it, then let the compiler be the final authority: fix imports and minor API drift, but **never change behaviour, names or signatures** that other milestones depend on.
4. Where this spec says "mirror `<file>` of Reminder", open that file in the sibling checkout (`../reminder`, see §1.2) and copy its structure, paddings and style. Replace names (`Reminder…` → `Note…`) and domain content.
5. **Do not** add libraries, modules, screens, settings or features that are not in this spec. **Do not** refactor earlier milestones unless a test in the current milestone forces it.
6. Write the tests of a milestone **together with** the code (test first when practical). A milestone is done only when its Acceptance commands pass **and** `git status` shows no stray build outputs.
7. If something in this spec contradicts the compiler or a library API, prefer the smallest change that keeps behaviour identical, and add a one-line note under the heading `## Deviations` at the end of `README.md`.
8. Commit after every milestone with message `M<n>: <title>`.

### 0.1 Glossary

| Term | Meaning |
|---|---|
| Notes folder | A user-chosen folder (Android Storage Access Framework tree) that contains the note files. It is the **single source of truth**. |
| Note | One file directly inside the notes folder. |
| Title | The **full file name** (e.g. `Shopping list`, `todo.txt`, `.hidden`). There is no separate title field on disk. |
| Body | The file's text content. |
| Revision | `(lastModified, size)` of a file, as reported by the document provider. Used to detect external changes. |
| Phase 1 | A single directory query returning name, size, modified time and id for every file. The list renders from this immediately. |
| Phase 2 | Background reading of file contents to check readability, build previews and fill the in-memory body cache. |

---

## 1. Product definition

### 1.1 Functional scope (all of it, nothing more)

* Create, edit, delete notes.
* Notes are stored as **plain text files** in the notes folder; the files are the only persistent copy of the content.
* List screen: search by title **and** body content, sort, filter.
* Editor screen: search text inside the note (find bar with next / previous and an "n of m" counter).
* The list updates **live** when files change on disk (created, edited, renamed, deleted by any other app).
* Everything works fully offline. The app declares **no** `INTERNET` permission.
* Settings: theme colour (6 Glass presets) and change of notes folder.
* English UI only. Light/dark follows the system.

### 1.2 Non-goals (do NOT build)

iOS, tags, pinning, folders/subfolders, trash/undo, rich text/markdown rendering, replace in editor, backup/restore, sync, widgets, notifications, app lock, on-disk index or database, Room, any network code, dark/light override, localisation other than English.

### 1.3 Project identity

| Item | Value |
|---|---|
| App name | `Note` |
| Repository / directory | `note` (sibling of `reminder` and `glass`) |
| Package root | `com.github.rtgitsrc.note` |
| `applicationId` | `com.github.rtgitsrc.note` |
| minSdk / compileSdk / targetSdk | 26 / 37 (minor 2) / 37 |
| Language / UI | Kotlin 2.5.0, Compose Multiplatform 1.13.0 (Material3 as base, **Glass** for look and feel) |
| Platforms | **Android only.** No iOS targets, no `iosMain`, no `iosApp`. All code except Android specifics must stay in `commonMain` and not use Android APIs, so iOS can be added later. |

### 1.4 Required sibling checkouts

The builder must have this layout on disk:

```
<workspace>/
  glass/      # https://github.com/rt-git-src/glass  (branch: master)  – modified in M2
  reminder/   # https://github.com/rt-git-src/reminder (branch: design-system-extraction) – READ-ONLY style reference
  note/       # this project
```

Glass is consumed exactly like Reminder does on branch `design-system-extraction`: a Gradle composite build
`includeBuild("../glass")` plus a **version-less** catalog entry `glass = { module = "com.github.rtgitsrc:glass" }`.
Kotlin, AGP and Compose Multiplatform versions must be identical in `note` and `glass`.
Reminder is only a style reference: never edit it.

---

## 2. Architecture (mirror of Reminder)

### 2.1 Modules

```
:domain      pure Kotlin (commonMain + jvm for tests). Models, pure logic, interfaces, repository engine. No Android, no Compose.
:data        DataStore-backed SettingsStore. (commonMain + jvm for tests)
:platform    Android implementation of the notes folder (Storage Access Framework). androidMain only.
:ui          Compose screens, ViewModels, navigation routes, Koin uiModule, strings. commonMain + androidMain (pickers, date formatting).
:composeApp  Composition root (NoteApp composable, Koin appModules). commonMain.
:androidApp  Application + MainActivity + manifest + resources.
```

Dependency direction: `androidApp → composeApp → (ui, data, platform) → domain`. `ui` depends only on `domain` (+ Glass). `data` and `platform` depend only on `domain`.

### 2.2 Conventions (identical to Reminder)

* **MVVM.** One `ViewModel` per screen exposing `StateFlow<XUiState>` built with
  `combine(...).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`.
  Screens are stateless composables: `XScreen(state, callbacks…)`; they collect state with `collectAsStateWithLifecycle()`.
* **Naming:** `XScreen`, `XViewModel`, `XUiState`, `SafNoteFolder`, `PreferencesSettingsStore`, `Fake…` for test fakes (hand-written, no mocking library).
* **Errors:** no exceptions across module boundaries for expected failures. Use the sealed result types defined in §3. Catch `CancellationException` and rethrow it; wrap platform calls with `try/catch`.
* **DI:** Koin. One module per layer: `dataModule`, `platformModule()`, `uiModule`, `appModule`. ViewModels use the `viewModel { }` DSL; the editor takes a parameter `(id: String)`.
* **Navigation:** Navigation Compose, type-safe `@Serializable` routes, single stack, no bottom bar, fade transitions 180 ms in / 140 ms out (copy `NavHost` from Reminder's `composeApp/.../app/App.kt`).
* **Strings:** all user-visible text in `ui/src/commonMain/composeResources/values/strings.xml`, read with `stringResource(Res.string.x)`. Generated class: `com.github.rtgitsrc.note.ui.resources.Res`.
* **Code style:** `kotlin.code.style=official`, 4 spaces, trailing commas, no wildcard imports.
* **Time is injected** (`NoteClock`), never read directly in domain/ViewModel logic.
* **No `println`/`Log` calls** in committed code.

### 2.3 Data flow overview

```
SAF tree ──list()/read/write──▶ NoteFolder (interface, domain) ◀── SafNoteFolder (platform, Android)
                                   │
              NoteRepository (domain engine: scan → diff → cache → snapshot)
                                   │  StateFlow/SharedFlow<NoteSnapshot>
                  ┌────────────────┴───────────────┐
            ListViewModel                     EditorViewModel
        (filter → search → sort)        (baseline revision, conflict banners)
```

Live updates are driven by three triggers merged into one "rescan" signal (§M4): a `ContentObserver` (debounced 300 ms),
a 5-second poll that only runs while a screen is collecting the snapshot (= app in the foreground), and a `RefreshBus` ping from `MainActivity.onResume`.

---

## 3. Fixed decisions (do not re-decide)

| # | Decision |
|---|---|
| D1 | Title = full file name. No extension is added, removed or required. All extensions are listed, including names that start with `.` (so Android's `.trashed-*` and `.nomedia` files appear as notes — this is intended). |
| D2 | Only direct children files of the notes folder. Subfolders and virtual documents are ignored. |
| D3 | A file is a **note** only if its bytes are valid UTF-8 (optional BOM), contain **no NUL byte in the first 8192 bytes** (after the BOM), and its size is **≤ 2 MiB (2 097 152 bytes)**. Anything else is silently not listed. |
| D4 | Line endings and BOM are preserved: on load, text is normalised to `\n` and the dominant ending (`CRLF` if any `\r\n`, else `CR` if any `\r`, else `LF`) plus BOM flag are remembered and re-applied on save. New notes: LF, no BOM. |
| D5 | Editor has explicit **Save** and **Cancel**. Nothing is written until Save. Back/Cancel with unsaved edits asks to confirm discarding. A new note creates its file on first Save. An empty body is allowed. |
| D6 | Saving writes directly over the file in truncate mode (`"wt"`). No temp files. Documents are created with MIME type `application/octet-stream` so providers never append `.txt`. |
| D7 | Delete is a hard delete after a confirm dialog. Available as swipe-left on a list row and as a Delete button in the editor. |
| D8 | List pipeline order: **filter → search → sort**. |
| D9 | Search is a case-insensitive **literal substring** match (query trimmed, not tokenised) against the title and the body. |
| D10 | Sort fields: `MODIFIED` (default, descending), `NAME`, `SIZE`; direction `ASCENDING`/`DESCENDING`. Name sort is case-insensitive and natural (`note 2` < `note 10`); ties by exact name. Filter: date preset `ALL`/`TODAY`/`LAST_7_DAYS`/`LAST_30_DAYS` on modified time. Sort and filter persist; the search query does not. |
| D11 | Identity of a note is its provider document id (`NoteId`). A rename can change the id; the repository returns the new entry. An external rename looks like "deleted + created". |
| D12 | Name rules (new titles and renames): trimmed; not empty; ≤ 100 chars; none of `/ \ : * ? " < > |` and no control characters (< 0x20, 0x7F); not exactly `.` or `..`; unique in the folder **ignoring case**. New note default title: first free of `Untitled`, `Untitled 2`, `Untitled 3`, … |
| D13 | Scale target: 5 000 notes. Memory cache of decoded bodies keyed by `(id, lastModified, size)`; only new/changed files are re-read. Phase-2 concurrency: 4 parallel reads. |
| D14 | Preferences (theme, sort, filter, notes-folder handle) live in Jetpack DataStore (Preferences). Nothing else is persisted by the app. |
| D15 | Editor text field uses the stable value-based `BasicTextField(value: TextFieldValue, …, visualTransformation)` API; find highlights are applied with a `VisualTransformation` using `OffsetMapping.Identity`. |
| D16 | Accessibility: each list row has a semantics custom action "Delete"; every icon has a content description (decorative icons use `null`). |

### 3.1 Result types (domain) — names are fixed

```kotlin
sealed interface FolderListing {
    data class Ok(val entries: List<NoteEntry>) : FolderListing
    data object AccessLost : FolderListing          // permission revoked / folder deleted
    data class Failed(val message: String) : FolderListing
}
sealed interface ReadResult {
    data class Bytes(val data: ByteArray, val entry: NoteEntry) : ReadResult
    data object TooLarge : ReadResult
    data object Missing : ReadResult
    data class Failed(val message: String) : ReadResult
}
sealed interface WriteResult {
    data class Written(val entry: NoteEntry) : WriteResult
    data object Missing : WriteResult
    data class Failed(val message: String) : WriteResult
}
sealed interface CreateResult {
    data class Created(val entry: NoteEntry) : CreateResult
    data object NameTaken : CreateResult
    data class Failed(val message: String) : CreateResult
}
sealed interface RenameResult {
    data class Renamed(val entry: NoteEntry) : RenameResult
    data object NameTaken : RenameResult
    data object Missing : RenameResult
    data class Failed(val message: String) : RenameResult
}
sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data object Missing : DeleteResult
    data class Failed(val message: String) : DeleteResult
}
```

(`ReadResult.Bytes` contains an array: do **not** make it a `data class` equality dependency in tests — compare fields.)

---

## 4. Repository layout (target state after M14)

```
note/
  README.md  settings.gradle.kts  build.gradle.kts  gradle.properties  gradlew(.bat)  .gitignore
  gradle/ libs.versions.toml  wrapper/  gradle-daemon-jvm.properties
  domain/   src/commonMain/kotlin/com/github/rtgitsrc/note/domain/{model,names,text,search,list,folder,repository,settings,events}
            src/commonTest/…   (Fakes.kt + tests)
  data/     src/commonMain/…/data/{PreferencesSettingsStore.kt, DataModule.kt}   src/jvmTest/…
  platform/ src/androidMain/…/platform/{SafNoteFolder.kt, SafNoteFolderFactory.kt, AndroidPlatformModule.kt}
  ui/       src/commonMain/kotlin/…/ui/{list,editor,settings,setup,navigation,theme,components,format,platform,di}
            src/commonMain/composeResources/values/strings.xml
            src/androidMain/…/ui/{platform/Pickers.android.kt, format/DateFormatting.android.kt}
            src/commonTest/…  (ViewModel tests)
  composeApp/ src/commonMain/…/app/{App.kt, AppModule.kt}
  androidApp/ src/main/{AndroidManifest.xml, kotlin/…/app/android/{NoteApplication.kt, MainActivity.kt}, res/…}
              src/androidTest/…  (SAF instrumented test + TestDocumentsProvider)
```

Every module's Android namespace: `com.github.rtgitsrc.note.<module>`; `androidApp` namespace `com.github.rtgitsrc.note.app.android`; `composeApp` namespace `com.github.rtgitsrc.note.app`.

---

## 5. Milestones

Legend: 📁 files · 🧪 tests · ✅ acceptance.

---

### M1 — Workspace: Gradle setup and an app that launches

**Goal:** an empty Android app named `Note` that builds, launches and shows the Glass background with the text "Note". Composite build with Glass works.

📁 **Create the `note/` directory as a git repository** and copy from `../reminder` (branch `design-system-extraction`) **unchanged**: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `gradle/gradle-daemon-jvm.properties`, `.gitignore`, `gradle.properties`.
Then create the files below.

**`settings.gradle.kts`** (copy of Reminder's with name and modules changed):

```kotlin
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Note"

includeBuild("../glass")

include(":domain")
include(":data")
include(":platform")
include(":ui")
include(":composeApp")
include(":androidApp")
```

**Root `build.gradle.kts`:**

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}
```

**`gradle/libs.versions.toml`** (Reminder's file minus Room/KSP/kaml/snakeyaml/sqlite, plus DataStore; keep the Kotlin/AGP/CMP/Gradle lines identical to Glass's):

```toml
[versions]
gradle = "9.9.3"
agp = "9.5.3"
kotlin = "2.5.0"
compose-multiplatform = "1.13.0"
koin = "4.2.2"
navigation = "2.10.0"
lifecycle = "2.11.0"
activity-compose = "1.13.0"
datetime = "0.8.0"
serialization = "1.13.0"
coroutines = "1.11.0"
datastore = "1.2.1"
test-runner = "1.7.0"
junit = "4.13.2"

compileSdk = "37"
compileSdkMinor = "2"
minSdk = "26"
targetSdk = "37"

[libraries]
glass = { module = "com.github.rtgitsrc:glass" }
kotlinx-coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
kotlinx-datetime = { module = "org.jetbrains.kotlinx:kotlinx-datetime", version.ref = "datetime" }
kotlinx-serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "serialization" }
kotlin-test = { module = "org.jetbrains.kotlin:kotlin-test", version.ref = "kotlin" }

androidx-datastore-preferences-core = { module = "androidx.datastore:datastore-preferences-core", version.ref = "datastore" }

koin-core = { module = "io.insert-koin:koin-core", version.ref = "koin" }
koin-compose = { module = "io.insert-koin:koin-compose", version.ref = "koin" }
koin-compose-viewmodel = { module = "io.insert-koin:koin-compose-viewmodel", version.ref = "koin" }
koin-android = { module = "io.insert-koin:koin-android", version.ref = "koin" }
koin-test = { module = "io.insert-koin:koin-test", version.ref = "koin" }
koin-core-viewmodel = { module = "io.insert-koin:koin-core-viewmodel", version.ref = "koin" }

navigation-compose = { module = "org.jetbrains.androidx.navigation:navigation-compose", version.ref = "navigation" }
lifecycle-viewmodel-compose = { module = "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
lifecycle-runtime-compose = { module = "org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activity-compose" }
compose-backhandler = { module = "org.jetbrains.compose.ui:ui-backhandler", version.ref = "compose-multiplatform" }

androidx-test-runner = { module = "androidx.test:runner", version.ref = "test-runner" }
junit = { module = "junit:junit", version.ref = "junit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
android-kmp = { id = "com.android.kotlin.multiplatform.library", version.ref = "agp" }
kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
compose-multiplatform = { id = "org.jetbrains.compose", version.ref = "compose-multiplatform" }
```

> `datastore = "1.2.1"` is the latest stable release at the time of writing. If Gradle cannot resolve it, use the newest stable `1.2.x`.

**`domain/build.gradle.kts`** (Reminder's, without iOS):

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
}

kotlin {
    android {
        namespace = "com.github.rtgitsrc.note.domain"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
```

**`data/build.gradle.kts`:**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
}

kotlin {
    android {
        namespace = "com.github.rtgitsrc.note.data"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":domain"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.androidx.datastore.preferences.core)
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
```

**`platform/build.gradle.kts`** (Android only):

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
}

kotlin {
    android {
        namespace = "com.github.rtgitsrc.note.platform"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":domain"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.koin.core)
            implementation(libs.androidx.datastore.preferences.core)
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
            implementation(libs.kotlinx.coroutines.android)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
```

**`ui/build.gradle.kts`** (Reminder's, without iOS, `reminder`→`note`):

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        withHostTest {}
        namespace = "com.github.rtgitsrc.note.ui"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":domain"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.compose.backhandler)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.koin.core.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.glass)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.github.rtgitsrc.note.ui.resources"
    generateResClass = always
}
```

**`composeApp/build.gradle.kts`:**

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.github.rtgitsrc.note.app"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":platform"))
            implementation(project(":domain"))
            implementation(project(":data"))
            implementation(project(":ui"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.navigation.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.glass)
        }
    }
}
```

**`androidApp/build.gradle.kts`** (Reminder's, with identity changed):

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.github.rtgitsrc.note.app.android"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "com.github.rtgitsrc.note"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
}

dependencies {
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
    implementation(project(":composeApp"))
    implementation(project(":domain"))
    implementation(project(":platform"))
    implementation(project(":ui"))
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.koin.android)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.koin.core.viewmodel)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.navigation.compose)
    implementation(libs.glass)
}
```

**`androidApp/src/main/AndroidManifest.xml`** — **no `<uses-permission>` at all** (offline, no network, no storage permission: the SAF grant is per folder):

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <application
        android:name=".NoteApplication"
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.Note">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTop"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

**Android resources** (`androidApp/src/main/res/`): copy `mipmap-anydpi-v26/ic_launcher*.xml`, `drawable/ic_launcher_*.xml`, `values/ic_launcher_background.xml` from Reminder unchanged. Create:
* `values/strings.xml`: `<string name="app_name">Note</string>`
* `values/themes.xml` and `values-night/themes.xml`: copy Reminder's, rename style `Theme.Reminder` → `Theme.Note` (keep the same Lavender window background colours `#F2EFF6` / `#0B090F`).

**Kotlin sources:**

`composeApp/src/commonMain/kotlin/com/github/rtgitsrc/note/app/App.kt`:

```kotlin
package com.github.rtgitsrc.note.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.github.rtgitsrc.glass.surface.GlassBackdrop
import com.github.rtgitsrc.glass.theme.GlassPalettes
import com.github.rtgitsrc.glass.theme.GlassTheme
import com.github.rtgitsrc.glass.theme.LocalGlassColors

@Composable
fun NoteApp() {
    GlassTheme(palette = GlassPalettes.Lavender) {
        GlassBackdrop {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Note", color = LocalGlassColors.current.text)
            }
        }
    }
}
```

`androidApp/src/main/kotlin/com/github/rtgitsrc/note/app/android/NoteApplication.kt`: `class NoteApplication : Application()` (empty for now).
`MainActivity.kt`: `ComponentActivity`, `enableEdgeToEdge()`, `setContent { NoteApp() }`.

**Also create** `README.md` with: what the app is, the sibling-checkout requirement (`../glass`), the build commands of §6, and the `## Deviations` heading (empty).

🧪 `domain/src/commonTest/kotlin/com/github/rtgitsrc/note/domain/SanityTest.kt`: one test `assertEquals(4, 2 + 2)` (proves `:domain:jvmTest` runs).

✅ **Acceptance**
```
./gradlew :domain:jvmTest
./gradlew :androidApp:assembleDebug
```
Manual: installing the debug APK shows the Lavender glass background with "Note" centred.

---

### M2 — Glass: eight new icons (work happens in `../glass`)

**Goal:** `GlassIcons` gets `Search`, `Edit`, `Sort`, `Filter`, `Close`, `ChevronLeft`, `ChevronUp`, `ChevronDown`; the Glass sample gallery shows them. Notes will consume them via `includeBuild`.

📁 In the **`../glass`** repository (create a branch `add-note-icons` there; do not touch `master`):
* `glass/src/commonMain/kotlin/com/github/rtgitsrc/glass/icons/Icons.kt` — add inside `object GlassIcons`.
* `sample/src/main/kotlin/com/github/rtgitsrc/glass/sample/MainActivity.kt` — add 8 entries to the icon list (the `"Plus" to GlassIcons.Plus, …` list around line 171).

Add exactly these (24×24 grid, same helpers as the existing icons; `Offset` is already imported in that file):

```kotlin
    val Search = GlassIcon { color, scale ->
        drawCircle(color, radius = 6.5f * scale, center = Offset(10.5f * scale, 10.5f * scale), style = glassStroke(scale))
        glassLine(15.5f, 15.5f, 20f, 20f, color, scale)
    }

    val Edit = GlassIcon { color, scale ->
        drawPath(
            glassPath(scale, 4f, 20f, 5f, 15.5f, 16f, 4.5f, 19.5f, 8f, 8.5f, 19f, 4f, 20f),
            color, style = glassStroke(scale),
        )
        glassLine(13.5f, 7f, 17f, 10.5f, color, scale)
    }

    val Sort = GlassIcon { color, scale ->
        glassLine(4f, 7f, 20f, 7f, color, scale)
        glassLine(4f, 12f, 15f, 12f, color, scale)
        glassLine(4f, 17f, 10f, 17f, color, scale)
    }

    val Filter = GlassIcon { color, scale ->
        drawPath(
            glassPath(scale, 4f, 5f, 20f, 5f, 14f, 12.5f, 14f, 19f, 10f, 19f, 10f, 12.5f, 4f, 5f),
            color, style = glassStroke(scale),
        )
    }

    val Close = GlassIcon { color, scale ->
        glassLine(6f, 6f, 18f, 18f, color, scale)
        glassLine(18f, 6f, 6f, 18f, color, scale)
    }

    val ChevronLeft = GlassIcon { color, scale ->
        drawPath(glassPath(scale, 15f, 5f, 8f, 12f, 15f, 19f), color, style = glassStroke(scale))
    }

    val ChevronUp = GlassIcon { color, scale ->
        drawPath(glassPath(scale, 5f, 15f, 12f, 8f, 19f, 15f), color, style = glassStroke(scale))
    }

    val ChevronDown = GlassIcon { color, scale ->
        drawPath(glassPath(scale, 5f, 9f, 12f, 16f, 19f, 9f), color, style = glassStroke(scale))
    }
```

Sample entries to add to the list: `"Search" to GlassIcons.Search`, `"Edit" to GlassIcons.Edit`, `"Sort" to GlassIcons.Sort`, `"Filter" to GlassIcons.Filter`, `"Close" to GlassIcons.Close`, `"ChevronLeft" to GlassIcons.ChevronLeft`, `"ChevronUp" to GlassIcons.ChevronUp`, `"ChevronDown" to GlassIcons.ChevronDown`.

Update Glass's `README.md` icon list if it enumerates icons (it currently says nine). Commit in the Glass repo: `Add Search, Edit, Sort, Filter, Close and Chevron icons`.

🧪 No unit test is meaningful for drawing code; the sample gallery is the visual check.

✅ **Acceptance** (run in `../glass`): `./gradlew :glass:allTests :sample:assembleDebug`. Then, in `note/`: `./gradlew :androidApp:assembleDebug` still passes (Notes now sees the new icons through `includeBuild`). Manual: open the sample app and confirm the 8 new icons are drawn legibly.

---

### M3 — Domain basics: models and pure logic

**Goal:** all pure, deterministic logic, fully unit-tested, no I/O, no coroutines.

📁 Package root `com.github.rtgitsrc.note.domain`, folder `domain/src/commonMain/kotlin/com/github/rtgitsrc/note/domain/`:

| File | Content |
|---|---|
| `model/Models.kt` | `NoteId`, `NoteRevision`, `NoteEntry`, `LineEnding`, `NoteText`, `Note`, `Previews` |
| `model/NoteClock.kt` | `interface NoteClock` |
| `names/NoteNames.kt` | `NameError`, `NameCheck`, `NoteNames` |
| `text/TextCodec.kt` | `TextCodec` (decode / encode, D3 + D4) |
| `search/TextSearch.kt` | `TextSearch` (literal case-insensitive find, match navigation) |
| `search/NoteSearch.kt` | `Snippet`, `SearchMatch`, `NoteSearch` |
| `list/ListModels.kt` | `SortField`, `SortDirection`, `SortOrder`, `DateFilter`, `ListQuery`, `NoteRow` |
| `list/NoteListing.kt` | `NoteListing.build`, `naturalCompare` |
| `settings/ThemeColour.kt` | `ThemeColour` enum |

#### `model/Models.kt`

```kotlin
package com.github.rtgitsrc.note.domain.model

import kotlin.jvm.JvmInline

@JvmInline
value class NoteId(val value: String)

/** What the document provider reports; used to detect external changes. */
data class NoteRevision(val lastModified: Long, val size: Long)

/** Phase-1 information about one file. [name] is the full file name = the note's title. */
data class NoteEntry(
    val id: NoteId,
    val name: String,
    val lastModified: Long,
    val size: Long,
) {
    val revision: NoteRevision get() = NoteRevision(lastModified, size)
}

enum class LineEnding(val sequence: String) { LF("\n"), CRLF("\r\n"), CR("\r") }

/** Decoded file content. [text] always uses `\n`; [lineEnding] and [hasBom] are re-applied by [com.github.rtgitsrc.note.domain.text.TextCodec.encode]. */
data class NoteText(
    val text: String,
    val lineEnding: LineEnding = LineEnding.LF,
    val hasBom: Boolean = false,
)

/** A listed note. [text] is null until phase 2 has read the file. */
data class Note(
    val entry: NoteEntry,
    val text: NoteText? = null,
    val preview: String = "",
) {
    val id: NoteId get() = entry.id
    val name: String get() = entry.name
    val body: String? get() = text?.text
}

object Previews {
    const val MAX_LENGTH = 160

    /** First non-blank line, trimmed, at most [MAX_LENGTH] characters. Empty string if there is none. */
    fun of(text: String): String {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return if (line.length <= MAX_LENGTH) line else line.substring(0, MAX_LENGTH)
    }
}
```

#### `model/NoteClock.kt`

```kotlin
package com.github.rtgitsrc.note.domain.model

interface NoteClock {
    fun nowMillis(): Long
    /** Epoch millis of 00:00 today in the device time zone. */
    fun startOfTodayMillis(): Long
}
```

#### `names/NoteNames.kt`

```kotlin
package com.github.rtgitsrc.note.domain.names

enum class NameError { EMPTY, TOO_LONG, FORBIDDEN_CHARACTER, RESERVED }

sealed interface NameCheck {
    data class Ok(val name: String) : NameCheck
    data class Invalid(val error: NameError) : NameCheck
}

object NoteNames {
    const val MAX_LENGTH = 100
    private val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** Applies rule D12 except uniqueness. The returned name is trimmed. */
    fun validate(raw: String): NameCheck {
        val name = raw.trim()
        return when {
            name.isEmpty() -> NameCheck.Invalid(NameError.EMPTY)
            name.length > MAX_LENGTH -> NameCheck.Invalid(NameError.TOO_LONG)
            name.any { it in FORBIDDEN || it.code < 0x20 || it.code == 0x7F } ->
                NameCheck.Invalid(NameError.FORBIDDEN_CHARACTER)
            name == "." || name == ".." -> NameCheck.Invalid(NameError.RESERVED)
            else -> NameCheck.Ok(name)
        }
    }

    /** True when [name] equals one of [existingNames] ignoring case. */
    fun isTaken(name: String, existingNames: Collection<String>): Boolean =
        existingNames.any { it.equals(name, ignoreCase = true) }

    /** `Untitled`, `Untitled 2`, `Untitled 3`, … – the first one not taken. */
    fun nextUntitled(existingNames: Collection<String>): String {
        if (!isTaken("Untitled", existingNames)) return "Untitled"
        var n = 2
        while (isTaken("Untitled $n", existingNames)) n++
        return "Untitled $n"
    }
}
```

#### `text/TextCodec.kt`

```kotlin
package com.github.rtgitsrc.note.domain.text

import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteText

object TextCodec {
    const val MAX_BYTES: Long = 2L * 1024 * 1024
    private const val SNIFF_BYTES = 8192

    sealed interface DecodeResult {
        data class Text(val value: NoteText) : DecodeResult
        data object NotText : DecodeResult
    }

    fun decode(bytes: ByteArray): DecodeResult {
        val hasBom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        val start = if (hasBom) 3 else 0
        val sniffEnd = minOf(bytes.size, start + SNIFF_BYTES)
        for (i in start until sniffEnd) {
            if (bytes[i] == 0.toByte()) return DecodeResult.NotText
        }
        val raw = try {
            bytes.decodeToString(start, bytes.size, throwOnInvalidSequence = true)
        } catch (e: Exception) {
            return DecodeResult.NotText
        }
        val ending = when {
            raw.contains("\r\n") -> LineEnding.CRLF
            raw.contains('\r') -> LineEnding.CR
            else -> LineEnding.LF
        }
        val normalised = if (ending == LineEnding.LF) raw else raw.replace("\r\n", "\n").replace('\r', '\n')
        return DecodeResult.Text(NoteText(normalised, ending, hasBom))
    }

    fun encode(note: NoteText): ByteArray {
        val body = if (note.lineEnding == LineEnding.LF) note.text else note.text.replace("\n", note.lineEnding.sequence)
        val data = body.encodeToByteArray()
        return if (note.hasBom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + data else data
    }
}
```

#### `search/TextSearch.kt`

```kotlin
package com.github.rtgitsrc.note.domain.search

object TextSearch {
    /**
     * All non-overlapping, case-insensitive occurrences of [query] in [text], left to right.
     * Ranges are inclusive (`first..last`). Empty query → empty list. The query is used as is (not trimmed).
     */
    fun findAll(text: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val result = ArrayList<IntRange>()
        var from = 0
        while (from <= text.length - query.length) {
            val i = text.indexOf(query, from, ignoreCase = true)
            if (i < 0) break
            result += i..(i + query.length - 1)
            from = i + query.length
        }
        return result
    }

    /** Index of the next match with wrap-around. [current] = -1 means "none selected yet". Count 0 → -1. */
    fun next(current: Int, count: Int): Int = if (count == 0) -1 else (current + 1) % count

    /** Index of the previous match with wrap-around. Count 0 → -1. */
    fun previous(current: Int, count: Int): Int = when {
        count == 0 -> -1
        current <= 0 -> count - 1
        else -> current - 1
    }

    /** Index of the first match whose start is ≥ [offset]; 0 if none; -1 if [matches] is empty. */
    fun indexAtOrAfter(matches: List<IntRange>, offset: Int): Int {
        if (matches.isEmpty()) return -1
        val i = matches.indexOfFirst { it.first >= offset }
        return if (i >= 0) i else 0
    }
}
```

#### `search/NoteSearch.kt`

```kotlin
package com.github.rtgitsrc.note.domain.search

import com.github.rtgitsrc.note.domain.model.Note

/** One line of body text around the first match. [highlights] are inclusive ranges inside [text]. */
data class Snippet(val text: String, val highlights: List<IntRange>)

data class SearchMatch(
    val titleHighlights: List<IntRange>,
    val snippet: Snippet?,
)

object NoteSearch {
    private const val BEFORE = 30
    private const val AFTER = 70

    /**
     * Matches [rawQuery] (trimmed, literal, case-insensitive) against title and body.
     * Returns null when neither matches. A body that is not loaded yet (`null`) only matches by title.
     * The snippet exists only when the body matches.
     */
    fun match(note: Note, rawQuery: String): SearchMatch? {
        val query = rawQuery.trim()
        if (query.isEmpty()) return null
        val titleHits = TextSearch.findAll(note.name, query)
        val body = note.body
        val bodyStart = body?.indexOf(query, ignoreCase = true) ?: -1
        if (titleHits.isEmpty() && bodyStart < 0) return null
        val snippet = if (body != null && bodyStart >= 0) snippetAround(body, bodyStart, query) else null
        return SearchMatch(titleHits, snippet)
    }

    internal fun snippetAround(body: String, matchStart: Int, query: String): Snippet {
        val lineStart = body.lastIndexOf('\n', matchStart - 1) + 1
        val lineEnd = body.indexOf('\n', matchStart).let { if (it < 0) body.length else it }
        val start = maxOf(lineStart, matchStart - BEFORE)
        val end = minOf(lineEnd, matchStart + query.length + AFTER)
        val text = (if (start > lineStart) "…" else "") +
            body.substring(start, end).trim() +
            (if (end < lineEnd) "…" else "")
        return Snippet(text, TextSearch.findAll(text, query))
    }
}
```

#### `list/ListModels.kt`

```kotlin
package com.github.rtgitsrc.note.domain.list

import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.search.SearchMatch

enum class SortField { MODIFIED, NAME, SIZE }
enum class SortDirection { ASCENDING, DESCENDING }
enum class DateFilter { ALL, TODAY, LAST_7_DAYS, LAST_30_DAYS }

data class SortOrder(
    val field: SortField = SortField.MODIFIED,
    val direction: SortDirection = SortDirection.DESCENDING,
)

data class ListQuery(
    val search: String = "",
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
)

/** One visible row. [match] is null when no search is active. */
data class NoteRow(val note: Note, val match: SearchMatch?)
```

#### `list/NoteListing.kt`

```kotlin
package com.github.rtgitsrc.note.domain.list

import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.search.NoteSearch

object NoteListing {
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /** Pipeline D8: filter → search → sort. */
    fun build(notes: List<Note>, query: ListQuery, clock: NoteClock): List<NoteRow> {
        val cutoff: Long? = when (query.dateFilter) {
            DateFilter.ALL -> null
            DateFilter.TODAY -> clock.startOfTodayMillis()
            DateFilter.LAST_7_DAYS -> clock.nowMillis() - 7 * DAY_MILLIS
            DateFilter.LAST_30_DAYS -> clock.nowMillis() - 30 * DAY_MILLIS
        }
        val filtered = if (cutoff == null) notes else notes.filter { it.entry.lastModified >= cutoff }
        val search = query.search.trim()
        val rows = if (search.isEmpty()) {
            filtered.map { NoteRow(it, null) }
        } else {
            filtered.mapNotNull { note -> NoteSearch.match(note, search)?.let { NoteRow(note, it) } }
        }
        return rows.sortedWith(comparatorFor(query.sort))
    }

    private fun comparatorFor(order: SortOrder): Comparator<NoteRow> {
        val ascending = Comparator<NoteRow> { a, b ->
            val primary = when (order.field) {
                SortField.MODIFIED -> a.note.entry.lastModified.compareTo(b.note.entry.lastModified)
                SortField.SIZE -> a.note.entry.size.compareTo(b.note.entry.size)
                SortField.NAME -> naturalCompare(a.note.name, b.note.name)
            }
            if (primary != 0) {
                primary
            } else {
                val byName = naturalCompare(a.note.name, b.note.name)
                if (byName != 0) byName else a.note.name.compareTo(b.note.name)
            }
        }
        return if (order.direction == SortDirection.DESCENDING) ascending.reversed() else ascending
    }
}

/** Case-insensitive comparison where runs of digits compare by numeric value ("note 2" < "note 10"). */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val ei = digitRunEnd(a, i)
            val ej = digitRunEnd(b, j)
            val ra = a.substring(i, ei).trimStart('0')
            val rb = b.substring(j, ej).trimStart('0')
            if (ra.length != rb.length) return ra.length.compareTo(rb.length)
            val c = ra.compareTo(rb)
            if (c != 0) return c
            i = ei
            j = ej
        } else {
            val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (c != 0) return c
            i++
            j++
        }
    }
    return (a.length - i).compareTo(b.length - j)
}

private fun digitRunEnd(s: String, start: Int): Int {
    var e = start
    while (e < s.length && s[e].isDigit()) e++
    return e
}
```

#### `settings/ThemeColour.kt`

```kotlin
package com.github.rtgitsrc.note.domain.settings

enum class ThemeColour(val storageId: String) {
    LAVENDER("lavender"), SKY("sky"), MINT("mint"), PEACH("peach"), ROSE("rose"), SAND("sand");

    companion object {
        fun fromStorageId(id: String?): ThemeColour? = entries.firstOrNull { it.storageId == id }
    }
}
```

🧪 **Tests** (`domain/src/commonTest/kotlin/…/domain/`), all in `kotlin.test`. Create `Fakes.kt` containing `FakeNoteClock(var now: Long, var startOfToday: Long) : NoteClock` and a helper `fun note(name: String, body: String? = "", modified: Long = 0, size: Long = body?.length?.toLong() ?: 0, id: String = name): Note` that builds a `Note` with `NoteEntry(NoteId(id), name, modified, size)`, `text = body?.let { NoteText(it) }` and `preview = Previews.of(body ?: "")`.

| Test class | Cases (input → expected) |
|---|---|
| `NoteNamesTest` | `"  a  "` → `Ok("a")`; `""` and `"   "` → `EMPTY`; 100 chars → Ok, 101 chars → `TOO_LONG`; each of `a/b`, `a\b`, `a:b`, `a*b`, `a?b`, `a"b`, `a<b`, `a>b`, `a|b` → `FORBIDDEN_CHARACTER`; `"a\u0001b"` → `FORBIDDEN_CHARACTER`; `"."`, `".."` → `RESERVED`; `".hidden"`, `"todo.txt"`, `"no extension"`, `"日本語"` → Ok. `isTaken("ABC", listOf("abc"))` true; `isTaken("abd", listOf("abc"))` false. `nextUntitled(emptyList())` = `"Untitled"`; with `["Untitled"]` → `"Untitled 2"`; with `["untitled","Untitled 2"]` → `"Untitled 3"`; with `["Untitled 2"]` → `"Untitled"`. |
| `TextCodecTest` | ASCII bytes → `Text("hi")` LF no BOM; `EF BB BF` + `"hi"` → hasBom true, text `"hi"`; `"a\r\nb\r\n"` → CRLF, text `"a\nb\n"`; `"a\rb"` → CR, text `"a\nb"`; mixed `"a\r\nb\nc"` → CRLF, text `"a\nb\nc"`; empty array → `Text("")`; BOM only → `Text("")` hasBom; byte `0x00` at index 5 → NotText; NUL after index 8192 (+3 with BOM) is **not** detected by the sniff but the file is still valid UTF-8 → Text; invalid UTF-8 (`0xC3 0x28`) → NotText; `encode(decode(x))` returns the original bytes for: LF text, CRLF text, CR text, BOM+CRLF text, a text with `é` and an emoji. `encode(NoteText("a\nb"))` → `"a\nb"` bytes. |
| `TextSearchTest` | `findAll("Abcabc","abc")` → `[0..2, 3..5]`; `findAll("aaaa","aa")` → `[0..1, 2..3]` (non-overlapping); `findAll("abc","")` → empty; `findAll("abc","abcd")` → empty; `findAll("ÄÖ","äö")` → `[0..1]`. `next(-1,3)`=0, `next(2,3)`=0, `next(0,0)`=-1. `previous(0,3)`=2, `previous(-1,3)`=2, `previous(2,3)`=1, `previous(0,0)`=-1. `indexAtOrAfter(listOf(2..3, 8..9), 5)`=1; `…, 10)`=0; empty list → -1. |
| `NoteSearchTest` | Title-only hit: `match(note("Shopping","milk"),"shop")` → titleHighlights `[0..3]`, snippet null. Body-only: `match(note("a","buy MILK today"),"milk")` → title `[]`, snippet text `"buy MILK today"`, highlights `[4..7]`. Both. No hit → null. Blank query → null. Query is trimmed (`"  milk "` same as `"milk"`). Body `null` → only title can match. Multi-line body: only the **line** containing the first match is used. Long line: body = 100×`x` + `"needle"` + 100×`y`, query `needle` → text starts with `"…"`, ends with `"…"`, contains `needle`, highlight range points exactly at `needle` inside the final text (`text.substring(r.first, r.last + 1).equals("needle", ignoreCase = true)`), and `text.length <= 30 + 6 + 70 + 2`. Match at the very start of the body (index 0) must not crash. |
| `NoteListingTest` | Pipeline order: with filter `TODAY`, a note outside today that matches the search is excluded. Date filters with `FakeNoteClock(now = 100 days, startOfToday = now - 3 h)`: `TODAY` keeps `modified = now - 1 h` and drops `now - 5 h`; `LAST_7_DAYS` keeps `now - 6 days`, drops `now - 8 days`; `LAST_30_DAYS` keeps `now - 29 days`, drops `now - 31 days`; `ALL` keeps all. Sort MODIFIED desc (default) newest first; asc oldest first; ties broken by name. Sort NAME asc: `["b","A","a10","a2"]` → `["A","a2","a10","b"]` (case-insensitive natural); NAME desc is the exact reverse. SIZE desc. Search + sort: rows carry `match`. Empty search → `match == null`. |
| `NaturalCompareTest` | `("a2","a10") < 0`; `("a02","a2")`: equal numeric value → compares as equal-then-length: result must be `0` when only leading zeros differ and nothing follows; `("Apple","apple")` = 0 (the exact-name tie-break lives in `NoteListing`); `("a","ab") < 0`; `("","a") < 0`; `("file9","file10") < 0`. |
| `PreviewsTest` | `"\n\n  hello  \nworld"` → `"hello"`; `""` → `""`; 200-char line → length 160. |

✅ **Acceptance:** `./gradlew :domain:jvmTest` (all green).

---

### M4 — Domain repository engine (scan, diff, cache, mutations)

**Goal:** the engine that turns a `NoteFolder` into a live `NoteSnapshot`, plus save/delete/open with conflict detection. Pure Kotlin + coroutines, fully tested with fakes.

📁 `domain/src/commonMain/kotlin/com/github/rtgitsrc/note/domain/`:

| File | Content |
|---|---|
| `events/RefreshBus.kt` | copy of Reminder's `domain/events/RefreshBus.kt`, package changed (see snippet) |
| `folder/NoteFolder.kt` | `NoteFolder`, `NoteFolderFactory` and the result types of §3.1 |
| `settings/SettingsStore.kt` | `SettingsStore`, `ListPreferences` (needed by the engine to know the folder handle) |
| `repository/NoteRepository.kt` | `NoteRepository`, `NoteSnapshot`, `FolderStatus`, `IndexProgress`, `OpenResult`, `SaveResult` |
| `repository/FolderNoteRepository.kt` | the implementation |

```kotlin
// events/RefreshBus.kt
package com.github.rtgitsrc.note.domain.events

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** App-level nudge ("rescan now"), e.g. from MainActivity.onResume or after a local mutation. */
class RefreshBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events: SharedFlow<Unit> = _events
    fun ping() { _events.tryEmit(Unit) }
}
```

```kotlin
// folder/NoteFolder.kt  (result types are in §3.1 of this spec – put them in the same file)
package com.github.rtgitsrc.note.domain.folder

interface NoteFolder {
    /** Phase 1: direct child **files** only (no directories, no virtual documents), one provider query. */
    suspend fun list(): FolderListing
    suspend fun stat(id: NoteId): NoteEntry?
    /** Reads at most [maxBytes]; larger files give [ReadResult.TooLarge]. */
    suspend fun read(id: NoteId, maxBytes: Long): ReadResult
    /** Fails with [CreateResult.NameTaken] when a file with this name exists (ignoring case). Never silently renames. */
    suspend fun create(name: String, bytes: ByteArray): CreateResult
    /** Replaces the whole content (truncate + write). */
    suspend fun write(id: NoteId, bytes: ByteArray): WriteResult
    suspend fun rename(id: NoteId, newName: String): RenameResult
    suspend fun delete(id: NoteId): DeleteResult
    /** Cold flow; collecting registers the provider's change observer. Emits Unit on any reported change. */
    fun changes(): Flow<Unit>
}

fun interface NoteFolderFactory {
    /** [handle] is the opaque folder handle saved in settings (the SAF tree URI as a string). */
    fun open(handle: String): NoteFolder
}
```

```kotlin
// settings/SettingsStore.kt
package com.github.rtgitsrc.note.domain.settings

interface SettingsStore {
    val themeColour: Flow<ThemeColour>
    /** Opaque folder handle, null until the user picked a folder. */
    val notesFolder: Flow<String?>
    val listPreferences: Flow<ListPreferences>
    suspend fun setThemeColour(colour: ThemeColour)
    suspend fun setNotesFolder(handle: String?)
    suspend fun setSortOrder(order: SortOrder)
    suspend fun setDateFilter(filter: DateFilter)
}

data class ListPreferences(
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
)
```

```kotlin
// repository/NoteRepository.kt
package com.github.rtgitsrc.note.domain.repository

enum class FolderStatus { NO_FOLDER, LOADING, READY, ACCESS_LOST, ERROR }

data class IndexProgress(val done: Int, val total: Int)

data class NoteSnapshot(
    val status: FolderStatus = FolderStatus.LOADING,
    val notes: List<Note> = emptyList(),
    /** Non-null while phase 2 is still reading files. */
    val indexing: IndexProgress? = null,
    val errorMessage: String? = null,
)

sealed interface OpenResult {
    data class Opened(val entry: NoteEntry, val text: NoteText) : OpenResult
    data object Missing : OpenResult
    /** Binary, invalid UTF-8 or larger than 2 MiB. */
    data object NotText : OpenResult
    data class Failed(val message: String) : OpenResult
}

sealed interface SaveResult {
    data class Saved(val entry: NoteEntry, val text: NoteText) : SaveResult
    /** The file changed (or vanished: [current] == null) since the editor loaded it. */
    data class Stale(val current: NoteEntry?) : SaveResult
    data class InvalidName(val error: NameError) : SaveResult
    data object NameTaken : SaveResult
    data class Failed(val message: String) : SaveResult
}

interface NoteRepository {
    /** Hot while collected. Polling and observing only run while there is at least one collector (plus 5 s grace). */
    val snapshot: StateFlow<NoteSnapshot>

    suspend fun open(id: NoteId): OpenResult

    /**
     * [id] == null creates a new note. For an existing note [expected] is the revision the editor loaded.
     * [overwrite] skips the stale check (and re-creates the file if it vanished).
     * The title is validated with [NoteNames] (D12). Name uniqueness ignores case.
     */
    suspend fun save(
        id: NoteId?,
        expected: NoteRevision?,
        title: String,
        text: NoteText,
        overwrite: Boolean = false,
    ): SaveResult

    suspend fun delete(id: NoteId): DeleteResult

    /** Existing note names, used by the editor to propose "Untitled N" and to pre-check collisions. */
    suspend fun existingNames(): List<String>
}
```

#### `FolderNoteRepository` — required behaviour

Constructor (all injected, no globals):

```kotlin
class FolderNoteRepository(
    private val settings: SettingsStore,
    private val factory: NoteFolderFactory,
    private val refreshBus: RefreshBus,
    scope: CoroutineScope,                       // application scope in production; backgroundScope in tests
    private val pollIntervalMillis: Long = 5_000,
    private val observerDebounceMillis: Long = 300,
    private val readConcurrency: Int = 4,
    private val progressChunk: Int = 50,
) : NoteRepository
```

**Snapshot pipeline**

```text
snapshot = settings.notesFolder.distinctUntilChanged()
    .flatMapLatest { handle ->
        if (handle == null) flowOf(NoteSnapshot(status = NO_FOLDER))
        else scanFlow(folderFor(handle)).onStart { emit(NoteSnapshot(status = FolderStatus.LOADING)) }
    }
    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), NoteSnapshot(status = LOADING))
```

`scanFlow(folder)`:

```text
triggers = merge(
    flowOf(Unit),                                            // initial scan
    folder.changes().debounce(observerDebounceMillis),       // @OptIn(FlowPreview::class)
    refreshBus.events,                                       // resume / after local mutations
    flow { while (true) { delay(pollIntervalMillis); emit(Unit) } },   // polling safety net
)
triggers.conflate().transformLatest { scanOnce(folder) }     // each scan may emit several snapshots
```

`folderFor(handle)` keeps the **last** `(handle, NoteFolder)` pair and returns the same instance for the same handle (so mutations and scans share one object).

**`scanOnce(folder)`** (runs inside `transformLatest`; a new trigger cancels a running scan, so only one scan touches the cache at a time):

1. `listing = folder.list()`
   * `AccessLost` → emit `NoteSnapshot(status = ACCESS_LOST)`; return.
   * `Failed(m)` → emit the previous snapshot content with `status = ERROR, errorMessage = m` (keep the notes already shown); return.
   * `Ok(entries)` → continue.
2. `candidates = entries.filter { it.size <= TextCodec.MAX_BYTES }` (D3: oversized files are never listed).
3. Prune the cache: remove ids that are not in `candidates`.
4. `toLoad = candidates.filter { cache[it.id]?.revision != it.revision }`.
5. **Emit phase-1 snapshot** immediately: `status = READY`, `notes = buildNotes(candidates)`, `indexing = if (toLoad.isEmpty()) null else IndexProgress(0, toLoad.size)`.
6. **Phase 2:** for `chunk in toLoad.chunked(progressChunk)`: read the chunk's files in parallel (`async` + a `Semaphore(readConcurrency)`), `awaitAll`, then write results into the cache in this coroutine, then emit a snapshot with `IndexProgress(done, total)`; the last emission has `indexing = null`.
   * Loading one file: `folder.read(id, MAX_BYTES)` → `Bytes` → `TextCodec.decode` → `Text(v)` ⇒ `Cached(revision = entry.revision, text = v, preview = Previews.of(v.text))`; `NotText` ⇒ `Cached(revision, text = null)` (= rejected); `TooLarge` ⇒ rejected; `Missing` or `Failed` ⇒ **do not cache** (the next scan retries/prunes).

`buildNotes(candidates)`: for each entry, `c = cache[entry.id]`; if `c == null` → `Note(entry)` (body not loaded yet); if `c.text == null` → **skip** (rejected: not text); else `Note(entry, c.text, c.preview)` — a cached entry with an *older* revision still supplies its old text until the new read finishes (avoids flicker).

The cache is a plain `HashMap<NoteId, Cached>` touched **only** from `scanOnce`.

**Mutations** (`open`, `save`, `delete`, `existingNames`) run on the caller's coroutine and use the folder for the *current* handle: `settings.notesFolder.first() ?: return Failed("No notes folder")` then `folderFor(handle)`. After every successful mutation call `refreshBus.ping()`.

`open(id)`: `folder.read(id, MAX_BYTES)` → `Bytes` ⇒ decode (`Text` ⇒ `Opened(entry, text)`, `NotText` ⇒ `NotText`); `TooLarge` ⇒ `NotText`; `Missing` ⇒ `Missing`; `Failed(m)` ⇒ `Failed(m)`.

`save(id, expected, title, text, overwrite)`:

1. `NoteNames.validate(title)` → `Invalid(e)` ⇒ `SaveResult.InvalidName(e)`; else `name`.
2. `listing = folder.list()`; not `Ok` ⇒ `Failed(...)`. `bytes = TextCodec.encode(text)`.
3. **New note** (`id == null`) or (`id != null`, the file is not in the listing, and `overwrite == true`): if `isTaken(name, all names)` ⇒ `NameTaken`; `folder.create(name, bytes)` → `Created(e)` ⇒ `Saved(e, text)`; `NameTaken` ⇒ `NameTaken`; `Failed(m)` ⇒ `Failed(m)`.
4. **Existing note** (`id != null`): `current = listing.entries.firstOrNull { it.id == id }`.
   * `current == null` (and `overwrite == false`) ⇒ `Stale(null)`.
   * `!overwrite && expected != null && current.revision != expected` ⇒ `Stale(current)`.
   * `renaming = name != current.name`. If `renaming` and `isTaken(name, names of all *other* entries)` ⇒ `NameTaken` (a case-only rename of the same file is allowed).
   * `folder.write(id, bytes)` → `Written(e1)` | `Missing` ⇒ `Stale(null)` | `Failed(m)` ⇒ `Failed(m)`.
   * If `renaming`: `folder.rename(id, name)` → `Renamed(e2)` (use `e2`) | `NameTaken` ⇒ `NameTaken` | `Missing` ⇒ `Stale(null)` | `Failed(m)` ⇒ `Failed(m)`.
   * Return `Saved(finalEntry, text)`; `refreshBus.ping()`.

`delete(id)`: pass the folder result through; ping on `Deleted`.

`existingNames()`: names from `folder.list()` (empty list if not `Ok`).

#### Test fakes (`domain/src/commonTest/…/Fakes.kt`, add to the file created in M3)

```kotlin
class FakeNoteFolder : NoteFolder {
    private class Doc(var name: String, var bytes: ByteArray, var modified: Long)
    private val docs = LinkedHashMap<String, Doc>()          // id -> doc
    private var nextId = 1
    private var clock = 1_000L                               // strictly increasing "lastModified"
    private val changeFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    var emitChanges = true               // set false to test polling only
    var listOverride: FolderListing? = null   // e.g. AccessLost / Failed
    var listCount = 0; private set
    var readCount = 0; private set

    private fun entry(id: String, d: Doc) = NoteEntry(NoteId(id), d.name, d.modified, d.bytes.size.toLong())
    private fun touch() = ++clock

    /** Simulates another app creating/overwriting a file. */
    fun externalWrite(name: String, bytes: ByteArray): NoteId {
        val existing = docs.entries.firstOrNull { it.value.name == name }
        val id = existing?.key ?: "id-${nextId++}"
        docs[id] = Doc(name, bytes, touch())
        if (emitChanges) changeFlow.tryEmit(Unit)
        return NoteId(id)
    }
    fun externalWrite(name: String, text: String) = externalWrite(name, text.encodeToByteArray())
    fun externalDelete(name: String) { docs.entries.removeAll { it.value.name == name }; if (emitChanges) changeFlow.tryEmit(Unit) }
    fun externalRename(old: String, new: String) { /* new id, same bytes, new modified; emit */ }
    fun bytesOf(name: String): ByteArray? = docs.values.firstOrNull { it.name == name }?.bytes
    fun names(): List<String> = docs.values.map { it.name }

    override suspend fun list(): FolderListing { listCount++; return listOverride ?: FolderListing.Ok(docs.map { entry(it.key, it.value) }) }
    override suspend fun stat(id: NoteId) = docs[id.value]?.let { entry(id.value, it) }
    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult {
        readCount++
        val d = docs[id.value] ?: return ReadResult.Missing
        return if (d.bytes.size > maxBytes) ReadResult.TooLarge else ReadResult.Bytes(d.bytes.copyOf(), entry(id.value, d))
    }
    override suspend fun create(name: String, bytes: ByteArray): CreateResult {
        if (docs.values.any { it.name.equals(name, ignoreCase = true) }) return CreateResult.NameTaken
        val id = "id-${nextId++}"; docs[id] = Doc(name, bytes, touch())
        return CreateResult.Created(entry(id, docs.getValue(id)))
    }
    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult {
        val d = docs[id.value] ?: return WriteResult.Missing
        d.bytes = bytes; d.modified = touch(); return WriteResult.Written(entry(id.value, d))
    }
    override suspend fun rename(id: NoteId, newName: String): RenameResult {
        val d = docs[id.value] ?: return RenameResult.Missing
        if (docs.any { it.key != id.value && it.value.name.equals(newName, ignoreCase = true) }) return RenameResult.NameTaken
        d.name = newName   // the id stays the same in the fake
        return RenameResult.Renamed(entry(id.value, d))
    }
    override suspend fun delete(id: NoteId): DeleteResult =
        if (docs.remove(id.value) != null) DeleteResult.Deleted else DeleteResult.Missing
    override fun changes(): Flow<Unit> = changeFlow
}

class FakeSettingsStore(initialFolder: String? = "tree://fake") : SettingsStore { /* MutableStateFlow for every property + setters */ }
class FakeNoteFolderFactory(val folder: FakeNoteFolder = FakeNoteFolder()) : NoteFolderFactory {
    val opened = mutableListOf<String>()
    var folders = mutableMapOf<String, NoteFolder>()          // optional per-handle override
    override fun open(handle: String): NoteFolder { opened += handle; return folders[handle] ?: folder }
}
```
(`var bytes` inside `Doc` is a `var` field; complete the `externalRename` and `FakeSettingsStore` bodies yourself following the comments.)

🧪 **Tests** (`FolderNoteRepositoryTest`, using `kotlinx.coroutines.test.runTest` and `backgroundScope` as the repository scope; collect `repository.snapshot` in `backgroundScope.launch { … }` and advance with `advanceTimeBy` / `runCurrent`):

1. **Initial load:** folder with `a` ("alpha"), `b` ("beta") → snapshots progress `LOADING` → `READY` with 2 notes whose `body == null` → both bodies loaded (`preview == "alpha"`), final `indexing == null`.
2. **Not text is dropped:** a file with a `0x00` byte, a file with invalid UTF-8 → listed in phase 1 (body null) and **gone** after phase 2. A file `> 2 MiB` (`ByteArray(2 * 1024 * 1024 + 1)`) is **never** in any snapshot. `.hidden` file with valid text is listed.
3. **Cache:** after the first full load note `readCount`; trigger 3 more scans (`refreshBus.ping()` + `runCurrent`); `readCount` unchanged and `listCount` grew. After `externalWrite("a", "new")` exactly **1** more read happens and the preview becomes `"new"`.
4. **Observer:** `externalWrite("c","x")` with `emitChanges = true` → within `advanceTimeBy(300)` + `runCurrent` the snapshot contains `c`. Burst of 5 writes within 100 ms causes a single extra `list()` (debounce).
5. **Polling only:** with `emitChanges = false`, `externalWrite("d","x")`; after `advanceTimeBy(4_999)` the snapshot does not contain `d`, after `advanceTimeBy(1)` it does.
6. **Polling stops without collectors:** cancel the collecting job, `advanceTimeBy(60_000)`; `listCount` stops growing after ≈ 5 s of grace.
7. **External rename / delete:** `externalRename("a","a2")` → `a` gone, `a2` present; `externalDelete("b")` → gone.
8. **Progress:** 120 notes, `progressChunk = 50` → the recorded `indexing` values (distinct, in order) are `IndexProgress(0,120)`, `(50,120)`, `(100,120)`, then `null`.
9. **Failure statuses:** `listOverride = AccessLost` → `ACCESS_LOST`, notes empty; `listOverride = Failed("x")` after a good scan → `ERROR` with the **previous notes kept** and `errorMessage == "x"`; clearing the override recovers to `READY`.
10. **Folder switching:** `settings.setNotesFolder(null)` → `NO_FOLDER`; setting another handle opens a second fake folder (`FakeNoteFolderFactory.folders`) and shows its notes.
11. **`open`:** valid → `Opened` (text normalised, `lineEnding`/`hasBom` detected); binary → `NotText`; unknown id → `Missing`.
12. **`save` new:** creates the file with exact bytes; title `" x "` stored as `x`; `"a/b"` → `InvalidName(FORBIDDEN_CHARACTER)`; `"ABC"` when `abc` exists → `NameTaken`.
13. **`save` existing:** happy path updates bytes and returns the new revision; `expected` older than current → `Stale(current)`; `overwrite = true` writes anyway; file deleted externally + `overwrite = false` → `Stale(null)`; deleted + `overwrite = true` → file re-created under the title; rename + content change in one save; rename onto an existing name → `NameTaken` and **nothing was written**; case-only rename (`a`→`A`) succeeds; **CRLF + BOM preserved**: open a CRLF/BOM file, save changed text, `bytesOf(name)` is `EF BB BF` + text with `\r\n`.
14. **`delete`:** `Deleted`, then a second call → `Missing`; the snapshot loses the note after the ping.

✅ **Acceptance:** `./gradlew :domain:jvmTest`.

---

### M5 — Preferences (DataStore)

**Goal:** `SettingsStore` implemented on Jetpack DataStore (Preferences), tested on the JVM.

📁 `data/src/commonMain/kotlin/com/github/rtgitsrc/note/data/`:
* `PreferencesSettingsStore.kt`
* `DataModule.kt`

```kotlin
// PreferencesSettingsStore.kt
package com.github.rtgitsrc.note.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.rtgitsrc.note.domain.list.*
import com.github.rtgitsrc.note.domain.settings.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PreferencesSettingsStore(private val store: DataStore<Preferences>) : SettingsStore {
    private object Keys {
        val theme = stringPreferencesKey("theme_colour")
        val folder = stringPreferencesKey("notes_folder")
        val sortField = stringPreferencesKey("sort_field")
        val sortDirection = stringPreferencesKey("sort_direction")
        val dateFilter = stringPreferencesKey("date_filter")
    }

    override val themeColour: Flow<ThemeColour> =
        store.data.map { ThemeColour.fromStorageId(it[Keys.theme]) ?: ThemeColour.LAVENDER }

    override val notesFolder: Flow<String?> = store.data.map { it[Keys.folder] }

    override val listPreferences: Flow<ListPreferences> = store.data.map { p ->
        ListPreferences(
            sort = SortOrder(
                field = enumOrDefault(p[Keys.sortField], SortField.MODIFIED),
                direction = enumOrDefault(p[Keys.sortDirection], SortDirection.DESCENDING),
            ),
            dateFilter = enumOrDefault(p[Keys.dateFilter], DateFilter.ALL),
        )
    }

    override suspend fun setThemeColour(colour: ThemeColour) { store.edit { it[Keys.theme] = colour.storageId } }

    override suspend fun setNotesFolder(handle: String?) {
        store.edit { if (handle == null) it.remove(Keys.folder) else it[Keys.folder] = handle }
    }

    override suspend fun setSortOrder(order: SortOrder) {
        store.edit {
            it[Keys.sortField] = order.field.name
            it[Keys.sortDirection] = order.direction.name
        }
    }

    override suspend fun setDateFilter(filter: DateFilter) { store.edit { it[Keys.dateFilter] = filter.name } }
}

private inline fun <reified E : Enum<E>> enumOrDefault(stored: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == stored } ?: default
```

```kotlin
// DataModule.kt  – the DataStore<Preferences> instance itself is provided by the platform module (M6).
package com.github.rtgitsrc.note.data

import com.github.rtgitsrc.note.domain.settings.SettingsStore
import org.koin.core.module.Module
import org.koin.dsl.module

val dataModule: Module = module {
    single<SettingsStore> { PreferencesSettingsStore(get()) }
}
```

🧪 `data/src/jvmTest/kotlin/…/PreferencesSettingsStoreTest.kt`. Build a store per test:

```kotlin
private fun TestScope.newStore(): PreferencesSettingsStore {
    val file = kotlin.io.path.createTempDirectory("note-prefs").resolve("settings.preferences_pb").toFile()
    val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
    return PreferencesSettingsStore(ds)
}
```
Cases: defaults on an empty store (`LAVENDER`, `null` folder, `SortOrder(MODIFIED, DESCENDING)`, `ALL`); every setter round-trips (use `flow.first()`); `setNotesFolder(null)` removes the value; setting sort does not change the date filter and vice-versa; two instances on the same file see each other's writes **not required** (do not test); an unknown stored string (write it with the raw `ds.edit`) falls back to the default.

✅ **Acceptance:** `./gradlew :data:jvmTest :domain:jvmTest`.

---

### M6 — Android folder access (Storage Access Framework) and folder picker

**Goal:** a real `NoteFolder` on top of the Android document provider, the Koin platform module, and a folder-picker launcher. Verified by one instrumented test against an in-process test provider.

📁
* `platform/src/commonMain/kotlin/com/github/rtgitsrc/note/platform/PlatformModule.kt` — `expect fun platformModule(): Module`
* `platform/src/androidMain/kotlin/com/github/rtgitsrc/note/platform/PlatformModule.android.kt` — `actual`
* `platform/src/androidMain/kotlin/com/github/rtgitsrc/note/platform/android/SafNoteFolder.kt`
* `platform/src/androidMain/kotlin/com/github/rtgitsrc/note/platform/android/SafNoteFolderFactory.kt`
* `ui/src/commonMain/kotlin/com/github/rtgitsrc/note/ui/platform/Platform.kt` — `expect fun rememberFolderPicker`
* `ui/src/androidMain/kotlin/com/github/rtgitsrc/note/ui/platform/Pickers.android.kt` — `actual`
* `androidApp/src/androidTest/…` — `TestDocumentsProvider`, manifest, `SafNoteFolderInstrumentedTest`

#### `SafNoteFolder`

Rules (D1–D3, D6, D11):
* The constructor takes `(context: Context, treeUri: Uri)`.
* All provider calls run in `withContext(Dispatchers.IO)`. Never block the main thread.
* **Listing** queries the *children* URI of the tree root with the projection `[COLUMN_DOCUMENT_ID, COLUMN_DISPLAY_NAME, COLUMN_MIME_TYPE, COLUMN_LAST_MODIFIED, COLUMN_SIZE, COLUMN_FLAGS]`. Skip rows whose MIME type is `Document.MIME_TYPE_DIR` or whose flags contain `FLAG_VIRTUAL_DOCUMENT`, and rows without a name. Null `lastModified` → `0`; null `size` → `-1`.
* Exceptions → results: `SecurityException` and `IllegalArgumentException` while listing ⇒ `FolderListing.AccessLost`; a `null` cursor ⇒ `Failed`; any other `Exception` ⇒ `Failed(message)`. **Always rethrow `CancellationException`.**
* Documents are **created** with MIME type `application/octet-stream` (so no provider adds `.txt`). Before creating, list the folder; a name equal ignoring case ⇒ `NameTaken`. After creating and writing, `stat` the new document; if its display name differs from the requested name (provider renamed it), delete it again and return `Failed("The folder provider changed the file name")`.
* **Writing** opens the output stream with mode `"wt"` (truncate).
* **Rename** pre-checks collisions (other entries, ignoring case ⇒ `NameTaken`), calls `DocumentsContract.renameDocument`, and uses the **returned URI's document id** as the new `NoteId` (providers may change the id).
* **Reading** copies at most `maxBytes + 1` bytes; if more arrive ⇒ `TooLarge`. `FileNotFoundException` ⇒ `Missing`.
* `changes()` registers a `ContentObserver` (main-looper `Handler`) on the children URI with `notifyForDescendants = true` and unregisters in `awaitClose`.

```kotlin
package com.github.rtgitsrc.note.platform.android

import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.github.rtgitsrc.note.domain.folder.*
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import kotlin.coroutines.cancellation.CancellationException

class SafNoteFolder(
    private val context: Context,
    private val treeUri: Uri,
) : NoteFolder {
    private val resolver get() = context.contentResolver
    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)
    private val rootUri: Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    private val childrenUri: Uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)

    private fun docUri(id: NoteId): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id.value)

    override suspend fun list(): FolderListing = withContext(Dispatchers.IO) {
        try {
            val cursor = resolver.query(childrenUri, PROJECTION, null, null, null)
                ?: return@withContext FolderListing.Failed("The folder provider returned no data")
            cursor.use { c ->
                val entries = ArrayList<NoteEntry>(c.count.coerceAtLeast(0))
                while (c.moveToNext()) rowToEntry(c)?.let(entries::add)
                FolderListing.Ok(entries)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            FolderListing.AccessLost
        } catch (e: IllegalArgumentException) {
            FolderListing.AccessLost
        } catch (e: Exception) {
            FolderListing.Failed(e.message ?: "Could not list the folder")
        }
    }

    override suspend fun stat(id: NoteId): NoteEntry? = withContext(Dispatchers.IO) {
        try {
            resolver.query(docUri(id), PROJECTION, null, null, null)?.use { c ->
                if (c.moveToFirst()) rowToEntry(c) else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult = withContext(Dispatchers.IO) {
        try {
            val input = resolver.openInputStream(docUri(id))
                ?: return@withContext ReadResult.Failed("Could not open the file")
            val out = ByteArrayOutputStream()
            input.use { stream ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return@withContext ReadResult.TooLarge
                    out.write(buffer, 0, n)
                }
            }
            val entry = stat(id) ?: return@withContext ReadResult.Missing
            ReadResult.Bytes(out.toByteArray(), entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            ReadResult.Missing
        } catch (e: Exception) {
            ReadResult.Failed(e.message ?: "Could not read the file")
        }
    }

    override suspend fun create(name: String, bytes: ByteArray): CreateResult = withContext(Dispatchers.IO) {
        try {
            when (val listing = list()) {
                is FolderListing.Ok ->
                    if (listing.entries.any { it.name.equals(name, ignoreCase = true) }) {
                        return@withContext CreateResult.NameTaken
                    }
                else -> return@withContext CreateResult.Failed("Could not read the folder")
            }
            val uri = DocumentsContract.createDocument(resolver, rootUri, "application/octet-stream", name)
                ?: return@withContext CreateResult.Failed("Could not create the file")
            val id = NoteId(DocumentsContract.getDocumentId(uri))
            resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: return@withContext CreateResult.Failed("Could not write the file")
            val entry = stat(id)
            if (entry == null || entry.name != name) {
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                return@withContext CreateResult.Failed("The folder provider changed the file name")
            }
            CreateResult.Created(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CreateResult.Failed(e.message ?: "Could not create the file")
        }
    }

    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult = withContext(Dispatchers.IO) {
        try {
            resolver.openOutputStream(docUri(id), "wt")?.use { it.write(bytes) }
                ?: return@withContext WriteResult.Failed("Could not open the file for writing")
            val entry = stat(id) ?: return@withContext WriteResult.Missing
            WriteResult.Written(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            WriteResult.Missing
        } catch (e: Exception) {
            WriteResult.Failed(e.message ?: "Could not write the file")
        }
    }

    override suspend fun rename(id: NoteId, newName: String): RenameResult = withContext(Dispatchers.IO) {
        try {
            val listing = list() as? FolderListing.Ok
                ?: return@withContext RenameResult.Failed("Could not read the folder")
            if (listing.entries.none { it.id == id }) return@withContext RenameResult.Missing
            if (listing.entries.any { it.id != id && it.name.equals(newName, ignoreCase = true) }) {
                return@withContext RenameResult.NameTaken
            }
            val newUri = DocumentsContract.renameDocument(resolver, docUri(id), newName)
                ?: return@withContext RenameResult.Failed("Could not rename the file")
            val entry = stat(NoteId(DocumentsContract.getDocumentId(newUri)))
                ?: return@withContext RenameResult.Failed("The renamed file could not be found")
            RenameResult.Renamed(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            RenameResult.Missing
        } catch (e: Exception) {
            RenameResult.Failed(e.message ?: "Could not rename the file")
        }
    }

    override suspend fun delete(id: NoteId): DeleteResult = withContext(Dispatchers.IO) {
        try {
            if (DocumentsContract.deleteDocument(resolver, docUri(id))) {
                DeleteResult.Deleted
            } else if (stat(id) == null) {
                DeleteResult.Missing
            } else {
                DeleteResult.Failed("Could not delete the file")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            DeleteResult.Missing
        } catch (e: Exception) {
            DeleteResult.Failed(e.message ?: "Could not delete the file")
        }
    }

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
            override fun onChange(selfChange: Boolean, uri: Uri?) { trySend(Unit) }
        }
        resolver.registerContentObserver(childrenUri, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun rowToEntry(c: Cursor): NoteEntry? {
        val mime = c.getString(2)
        val flags = if (c.isNull(5)) 0 else c.getInt(5)
        if (mime == Document.MIME_TYPE_DIR || flags and Document.FLAG_VIRTUAL_DOCUMENT != 0) return null
        val name = c.getString(1) ?: return null
        return NoteEntry(
            id = NoteId(c.getString(0)),
            name = name,
            lastModified = if (c.isNull(3)) 0L else c.getLong(3),
            size = if (c.isNull(4)) -1L else c.getLong(4),
        )
    }

    private companion object {
        val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE,
            Document.COLUMN_FLAGS,
        )
    }
}
```

#### Factory and Koin module

```kotlin
// SafNoteFolderFactory.kt
class SafNoteFolderFactory(private val context: Context) : NoteFolderFactory {
    override fun open(handle: String): NoteFolder =
        try { SafNoteFolder(context, Uri.parse(handle)) } catch (e: IllegalArgumentException) { AccessLostFolder }
}

/** Returned for a handle that is not a valid tree URI: every call reports lost access. */
private object AccessLostFolder : NoteFolder {
    override suspend fun list() = FolderListing.AccessLost
    override suspend fun stat(id: NoteId): NoteEntry? = null
    override suspend fun read(id: NoteId, maxBytes: Long) = ReadResult.Missing
    override suspend fun create(name: String, bytes: ByteArray) = CreateResult.Failed("No access to the folder")
    override suspend fun write(id: NoteId, bytes: ByteArray) = WriteResult.Failed("No access to the folder")
    override suspend fun rename(id: NoteId, newName: String) = RenameResult.Failed("No access to the folder")
    override suspend fun delete(id: NoteId) = DeleteResult.Failed("No access to the folder")
    override fun changes(): Flow<Unit> = emptyFlow()
}
```

```kotlin
// platform/commonMain: PlatformModule.kt
expect fun platformModule(): Module

// platform/androidMain: PlatformModule.android.kt
actual fun platformModule(): Module = module {
    single<NoteFolderFactory> { SafNoteFolderFactory(androidContext()) }
    single<DataStore<Preferences>> {
        val context = androidContext()
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ) { context.filesDir.resolve("datastore/note_settings.preferences_pb") }
    }
}
```

#### Folder picker (`ui` module)

```kotlin
// ui/commonMain/.../ui/platform/Platform.kt
package com.github.rtgitsrc.note.ui.platform

import androidx.compose.runtime.Composable

/** Opens the system folder picker. The result is the opaque folder handle (SAF tree URI string) or null if cancelled/failed. */
@Composable
expect fun rememberFolderPicker(onResult: (String?) -> Unit): () -> Unit

interface AppInfo { val version: String }
```

```kotlin
// ui/androidMain/.../ui/platform/Pickers.android.kt
@Composable
actual fun rememberFolderPicker(onResult: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) {
            onResult(null)
        } else {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val granted = runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
            onResult(if (granted) uri.toString() else null)
        }
    }
    return remember(launcher) { { launcher.launch(null) } }
}
```
(`takePersistableUriPermission` is what keeps the folder accessible after a restart. Do not skip it.)

#### Instrumented test (`androidApp/src/androidTest/`)

`androidApp/src/androidTest/AndroidManifest.xml` registers the provider:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application>
        <provider
            android:name="com.github.rtgitsrc.note.app.android.TestDocumentsProvider"
            android:authorities="com.github.rtgitsrc.note.test.documents"
            android:exported="true"
            android:grantUriPermissions="true"
            android:permission="android.permission.MANAGE_DOCUMENTS">
            <intent-filter>
                <action android:name="android.content.action.DOCUMENTS_PROVIDER" />
            </intent-filter>
        </provider>
    </application>
</manifest>
```

`TestDocumentsProvider.kt` (flat folder backed by `cacheDir/test-docs`; document id = file name; root id = `"root"`):

```kotlin
package com.github.rtgitsrc.note.app.android

class TestDocumentsProvider : DocumentsProvider() {
    private lateinit var root: File

    override fun onCreate(): Boolean {
        root = File(context!!.cacheDir, "test-docs").apply { deleteRecursively(); mkdirs() }
        return true
    }

    private fun file(id: String) = if (id == "root") root else File(root, id)
    private fun notifyChildren() = context!!.contentResolver.notifyChange(
        DocumentsContract.buildChildDocumentsUri(AUTHORITY, "root"), null,
    )

    override fun queryRoots(projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_FLAGS, Root.COLUMN_ICON)).apply {
            newRow().add(Root.COLUMN_ROOT_ID, "root").add(Root.COLUMN_DOCUMENT_ID, "root")
                .add(Root.COLUMN_TITLE, "Test").add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE)
                .add(Root.COLUMN_ICON, android.R.drawable.ic_menu_agenda)
        }

    private fun include(cursor: MatrixCursor, id: String) {
        val f = file(id)
        val dir = f.isDirectory
        cursor.newRow()
            .add(Document.COLUMN_DOCUMENT_ID, id)
            .add(Document.COLUMN_DISPLAY_NAME, if (id == "root") "root" else f.name)
            .add(Document.COLUMN_MIME_TYPE, if (dir) Document.MIME_TYPE_DIR else "application/octet-stream")
            .add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            .add(Document.COLUMN_SIZE, f.length())
            .add(
                Document.COLUMN_FLAGS,
                if (dir) Document.FLAG_DIR_SUPPORTS_CREATE
                else Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME,
            )
    }

    private val docProjection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE, Document.COLUMN_FLAGS,
    )

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: docProjection).also { include(it, documentId) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        MatrixCursor(projection ?: docProjection).also { c ->
            file(parentDocumentId).listFiles()?.forEach { include(c, it.name) }
            c.setNotificationUri(context!!.contentResolver, DocumentsContract.buildChildDocumentsUri(AUTHORITY, parentDocumentId))
        }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        File(file(parentDocumentId), displayName).createNewFile()
        notifyChildren()
        return displayName
    }

    override fun deleteDocument(documentId: String) { file(documentId).delete(); notifyChildren() }

    override fun renameDocument(documentId: String, displayName: String): String? {
        val target = File(root, displayName)
        if (!file(documentId).renameTo(target)) return null
        notifyChildren()
        return displayName
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        parentDocumentId == "root" || documentId.startsWith("$parentDocumentId/")

    companion object { const val AUTHORITY = "com.github.rtgitsrc.note.test.documents" }
}
```
(Add the missing `import` lines: `android.database.Cursor`, `MatrixCursor`, `android.os.CancellationSignal`, `ParcelFileDescriptor`, `android.provider.DocumentsContract`, `DocumentsContract.Document`, `DocumentsContract.Root`, `android.provider.DocumentsProvider`, `java.io.File`.)

`SafNoteFolderInstrumentedTest` (AndroidJUnit4; `androidTestImplementation` already has `androidx.test:runner` and `junit`; add `androidTestImplementation("androidx.test.ext:junit:1.3.0")` **only if** `@RunWith(AndroidJUnit4::class)` cannot be resolved — otherwise use `androidx.test.runner.AndroidJUnit4`). Use `runBlocking`. Tree URI: `DocumentsContract.buildTreeDocumentUri(TestDocumentsProvider.AUTHORITY, "root")`. Context: `InstrumentationRegistry.getInstrumentation().context`. Clear the folder before each test (`File(context.cacheDir, "test-docs")` — note the provider process is the same package of the **test** APK, so use `context.cacheDir`).

Cases: (1) empty folder lists `Ok(emptyList)`; (2) `create("hello", "hi".toByteArray())` → `Created` with `name == "hello"` and `size == 2`; listing contains it; (3) `create` same name with different case → `NameTaken`; (4) `read` returns the bytes; `read(…, maxBytes = 1)` → `TooLarge`; (5) `write` replaces and **shrinks** (write 10 bytes, then 3 bytes → size 3: proves truncate mode); (6) `rename("hello","world")` → `Renamed` and listing shows only `world`; (7) `delete` → `Deleted`, second `delete` → `Missing`; (8) a `ContentObserver` signal: collect `changes().first()` with `withTimeout(5_000)` after a `create` from another coroutine (**if this single case proves flaky on the emulator, mark it `@Ignore("provider-dependent")` and note it in README — polling covers it**).

✅ **Acceptance**
```
./gradlew :platform:compileAndroidMain :ui:compileAndroidMain :androidApp:assembleDebug
./gradlew :androidApp:assembleDebugAndroidTest        # builds; run with connectedDebugAndroidTest when a device/emulator exists
./gradlew :androidApp:connectedDebugAndroidTest       # only if an emulator is available
```

---

### M7 — App shell: DI, theme, navigation, strings, first-run folder screen

**Goal:** the app starts Koin, applies the Glass theme from settings, shows the **folder setup screen** until a folder is picked, then a placeholder list screen. Navigation skeleton and **all strings** exist.

📁
* `ui/src/commonMain/kotlin/com/github/rtgitsrc/note/ui/`
  * `navigation/Routes.kt`
  * `theme/NoteTheme.kt`
  * `components/Dialogs.kt` (`ConfirmDialog`, `MessageDialog`)
  * `root/RootViewModel.kt`
  * `setup/FolderSetupScreen.kt`, `setup/FolderSetupViewModel.kt`
  * `format/FolderNames.kt`, `format/DateFormatting.kt` (expect), `format/Highlight.kt`
  * `di/UiModule.kt`
* `ui/src/androidMain/kotlin/…/ui/format/DateFormatting.android.kt`
* `ui/src/commonMain/composeResources/values/strings.xml`
* `composeApp/src/commonMain/kotlin/…/app/App.kt` (replace M1 stub), `AppModule.kt`
* `androidApp/src/main/kotlin/…/app/android/NoteApplication.kt`, `MainActivity.kt`

#### Routes (`navigation/Routes.kt`)

```kotlin
@Serializable data object FolderSetupRoute
@Serializable data object ListRoute
@Serializable data class EditorRoute(val id: String = "")   // id = NoteId.value; empty = new note
@Serializable data object SettingsRoute
```

#### Theme (`theme/NoteTheme.kt`) — mirror of Reminder's `ui/theme/ReminderTheme.kt`

```kotlin
fun ThemeColour.toGlassPalette(): GlassPalette = when (this) {
    ThemeColour.LAVENDER -> GlassPalettes.Lavender
    ThemeColour.SKY -> GlassPalettes.Sky
    ThemeColour.MINT -> GlassPalettes.Mint
    ThemeColour.PEACH -> GlassPalettes.Peach
    ThemeColour.ROSE -> GlassPalettes.Rose
    ThemeColour.SAND -> GlassPalettes.Sand
}

@Composable
fun NoteTheme(preset: ThemeColour, content: @Composable () -> Unit) =
    GlassTheme(palette = preset.toGlassPalette(), content = content)
```

#### Dialogs (`components/Dialogs.kt`)

`ConfirmDialog(title, message, confirm, onConfirm, onDismiss, dismiss: String = stringResource(Res.string.cancel))` — copy the composable verbatim from Reminder's `ListScreen.kt` (private there; make it `internal` here, strings `cancel` from this app's resources). Add `MessageDialog(title: String, message: String, onDismiss: () -> Unit)`: same `AlertDialog` styling (`containerColor = colors.background`, `titleContentColor = colors.text`, `textContentColor = colors.textDim`), a single `TextButton` "OK" (`stringResource(Res.string.ok)`) in `colors.accent`.

#### Root state (`root/RootViewModel.kt`)

```kotlin
sealed interface RootState {
    data object Loading : RootState
    data class NeedsFolder(val accessLost: Boolean) : RootState
    data object Ready : RootState
}

class RootViewModel(settings: SettingsStore, repository: NoteRepository) : ViewModel() {
    val state: StateFlow<RootState> = combine(
        settings.notesFolder,
        repository.snapshot.map { it.status }.distinctUntilChanged(),
    ) { folder, status ->
        when {
            folder == null -> RootState.NeedsFolder(accessLost = false)
            status == FolderStatus.ACCESS_LOST -> RootState.NeedsFolder(accessLost = true)
            else -> RootState.Ready
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RootState.Loading)
}
```

> **Required change in M4's `FolderNoteRepository`** (do it now if not yet done): when the folder handle changes, the new `scanFlow` must start by emitting `NoteSnapshot(status = LOADING)`, i.e. `else scanFlow(folderFor(handle)).onStart { emit(NoteSnapshot(status = FolderStatus.LOADING)) }`, so a stale `ACCESS_LOST` from the previous folder never survives a re-pick. Add test case "re-pick after ACCESS_LOST goes LOADING → READY".

#### Folder setup (`setup/`)

* `FolderSetupViewModel(settings: SettingsStore)` with `fun onFolderPicked(handle: String?) { if (handle != null) viewModelScope.launch { settings.setNotesFolder(handle) } }`.
* `FolderSetupScreen(accessLost: Boolean, onChoose: () -> Unit)`; layout: full screen, content centred, horizontal padding 32 dp. Inside one `GlassSurface(cornerRadius = 24)` with `Column(padding 28.dp, horizontalAlignment = CenterHorizontally)`:
  1. Title `folder_setup_title` — 26 sp Bold, `colors.text`, centred.
  2. `VSpacer(12)`; message `folder_setup_message` — 14 sp, `colors.textDim`, centred.
  3. If `accessLost`: `VSpacer(12)` + `WarnText(folder_setup_lost)`.
  4. `VSpacer(24)`; `PrimaryButton(stringResource(Res.string.choose_folder), Modifier.fillMaxWidth(), leadingIcon = GlassIcons.Plus, onClick = onChoose)`.
* Wiring (in the NavHost): `val pick = rememberFolderPicker(viewModel::onFolderPicked)` and `onChoose = pick`.

#### Formatting helpers

```kotlin
// format/FolderNames.kt  – readable name of a SAF tree URI string, e.g. "content://com.android.externalstorage.documents/tree/primary%3ANotes%2FWork" -> "Notes/Work"
fun folderDisplayName(handle: String): String {
    val last = handle.substringAfterLast("/tree/", handle)
    val decoded = last.replace("%2F", "/", ignoreCase = true).replace("%3A", ":", ignoreCase = true)
    return decoded.substringAfter(':', decoded).ifEmpty { decoded }
}

// format/DateFormatting.kt
expect fun formatNoteDate(lastModified: Long, startOfTodayMillis: Long): String
```
Android actual (`DateFormatting.android.kt`): `lastModified <= 0` → `""`; if `lastModified >= startOfTodayMillis` → `java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(lastModified))`, else `java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(...)`.

```kotlin
// format/Highlight.kt
fun highlightedText(text: String, ranges: List<IntRange>, highlight: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        append(text)
        ranges.forEach { r ->
            val start = r.first.coerceIn(0, text.length)
            val end = (r.last + 1).coerceIn(start, text.length)
            if (end > start) addStyle(highlight, start, end)
        }
    }
```
The row highlight style (use everywhere): `SpanStyle(background = colors.accentSoft, color = colors.accent, fontWeight = FontWeight.SemiBold)`.

#### Strings (`ui/.../composeResources/values/strings.xml`) — create the **complete** file now; later milestones only reference keys

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Note</string>
    <string name="ok">OK</string>
    <string name="settings">Settings</string>
    <string name="back">Back</string>
    <string name="cancel">Cancel</string>
    <string name="save">Save</string>
    <string name="delete">Delete</string>
    <string name="close">Close</string>

    <string name="add_note">Add note</string>
    <string name="search_notes">Search notes</string>
    <string name="clear_search">Clear search</string>
    <string name="sort_and_filter">Sort and filter</string>
    <string name="sort_by">SORT BY</string>
    <string name="sort_modified">Modified</string>
    <string name="sort_name">Name</string>
    <string name="sort_size">Size</string>
    <string name="sort_order">ORDER</string>
    <string name="sort_ascending">Ascending</string>
    <string name="sort_descending">Descending</string>
    <string name="filter_modified">MODIFIED</string>
    <string name="filter_all">Any time</string>
    <string name="filter_today">Today</string>
    <string name="filter_7_days">Last 7 days</string>
    <string name="filter_30_days">Last 30 days</string>
    <string name="reset">Reset</string>
    <string name="note_count">%1$d notes</string>
    <string name="note_count_one">1 note</string>
    <string name="note_count_filtered">%1$d of %2$d notes</string>
    <string name="indexing_progress">Indexing %1$d / %2$d</string>
    <string name="no_text">No text</string>
    <string name="empty_title">No notes yet</string>
    <string name="empty_line">Create your first note.</string>
    <string name="create_note">Create a note</string>
    <string name="no_matches_title">No matches</string>
    <string name="no_matches_line">Try another search or reset the filters.</string>
    <string name="delete_note_title">Delete note</string>
    <string name="delete_note_message">Delete \"%1$s\"? This can\'t be undone.</string>
    <string name="confirm_delete">Delete</string>
    <string name="delete_failed">Couldn\'t delete the note.</string>
    <string name="folder_error">Couldn\'t read the notes folder.</string>

    <string name="folder_setup_title">Choose a notes folder</string>
    <string name="folder_setup_message">Notes are plain text files in a folder you pick. Any other app can edit them too.</string>
    <string name="folder_setup_lost">Access to the notes folder was lost. Choose the folder again.</string>
    <string name="choose_folder">Choose folder</string>
    <string name="change_folder">Change folder</string>
    <string name="notes_folder">NOTES FOLDER</string>
    <string name="theme_colour">THEME COLOUR</string>
    <string name="theme_lavender">Lavender</string>
    <string name="theme_sky">Sky</string>
    <string name="theme_mint">Mint</string>
    <string name="theme_peach">Peach</string>
    <string name="theme_rose">Rose</string>
    <string name="theme_sand">Sand</string>
    <string name="about">ABOUT</string>
    <string name="version">Version %1$s</string>

    <string name="editor_new_title">New note</string>
    <string name="editor_edit_title">Edit note</string>
    <string name="title_label">TITLE</string>
    <string name="note_label">NOTE</string>
    <string name="title_hint">Title</string>
    <string name="body_hint">Write something…</string>
    <string name="name_error_empty">Enter a title.</string>
    <string name="name_error_too_long">Use at most 100 characters.</string>
    <string name="name_error_forbidden">A title can\'t contain / \\ : * ? \" &lt; &gt; |</string>
    <string name="name_error_reserved">This title isn\'t allowed.</string>
    <string name="name_error_taken">A note with this title already exists.</string>
    <string name="discard_title">Discard changes?</string>
    <string name="discard_message">Your changes to this note haven\'t been saved.</string>
    <string name="discard">Discard</string>
    <string name="keep_editing">Keep editing</string>
    <string name="save_failed">Couldn\'t save the note.</string>
    <string name="open_failed">Couldn\'t open this note.</string>
    <string name="not_text">This file can\'t be opened as text.</string>
    <string name="note_not_found">This note no longer exists.</string>

    <string name="find_in_note">Find in note</string>
    <string name="find_hint">Find</string>
    <string name="find_counter">%1$d of %2$d</string>
    <string name="find_none">No matches</string>
    <string name="find_next">Next match</string>
    <string name="find_previous">Previous match</string>
    <string name="find_close">Close find</string>

    <string name="banner_changed">This note changed on disk.</string>
    <string name="banner_changed_dirty">This note changed on disk. You have unsaved edits.</string>
    <string name="banner_deleted">This note was deleted or renamed on disk. Saving will create it again.</string>
    <string name="banner_reload">Reload</string>
    <string name="banner_keep_mine">Keep mine</string>
    <string name="banner_overwrite">Overwrite</string>
    <string name="banner_stale_save">The note changed on disk before it could be saved.</string>
</resources>
```

#### DI (`di/UiModule.kt`) — grows with each milestone

```kotlin
val uiModule: Module = module {
    viewModel { RootViewModel(settings = get(), repository = get()) }
    viewModel { FolderSetupViewModel(settings = get()) }
    // M8: viewModel { ListViewModel(repository = get(), settings = get(), clock = get()) }
    // M10: viewModel { (id: String) -> EditorViewModel(noteId = id, repository = get()) }
    // M12: viewModel { SettingsViewModel(settings = get(), appInfo = get()) }
}
```

#### Composition root

`composeApp/.../app/AppModule.kt`:

```kotlin
@OptIn(ExperimentalTime::class)
private object SystemNoteClock : NoteClock {
    override fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
    override fun startOfTodayMillis(): Long {
        val zone = TimeZone.currentSystemDefault()
        return Clock.System.now().toLocalDateTime(zone).date.atStartOfDayIn(zone).toEpochMilliseconds()
    }
}
// copy the exact imports/@OptIn style of Reminder's `PlatformClock` in composeApp/.../app/AppModule.kt

val appModule: Module = module {
    single<NoteClock> { SystemNoteClock }
    single<AppInfo> { object : AppInfo { override val version = "0.1.0" } }
    single { RefreshBus() }
    single<NoteRepository> {
        FolderNoteRepository(
            settings = get(),
            factory = get(),
            refreshBus = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}

fun appModules(): List<Module> = listOf(dataModule, platformModule(), uiModule, appModule)
```

`composeApp/.../app/App.kt`:

```kotlin
@Composable
fun NoteApp() {
    val settings = koinInject<SettingsStore>()
    val theme by settings.themeColour.collectAsStateWithLifecycle(initialValue = ThemeColour.LAVENDER)
    NoteTheme(preset = theme) {
        GlassBackdrop {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val rootViewModel = koinViewModel<RootViewModel>()
                val root by rootViewModel.state.collectAsStateWithLifecycle()
                if (root !is RootState.Loading) NoteNavHost(initial = root, current = root)
            }
        }
    }
}
```

`NoteNavHost` (same file): `val navController = rememberNavController()`; `val start = remember { if (initial is RootState.NeedsFolder) FolderSetupRoute else ListRoute }`.
Navigation effect (keeps the gate in sync when the folder is lost or picked):

```kotlin
LaunchedEffect(current) {
    val destination = navController.currentDestination
    when (current) {
        is RootState.NeedsFolder ->
            if (destination?.hasRoute<FolderSetupRoute>() != true) {
                navController.navigate(FolderSetupRoute) { popUpTo(0) }
            }
        RootState.Ready ->
            if (destination?.hasRoute<FolderSetupRoute>() == true) {
                navController.navigate(ListRoute) { popUpTo(0) }
            }
        RootState.Loading -> Unit
    }
}
```
`NavHost(navController, startDestination = start, enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(140)) }, popEnterTransition = { fadeIn(tween(180)) }, popExitTransition = { fadeOut(tween(140)) })` — copy the exact transition lambdas from Reminder's `App.kt`. Destinations:
* `composable<FolderSetupRoute>`: `val vm = koinViewModel<FolderSetupViewModel>(); val pick = rememberFolderPicker(vm::onFolderPicked); FolderSetupScreen(accessLost = (current as? RootState.NeedsFolder)?.accessLost == true, onChoose = pick)`
* `composable<ListRoute>`: placeholder `Text("Notes")` until M8.
* (M10 adds `EditorRoute`, M12 adds `SettingsRoute`.)

Android: `NoteApplication.onCreate()` = `startKoin { androidLogger(Level.ERROR); androidContext(this@NoteApplication); modules(appModules()) }` (mirror of `ReminderApplication`). `MainActivity`: `enableEdgeToEdge()`, `setContent { NoteApp() }`, and in `onResume()`: `runCatching { KoinPlatform.getKoinOrNull()?.get<RefreshBus>()?.ping() }` (mirror of Reminder's `MainActivity.onResume`).

🧪 **Tests** in `ui/src/commonTest/kotlin/…/ui/` (run with `:ui:testAndroidHostTest`):
* Create `Fakes.kt` here (the `domain` test fakes are not visible to `ui`): `FakeNoteRepository` (implements `NoteRepository`; `val snapshot = MutableStateFlow(NoteSnapshot())` exposed as `StateFlow`; recorded calls `deleted: MutableList<NoteId>`, `saves: MutableList<SaveCall>`; programmable results `var deleteResult: DeleteResult = Deleted`, `var openResult: OpenResult`, `var saveResult: SaveResult`, `var existingNames: List<String>`), `FakeSettingsStore` (a `MutableStateFlow` per property, setters update them and record calls) and `FakeNoteClock`. Also `fun note(...)` like in M3.
* Dispatcher helper: in each ViewModel test class `@BeforeTest { Dispatchers.setMain(StandardTestDispatcher()) }` and `@AfterTest { Dispatchers.resetMain() }` (needs `kotlinx.coroutines.test`).
* `RootViewModelTest`: folder `null` → `NeedsFolder(false)`; folder set + `READY` → `Ready`; folder set + `ACCESS_LOST` → `NeedsFolder(true)`; before the first emission the value is `Loading`.
* `FolderNamesTest`: `"content://com.android.externalstorage.documents/tree/primary%3ANotes"` → `"Notes"`; `…/tree/primary%3ANotes%2FWork` → `"Notes/Work"`; `…/tree/primary%3A` → `"primary:"` (nothing after the colon, so the whole decoded string is returned); `"garbage"` → `"garbage"`.
* `HighlightTest`: ranges `[0..1, 4..5]` on `"abcdefg"` produce two `SpanStyle` annotations at `0–2` and `4–6`; a range past the end is clipped; empty list → no annotations.
* In `domain` add the re-pick test mentioned above.

✅ **Acceptance**
```
./gradlew :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest
./gradlew :androidApp:assembleDebug
```
Manual: first launch shows the folder screen; choosing a folder (system picker) shows the placeholder list; killing and restarting the app goes straight to the placeholder (permission persisted); revoking access (delete the folder in a file manager) returns to the folder screen with the warning text.

---

### M8 — List screen: rows, search, create button, swipe-to-delete

**Goal:** a working list screen that mirrors Reminder's `ListScreen`: live updating rows, search with highlights and snippets, count and indexing label, empty/no-match states, swipe-left delete with confirm.

📁 `ui/src/commonMain/kotlin/…/ui/list/`: `ListViewModel.kt`, `ListScreen.kt`, `NoteRowItem.kt` (row + swipe). Wire into `UiModule` and the NavHost.

#### `ListViewModel`

```kotlin
data class ListUiState(
    val status: FolderStatus = FolderStatus.LOADING,
    val rows: List<NoteRow> = emptyList(),
    val search: String = "",              // what the user typed (immediate)
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
    val totalCount: Int = 0,              // notes in the folder before filter and search
    val indexing: IndexProgress? = null,
    val startOfTodayMillis: Long = 0,
    val deleteFailed: Boolean = false,
    val folderError: Boolean = false,
) {
    val filtersActive: Boolean get() = sort != SortOrder() || dateFilter != DateFilter.ALL
    val isEmptyFolder: Boolean get() = status == FolderStatus.READY && totalCount == 0
    val noMatches: Boolean get() = totalCount > 0 && rows.isEmpty()
}

class ListViewModel(
    private val repository: NoteRepository,
    private val settings: SettingsStore,
    private val clock: NoteClock,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    fun onSearchChange(text: String)
    fun onSortFieldChange(field: SortField)          // keeps the current direction
    fun onSortDirectionChange(direction: SortDirection)
    fun onDateFilterChange(filter: DateFilter)
    fun onResetFilters()                             // sort = SortOrder(), dateFilter = ALL, search untouched
    fun delete(note: Note)
    fun dismissError()
    val state: StateFlow<ListUiState>
}
```

Behaviour:
* `typed = MutableStateFlow("")`; the filter uses `typed.debounce(200)` (`@OptIn(FlowPreview::class)`), but `state.search` shows `typed` immediately. The first value of the debounced flow is `""` without delay (`onStart { emit("") }` + `distinctUntilChanged`).
* `state = combine(repository.snapshot, settings.listPreferences, typed, debouncedTyped) { … }` → `NoteListing.build(snapshot.notes, ListQuery(debounced, prefs.sort, prefs.dateFilter), clock)`, computed with `.flowOn(worker)`, then `.stateIn(viewModelScope, WhileSubscribed(5_000), ListUiState())`. `folderError = snapshot.status == ERROR`.
* Sort/filter setters write to `settings` (`setSortOrder`, `setDateFilter`) inside `viewModelScope.launch`; the UI updates through `listPreferences`.
* `delete(note)`: `viewModelScope.launch { when (repository.delete(note.id)) { Deleted, Missing -> Unit; is Failed -> error flag = true } }` (keep the flag in a private `MutableStateFlow<Boolean>` merged into the state).

#### `ListScreen` layout (mirror of Reminder `ListScreen`, composables in the same order)

`ListScreen(state, onCreate, onOpen: (NoteId) -> Unit, onSettings, onSearchChange, onSortFieldChange, onSortDirectionChange, onDateFilterChange, onResetFilters, onDelete: (Note) -> Unit, onDismissError)`.

* Root: `Box(Modifier.fillMaxSize())`, then a `LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp))`.
* **Item 1 – header** (like `ListHeader`): `Row(fillMaxWidth, SpaceBetween, CenterVertically)`; left `Column(weight 1f)`: app name `stringResource(app_name)` 32 sp Bold `colors.text`; `VSpacer(4)`; count line 14 sp `colors.textDim` — `note_count_one` / `note_count` when no filter and no search, `note_count_filtered` (`rows.size`, `totalCount`) when `filtersActive || search.isNotBlank()`. Right: `IconGlassButton(GlassIcons.Gear, contentDescription = settings, onClick = onSettings)`. Below: `VSpacer(18)`.
* **Item 2 – search row**: `Row(spacedBy(10.dp), CenterVertically)`:
  * `GlassSurface(Modifier.weight(1f).height(50.dp), cornerRadius = 19)` containing `Row(padding(horizontal = 16.dp), CenterVertically)`: `Icon(GlassIcons.Search, tint = colors.textDim, size = 20.dp)`; `HSpacer(10)`; `Box(Modifier.weight(1f))` with a `BasicTextField(value = state.search, onValueChange = onSearchChange, singleLine = true, textStyle = TextStyle(color = colors.text, fontSize = 15.sp), cursorBrush = SolidColor(colors.accent), decorationBox = { inner -> if (state.search.isEmpty()) Text(stringResource(search_notes), color = colors.textDim, fontSize = 15.sp); inner() })` and `keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)`; when `search.isNotEmpty()`: `Icon(GlassIcons.Close, tint = colors.textDim, size = 18.dp, modifier = Modifier.clickable(onClickLabel = clear_search) { onSearchChange("") })` with `contentDescription` set through `semantics`.
  * `Box { IconGlassButton(GlassIcons.Sort, contentDescription = sort_and_filter) { showSheet = true }; if (state.filtersActive) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(9.dp).background(colors.accent, CircleShape)) }`.
  * `VSpacer(…)` is the lazy column spacing (10 dp).
* **Item 3 – indexing label** (only when `state.indexing != null`): `DimText(stringResource(indexing_progress, done, total))`.
* **Rows:** `items(state.rows, key = { it.note.id.value }) { row -> NoteRowItem(row, state.startOfTodayMillis, Modifier.animateItem(), onOpen = { onOpen(row.note.id) }, onDeleteRequest = { pendingDelete = row.note }) }`.
* **Empty states** (`Box(Modifier.fillMaxSize(), contentAlignment = Center)` placed under the list header area — implement as a lazy item with `Modifier.fillParentMaxHeight(0.6f)`): if `state.isEmptyFolder` → title `empty_title` (22 sp SemiBold `colors.text`), `empty_line` (14 sp `colors.textDim`), `VSpacer(20)`, `PrimaryButton(create_note, leadingIcon = GlassIcons.Plus, onClick = onCreate)`; if `state.noMatches` → `no_matches_title`, `no_matches_line`, and a `GlassPillButton(reset, onClick = { onResetFilters(); onSearchChange("") })`.
* **Create button:** copy Reminder's 64 dp rounded `Canvas` button (aligned `BottomEnd`, `padding(end = 24.dp, bottom = 24.dp)`, `clickable(onClickLabel = description)`, `GlassIcons.Plus` in `onAccent` 26 dp). Content description `add_note`.
* **Dialogs:** `pendingDelete: Note?` (`remember`) → `ConfirmDialog(title = delete_note_title, message = stringResource(delete_note_message, note.name), confirm = confirm_delete, onConfirm = { onDelete(note); pendingDelete = null }, onDismiss = { pendingDelete = null })`. `state.deleteFailed` → `MessageDialog(delete_note_title, delete_failed, onDismissError)`. `state.folderError` → a `WarnText(folder_error)` item under the search row (no dialog).
* The sort/filter sheet is added in M9; in M8 the sort button does nothing yet (`showSheet` state exists but nothing is shown).

#### `NoteRowItem` (swipe + row)

* **Swipe:** copy Reminder's `ReminderRowItem` (`SwipeToDismissBox`, left swipe in LTR, `confirmValueChange` always `false` and calling `onDeleteRequest()` for any non-`Settled` value, red `colors.error.copy(alpha = 0.18f)` background with `GlassIcons.Trash`, the `drawWithCache` cut-out) **verbatim**, only renaming `ReminderRow` → `NoteRow`. Reminder's lines 351–435 of `ui/list/ListScreen.kt` are the source. Differences: (1) add `Modifier.semantics { customActions = listOf(CustomAccessibilityAction(label = deleteLabel) { onDeleteRequest(); true }) }` on the `SwipeToDismissBox` (D16), (2) give the Trash icon `contentDescription = null` (decorative).
* **Row content:**

```text
GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24, onClick = onOpen) {
    Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(highlightedText(note.name, match?.titleHighlights.orEmpty(), highlightStyle),
                 color = colors.text, fontSize = 16.sp, fontWeight = SemiBold, maxLines = 1, overflow = Ellipsis)
            Spacer(Modifier.height(3.dp))
            // second line: snippet while searching and the body matched, otherwise the preview
            val second = match?.snippet?.let { highlightedText(it.text, it.highlights, highlightStyle) }
                ?: AnnotatedString(note.preview.ifEmpty { if (note.body == null) "" else stringResource(no_text) })
            Text(second, color = colors.textDim, fontSize = 12.sp, maxLines = 1, overflow = Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Text(formatNoteDate(note.entry.lastModified, startOfTodayMillis), color = colors.textDim, fontSize = 12.sp)
    }
}
```
(`note.body == null` means "still indexing": show an empty second line, not "No text".)

Wire into NavHost: `composable<ListRoute> { val vm = koinViewModel<ListViewModel>(); val state by vm.state.collectAsStateWithLifecycle(); ListScreen(state, onCreate = { navController.navigate(EditorRoute()) }, onOpen = { navController.navigate(EditorRoute(it.value)) }, onSettings = { navController.navigate(SettingsRoute) }, …) }`. (`EditorRoute`/`SettingsRoute` composables arrive in M10/M12; until then add temporary `composable<EditorRoute> { Text("Editor") }` and `composable<SettingsRoute> { Text("Settings") }` placeholders.)

🧪 **Tests** (`ListViewModelTest`, `ui/commonTest`, with the fakes; set `Dispatchers.setMain(StandardTestDispatcher(testScheduler))` inside `runTest` and pass `worker = UnconfinedTestDispatcher(testScheduler)` to the ViewModel; keep a collector alive with `backgroundScope.launch { vm.state.collect {} }`):
1. Rows mirror the snapshot, default order = modified descending.
2. `onSearchChange("mi")`: `state.search == "mi"` immediately, rows unchanged until `advanceTimeBy(200)`, then filtered (title match and body match each covered; case-insensitive).
3. Notes with `body == null` match by title only.
4. `onSortFieldChange(NAME)` → `settings.setSortOrder(SortOrder(NAME, DESCENDING))` was called and rows re-sort; direction keeps; `onSortDirectionChange(ASCENDING)` works; `onDateFilterChange(TODAY)` persists and filters (clock fake); `filtersActive` true; `onResetFilters()` restores defaults and `filtersActive` false, **search text untouched**.
5. `totalCount` counts all notes; `isEmptyFolder` (READY + 0 notes) vs `LOADING` + 0 notes (false); `noMatches`.
6. `delete`: success → `repository.deleted` contains the id, `deleteFailed == false`; `DeleteResult.Failed` → `deleteFailed == true`, `dismissError()` clears it; `Missing` → no error.
7. `indexing` and `status` are forwarded; `status == ERROR` → `folderError`.

✅ **Acceptance:** `./gradlew :ui:testAndroidHostTest :androidApp:assembleDebug`. Manual (needs a folder with a few `.txt` files): rows appear immediately and previews fill in; typing in the search field filters with highlighted matches; swipe-left shows the red background, release opens the confirm dialog, row snaps back; deleting removes the file; adding a file with another app (e.g. a file manager) makes the row appear within ~5 s without any user action.

---

### M9 — Sort and filter sheet

**Goal:** the bottom sheet opened by the Sort button; sort field, direction and date filter, with Reset. (State logic already exists from M8.)

📁 `ui/src/commonMain/kotlin/…/ui/list/SortFilterSheet.kt`; update `ListScreen` to show it when `showSheet`.

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortFilterSheet(
    sort: SortOrder,
    dateFilter: DateFilter,
    onSortField: (SortField) -> Unit,
    onSortDirection: (SortDirection) -> Unit,
    onDateFilter: (DateFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
)
```

Layout:
* `ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colors.background, contentColor = colors.text)`.
* Content `Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp))`:
  1. `Row(fillMaxWidth, SpaceBetween, CenterVertically)`: `SectionLabel(sort_by)` and (only when `sort != SortOrder() || dateFilter != ALL`) `GlassPillButton(reset, onClick = onReset)`.
  2. Three `OptionRow`s for `MODIFIED`, `NAME`, `SIZE` (labels `sort_modified`, `sort_name`, `sort_size`).
  3. `VSpacer(8)`; `SectionLabel(sort_order)`; two `OptionRow`s `ASCENDING`, `DESCENDING`.
  4. `VSpacer(8)`; `SectionLabel(filter_modified)`; four `OptionRow`s `ALL`, `TODAY`, `LAST_7_DAYS`, `LAST_30_DAYS` (labels `filter_all`, `filter_today`, `filter_7_days`, `filter_30_days`).
* `OptionRow(selected, label, onClick)` = Glass `SelectableRow(selected, onClick) { Row(verticalAlignment = CenterVertically) { RadioDot(selected); HSpacer(12); Text(label, color = colors.text, fontSize = 15.sp) } }`. Selecting a row applies immediately (no confirm button) and keeps the sheet open; tapping outside or swiping down dismisses it.

🧪 No new unit tests (logic covered in M8). Add one ViewModel test if you changed anything there.

✅ **Acceptance:** `./gradlew :ui:testAndroidHostTest :androidApp:assembleDebug`. Manual: choosing *Name / Ascending* sorts A→Z immediately and the dot on the sort button appears; *Today* hides older notes; Reset clears both; the choice survives an app restart (D10).

---

### M10 — Editor screen: title, body, Save / Cancel / Delete, external-change banners

**Goal:** create and edit notes with explicit Save/Cancel (D5), delete with confirm, and safe handling of files that change on disk while the editor is open.

📁 `ui/src/commonMain/kotlin/…/ui/editor/`: `EditorViewModel.kt`, `EditorScreen.kt`. Register in `UiModule` (`viewModel { (id: String) -> EditorViewModel(noteId = id, repository = get()) }`) and add `composable<EditorRoute>` to the NavHost, replacing the M8 placeholder:

```kotlin
composable<EditorRoute> { entry ->
    val route = entry.toRoute<EditorRoute>()
    val vm = koinViewModel<EditorViewModel>(key = "editor-${route.id}") { parametersOf(route.id) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) navController.popBackStack() }
    EditorScreen(/* see below */)
}
```
(`entry.toRoute<T>()` from `androidx.navigation`; mirror Reminder's `EditorRoute` composable in `App.kt` for the exact imports and the `parametersOf` form.)

#### Types

```kotlin
enum class EditorPhase { LOADING, READY, NOT_FOUND, NOT_TEXT, FAILED }

enum class EditorBanner {
    CHANGED_ON_DISK,   // external change while there are unsaved edits   → actions: Reload / Keep mine
    DELETED_ON_DISK,   // file deleted or renamed externally              → no actions; Save re-creates the file
    STALE_SAVE,        // Save was rejected because the file changed      → actions: Reload / Overwrite
}

enum class TitleError { EMPTY, TOO_LONG, FORBIDDEN_CHARACTER, RESERVED, TAKEN }

data class EditorUiState(
    val phase: EditorPhase = EditorPhase.LOADING,
    val isNew: Boolean = false,
    val dirty: Boolean = false,
    val canSave: Boolean = false,
    val titleError: TitleError? = null,
    val banner: EditorBanner? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val deleteFailed: Boolean = false,
    val finished: Boolean = false,     // set after a successful save or delete: the screen pops itself
)
```

#### `EditorViewModel(noteId: String, repository: NoteRepository)`

Public API (names fixed — tests use them):

```kotlin
var title: String                       // snapshot state, read-only outside (private set)
var body: TextFieldValue                // snapshot state, read-only outside (private set)
val state: StateFlow<EditorUiState>
fun onTitleChange(value: String)
fun onBodyChange(value: TextFieldValue)
fun save()                              // Save button
fun overwrite()                         // banner action after STALE_SAVE
fun reload()                            // banner action: discard my text, load what is on disk
fun keepMine()                          // banner action after CHANGED_ON_DISK
fun delete()                            // after the confirm dialog
fun dismissSaveFailed(); fun dismissDeleteFailed()
```
`title` and `body` are Compose snapshot state (`mutableStateOf`) so typing is synchronous and the cursor never jumps; everything else is in `state`.

Internal data (all private): `currentId: NoteId?`, `baselineName`, `baselineText: NoteText?` (text + line ending + BOM as loaded), `baselineRevision: NoteRevision?`, `knownRevisions: MutableSet<NoteRevision>`, `externallyDeleted: Boolean`, `otherNames: List<String>`.

**Start**
* *New note* (`noteId.isEmpty()`): `names = repository.existingNames()`; `title = NoteNames.nextUntitled(names)`; `body = TextFieldValue("")`; baseline name = that title, baseline text = `NoteText("")`; `phase = READY`, `isNew = true`.
* *Existing note*: `repository.open(NoteId(noteId))` → `Opened(entry, text)` ⇒ `title = entry.name`, `body = TextFieldValue(text.text)`, baselines from `entry`/`text`, `knownRevisions = {entry.revision}`, `phase = READY`; `Missing` ⇒ `NOT_FOUND`; `NotText` ⇒ `NOT_TEXT`; `Failed` ⇒ `FAILED`.
* After `READY` (existing notes only) start collecting `repository.snapshot` for external changes (below). Also keep `otherNames` = names of all notes except `currentId`, refreshed from each snapshot whose status is `READY`.

**Derived flags** (recomputed when `title`, `body.text` or internal state change; use `snapshotFlow { title to body.text }` merged with an internal `MutableStateFlow` of the non-text fields):
* `dirty = title != baselineName || body.text != baselineText.text`.
* `titleError`: `NoteNames.validate(title)` → `Invalid(e)` maps 1:1 to `TitleError`; `Ok(name)` and `NoteNames.isTaken(name, otherNames)` ⇒ `TAKEN`; otherwise `null`. (`otherNames` excludes the note itself, so a case-only rename is fine.)
* `canSave = phase == READY && !saving && titleError == null && (isNew || dirty || externallyDeleted)`.

**`save()`** (ignored unless `canSave`): `saving = true`; `repository.save(id = currentId, expected = baselineRevision, title = title, text = NoteText(body.text, baselineText.lineEnding, baselineText.hasBom), overwrite = externallyDeleted)`:
* `Saved` ⇒ `finished = true`.
* `Stale(current)` ⇒ `banner = if (current == null) DELETED_ON_DISK else STALE_SAVE`; `externallyDeleted = (current == null)`; `saving = false`.
* `InvalidName(e)` ⇒ `titleError` from `e`; `NameTaken` ⇒ `titleError = TAKEN`; `Failed` ⇒ `saveFailed = true`. In all failure cases `saving = false`.

**`overwrite()`**: same call as `save()` with `overwrite = true`.
**`reload()`**: `repository.open(currentId)` → `Opened` ⇒ replace `title`, `body` and all baselines, `knownRevisions += entry.revision`, `banner = null`, `externallyDeleted = false`; `Missing`/`NotText`/`Failed` ⇒ `banner = DELETED_ON_DISK`, `externallyDeleted = true`.
**`keepMine()`**: `banner = null` (the next Save is rejected as stale and offers *Overwrite*; that is intended, D5/Q12).
**`delete()`**: `repository.delete(currentId)` → `Deleted`/`Missing` ⇒ `finished = true`; `Failed` ⇒ `deleteFailed = true`. Only for existing notes.

**External-change detection** (existing notes, on every snapshot with `status == READY`; ignore other statuses so a temporary error never shows a banner):
* `entry = snapshot.notes.firstOrNull { it.id == currentId }?.entry`.
* `entry == null` ⇒ `externallyDeleted = true`, `banner = DELETED_ON_DISK`.
* `entry != null` and `entry.revision` is **not** in `knownRevisions` ⇒ an outside change:
  * not `dirty` ⇒ call `reload()` silently (no banner);
  * `dirty` ⇒ `banner = CHANGED_ON_DISK`, and add `entry.revision` to `knownRevisions` so the same revision never re-triggers the banner after `keepMine()`.
* `entry` reappears after a deletion (file re-created externally with the same id) and `externallyDeleted` ⇒ treat as an outside change as above.
* Revisions the editor produced itself (loaded or saved) are in `knownRevisions`; a **lagging** snapshot that still carries an older, known revision is therefore ignored.

#### `EditorScreen` layout (mirror of Reminder's editor)

`EditorScreen(state, title, body, onTitleChange, onBodyChange, onBack, onSave, onDelete, onOverwrite, onReload, onKeepMine, onDismissSaveFailed, onDismissDeleteFailed)` (M11 adds the find parameters).

* Root `Box(Modifier.fillMaxSize().imePadding())` → `Column(Modifier.fillMaxSize())`.
* **Header row** — copy Reminder's (padding `horizontal = 24.dp, vertical = 14.dp`, `SpaceBetween`): left *Cancel* text (14 sp, `colors.accent`, `clip(12.dp).clickable`, padding 8 dp) → `requestClose()`; centre title `editor_new_title`/`editor_edit_title` (18 sp SemiBold); right *Save* text (14 sp Bold, `colors.accent`, `alpha(if (canSave) 1f else 0.4f)`, clickable only when `canSave`).
* **Action row** (below the header, `Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.End, spacedBy(10.dp))`): in M10 only `IconGlassButton(GlassIcons.Trash, contentDescription = delete)` for existing notes (`!state.isNew`) → opens the delete `ConfirmDialog`. (M11 adds the find button before it.)
* **Content** `Column(Modifier.weight(1f).padding(horizontal = 24.dp))`:
  1. `SectionLabel(title_label)`, `VSpacer(8)`, `GlassField { BasicTextField(value = title, onValueChange = onTitleChange, singleLine = true, textStyle = TextStyle(color = colors.text, fontSize = 17.sp, fontWeight = SemiBold), cursorBrush = SolidColor(colors.accent), modifier = Modifier.fillMaxWidth(), decorationBox = hint `title_hint` when empty) }`; below it, when `state.titleError != null`: `ErrorText(...)` with the string of §"Error texts".
  2. `VSpacer(16)`; **banner** (if `state.banner != null`): `GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 18) { Column(Modifier.padding(14.dp)) { WarnText(text); Row(Modifier.padding(top = 8.dp), spacedBy(10.dp)) { GlassPillButton(...) } } }` then `VSpacer(16)`. Texts/buttons: `CHANGED_ON_DISK` → `banner_changed_dirty`, [`banner_reload` → onReload] [`banner_keep_mine` → onKeepMine]; `DELETED_ON_DISK` → `banner_deleted`, no buttons; `STALE_SAVE` → `banner_stale_save`, [`banner_reload`] [`banner_overwrite` → onOverwrite].
  3. `SectionLabel(note_label)`, `VSpacer(8)`, then the body field (below).
  4. `VSpacer(16)`.
* **Body field:**

```kotlin
val scroll = rememberScrollState()
GlassField(Modifier.weight(1f).fillMaxWidth(), minHeight = 160) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        BasicTextField(
            value = body,
            onValueChange = onBodyChange,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 200.dp).focusRequester(bodyFocus),
            textStyle = TextStyle(color = colors.text, fontSize = 16.sp, lineHeight = 23.sp),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = highlightTransformation,   // M11; VisualTransformation.None in M10
            onTextLayout = { layoutResult = it },             // M11 uses it to scroll to a match
            decorationBox = { inner -> if (body.text.isEmpty()) Text(stringResource(body_hint), color = colors.textDim, fontSize = 16.sp); inner() },
        )
    }
}
```
* For a new note, request focus on the body once (`LaunchedEffect(Unit) { if (state.isNew) bodyFocus.requestFocus() }`).
* **Back/Cancel:** `fun requestClose() = if (state.dirty) showDiscard = true else onBack()`; `BackHandler(onBack = ::requestClose)` (`androidx.compose.ui.backhandler.BackHandler`). `showDiscard` → `ConfirmDialog(title = discard_title, message = discard_message, confirm = discard, dismiss = keep_editing, onConfirm = onBack, onDismiss = { showDiscard = false })`. (Add the optional `dismiss: String` parameter to `ConfirmDialog`, default `stringResource(Res.string.cancel)`.)
* **Delete:** `ConfirmDialog(delete_note_title, stringResource(delete_note_message, title), confirm_delete, onConfirm = onDelete, …)`.
* `state.saveFailed` → `MessageDialog(editor_edit_title, save_failed, onDismissSaveFailed)`; `state.deleteFailed` → `MessageDialog(delete_note_title, delete_failed, onDismissDeleteFailed)`.
* **Non-READY phases:** `LOADING` → blank backdrop; `NOT_FOUND`/`NOT_TEXT`/`FAILED` → centred message (`note_not_found` / `not_text` / `open_failed`, 16 sp `colors.text`) and a `GlassPillButton(back, onClick = onBack)` below it.
* **Error texts** for `TitleError`: `EMPTY`→`name_error_empty`, `TOO_LONG`→`name_error_too_long`, `FORBIDDEN_CHARACTER`→`name_error_forbidden`, `RESERVED`→`name_error_reserved`, `TAKEN`→`name_error_taken`.

🧪 **Tests** (`EditorViewModelTest`, `ui/commonTest`; fakes from M7; the VM is created per test; `Dispatchers.setMain(StandardTestDispatcher())`; read snapshot-state properties directly):
1. **New note:** `title == "Untitled"`; with existing names `["Untitled"]` → `"Untitled 2"`; `phase == READY`, `isNew`, `dirty == false`, `canSave == true`; `save()` calls `repository.save(id = null, expected = null, title = "Untitled", text = NoteText(""))` once and then `finished == true`.
2. **Existing note:** `Opened(entry("a.txt", rev(5, 3)), NoteText("abc"))` → `title == "a.txt"`, `body.text == "abc"`, `dirty == false`, `canSave == false`; edit body → `dirty`, `canSave`; edit it back → not dirty again; edit title → dirty.
3. **Title validation:** `""` → `EMPTY`; `"a/b"` → `FORBIDDEN_CHARACTER`; 101 chars → `TOO_LONG`; `".."` → `RESERVED`; title equal (ignoring case) to another note's name → `TAKEN` and `canSave == false`; title equal to its **own** name with different case → no error.
4. **Save outcomes:** `Stale(current)` → `banner == STALE_SAVE`, `finished == false`, `saving == false`; `overwrite()` then calls `save(..., overwrite = true)`; `Stale(null)` → `DELETED_ON_DISK`; `NameTaken` → `titleError == TAKEN`; `InvalidName(EMPTY)` → `EMPTY`; `Failed` → `saveFailed == true`, `dismissSaveFailed()` clears it.
5. **Line endings / BOM preserved:** opened `NoteText("a\nb", CRLF, hasBom = true)`; after editing the body the `save` call receives `lineEnding == CRLF` and `hasBom == true`.
6. **External change, no unsaved edits → silent reload:** push a snapshot containing the note with a new revision and set `repository.openResult` to the new text; after `runCurrent()`: `body.text` is the new text, `banner == null`, `dirty == false`.
7. **External change with unsaved edits:** same, but edit first → `banner == CHANGED_ON_DISK`, `body` unchanged. `keepMine()` → `banner == null`, and pushing the same snapshot again does **not** bring it back. `reload()` instead → body replaced, `dirty == false`, `banner == null`.
8. **Own revisions are ignored:** a snapshot carrying the loaded revision (lagging) → no banner, no reload call (`repository.openCalls` unchanged).
9. **External delete:** a `READY` snapshot without the note → `banner == DELETED_ON_DISK`, `canSave == true`; `save()` passes `overwrite = true`. A snapshot with `status = ERROR` (or `LOADING`) and no notes does **not** produce the banner.
10. **Open failures:** `Missing` → `NOT_FOUND`; `NotText` → `NOT_TEXT`; `Failed` → `FAILED`.
11. **Delete:** `Deleted` → `finished`; `Missing` → `finished`; `Failed` → `deleteFailed`, `dismissDeleteFailed()` clears it. `delete()` on a new note does nothing.

✅ **Acceptance:** `./gradlew :ui:testAndroidHostTest :androidApp:assembleDebug`. Manual: "+" opens a new note titled `Untitled`; typing and Save returns to the list where the note appears; a second note with the same title shows the red "already exists" text and Save is dimmed; Cancel with edits asks "Discard changes?"; opening an existing note, deleting it from a file manager and tapping Save recreates it; editing the same file in another app while the editor has unsaved text shows the yellow banner.

---

### M11 — Editor find bar

**Goal:** find text inside the open note with highlights, next/previous and an "n of m" counter (D9, D15; no replace).

📁 Extend `EditorViewModel` and `EditorScreen`; new `ui/editor/FindBar.kt` and `ui/editor/FindHighlight.kt`.

**ViewModel additions** (Compose snapshot state; names fixed):

```kotlin
var findOpen: Boolean          // private set
var findQuery: String          // private set
val findMatches: List<IntRange>    // by derivedStateOf { if (!findOpen) emptyList() else TextSearch.findAll(body.text, findQuery) }
var findIndex: Int             // private set; -1 = nothing selected; the screen uses `currentFindIndex` below
val currentFindIndex: Int      // by derivedStateOf { if (findMatches.isEmpty()) -1 else findIndex.coerceIn(0, findMatches.lastIndex) }
fun openFind(); fun closeFind(); fun onFindQueryChange(query: String); fun findNext(); fun findPrevious()
```
* `openFind()` sets `findOpen = true`. `closeFind()` sets `findOpen = false`, `findQuery = ""`, `findIndex = -1`.
* `onFindQueryChange(q)`: `findQuery = q` (**not trimmed**, case-insensitive, literal) and `findIndex = TextSearch.indexAtOrAfter(findMatches, body.selection.min)` (so the first highlighted match is the one at or after the cursor).
* `findNext()` / `findPrevious()`: `findIndex = TextSearch.next(currentFindIndex, findMatches.size)` / `.previous(...)`.
* Editing the body while find is open keeps `findIndex` (clamped by `currentFindIndex`).

**UI**
* The **action row** gets `IconGlassButton(GlassIcons.Search, contentDescription = find_in_note) { if (findOpen) closeFind() else openFind() }` placed before the Trash button (also for new notes).
* **FindBar** (shown between the action row and the content, horizontal padding 24 dp, bottom 10 dp, only when `findOpen`): `GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 19) { Row(Modifier.height(50.dp).padding(horizontal = 14.dp), CenterVertically) { Icon(Search 18 dp, textDim); HSpacer(8); Box(weight 1f) { BasicTextField(findQuery, onFindQueryChange, singleLine, keyboardOptions = ImeAction.Search, keyboardActions = KeyboardActions(onSearch = { findNext() }), hint = find_hint, focused automatically via FocusRequester when the bar opens) }; counter; three 40 dp tap targets: ChevronUp (`find_previous`), ChevronDown (`find_next`), Close (`find_close`) } }`.
  * Counter text (12 sp, `colors.textDim`): empty query → nothing; no matches → `find_none`; else `find_counter` with `currentFindIndex + 1` and `findMatches.size`.
  * Previous/Next are disabled (alpha 0.4, not clickable) when there are no matches.
* **Highlighting** (`FindHighlight.kt`):

```kotlin
class FindHighlightTransformation(
    private val matches: List<IntRange>,
    private val current: Int,
    private val others: SpanStyle,
    private val currentStyle: SpanStyle,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (matches.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val annotated = buildAnnotatedString {
            append(text)
            matches.forEachIndexed { i, r ->
                val start = r.first.coerceIn(0, text.length)
                val end = (r.last + 1).coerceIn(start, text.length)
                if (end > start) addStyle(if (i == current) currentStyle else others, start, end)
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}
```
  Styles: others `SpanStyle(background = colors.accentSoft)`, current `SpanStyle(background = colors.accent, color = colors.onAccent)`. Pass `remember(matches, current) { FindHighlightTransformation(...) }` to the body field; when `matches.isEmpty()` pass `VisualTransformation.None`.
* **Scroll to the current match:**

```kotlin
LaunchedEffect(current, matches, layoutResult) {
    val layout = layoutResult ?: return@LaunchedEffect
    val range = matches.getOrNull(current) ?: return@LaunchedEffect
    if (range.first >= layout.layoutInput.text.length) return@LaunchedEffect
    val line = layout.getLineForOffset(range.first)
    val target = (layout.getLineTop(line) - 80f).coerceAtLeast(0f)
    scroll.animateScrollTo(target.toInt())
}
```
  (The text field is the first child of the scrolling `Column`, so line tops map directly to scroll offsets.)
* **Back:** add `BackHandler(enabled = findOpen) { closeFind() }` **after** the discard handler so it takes priority.

🧪 **Tests** (add to `EditorViewModelTest`, body `"aXa a"`): `openFind()`; `onFindQueryChange("a")` → `findMatches == [0..0, 2..2, 4..4]`, `currentFindIndex == 0`; `findNext()` ×3 → `1, 2, 0` (wrap); `findPrevious()` from 0 → 2; query `"A"` gives the same matches (case-insensitive); query `"zz"` → `findMatches` empty, `currentFindIndex == -1`, `findNext()` stays `-1`; cursor at offset 3 (`body = TextFieldValue("aXa a", TextRange(3))`) then `onFindQueryChange("a")` → `currentFindIndex == 2` (first match at or after the cursor); editing the body to `"aXa a a"` while open adds a match; `closeFind()` clears `findQuery`, `findOpen == false`, `findMatches` empty. A `FindHighlightTransformationTest` in `ui/commonTest`: two matches, current = 1 → the returned `AnnotatedString` has exactly two `SpanStyle` ranges and the second uses `currentStyle`; empty matches returns the text unchanged.

✅ **Acceptance:** `./gradlew :ui:testAndroidHostTest :androidApp:assembleDebug`. Manual: open a note with repeated words, tap the magnifier, type a word: all hits are highlighted, the counter shows "1 of n", ▲/▼ move the strong highlight and scroll the text, Back closes the find bar before leaving the editor.

---

### M12 — Settings screen

**Goal:** theme colour picker (6 Glass presets) and change of the notes folder; version in About.

📁 `ui/src/commonMain/kotlin/…/ui/settings/`: `SettingsViewModel.kt`, `SettingsScreen.kt`. Register in `UiModule` and the NavHost (`composable<SettingsRoute>`, replacing the M8 placeholder).

```kotlin
data class SettingsUiState(
    val themeColour: ThemeColour = ThemeColour.LAVENDER,
    val folderName: String? = null,        // folderDisplayName(handle) or null
    val version: String = "",
)

class SettingsViewModel(
    private val settings: SettingsStore,
    appInfo: AppInfo,
) : ViewModel() {
    val state: StateFlow<SettingsUiState>      // combine(themeColour, notesFolder) + appInfo.version
    fun onThemeSelected(colour: ThemeColour)   // settings.setThemeColour
    fun onFolderPicked(handle: String?)        // null is ignored; otherwise settings.setNotesFolder(handle)
}
```

`SettingsScreen(state, onBack, onThemeSelected, onChangeFolder)` — mirror of Reminder's `SettingsScreen` (same header, section structure and swatch picker; open `ui/settings/SettingsScreen.kt` in Reminder and keep its look):
* Header: `IconGlassButton(GlassIcons.ChevronLeft, contentDescription = back, onClick = onBack)` on the left, title `settings` (24 sp Bold) next to it. `BackHandler` → `onBack`.
* Scrollable `Column(padding horizontal 24 dp, spacedBy 10 dp)`:
  1. `SectionLabel(theme_colour)`; the swatch row from Reminder: six 44 dp circles filled with each preset's light accent colour (`GlassPalettes.<X>.light.accent`), the selected one with a 2 dp ring in `colors.text`; each swatch is clickable with `contentDescription` = its name string (`theme_lavender` …). Colour changes apply immediately app-wide (the root collects `themeColour`).
  2. `SectionLabel(notes_folder)`; `GlassSurface(Modifier.fillMaxWidth()) { Row(Modifier.padding(18.dp), CenterVertically) { Text(folderName ?: "—", weight 1f, color text, 15 sp, maxLines 1, Ellipsis); HSpacer(12); GlassPillButton(change_folder, onClick = onChangeFolder) } }`.
  3. `SectionLabel(about)`; `DimText(stringResource(version, state.version), fontSize = 14)`.
* NavHost wiring: `val pick = rememberFolderPicker(vm::onFolderPicked)` and `onChangeFolder = pick`; after a successful pick the repository restarts scanning with the new folder automatically (`flatMapLatest`), and `onBack` returns to the list which shows the new folder's notes.

🧪 **Tests** (`SettingsViewModelTest`): initial state from the fake store (`folderName` is `folderDisplayName(handle)`); `onThemeSelected(MINT)` persists; `onFolderPicked("tree://x")` persists; `onFolderPicked(null)` does nothing; `version` forwarded from `AppInfo`.

✅ **Acceptance:** `./gradlew :ui:testAndroidHostTest :androidApp:assembleDebug`. Manual: picking *Mint* recolours the whole app at once and survives a restart; *Change folder* → a different folder → the list shows that folder's notes.

---

### M13 — Live-update integration against real files

**Goal:** prove the whole engine against a **real directory** (no fakes), and harden edge cases.

📁 `data/src/jvmTest/kotlin/com/github/rtgitsrc/note/data/`:
* `JvmDirectoryNoteFolder.kt` — test helper implementing `NoteFolder` on a `java.io.File` directory.
* `LiveUpdateIntegrationTest.kt`

```kotlin
class JvmDirectoryNoteFolder(private val dir: File) : NoteFolder {
    private fun entry(f: File) = NoteEntry(NoteId(f.name), f.name, f.lastModified(), f.length())
    override suspend fun list(): FolderListing =
        FolderListing.Ok(dir.listFiles { f -> f.isFile }.orEmpty().map(::entry))   // sub-directories ignored (D2)
    override suspend fun stat(id: NoteId): NoteEntry? = File(dir, id.value).takeIf { it.isFile }?.let(::entry)
    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult {
        val f = File(dir, id.value)
        if (!f.isFile) return ReadResult.Missing
        if (f.length() > maxBytes) return ReadResult.TooLarge
        return ReadResult.Bytes(f.readBytes(), entry(f))
    }
    override suspend fun create(name: String, bytes: ByteArray): CreateResult {
        if (dir.listFiles().orEmpty().any { it.name.equals(name, ignoreCase = true) }) return CreateResult.NameTaken
        val f = File(dir, name); f.writeBytes(bytes); return CreateResult.Created(entry(f))
    }
    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult {
        val f = File(dir, id.value); if (!f.isFile) return WriteResult.Missing
        f.writeBytes(bytes); return WriteResult.Written(entry(f))
    }
    override suspend fun rename(id: NoteId, newName: String): RenameResult {
        val f = File(dir, id.value); if (!f.isFile) return RenameResult.Missing
        if (dir.listFiles().orEmpty().any { it != f && it.name.equals(newName, ignoreCase = true) }) return RenameResult.NameTaken
        val target = File(dir, newName); f.renameTo(target); return RenameResult.Renamed(entry(target))
    }
    override suspend fun delete(id: NoteId): DeleteResult {
        val f = File(dir, id.value)
        return if (!f.isFile) DeleteResult.Missing else if (f.delete()) DeleteResult.Deleted else DeleteResult.Failed("delete failed")
    }
    override fun changes(): Flow<Unit> = emptyFlow()    // polling only
}
```
(`data`'s `jvmTest` depends on `:domain` already through `commonMain`.)

🧪 **Scenarios** (`runTest`, a temp directory per test, `FolderNoteRepository(settings = in-memory SettingsStore fake defined in the test file, factory = { JvmDirectoryNoteFolder(dir) }, refreshBus = RefreshBus(), scope = backgroundScope)`; collect `snapshot` in `backgroundScope`; ensure file `lastModified` differs between edits with `file.setLastModified(previous + 2_000)`):
1. Files created with `File.writeText` (`a.txt`, `b` without extension, `.hidden`) appear after the first scan; their previews are loaded; `.hidden` **is** listed.
2. A new file written after the first scan appears after `advanceTimeBy(5_000)`.
3. Editing a file's content (and bumping `lastModified`) updates the preview on the next poll.
4. Deleting a file removes it; renaming a file (`File.renameTo`) removes the old row and adds the new one.
5. A sub-directory and a 3 MiB file never appear; a file with random bytes including `0x00` appears after phase 1 only if its size ≤ 2 MiB and **disappears** after phase 2.
6. `repository.save(null, null, "new note", NoteText("hello"))` creates `<dir>/new note` containing exactly `hello`; a second save with the same title in different case → `NameTaken`.
7. CRLF/BOM round trip on disk: write bytes `EF BB BF` + `"x\r\ny"`; `open` → `lineEnding == CRLF`, `hasBom`; `save` with text `"x\r\nz".replace("\r\n","\n")` → the file bytes are `EF BB BF` + `"x\r\nz"`.
8. Stale detection on real files: `open`, modify the file externally with a new `lastModified`, `save(expected = oldRevision)` → `Stale`; with `overwrite = true` → `Saved`.
9. Scale smoke test: 600 small files; after `advanceUntilIdle()` the final snapshot has 600 notes and `indexing == null`.
10. Folder removed (`dir.deleteRecursively()`) → `list()` of this helper returns an empty list (no crash); *(AccessLost is covered by the fake in M4)*.

**Android hardening checklist** (read the code once more and fix if wrong; no new files):
* `SafNoteFolder` never touches the main thread; every `catch` that swallows `Exception` rethrows `CancellationException` first.
* `FolderNoteRepository` never keeps a reference to a `NoteFolder` whose handle is no longer the saved one (`folderFor`).
* `ListScreen` uses stable `key`s (`note.id.value`) and `animateItem()`.
* No `GlobalScope`; the only application-wide scope is the one in `appModule`.

✅ **Acceptance:** `./gradlew :data:jvmTest :domain:jvmTest :ui:testAndroidHostTest`.

---

### M14 — Final verification

**Goal:** everything green, lint clean, README written, manual checklist done.

1. `./gradlew clean :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest :androidApp:lintDebug :androidApp:assembleDebug` — all pass. Fix lint **errors**; warnings may stay.
2. Merged manifest check: `./gradlew :androidApp:processDebugManifest`, then confirm `androidApp/build/intermediates/merged_manifests/debug/…/AndroidManifest.xml` contains **no** `android.permission.INTERNET` (the androidx `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` entry is fine).
3. `grep -rn "println\|Log\.\|GlobalScope\|TODO" --include=*.kt .` returns nothing in `src` folders (tests excluded for `println`).
4. `README.md` is complete: what the app is, sibling-checkout layout (§1.4), build/test commands (§6), the 15 fixed decisions summarised in five bullets, and the `## Deviations` list.
5. Run the **manual checklist** on a device or emulator and tick every line:

   *First run and folder*
   - [ ] First launch shows the folder screen; picking a folder opens the list.
   - [ ] App restart keeps the folder (no prompt). Revoking/deleting the folder returns to the folder screen with the warning text.
   - [ ] Settings → Change folder switches the list to the new folder.

   *List and live updates*
   - [ ] Existing `.txt`, extension-less and dot-files are listed; sub-folders and binary files (e.g. a `.jpg`) are not.
   - [ ] Creating, editing, renaming and deleting a file with another app updates the list within ≈ 5 s without touching the app; returning from the background refreshes immediately.
   - [ ] Airplane mode on: everything still works (offline).

   *Search, sort, filter*
   - [ ] Typing matches titles and body text, case-insensitively; matches are highlighted in the title and in the snippet; clearing the field restores the list.
   - [ ] Sort by Modified / Name / Size, both directions; "note 2" sorts before "note 10".
   - [ ] Date filters (Today, 7, 30 days) behave; Reset clears; sort and filter survive a restart; the search text does not.

   *Editor*
   - [ ] New note starts as `Untitled` (or `Untitled 2`…); Cancel without edits leaves no file; Save creates `<title>` exactly (no extension appended).
   - [ ] Title rules: duplicate title (different case) blocked; `a/b` blocked; 101 characters blocked.
   - [ ] Editing and Save updates the file on disk (verify with a file manager or `adb`); CRLF files keep CRLF.
   - [ ] Cancel/Back with unsaved edits asks to discard; delete (editor button and list swipe-left) asks for confirmation and removes the file.
   - [ ] External change: no unsaved edits → reloads silently; with unsaved edits → banner; *Reload*, *Keep mine → Save → Overwrite* all work; deleting the file externally shows the "deleted" banner and Save recreates it.
   - [ ] Find bar: highlights, n of m, next/previous wrap, scroll to match, Back closes the bar first.
   - [ ] A 1.5 MiB text file opens and scrolls without freezing; a 3 MiB file is not listed.

   *Look and feel*
   - [ ] All six themes; light and dark system modes; no text is clipped on a small phone; TalkBack announces the row delete action and icon buttons.

✅ **Acceptance:** all items above are done and committed (`M14: final verification`).

---

## 6. Command reference

| Purpose | Command |
|---|---|
| Domain + data unit tests | `./gradlew :domain:jvmTest :data:jvmTest` |
| ViewModel / UI-logic tests | `./gradlew :ui:testAndroidHostTest` |
| Everything JVM-side | `./gradlew :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest` |
| Debug APK | `./gradlew :androidApp:assembleDebug` |
| Lint | `./gradlew :androidApp:lintDebug` |
| Instrumented test (device/emulator) | `./gradlew :androidApp:connectedDebugAndroidTest` |
| Glass (in `../glass`) | `./gradlew :glass:allTests :sample:assembleDebug` |

## 7. Requirement traceability

| Requirement | Where |
|---|---|
| Create, edit, delete notes | M4 (`save`, `delete`), M10 (editor), M8 (swipe delete) |
| Plain text files on disk | D1–D6, M3 `TextCodec`, M6 `SafNoteFolder` |
| Search by file content and file names in the list | M3 `NoteSearch`, M8 |
| Search text in the editor | M3 `TextSearch`, M11 |
| Live list updates from disk changes (files are the source of truth) | M4 engine (observer + polling + resume), M6 `changes()`, M13 |
| Sorting and filtering | M3 `NoteListing`, M5 persistence, M8/M9 UI |
| Fully offline | no `INTERNET` permission (M1, M14), no network code |
| Architecture and UI like Reminder | §2, M1 build files, M7–M12 "mirror of Reminder" instructions |
| Reuse the Glass design system | M1 `includeBuild("../glass")`, M2 icons, all screens use Glass components |

## 8. Known limitations (intentional, documented)

* Direct truncating writes (D6): a crash during a save can leave a partly written file.
* Providers that never notify (some cloud providers) rely on the 5-second poll.
* Opening a file in the editor shows the whole text in one text field: very large files (up to 2 MiB) are slower to edit than small ones.
* Names are unique ignoring case, even on file systems that are case-sensitive.
* Dot-files created by Android itself (`.trashed-*`, `.nomedia`) show up as notes.
* Unsaved editor text is lost if Android kills the process.
