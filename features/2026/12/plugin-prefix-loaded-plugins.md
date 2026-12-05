# Read a view name's plugin prefix only for a plugin that is loaded

## Problem

The plugin decides in three ways whether `Name.rest` in a view name is a plugin prefix:

| Where | Rule |
|---|---|
| `TemplateDirStructure.resolveName` and `hasPluginPrefix`, used by the view file index, the view variable index, `ViewCallResolution`, `ViewFile`, and the markers' `renderNamesUnderPaths` | The regex `^([A-Z][A-Za-z0-9_/]*)\.(.+)$`: a capitalised name, a dot, the rest |
| `parseAndLookupPlugin` in `CakeView.kt`, used by `TemplateGotoDeclarationHandler` and `ElementGotoDeclarationHandler` | The part before the first dot, with no slash in it, names a configured plugin (`settings.findPluginConfigByName`) |

CakePHP uses neither. In the pinned CakePHP 5 source, `View::pluginSplit()` splits the name
with `pluginSplit()` and takes the first part as the plugin only when `Plugin::isLoaded()` is
true for it. Otherwise the whole name, dot included, is the template or element name.

So a name such as `Mobile.page` in an app with no `Mobile` plugin is read as a plugin name by
the index and the markers, but CakePHP looks up a template called `Mobile.page`. Go to
declaration treats the name the way CakePHP does, but only for plugins in the settings.

It came up in the review of #345 (`features/2026/12/view-builder-template-path.md`, session
#4). That PR made the markers use the index's regex, so the two agree, but neither matches
CakePHP.

## What CakePHP does

To pin before the plan settles, on every version where it applies:

- `render('Unloaded.page')`, where `Unloaded` is not a loaded plugin, renders the template
  `Unloaded.page` under the controller's directory (CakePHP 3, 4, 5; CakePHP 2 has
  `View::pluginSplit()` with `CakePlugin::loaded()`, to check).
- The same for an element: `element('Unloaded.box')` renders the element `Unloaded.box`.
- The same for a layout name.
- A lower-case loaded plugin name, if CakePHP allows one, is still a prefix. This decides
  whether the capital-letter check in the regex can go.
- After `setTemplatePath('Gadgets')`, `render('Unloaded.page')` renders `Gadgets/Unloaded.page`.

Each needs a decoy template or element at the plugin reading, so a failure names what rendered.

Two related gaps, found in #345:

- A `Plugin.name` `setTemplate()` after `setTemplatePath('Gadgets')` renders the plugin's
  `Gadgets/name` (pinned by `testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin`
  on CakePHP 3, 4 and 5). The plugin leaves such a name alone and does not apply the path.
  `View::_getTemplateFileName()` also skips the path for a plugin name with a slash when the
  path equals the controller's name.
- Go to declaration resolves a plugin name with no slash, such as `TestPlugin.viewAll`, from
  the plugin's templates root (`allViewPathsFromPluginTemplate` uses an empty controller path).
  CakePHP looks under the controller's directory in the plugin.

## Plan

1. Write the assumption tests above.
2. One function decides whether a name has a plugin prefix: the part before the first dot
   names a plugin the plugin knows of. Settle what "knows of" covers: the configured
   `pluginConfigs`, and whether plugins found by discovery count too (composer-installed,
   `plugins/`; see the catalogue in `src/test/php/README.md`).
3. Use it in `TemplateDirStructure.resolveName`, `hasPluginPrefix` and `parseAndLookupPlugin`,
   so the index, the markers and go to declaration agree.
4. The view file index and the view variable index then depend on the plugin settings. Rebuild
   them when the plugin list changes (`requestAllIndexesRebuild` in `AllIndexes.kt` already
   does this for enabling the plugin), and bump both index versions.
5. Kotlin tests, cake5 first, then cake4, cake3 and cake2: an unknown prefix resolves as a
   plain name in the index, the markers and go to declaration, for templates, elements and
   layouts. Existing plugin tests that use a name like `Plugin.x` for a plugin that is not
   configured need a configured plugin or a new expectation.

## Open questions

- Whether discovered plugins count, or only configured ones. Discovery may not be available
  while indexing.
- Whether a rebuild on every plugin settings change is acceptable on large projects.
