# Gate the configured member index on the plugin being enabled

## Status

Planned and implemented 2026-11-29, from the review of #325 (behavior support).

## The problem

`ConfiguredMemberDataIndexer.map()` only checks its text needles before walking a file's PSI.
The needles (`load`, `uses`, `helpers` and so on) match most PHP files, so the index does its
full work in every PHP project the plugin is installed in, CakePHP or not. The lookups that read
the index are all gated on the settings, so in a project without CakePHP the work is wasted.
`ViewVariableASTDataIndexer` and `ViewFileDataIndexer` already return early when
`Settings.enabled` is false.

## The change

- `ConfiguredMemberDataIndexer.map()` returns nothing when `Settings.enabled` is false, before
  the needle check.
- `AssetUsageDataIndexer.map()` gets the same guard. It was the last index without one, and had
  no text check either, so it walked the whole tree of every PHP file.
- The three settings forms each kept their own list of indexes to rebuild, which covered only
  the two view indexes. They now call one `requestAllIndexesRebuild()`, which rebuilds all four.
  The plugin, theme and data view forms rebuild the configured member and asset indexes with
  the rest although their settings do not change those two; one list is worth the extra work on
  a rare action.
- The index version is not bumped. Entries a project without CakePHP already has are never read,
  and go as their files change.

## Becoming enabled without the settings form

Auto-detection can turn the plugin on without the settings form, for example when
`composer install` adds CakePHP after the project was first indexed. Files indexed before then
have no entries, in this index and in the other three, which are gated the same way.

The project remembers, in its workspace `PropertiesComponent`, whether the plugin was enabled
when its indexes were last looked at. `rebuildIndexesIfNewlyEnabled()` in `AllIndexes.kt`
compares that with `Settings.enabled`, records the new state, and requests a rebuild of the
plugin's four indexes when it went from off to on. It runs:

- from `CakePhpFilesModificationTracker`, when the configured `composer.json` or the
  `config/app.php` beside it changes, on a pooled thread so the file is not read in the VFS event;
- from `AllIndexesStartupActivity` on project open, for a change made while the project was
  closed.

A project with no state recorded, which is every project opened before this change and every new
one, only has its state recorded: its indexes are not rebuilt. Becoming disabled records the
state and rebuilds nothing, since the entries are never read. `ConfigForm.apply()` records the
state after its own rebuild so that the next check does not repeat it.

Neither caller runs in unit test mode, where a rebuild would reindex the fixture project under a
running test; `AllIndexesRebuildTest` calls the function directly with a counting rebuild.

If the workspace file is deleted the state is lost and the next check only records it, so a
project that became enabled just then is not rebuilt.

## Implementation Progress

### Session #1

Guard and rebuild added. `ConfiguredMemberIndexerTest` calls the indexer directly on a bare
project, so it now force-enables CakePHP 3+ in `setUp()` and restores the defaults in
`tearDown()`, and gains a case for the plugin being off.

### Session #2

Review of #332 asked for the auto-detection transition to be handled. Added `GatedIndexes.kt`
(the remembered state, the check, the startup activity), the call from
`CakePhpFilesModificationTracker`, the `postStartupActivity` registration and
`GatedIndexRebuildTest` (5 cases, passing).

### Session #3

Gated `AssetUsageIndex` too. With every index gated, the session 2 names changed from "Gated" to
"All": `AllIndexes.kt`, `requestAllIndexesRebuild()`, `AllIndexesStartupActivity` and
`AllIndexesRebuildTest`. `ConfigForm`, `PluginForm` and `DataViewsForm` lost their own
`requestIndexRebuild()` and call `requestAllIndexesRebuild()`.
