# Roll back the IntelliJ Platform Gradle Plugin to 2.13.1

Dependabot's bump of `org.jetbrains.intellij.platform` from 2.10.4 to 2.20.1 (`715a416a`) broke
`./gradlew runIde`:

```
Execution failed for task ':runIde' (registered by plugin 'org.jetbrains.intellij.platform').
> The minimal supported IDE version is 2023.3 (233), the provided version is too low: '2023.2' ('232.8660.185')
```

The plugin builds and runs against IntelliJ 2023.2, the oldest IDE it supports
(`platformVersion` and `pluginSinceBuild` in `gradle.properties`). The Gradle plugin's
changelog says 2.14.0 raised its minimal IntelliJ Platform version to 2023.3. The tests kept
passing on 2.20.1, because only some tasks check the version, so CI did not catch it.

## Plan

Pin the Gradle plugin to 2.13.1, the last release that supports 2023.2. It needs Gradle 9.0 or
later, which the 9.9.4 wrapper satisfies.

Stop Dependabot from offering the versions that can't build for 2023.2, with `ignore` rules in
`.github/dependabot.yml`:

- `org.jetbrains.intellij.platform` 2.14.0 and later.
- `org.jetbrains.kotlin.jvm` 2.3.0 and later, which reject the `languageVersion` 1.8 that
  since-build 232 needs (`gradle-wrapper-9.9.4.md`).

Releases below those versions are still offered. Moving past either one means raising
`platformVersion` and `pluginSinceBuild` to 233, and removing its rule.

## Implementation Progress

### Session #1

- Set `intellijPlatform` to 2.13.1 in `gradle/libs.versions.toml`.
- `./gradlew runIde` failed with the error above on 2.20.1. On 2.13.1 it starts the 2023.2 IDE.
  It was run without a display, so the IDE stopped at "Unable to detect graphics environment".
- `InflectorTest` passes on 2.13.1. The full suite has not been run.
- Added the two `ignore` rules to the Gradle updates in `.github/dependabot.yml`. Dependabot
  only reads the file from `main`, so the rules are untested until this merges.
