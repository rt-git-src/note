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

| Purpose | Command |
|---|---|
| Domain + data unit tests | `./gradlew :domain:jvmTest :data:jvmTest` |
| ViewModel / UI-logic tests | `./gradlew :ui:testAndroidHostTest` |
| Everything JVM-side | `./gradlew :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest` |
| Debug APK | `./gradlew :androidApp:assembleDebug` |
| Lint | `./gradlew :androidApp:lintDebug` |
| Instrumented test (device/emulator) | `./gradlew :androidApp:connectedDebugAndroidTest` |
| Glass (in `../glass`) | `./gradlew :glass:allTests :sample:assembleDebug` |

## Deviations

