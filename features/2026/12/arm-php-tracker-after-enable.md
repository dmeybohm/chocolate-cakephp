# Arm the PHP files tracker after the plugin is enabled

## Status

Planned 2026-12-23, on `arm-php-tracker-after-enable`. Not implemented yet.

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

1. Add `core/PhpFilesModificationTrackerTest`, which fails before the fix:
   - a tracker that `ensureArmed()` was called on while the plugin was disabled is armed by a
     call after the plugin is enabled, and then counts a PHP file being written.
   - a tracker is not armed while the plugin is disabled.
   - an armed tracker stays armed when the plugin is disabled.

   The tests make their own `PhpFilesModificationTracker(project)`, disposed with the test. The
   light tests share a project, so the project's own tracker may already be armed by an earlier
   test.
2. Replace the `by lazy` with an `AtomicBoolean` that only goes from `false` to `true`.
   `ensureArmed()` returns when it is set or when the plugin is disabled, and otherwise sets it
   and subscribes. `isArmed` reads it.

While the plugin is disabled, each `ensureArmed()` call then reads `settings.enabled`, which is a
cached value. Once armed it reads the `AtomicBoolean` and nothing else.

Another thread can see the tracker as armed just before the listener is connected. The callers
traced run in a read action and file changes are delivered in a write action, so no change should
arrive in between. Not every caller was checked.

### Assumption tests

None. The change depends on how the IDE delivers file changes, and on nothing CakePHP does at
runtime.

## Left out

- Checking `settings.enabled` in the two `complete()` methods above. It would stop a disabled
  project from doing their index lookups and walks, but the tracker no longer depends on it. To
  propose separately.
- `isArmed` has no caller in `src/main`. It is kept, and the tests read it.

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
