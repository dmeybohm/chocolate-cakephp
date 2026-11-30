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
- `ConfigForm.requestIndexRebuild()` rebuilds `CONFIGURED_MEMBER_INDEX_KEY` beside the two view
  indexes, so enabling the plugin in the settings fills the index. Only `ConfigForm` needs this:
  the index records what the source says and resolves namespaces and plugins when it is read, so
  the plugin, theme and data view forms do not change its content.
- The index version is not bumped. Entries a project without CakePHP already has are never read,
  and go as their files change.

## Becoming enabled without the settings form

Auto-detection can turn the plugin on without the settings form, for example when
`composer install` adds CakePHP after the project was first indexed. Files indexed before then
have no entries, in this index and in the two view indexes, which are gated the same way.

The project remembers, in its workspace `PropertiesComponent`, whether the plugin was enabled
when its indexes were last looked at. `rebuildIndexesIfNewlyEnabled()` in `GatedIndexes.kt`
compares that with `Settings.enabled`, records the new state, and requests a rebuild of the
three gated indexes when it went from off to on. It runs:

- from `CakePhpFilesModificationTracker`, when the configured `composer.json` or the
  `config/app.php` beside it changes, on a pooled thread so the file is not read in the VFS event;
- from `GatedIndexStartupActivity` on project open, for a change made while the project was
  closed.

A project with no state recorded, which is every project opened before this change and every new
one, only has its state recorded: its indexes are not rebuilt. Becoming disabled records the
state and rebuilds nothing, since the entries are never read. `ConfigForm.apply()` records the
state after its own rebuild so that the next check does not repeat it.

Neither caller runs in unit test mode, where a rebuild would reindex the fixture project under a
running test; `GatedIndexRebuildTest` calls the function directly with a counting rebuild.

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
