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
