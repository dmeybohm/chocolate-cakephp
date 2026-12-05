# Read a view name's plugin prefix only for a configured plugin

The plugin cannot tell which plugins an app loads, so the plugin settings stand in for that
list: a prefix is a plugin prefix only when it names a configured plugin.

## Problem

The plugin decides in four ways whether `Name.rest` in a view name is a plugin prefix:

| Where | Rule |
|---|---|
| `TemplateDirStructure.resolveName` and `hasPluginPrefix`, used by the view file index, `ViewFile`, and `templateNamesUnderPaths` in `CakeController.kt`, which the markers, go to declaration and the view file index call | The regex `^([A-Z][A-Za-z0-9_/]*)\.(.+)$`: a capitalised name, a dot, the rest |
| `viewCallResolution`, after `resolveName` | The regex, and then `isKnownPlugin`: the plugin is configured, has a `plugins/Name` directory (CakePHP 2: is a unit found by `cakeTwoUnits`), or has an override directory in the app. Otherwise the call is not resolved at all |
| `parseAndLookupPlugin` in `CakeView.kt`, used by `TemplateGotoDeclarationHandler` and `ElementGotoDeclarationHandler` | The part before the first dot, with no slash in it, names a configured plugin (`settings.findPluginConfigByName`) |
| `findAssetPlugin` in `CakeAssets.kt` | The part before the first dot names a configured plugin, or is the namespace of one written with slashes |

CakePHP uses none of them. In the pinned CakePHP 5 source, `View::pluginSplit()` splits the name
with `pluginSplit()` and takes the first part as the plugin only when `Plugin::isLoaded()` is
true for it. Otherwise the whole name, dot included, is the template or element name.

So a name such as `Mobile.page` in an app with no `Mobile` plugin is read as a plugin name by
the index and the markers, but CakePHP looks up a template called `Mobile.page`. Go to
declaration treats the name the way CakePHP does, but only for plugins in the settings.

It came up in the review of #345 (`features/2026/12/view-builder-template-path.md`, session
#4). That PR made the markers use the index's regex, so the two agree, but neither matches
CakePHP.

## What CakePHP does

Pinned by assumption tests, which pass on every version named. Each has a decoy at the other
readings, so a failure names what rendered. The `Unloaded` plugin has a directory where plugins
conventionally are, with the decoys in it, and is not loaded.

| Behavior | Test | Versions |
|---|---|---|
| `render('Unloaded.viewAll')` in `Widgets` renders the app's `Widgets/unloaded.view_all`: the whole name, dot included, is the template name, and it is underscored whole | `TemplateResolutionTest::testPrefixOfUnloadedPluginIsPartOfTemplateName` | 2, 3, 4, 5 |
| After `setTemplatePath('Gadgets')`, it renders `Gadgets/unloaded.view_all` | `TemplateResolutionTest::testPrefixOfUnloadedPluginAfterSetTemplatePathIsUnderThatPath` | 3, 4, 5 |
| `element('Unloaded.box')` renders the app's element `Unloaded.box`, as written | `ElementResolutionTest::testPrefixOfUnloadedPluginIsPartOfElementName` | 2, 3, 4, 5 |
| The layout `Unloaded.frame` is the app's layout `Unloaded.frame`, as written | `LayoutResolutionTest::testPrefixOfUnloadedPluginIsPartOfLayoutName` | 2, 3, 4, 5 |
| The plugin's name is matched in its exact case: `render('probe.only_in_plugin')` with `Probe` loaded renders the app's `Widgets/probe.only_in_plugin` | `TemplateResolutionTest::testPluginPrefixInAnotherCaseIsPartOfTemplateName` | 2, 3, 4, 5 |
| A plugin loaded under a lower-case name is a prefix: `render('lower.only_in_lower')` renders the plugin's template | `TemplateResolutionTest::testLowerCasePluginNameIsAPrefix` | 2, 3, 4, 5 |
| A vendor-namespaced plugin is a prefix, slash included: `element('Acme/Vendored.vendored_only')` renders the plugin's element | `ElementResolutionTest::testVendorPrefixedElementFindsThePluginElement` | 3, 4, 5 |
| A `Plugin.name` with a slash, in a controller whose template path is its own name, is relative to the plugin's templates root: `render('Probe.Sub/viewAll')` in `Widgets` renders the plugin's `Sub/viewAll` | `TemplateResolutionTest::testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot` | 2, 3, 4, 5 |

Already pinned, and relied on here too:

- An asset name with a dotted prefix that is not a loaded plugin is a file name
  (`AssetUrlTest::testPrefixOfUnloadedPluginIsPartOfFileName`).
