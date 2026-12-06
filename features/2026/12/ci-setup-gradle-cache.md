# Cache Gradle's downloads in CI

## Goal

Stop the CakePHP test jobs from failing when Maven Central rate limits them.

A CakePHP 3 job on PR #355 failed while Gradle resolved its plugins, with "Received status
code 429 from server: Too Many Requests" from `repo.maven.apache.org`. The workflow cached only
the pinned CakePHP releases, so each of the four parallel test jobs downloaded every dependency,
the Kotlin and IntelliJ Platform Gradle plugins and the IDE included, on every run.

## Plan

Add `gradle/actions/setup-gradle@v4` to the test job, after `setup-java`. It saves Gradle's
dependency caches and the Gradle distribution to the Actions cache, keyed on the build files,
and restores them in later runs. By default only builds on the default branch write the
cache, and other branches read it, so pull requests reuse what `main` downloaded.

The `Cache CakePHP Releases` step stays. The releases are downloaded by the `fetchCake{N}Vendor`
tasks rather than resolved as dependencies, and that step already keys them on
`build.gradle.kts`.

Pull requests only gain from this once a build on `main` has filled the cache.

## Implementation Progress

### Session #1

Added the step to `.github/workflows/build.yml`. CI on the pull request is the test.
