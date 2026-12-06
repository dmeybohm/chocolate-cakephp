# Remove Kover

CI stopped uploading the Kover report to Codecov in #358, because the upload often failed with
429. Nothing else read the report, so Kover only cost time:

- `check` wrote `build/reports/kover/report.xml` after every CI test job, through
  `reports.total.xml.onCheck`.
- Every test run, local or CI, ran with Kover's agent instrumenting `com.daveme.*`. That
  instrumentation once broke Velocity in the tests (`create-missing-cell.md`), which is why it
  was limited to the plugin's own classes.

## Plan

Remove the Kover plugin and its configuration from `build.gradle.kts`, and its version and
plugin entries from `gradle/libs.versions.toml`. Coverage can be added back with those few lines
if it is wanted again.

## Implementation Progress

### Session #1

- Removed the plugin, the `kover { }` block and the version catalog entries. No other file
  referred to Kover.
- `./gradlew tasks --all` lists no Kover tasks. The cake5 `MissingCell*` tests, which render
  file templates through Velocity, and `FetchTableTest` pass.

### Session #2

Removed other dependencies nothing used:

- Dokka, from the version catalog. It was never applied in `build.gradle.kts`.
- The `annotations` library, from the version catalog, with the commented-out
  `implementation(libs.annotations)`. The code's `org.jetbrains.annotations` imports come from
  the IntelliJ Platform. The plugin compiles without it.
- `org.junit.jupiter:junit-jupiter`. No test uses the Jupiter API: the vintage engine runs the
  JUnit 3 and 4 style platform tests. Targeted cake5, cake2 and core tests are still found and
  pass, the core and cake2 ones with two forks through `ForkSandboxListener`.

The UI test setup, `runIdeForUiTests` and `run-ui-tests.yml`, has no tests yet but stays, in
case UI tests are added.