- A loaded plugin with no templates directory is still a prefix, and its names fall back to
  the app (`ElementResolutionTest::testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement`,
  `ViewToViewResolutionTest::testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate`,
  from #347).
- `Plugin.name` with no slash is under the controller's directory in the plugin
  (`TemplateResolutionTest::testAppControllerRendersPrefixedPluginTemplate`).

What follows for the plugin:

- The capital-letter check in the regex goes. Only the plugin list decides, in exact case.
- The check in `parseAndLookupPlugin` that the prefix has no slash is wrong for a
  vendor-namespaced plugin.
- A template name with an unknown prefix is underscored whole, so `Mobile.viewAll` is the file
  `mobile.view_all`. An element or layout name is kept as written.
- Whether a plugin is loaded cannot be read from its directory: one can be there and not be
  loaded, and a loaded one can have no templates.

Two related gaps, found in #345:

- A `Plugin.name` `setTemplate()` after `setTemplatePath('Gadgets')` renders the plugin's
  `Gadgets/name` (pinned by `testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin`
  on CakePHP 3, 4 and 5). The plugin leaves such a name alone and does not apply the path.
  `View::_getTemplateFileName()` also skips the path for a plugin name with a slash when the
  path equals the controller's name, now pinned by
  `testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot`.
- Go to declaration resolves a plugin name with no slash, such as `TestPlugin.viewAll`, from
  the plugin's templates root (`allViewPathsFromPluginTemplate` uses an empty controller path).
  CakePHP looks under the controller's directory in the plugin.

## Plan

1. Write the assumption tests above. Done, see session #1.
2. One function decides whether a name has a plugin prefix: the part before the first dot,
   in exact case and with any slashes, names a configured plugin. It returns the plugin's
   config and the rest of the name. For a vendor-namespaced plugin the prefix is its namespace
   written with slashes, as `findAssetPlugin` matches it today.
3. Use it everywhere a prefix is read, in place of the regex and of `isKnownPlugin`:
   `TemplateDirStructure.resolveName`, `hasPluginPrefix` and `templateNamesUnderPaths`,
   `viewCallResolution`, `parseAndLookupPlugin`, `ViewFile.relativeRenderDirectory` and
   `findAssetPlugin`. The indexer calls it too, since it already reads the plugin settings and
   they rebuild the indexes when they change.

   `ConfiguredMemberService` is not one of them and does not change. It reads class names and
   not view names, and always takes the part before the first dot as a plugin: a configured one
   gives its namespace, and any other is looked up by convention. For a table, CakePHP does
   split the name at the dot when the plugin is not loaded
   (`TableLocatorTest::testUnloadedPluginTableResolvesByNamespace`). The other kinds of class
   it reads are not pinned, and are for a separate change if they need one. The rule here is
   only for the names a view looks up as files: templates, elements, layouts and assets.
4. `renderedTemplateName` asks the function before it converts the case. With a configured
   prefix it underscores the part after the dot, as now. Without one it underscores the whole
   name, so `Mobile.viewAll` is `mobile.view_all`. Its callers in the controller and navigation
   paths convert before they look the plugin up, so each needs the settings passed in.
5. `ViewFile.resolvesTo` compares plugin names in exact case.
6. Bump the view file index version. The view variable index was not found to read a prefix, in
   the review in session #1. Confirm that before leaving its version alone. It does read one, for
   the key of an element's data (`ViewVariableASTDataIndexer.indexElementCall`), so both versions
   are bumped. See session #3.
7. Kotlin tests, cake5 first, then cake4, cake3 and cake2:
   - an unconfigured prefix resolves as a plain name in the index, the markers and go to
     declaration, for templates, elements and layouts, and the template's file name is
     underscored whole;
   - a vendor-namespaced prefix and a lower-case one resolve as plugins when configured;
   - a prefix in another case than the configured plugin's is a plain name, including in a
     reverse lookup from the plugin's file to the references that reach it;
   - a plugin with a `plugins/Name` directory and no setting is not a prefix.

   Existing tests that use a name like `Plugin.x` for a plugin that is not configured need the
   plugin configured or a new expectation.

The two related gaps are separate fixes and stay out of this change.

## Decisions

- Only configured plugins count. Decided on 2026-12-05, reversing the recommendation of
  session #1 to count a plugin with a directory where plugins conventionally are.

  Counting those made a half-supported case: go to declaration needs a `PluginConfig` to find
  a plugin's files, so it would have needed a second way to find them, and the index could not
  depend on directories, so it would have recorded every dotted name under both readings for
  each reader to filter. With the settings alone, the indexer calls the one function. If plugin
  discovery is added later, it fills the same list and nothing here changes.

  Nothing released reads an unconfigured prefix as a plugin. In v1.1.0 the only reading was
  `parseAndLookupPlugin`, with configured plugins. The regex and `isKnownPlugin` came after it
  and have not been released.

- No new rebuild is needed. `PluginForm.apply()` already rebuilds all four indexes on any change
  to the plugin or theme settings.

- A file's own plugin is still found from its directory (`cakeThreePluginName`,
  `cakeTwoUnits`), so an unprefixed name in an unconfigured plugin's view resolves in that
  plugin while `Name.rest` from the app does not. That is left as it is here.

