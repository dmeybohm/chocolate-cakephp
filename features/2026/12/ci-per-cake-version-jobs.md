# Run each CakePHP version's tests in its own CI job

## Context

`build.yml` runs the whole Kotlin suite in one job with `./gradlew check`. The "Run Tests" step
has taken between 347s and 558s on the 4-core runner, and a second Gradle test fork on the same
runner made it slower (see `features/2026/09/parallel-tests.md`), because one fork already keeps
about four cores busy. That document suggested a matrix split by test package as the next step.

The assumption tests already run that way: `cake-assumptions.yml` has a job for each CakePHP
version, but only on changes to `src/test/php/**`, the runner script or `build.gradle.kts`.

## Plan

One workflow, `build.yml`, with a job for each CakePHP version. Each job runs on its own runner,
so the Kotlin tests need no container: the runner is the isolation, and each job has all four
cores for its one test fork. Only the assumption tests keep their PHP container.

### Jobs

| Job | Runs |
|-----|------|
| `Validate` | Gradle wrapper validation and `run-cakephp-assumption-tests.sh check-pins` |
| `CakePHP 2` | Assumption tests for 2, then the `cake2` and `core` Kotlin tests |
| `CakePHP 3`, `4`, `5` | Assumption tests for that version, then its Kotlin tests |
| `Build` | Fails unless every job above succeeded |

- The version jobs are a matrix with `fail-fast: false`, and do not wait for `Validate`.
- In a version job the Kotlin tests also run when the assumption tests failed, so one push
  reports both.
- `Build` keeps the name of the old single job. If branch protection requires the `Build`
  check, it still means that all the tests passed.
- `cake-assumptions.yml` is removed. The assumption tests now run on every push and pull
  request rather than only on changes under `src/test/php`. `composer.lock` pins what they
  install, so they can only start failing on a change to the tests or the pins.

### Selecting a version's tests

`./gradlew check -PtestCake=N` filters the `test` task:

- `N` of 3, 4 or 5 includes only `com.daveme.chocolateCakePHP.test.cakeN.*`.
- `N` of 2 excludes the `cake3`, `cake4` and `cake5` packages and runs everything else.

CakePHP 2 has the fewest tests of its own, so it takes the rest:

| Package | Test files | Test methods |
|---------|------------|--------------|
| `core`  | 11 | 171 |
| `cake2` | 44 | 376 |
| `cake3` | 45 | 602 |
| `cake4` | 43 | 563 |
| `cake5` | 63 | 845 |

Excluding rather than including for 2 means that a test added to a new package, or outside
every package, runs in the CakePHP 2 job instead of in none. The four selections cover every
test once. Without the property, the task runs the whole suite as before.

Every job still fetches all four framework releases. They come from the cache, and unpacking
them is quick next to the tests.

### Coverage

Each version job uploads its own Kover report to Codecov with a `cakeN` flag. Codecov merges
the uploads for a commit, so the total is the union of the four. Until the last job uploads,
the Codecov status on a pull request can show a partial figure.

### Not done

- A container for the Kotlin tests. It was already rejected for local runs in
  `features/2026/09/parallel-tests.md`, and on CI a separate runner gives the same isolation.
- Running the assumption tests only when `src/test/php` changes. It would need a path filter
  inside the job. Worth adding if the step turns out to cost much on every push.

## To measure on the pull request

- Wall time of the slowest version job (expected to be `CakePHP 5`) against the old single
  job. Each job pays the fixed cost of the Gradle setup, the IDE download and the compile, so
  the gain is less than the split of the test counts suggests.
- Time of the "Run Assumption Tests" step, which builds the PHP image on every run.
- That Codecov reports the merged coverage at about the same figure as before.

## Implementation Progress

### Session #1 (2026-12-06)

- Created worktree `worktree/ci-per-cake-version-jobs` on branch `ci-per-cake-version-jobs`.
- Added `-PtestCake=N` to the `test` task in `build.gradle.kts`.
- Rewrote `build.yml` as the `Validate`, `CakePHP N` and `Build` jobs, and removed
  `cake-assumptions.yml`. The old `Build` job's `version` and `changelog` outputs went with it:
  they read a `properties` step that no longer existed, and nothing used them.
- Local check: `./gradlew test -PtestCake=2` ran 41 `cake2` and 11 `core` test classes and
  none from the other packages, in 2m 3s. `-PtestCake=9` fails at configuration with a message
  naming the valid versions.
- Not verified yet: the workflow has not run on GitHub, and `-PtestCake=3`, `4` and `5` have
  not been run locally.

### Session #2 (2026-12-06)

Opened PR #352. The first run of the workflow, with the assumption tests in each version job
and nothing cached for them:

| Job | Whole job | Assumption tests | `./gradlew check` |
|-----|-----------|------------------|-------------------|
| `CakePHP 2` (with `core`) | 321s | 34s | 263s |
| `CakePHP 3` | 375s | 48s | 308s |
| `CakePHP 4` | 355s | 40s | 293s |
| `CakePHP 5` | 519s | 62s | 439s |

The last three runs of the old single job on `main` took 536s, 558s and 673s, with 521s, 540s
and 658s of that in `./gradlew check`.

The workflow finishes when `CakePHP 5` does, so the wall time went from 536s to 673s down to
519s, of which 62s was the uncached assumption tests. Splitting `cake5` further is what would
shorten it more: it has 845 of the 2557 test methods.

The `cake2` and `core` group takes 123s locally and 263s on the runner, so more than half of
a small job is the fixed cost of the Gradle setup, the IDE download and the compile.

#### Revised plan: the assumption tests in their own job

The assumption tests move out of the version jobs into one `CakePHP assumptions` job that
runs all four versions, and the path filter comes back for that job. This replaces the
"Jobs" table and the "Not done" entry about the path filter above.

| Job | Runs |
|-----|------|
| `Validate` | Gradle wrapper validation, `check-pins`, and the path filter |
| `CakePHP 2` | The `cake2` and `core` Kotlin tests |
| `CakePHP 3`, `4`, `5` | That version's Kotlin tests |
| `CakePHP assumptions` | Every version's assumption tests, when the change touches them |
| `Build` | Fails unless every job above succeeded, or `CakePHP assumptions` was skipped |

- A workflow's `paths` filter applies to the whole workflow, so the filter is a step in
  `Validate`, using `dorny/paths-filter`. It sets an output that `CakePHP assumptions` is
  conditional on. The paths are the ones `cake-assumptions.yml` had, with `build.yml` in
  place of that workflow's own file.
- `CakePHP assumptions` waits for `Validate`, as the old `test` job waited for `check-pins`.
- The version jobs no longer need the PHP image or the Composer packages.
- `-PtestCake=N` is unchanged: `core` still runs with CakePHP 2.

The run with the revised jobs (c40b1f71), all passing:

| Job | Whole job | Tests step |
|-----|-----------|------------|
| `CakePHP 2` (with `core`) | 290s | 275s |
| `CakePHP 3` | 303s | 289s |
| `CakePHP 4` | 299s | 288s |
| `CakePHP 5` | 422s | 408s |
| `CakePHP assumptions` | 114s | 107s |

The workflow took 430s from the first job starting to `Build` finishing. The path filter ran
the assumptions job, as this change touches `build.yml`; the skipped case has not been seen
on GitHub yet. The 107s for all four versions was without a Composer cache, since the cache
key changed with the job.
