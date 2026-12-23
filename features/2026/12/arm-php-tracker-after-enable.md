# Arm the PHP files tracker after the plugin is enabled

## Status

Implemented 2026-12-23, on `arm-php-tracker-after-enable`. See
[Implementation Progress](#implementation-progress).

## The problem

`PhpFilesModificationTracker` counts the saves of PHP files, and the caches built from PHP code
depend on it. It subscribes to file changes the first time `ensureArmed()` is called, and only if
the plugin is enabled, so that a project that is not a CakePHP project pays nothing.

The decision is a `by lazy`, which keeps its first answer. When the first call comes while the
plugin is disabled, the answer is `false` for the rest of the session, and enabling the plugin
later does not arm the tracker.

Most callers check `settings.enabled` before they reach `ensureArmed()`. Two do not:

- `ViewVariableTypeProvider.complete` reaches it through `ViewVariableIndexService` and its
  `ViewFileCache`.
- `ViewHelperInViewTypeProvider.complete` reaches it through `ViewHelperReceivers.of` and
  `RenderingControllers`, for a view file whose structure uses rendering controllers.

`complete()` runs for a signature that `getType()` gave earlier, and `getType()` does check
`settings.enabled`. So the plugin has to have been enabled when the signature was made, and
disabled when it is completed. That the signatures of an earlier session are still completed after
a restart was not verified.

Once the tracker has settled on `false` and the plugin is enabled again:

- `EntityAccessors` depends on this tracker alone, so its table of accessors is never dropped.
- `ViewHelperReceivers.aliasesOfRenderingClasses` depends on it alone too.
- `ViewFileCache` also depends on the roots, the settings and `CakePhpFilesModificationTracker`,
  so it is still dropped by those, but not by saving a PHP file.

This came out of a review of the plugin's threading. It is not a race: no two threads are needed,
only the order of the calls.

## Plan

1. Subscribe to file changes in the `init` of `PhpFilesModificationTracker`, as
   `CakePhpFilesModificationTracker` does, and remove `ensureArmed()` and `isArmed` with their
   calls. The tracker no longer reads `settings.enabled`.
2. Add `core/PhpFilesModificationTrackerTest`: a PHP file written while the plugin is disabled is
   counted. The test makes its own `PhpFilesModificationTracker(project)`, disposed with the test,
   since the light tests share a project.
3. Return null from the two `complete()` methods above when the plugin is disabled, as their
   `getType()` does. The tracker no longer depends on it, but a disabled project then does none of
   their index lookups and walks. `cake5/DisabledPluginTypeProvidersTest` takes a signature from
   `getType()`, disables the plugin, and checks that `complete()` gives nothing for it.

The platform creates the service once, and gives it out only after `init` has run, so the tracker is
listening before anything can be cached against it.

A project that is not a CakePHP project still pays nothing as long as the callers check
`settings.enabled`, since the service is created when a cache first asks for it. If one is created
there anyway, it costs a check of the file types in each batch of file changes.

### Why not arm the tracker later

The first version kept `ensureArmed()`, with an `AtomicBoolean` in place of the `by lazy`. It had
two gaps:

- The flag was set before the listener was connected, so another thread could see the tracker as
  armed too early.
- A value cached while the plugin was disabled was stamped with a count that no save had raised.
  Arming the tracker later did not raise it either, so a PHP file saved in between was missed.

A project open listener (`postStartupActivity`) would run in every project, and after a cache could
already have been filled.

### Assumption tests

None. The change depends on how the IDE delivers file changes, and on nothing CakePHP does at
runtime.

## Left out

- `ViewHelperInViewHelperTypeProvider`, `TableLocatorTypeProvider` and `ControllerFieldTypeProvider`
  do not check `settings.enabled` at the top of `complete()` either. They do not reach the
  tracker, and were not looked at further.

The same review made three other suggestions, which are not taken:

- Loading the settings in a write action. A cached value computed across an Apply can be kept as
  current, because the platform reads the stamps of its dependencies after computing. It takes a
  computation that starts before the settings are copied and ends after the tracker is bumped, and
  it lasts until the next Apply or change to composer.json. A write action is the IDE's write
  lock, and the platform calls `loadState` outside the forms as well.
- Running `rebuildIndexesIfStateChanged` as a coalesced non-blocking read action. A second request
  to rebuild an index that is already waiting to be rebuilt does nothing
  (`RebuildStatus.requestRebuild` is a compare-and-set). The function records the state before it
  requests the rebuild, so making it cancellable could lose a rebuild.
- Not keeping a `ViewFileCache` value computed while a recursion guard fired. PhpStorm does guard
  `complete()` with `RecursionManager`, so the check would work, but no path was found on which
  the guard fires inside one of the cached walks.

## Implementation Progress

### Session #1

The first version of the three steps, which armed the tracker later, is done.

- `core/PhpFilesModificationTrackerTest` has three tests of the arming. Before the fix, the test
  that arms a tracker after the plugin is enabled failed, and the other two passed.
- `PhpFilesModificationTracker` keeps an `AtomicBoolean` in place of the `by lazy`.
- `ViewVariableTypeProvider.complete` and `ViewHelperInViewTypeProvider.complete` return null
  when the plugin is disabled. Both tests of `cake5/DisabledPluginTypeProvidersTest` failed before
  the checks: each `complete()` still gave a type for the signature after the plugin was disabled.
  The test is not copied to the other versions, since the checks come before anything that
  depends on the version.

Ran the two new test classes with `cake5.ViewVariableTest` and
`cake5.MissingViewFileInspectionTest`. The full suite was not run.

### Session #2

Replaced the arming with a subscription in `init`, for the reasons in
[Why not arm the tracker later](#why-not-arm-the-tracker-later). The three arming tests of session
#1 became the one test of step 2.

Ran the two test classes with `cake5.ViewVariableTest`, `cake5.MissingViewFileInspectionTest` and the
entity and helper tests of `cake5`. CI runs the full suite.
