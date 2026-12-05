# Read a view name's plugin prefix only for a plugin that is loaded

## Problem

The plugin decides in five ways whether `Name.rest` in a view name is a plugin prefix:

| Where | Rule |
|---|---|
| `TemplateDirStructure.resolveName` and `hasPluginPrefix`, used by the view file index, `ViewFile`, and `templateNamesUnderPaths` in `CakeController.kt`, which the markers, go to declaration and the view file index call | The regex `^([A-Z][A-Za-z0-9_/]*)\.(.+)$`: a capitalised name, a dot, the rest |
| `viewCallResolution`, after `resolveName` | The regex, and then `isKnownPlugin`: the plugin is configured, has a `plugins/Name` directory (CakePHP 2: is a unit found by `cakeTwoUnits`), or has an override directory in the app. Otherwise the call is not resolved at all |
| `parseAndLookupPlugin` in `CakeView.kt`, used by `TemplateGotoDeclarationHandler` and `ElementGotoDeclarationHandler` | The part before the first dot, with no slash in it, names a configured plugin (`settings.findPluginConfigByName`) |
| `findAssetPlugin` in `CakeAssets.kt` | The part before the first dot names a configured plugin, or is the namespace of one written with slashes |
| `ConfiguredMemberService` | The part before the first dot names a configured plugin |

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
   in exact case and with any slashes, names a known plugin. A known plugin is a configured one
   or one found where plugins conventionally are, which is what `isKnownPlugin` checks today.
   See the first decision.
3. Use it in `viewCallResolution`, `parseAndLookupPlugin`, `templateNamesUnderPaths`,
   `ViewFile.relativeRenderDirectory`, `findAssetPlugin` and `ConfiguredMemberService`, so the
   markers, go to declaration and assets agree.
4. The view file index does not call it. It records a name with a dot under both readings: the
   rest of the name with the prefix beside it, as now, and the whole name, marked as the reading
   for when the prefix is not a plugin. The whole name of a template is underscored whole. What
   reads the index keeps the reading that matches the function's answer. Bump the index version.
   See the second decision. The indexer also calls `templateNamesUnderPaths`, which needs
   the same two readings there. The view variable index was not found to read a prefix, in the
   review in session #1. Confirm that before leaving its version alone.
5. Kotlin tests, cake5 first, then cake4, cake3 and cake2: an unknown prefix resolves as a
   plain name in the index, the markers and go to declaration, for templates, elements and
   layouts; a vendor-namespaced prefix and a lower-case one resolve as plugins. Existing plugin
   tests that use a name like `Plugin.x` for a plugin that is neither configured nor in the
   fixture's `plugins` directory need one or a new expectation.

The two related gaps are separate fixes and stay out of this change.

## Decisions

These were the open questions. Both recommendations were accepted on 2026-12-05.
Implementation waits for a review of this document.

- Whether discovered plugins count, or only configured ones.

  Decided: they count. With only configured plugins, `Plugin.name` stops working in a
  project that has not filled in the plugin settings, where the regex reads it as a plugin
  today. Counting a plugin that has a directory but is not loaded is the smaller error: the
  app would have to use that plugin's name as a dotted file name prefix. Reading the loaded
  list from `Application::bootstrap()`, `config/plugins.php` or `CakePlugin::load()` would be
  exact, but it is a feature of its own.

  Discovery is not safe inside the indexer, though. It reads directories, and a file is not
  indexed again when a `plugins/Name` directory appears. That is why step 4 keeps the decision
  out of the index.

- Whether a rebuild on every plugin settings change is acceptable on large projects.

  Decided: the question goes away with step 4, since the index no longer depends on the
  plugin list for this. `PluginForm.apply()` already rebuilds all four indexes on any change to
  the plugin or theme settings, because the indexer reads them to find a file's own plugin, so
  this change adds no rebuild either way. It needs one version bump of the view file index.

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