## Implementation Progress

### Session #1

- Created the `plugin-prefix-loaded-plugins` branch and worktree from `main`, including #347.
- Wrote the eight assumption tests in the table above, with their fixtures and catalogue rows.
  All pass on CakePHP 2, 3, 4 and 5 (`scripts/run-cakephp-assumption-tests.sh test`).
- The one surprise: a template name with an unknown prefix is underscored whole, capital
  included, so the file is `unloaded.view_all` and not `Unloaded.view_all`.
- On CakePHP 5 the test application makes a new plugin collection for each request, so
  `testLowerCasePluginNameIsAPrefix` loads its plugin through `appPluginsToLoad` there, and
  through `Plugin::getCollection()` on 3 and 4.
- Reviewed the plan against the code: found the three other rules now in the Problem table,
  and that the plugin settings form already rebuilds the indexes.
- Both recommendations were accepted. Steps 2 to 5 wait for a review of this document.

### Session #2

- A review of this document found four gaps, each checked against the code and now in the plan:
  `renderedTemplateName` converts only the part after the dot (step 4), go to declaration
  cannot find a plugin without a `PluginConfig`, `actionTemplateKeys` reads index keys without
  the prefix, and `ViewFile.resolvesTo` ignores case (step 5).
- Changed the decision to configured plugins only, which removes the second and third gaps
  along with the two-readings index design. Renamed the document's title to match.
- Implementation has not started.
- A second review pointed out that `ConfiguredMemberService` follows the rule for class names,
  which is a different one. Took it out of step 3. Session #1 was wrong to list it with the
  view names.
- A third review found no blocker. Moved the `ConfiguredMemberService` row out of the Problem
  table, which is about view names, and narrowed the note under step 3 to what the table test
  pins.

### Session #3

- Implemented steps 2 to 7.
- `Settings.pluginPrefixOf` is the one function. It matches the part before the first dot,
  in exact case, against a configured plugin's name or its namespace written with slashes, and
  returns the config and the rest of the name. `resolveName`, `templateNamesUnderPaths`,
  `parseAndLookupPlugin` and `resolveAssetFiles` call it. The regex, `hasPluginPrefix` and
  `findAssetPlugin` are gone.
- `viewCallResolution` no longer calls `isKnownPlugin`, since a prefix it is given is configured.
  `cellCallResolution` still does: a cell name is a class name, which step 3 leaves alone.
- `renderedTemplateName` takes the settings. Where the prefix is already split off, the rest
  goes through the new `inflectedTemplateName`, so a name is never split twice. The PSI-based
  callers in `CakeController.kt` read the settings from their element's project.
- Step 6 was wrong about the view variable index: it splits the prefix off an element name for
  the key of the element's data. It now gets the settings, and its version is bumped with the
  view file index's (34 and 26).
- Tests that read the prefix of `Blog`, `Other` or `Foo` from a directory only now configure the
  plugin, through a new `configurePlugin` helper in `BaseTestCase`. The tests that expected an
  unknown prefix to name nothing now expect the name in full.
- New tests on every version: an unconfigured prefix in `viewCallResolution` (elements, and
  templates underscored whole), a plugin with a directory and no setting, a prefix in another
  case, a lower-case plugin, and go to declaration for an unknown prefix. CakePHP 3 to 5 also
  test a vendor-namespaced prefix and the reverse lookup from a controller's render. CakePHP 5
  adds layouts, element data, controller go to declaration with and without `setTemplatePath`,
  and the reverse lookup for a prefix in another case.
- The full suite passes. `cake3.EntityVirtualFieldTest` failed once in a run of cake2 to cake4
  and passed alone and in the full run. It has nothing to do with this change.

### Session #4

- A review of #349 found that a prefix in the wrong case could become a plugin prefix after its
  case was converted: with a plugin `lower` configured, `Lower.viewAll` became `lower.view_all`,
  which navigation then read again as a prefix of `lower`, and `templateNamesUnderPaths` then
  left out of the template paths. Session #3 had seen only the index's side of this.
- The prefix is now decided once, from the name as given. `templateNamesUnderPaths` no longer
  checks for a prefix. The new `renderedTemplateNamesUnderPaths` decides it and then converts
  the name. `findViewBuilderCalls` keeps the names as written, so this happens in one place.
  `TemplateGotoDeclarationHandler` builds a `PluginLookupResult` for each name from the name as
  given and passes it to `navigateToViews` and `resolveTemplateViewPaths`, which no longer call
  `parseAndLookupPlugin`.
- Tests with a configured `lower` and a name `Lower.…`: controller go to declaration for
  `render()`, and for `setTemplate()` after `setTemplatePath()`, and the index for both (cake5).
  Also a `$this->view` assignment (cake2). All four failed before the fix.
