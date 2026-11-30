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

## Known gap

Auto-detection can turn the plugin on without the settings form, for example when
`composer install` adds CakePHP after the project was first indexed. Nothing requests a rebuild
then, so files indexed before stay empty until they change. The two view indexes have the same
gap today.

## Implementation Progress

### Session #1

Guard and rebuild added. `ConfiguredMemberIndexerTest` calls the indexer directly on a bare
project, so it now force-enables CakePHP 3+ in `setUp()` and restores the defaults in
`tearDown()`, and gains a case for the plugin being off.
