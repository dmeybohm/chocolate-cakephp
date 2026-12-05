# Load the PHP plugin only once in tests

A follow-up from `fix-element-create-path`.

## Problem

Loading any file template in a test fails it with a logged error:

```
Duplicate bundled template Codeception Functional Test.php [
  (root=jar:file:~/.gradle/caches/.../com.jetbrains.php-232.8660.205/php-impl/lib/php.jar!/fileTemplates, ...),
  (root=jar:file:.../build/idea-sandbox/IU-2023.2/plugins-test/php-impl/lib/php.jar!/fileTemplates, ...)
]
```

The test IDE can reach the PHP plugin's `php.jar` in two places: the copy on the test classpath, from
the Gradle transforms cache, and the copy installed as a plugin in the test sandbox. Both come from the
one `plugins(properties("platformPlugins")...)` line in `build.gradle.kts`. The IntelliJ Platform
Gradle Plugin (2.10.4) puts a plugin dependency's jars on the compile and test classpaths, and also
installs the plugin into `plugins-test`.

File templates load lazily. The first call to `FileTemplateManager.getInternalTemplate(...)` builds the
internal template manager (`FTManager`). It reads every bundled template and logs an error for each
name it finds twice. The light test framework turns a logged error into a failure. The template the
caller asked for is found, and the duplicate it reports first (Codeception's) is unrelated to it.

An installed IDE loads PHP only as a plugin, so users don't see this.

`RootLevelViewFileLineMarkerTest` (cake5) works around it: it runs `CreateViewFileAction` under a
`LoggedErrorProcessor` that ignores only messages starting with "Duplicate bundled template". Every
test that loads a file template would need the same workaround.

## Investigation

Not verified yet:

- How `FileTemplatesLoader` finds the `fileTemplates` roots it reads, and why the classpath copy
  counts as a separate root from the plugin's. The error names both jars, so the duplicate itself is
  certain, but the mechanism is not.
- Whether the classpath copy is what the tests compile against, and what they would compile against
  without it.

## Plan

1. Read `FileTemplatesLoader` and `FTManager` in the 2023.2 platform to confirm how the roots are
   collected. If the classpath copy isn't what adds the second root, stop and revise this plan.
2. Find out from the IntelliJ Platform Gradle Plugin 2.x docs and source whether a plugin dependency
   can go into the sandbox without also going on the test runtime classpath, or the reverse. Check
   whether a newer 2.x release than 2.10.4 changes this.
3. Change `build.gradle.kts` so that `php.jar` reaches the test IDE once. It still has to be on the
   compile classpath for `src/main` and `src/test`. Possible routes, to be weighed after step 2:
   - exclude the PHP plugin's jars from `testRuntimeClasspath`, so the tests use the sandbox copy;
   - drop the sandbox copy, if the test IDE loads PHP as a plugin from the classpath alone.
4. Check that `ForkSandboxListener`, which gives each Gradle test fork its own sandbox, still finds
   the PHP plugin in each fork's sandbox.
5. Remove `ignoringDuplicateBundledTemplates` from `RootLevelViewFileLineMarkerTest`. Its test of the
   create actions has to pass without it.
6. Run the full test suite, since a classpath change can break any test. Also run `verifyPlugin` and
   `runIde` to check that the shipped plugin is unaffected.

## Assumption tests

None. This is about the test IDE's classpath, not about what CakePHP does at runtime.

## Risks

- If the sandbox copy is the only one the test IDE loads, PHP classes may load through a different
  class loader than the tests', giving `ClassCastException`s or "class not found" errors. Step 6's
  full run is there to catch that.
- If the build can't load the jar once without breaking the tests, keep the `LoggedErrorProcessor`
  workaround, move it into `BaseTestCase` so other tests can use it, and record why here.
