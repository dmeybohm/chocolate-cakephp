# Gradle 9.9.4 and Kotlin 2.2.21

Dependabot's PR #380 bumps the Gradle wrapper from 8.14.3 to 9.9.4. Every CakePHP test job
passed its tests but failed the build when storing the configuration cache:

```
- Plugin 'org.jetbrains.kotlin.jvm': Unsupported provider is registered as a task completion
  listener in 'org.gradle.build.event.BuildEventsListenerRegistry'.
```

Kotlin 1.9.21's Gradle plugin registers that listener in a way Gradle 9's configuration cache
rejects, so Kotlin has to move to 2.x with the Gradle upgrade.

## Which Kotlin

The plugin runs on the Kotlin stdlib of the IDE, since `kotlin.stdlib.default.dependency` is
false. IntelliJ 2023.2 (`IU-232.8660.185`), the oldest supported IDE, has Kotlin 1.8.20 in
`lib/util-8.jar`. The 1.9.0 stdlib under `plugins/Kotlin/kotlinc` belongs to the Kotlin
plugin's compiler and is not on other plugins' classpath.

So the compiler targets `apiVersion` and `languageVersion` 1.8, which keeps the plugin to the
1.8 stdlib whichever compiler builds it. Kotlin 2.2 still accepts 1.8 with a deprecation
warning, and Kotlin 2.3 rejects it:

```
e: Language version 1.8 is no longer supported; please, use version 2.0 or greater.
```

2.2.21 is the newest Kotlin that can build for since-build 232. A Gradle upgrade that needs
Kotlin 2.3 or later will mean raising since-build.

## Plan

- Kotlin 2.2.21, with `apiVersion` and `languageVersion` set to 1.8.
- Move `kotlinOptions.jvmTarget` to `compilerOptions.jvmTarget`, which Kotlin 2.2 requires.
- Set `gradleVersion` in `gradle.properties` to 9.9.4, to match the wrapper.

## Implementation Progress

### Session #1

- With Kotlin 2.2.21 `compileTestKotlin` ran out of heap after 11 minutes. Raising
  `org.gradle.jvmargs` and `kotlin.daemon.jvmargs` to 3g compiles the tests in under a
  minute.
- The configuration cache is stored without problems, and the cake5 tests pass.
