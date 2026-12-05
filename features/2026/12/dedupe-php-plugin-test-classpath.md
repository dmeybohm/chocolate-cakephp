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

The test JVM has the PHP plugin's `php.jar` on its classpath twice: the copy installed as a plugin in
the test sandbox, and the copy from the Gradle transforms cache. Both come from the one
`plugins(properties("platformPlugins")...)` line in `build.gradle.kts`. See the investigation below
for how each one gets there.

File templates load lazily. The first call to `FileTemplateManager.getInternalTemplate(...)` builds the
internal template manager (`FTManager`). It reads every bundled template and logs an error for each
name it finds twice. The light test framework turns a logged error into a failure. The template the
caller asked for is found, and the duplicate it reports first (Codeception's) is unrelated to it.

An installed IDE loads PHP only as a plugin, so users don't see this.

`RootLevelViewFileLineMarkerTest` (cake5) works around it: it runs `CreateViewFileAction` under a
`LoggedErrorProcessor` that ignores only messages starting with "Duplicate bundled template". Every
test that loads a file template would need the same workaround.

## Investigation

Done in session #1, against the IntelliJ Platform Gradle Plugin 2.10.4 source, the platform's
`232.8660.185` source, and a test that dumped the test JVM's `java.class.path` and each enabled
plugin's class loader.

### Why there are two roots

- `TestIdeTask` builds the `Test` task's classpath itself. It adds the `lib/*.jar` of every other
  plugin in the sandbox ("other plugins' libraries"), and then `intellijPlatformTestClasspath`, which
  extends `intellijPlatformDependencies` and so resolves the same plugin from the Gradle transforms
  cache. The dump showed both next to each other:
  `build/idea-sandbox/IU-2023.2/plugins-test/php-impl/lib/php.jar`, then
  `~/.gradle/caches/.../transformed/com.jetbrains.php-232.8660.205/php-impl/lib/php.jar`.
- `TestIdeTask` also sets `idea.force.use.core.classloader` and
  `idea.use.core.classloader.for.plugin.path`, so no plugin gets its own class loader. In the dump
  the platform, PHP and this plugin all had the same `PathClassLoader` instance.
- `loadDefaultTemplates` in `FileTemplatesLoader.kt` asks each plugin's class loader for its
  `fileTemplates` resources, and skips a loader it has already seen. So it asks the one core loader
  once, and gets a root for each jar on the classpath that has the directory: both `php.jar`s. It
  only skips a URL it has seen, and the two copies have different URLs.

So the duplicate is two classpath entries in one class loader. It is not a plugin class loader next
to the classpath, which the problem statement first assumed.

### What the code compiles against

`compileOnly` and `testCompileOnly` extend `intellijPlatformDependencies`, so `src/main` and
`src/test` compile against the Gradle cache copy. The sandbox copy is only on the `Test` task's
classpath. Changing that task's classpath leaves compilation alone.

### Whether a newer Gradle plugin fixes it

Not by itself. 2.19.0 builds the classpath from the same two sources in the same order. Its changelog
lists "Duplicate bundled template error in tests" (#1755) as fixed in 2.1.0, which is older than the
2.10.4 used here, so that fix doesn't cover this case. I did not read the issue to see which case it
did cover. There is no option in 2.10.4 or 2.19.0 to install a plugin dependency into the sandbox
without also putting it on the test classpath, or the reverse.

### Experiments

Each ran `RootLevelViewFileLineMarkerTest` with `ignoringDuplicateBundledTemplates` turned off, with
one fork.

| Change to the `test` task | `php.jar` on the classpath | Result |
| --- | --- | --- |
| None | sandbox and cache | create-actions test fails with the duplicate error |
| Filter out the sandbox copy by path | cache | 3 pass |
| Filter out the cache copy by path | sandbox | 3 pass |
| Subtract the Marketplace plugin artifacts of `intellijPlatformTestClasspath` | sandbox | 3 pass |

With either copy removed, the PHP plugin's descriptor still came from `plugins-test/php-impl` and
its classes still loaded through the core loader.

A filter set in a `doFirst` action changed what `classpath` returned but not the forked JVM's
classpath. It has to be set when the task is configured. The `test { }` block in `build.gradle.kts`
runs after the Gradle plugin has set the classpath, so a filter there works.

## Plan

1. ~~Read `FileTemplatesLoader` and `FTManager` to confirm how the roots are collected.~~ Done, see
   above.
2. ~~Find out whether the Gradle plugin can keep a plugin dependency off one of the two places.~~
   Done: it can't, and upgrading doesn't help.
3. ~~In the `test { }` block of `build.gradle.kts`, drop the Gradle cache copy and keep the sandbox
   copy.~~ Done:

   ```kotlin
   val cachedPluginJars = configurations["intellijPlatformTestClasspath"].incoming.artifactView {
       componentFilter { it is ModuleComponentIdentifier && it.group == "com.jetbrains.plugins" }
   }.files
   classpath -= cachedPluginJars
   ```

   This selects by dependency coordinates, so it doesn't depend on the layout of the Gradle cache or
   on the PHP plugin's directory name, and it covers any Marketplace plugin added to
   `platformPlugins` later. The sandbox copy is the one to keep because the plugin's descriptor is
   loaded from the sandbox, so the classes then come from the plugin directory the IDE thinks they
   come from.

   The task fails before running any test if `cachedPluginJars` is empty. Otherwise a filter that
   stopped matching would let the duplicate come back without the build saying why.
4. ~~Remove `ignoringDuplicateBundledTemplates` from `RootLevelViewFileLineMarkerTest`. Its test of
   the create actions has to pass without it.~~ Done. This comes before the runs below, so that the
   workaround can't hide the error they are meant to catch.
5. ~~Run the full test suite with two forks (`-PtestForks=2`), since a classpath change can break any
   test. `ForkSandboxListener` leaves `idea.plugins.path` shared and doesn't touch the classpath, so
   no change from the forks is expected.~~ Done.
6. ~~Run `verifyPlugin`. It doesn't use the `Test` task's classpath, so no change is expected.~~
   Done.
7. ~~Smoke-test `runIde` by hand. It opens an IDE that a developer has to look at and close, so it is
   not part of the automated checks. `runIde` doesn't use the `Test` task's classpath either, so this
   only confirms the build file change didn't disturb it:
   - the IDE starts, and Settings | Plugins lists PHP and Chocolate CakePHP as enabled;
   - in a CakePHP 5 project, the gutter icon of an action without a template offers to create the
     view file, and choosing it creates the file, which loads a file template;
   - after closing the IDE, `build/idea-sandbox/IU-2023.2/log/idea.log` has no
     "Duplicate bundled template" line.

   Record the date, who ran it and the result of each check under Implementation Progress.~~ Done.

## Assumption tests

None. This is about the test IDE's classpath, not about what CakePHP does at runtime.

## Risks

- The change relies on the sandbox always holding every Marketplace plugin that the test classpath
  configuration resolves. `prepareTestSandbox` installs them from the same `plugins(...)` line, and
  the `test` task depends on it.
- `com.jetbrains.plugins` is the group the Gradle plugin gives Marketplace plugins from JetBrains'
  repository. If a later Gradle plugin version changes the group, the filter matches nothing and the
  task fails with a message that points at this document.
- If the full run shows a problem, the fallback is the `LoggedErrorProcessor` workaround, moved
  into `BaseTestCase` so other tests can use it, with the reason recorded here.

## Implementation Progress

### Session #1

Answered both open questions, tried the three classpath changes in the table above, and chose the
one in step 3.

Steps 3 and 4 are done:

- `build.gradle.kts` removes the cached Marketplace plugin jars from the `test` task's classpath and
  fails the task when there are none to remove.
- With the group in the filter changed to one that matches nothing, the task failed with the new
  message before running a test.
- `RootLevelViewFileLineMarkerTest` no longer has `ignoringDuplicateBundledTemplates`, and its
  three tests pass.

### Session #2

- Step 5: the full suite passed with `-PtestForks=2`: 2518 tests, no failures, errors or skips, and
  no "Duplicate bundled template" line in the output.
- Step 6: `verifyPlugin` passed against IU-2023.2, IU-2024.3.7 and PS-2026.2, all "Compatible". The
  two experimental API usages it lists on the first two are below the configured failure level.

- Step 7: David Meybohm ran the `runIde` smoke test on 2026-12-05. All three checks passed:
  - PHP and Chocolate CakePHP were listed as enabled.
  - The gutter icon offered to create the missing view file, and creating it succeeded.
  - `idea.log` had no "Duplicate bundled template" line.

All steps are done.
