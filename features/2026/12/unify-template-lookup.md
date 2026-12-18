# One lookup for template names

## Goal

Find the file of a template name in one way, wherever the name is written. CakePHP has one function
that turns a name into a path (`View::_getTemplateFileName()`) and one that lists the directories to
look in (`View::_paths()`). The plugin has several of each, and each has its own gaps. The fixes on
the branches under "What builds on this" would otherwise add a case to every one of them.

This branch is mostly a refactor. It changes behaviour in one place, the directories a template is
looked for in (steps 3 and 4), because the two lists of directories there are now cannot both be kept.

## What the plugin does

### Names

| Used by | Where the name becomes a path |
|---|---|
| Marker, toggle action | `actionNamesFromControllerMethod` and the functions for one call, in `cake/CakeController.kt` |
| Inspection | `templateExpressionOf` in `controller/ControllerTemplateNames.kt` |
| Goto declaration | `templateLookups` in `view/TemplateGotoDeclarationHandler.kt` |
| Index | `setViewPath`, `indexViewFieldAssignments` and `indexViewBuilderCalls` in `ViewFileDataIndexer.kt` |
| Calls in a view file | `viewCallResolution` in `view/ViewCallResolution.kt` |

They share `renderedTemplateName` and `templateNamesUnderPaths`, but each splits the plugin prefix
and applies the template paths itself.

### Directories

- **Calls in a view file** use `TemplateRoots` (`view/ViewCallResolution.kt`): the app's override
  directory for the plugin, the plugin, the app, the themes and the framework. That is CakePHP's list,
  though not its order, which has the themes first (`testThemeTemplateWinsOverAppTemplate`,
  `testThemeTemplateWinsOverPluginControllerTemplate`). CakePHP also looks in the theme's own override
  directory for the plugin, ahead of the theme (`testThemeOverrideOfPluginWinsOverThemeTemplate`). The
  plugin does not, and `plugin-prefixed-controller-templates` adds it.
- **Controllers and cells** use `AllTemplatePaths` (`cake/CakePaths.kt`): the templates beside the
  class's source directory, then those of every configured plugin and theme.

The second list differs from what CakePHP does, for an unprefixed name. Each was seen in a
throwaway test on the inspection, on CakePHP 5:

| Template | CakePHP | The plugin |
|---|---|---|
| In the app's override directory, from a plugin's controller | Found (`testAppOverrideWinsOverPluginTemplate`) | Reported as missing |
| In the app only, from a plugin's controller | Found (`testPluginControllerFallsBackToAppTemplate`) | Not found when the plugin's source directory has the name of the app's, as with the usual `src` |
| In a plugin only, from an app controller | Not found (`testAppControllerDoesNotReachPluginTemplateUnprefixed`) | Found |

In the second row, `appOrSrcDirectoryFromSourceFile` goes up from the class to the first directory
named like the app's. With another name it goes past the plugin to the app. Then the app's templates
are looked in, but a new file is offered in the app and not in the plugin.

The first two rows are false warnings of the inspection, which is new in 1.2.0.

The third row also hides something. From CakePHP 3 a theme is a plugin, and the plugin knows one as a
theme only when it is in the theme settings. Nothing reads the name given to `setTheme()`. A theme that
is only in the plugin settings is found from a controller because every plugin is searched. From a view
file it is not found, so an element only such a theme has is reported as missing.

What a theme can name differs by version:

| Version | A theme can be |
|---|---|
| 3, 6 | A loaded plugin only (`testThemeThatIsNotALoadedPluginFails`) |
| 4, 5 | A loaded plugin, or any directory of `plugins/`, which is loaded when the theme is looked up (`testThemeThatIsNotALoadedPluginIsFoundInThePluginsDirectory`) |
| 2 | A directory of `View/Themed`. One that is not there is ignored (`testThemeWithoutADirectoryFallsBackToAppTemplate`) |

On 3 to 6 a name that is no plugin at all fails (`testThemeWithNoPluginDirectoryFails`).

## Plan

### 1. Assumption tests

Done, see "Session #3". The tables above name the tests that pin each behaviour, and the names of step 2
keep the rules they have. The tests added for this branch, all in `TemplateResolutionTest`:

- The themes come first, for an app's controller and a plugin's:
  `testThemeTemplateWinsOverAppTemplate`, `testThemeFallsBackToAppTemplate`,
  `testThemeTemplateWinsOverPluginControllerTemplate` and
  `testThemeOverrideOfPluginWinsOverThemeTemplate`.
- What a theme can name, for the fallback of step 3: the four tests of the table above.
- More than one templates directory, for step 4: `testSecondAppTemplatesPathIsLookedIn`,
  `testFirstAppTemplatesPathWinsOverTheSecond` and
  `testTemplatesDirectoryOfTheOtherKindIsNotLookedIn`.

### 2. The context and the names

A `TemplateContext` holds what CakePHP's `View` knows when it renders:

- The plugin of the class or view file, or none.
- The template paths the code can have set, as written, the last one first.
- The path that applies when none is set, and the controller's name. A cell has no name.
- The `TemplateDirStructure`, which tells the versions apart.

One function takes a name and a context, and gives the paths under a templates directory that the name
can have, the default first, each with the plugin its prefix names. It is the only place that splits a
prefix, underscores a name, and applies template paths and leading slashes. It reads no files and no
PSI, so the index can use it. It does read the settings, for the configured plugins and the data view
extensions, as the indexer does already.

**The indexes are rebuilt when the detected values change.** The indexer reads the settings: it splits a
plugin prefix by the configured plugins, and takes the version, the namespace and the app directory. A
key it wrote goes stale when one of them changes.

- A change on a settings page is covered already. `ConfigForm`, `PluginForm` and `DataViewsForm` each
  request a rebuild in `apply()` when a setting the indexer reads has changed. They stay as they are.
  `Settings.loadState` is no place for it, since `isModified()` calls it on a copy.
- A change of the detected values is not. `CakePhpFilesModificationTracker` sees `composer.json` and
  `config/app.php` change, and `AllIndexesStartupActivity` runs when the project opens, but both
  rebuild only when the plugin has become enabled (`rebuildIndexesIfNewlyEnabled`).

So what is recorded as the state the indexes were built in becomes more than whether the plugin is
enabled: also the versions enabled, the major version, the namespace and the app directory, as the
settings give them once detection is applied. The same two places compare it, and rebuild when the
plugin is enabled and any of them differs. A project with nothing recorded only has it recorded, and
becoming disabled does not rebuild, both as now.

Only a committed change counts, so nothing is requested where state is loaded or copied:

- **`Settings.loadState` requests nothing.** It runs when a project opens and restores its saved
  settings, and on the copy each form makes in `isModified()`.
- **A project that opens** compares the recorded state with the one it has now. Saved settings that
  are not the defaults are no change, since the comparison is never with the defaults.
- **`ConfigForm.apply()`** records the new state after its own check, as now. It records without
  comparing when that check has requested a rebuild, so one change gives one request. Otherwise it
  compares, which catches the major version: the form sets it, and its check leaves it out.
- **`PluginForm` and `DataViewsForm`** set nothing that is recorded, so they cannot request a second
  rebuild.

With that, the names of the index and of the PSI side are the same after any of these changes, and
neither side needs to match names to plugins again when it looks them up.

It is written for unprefixed names first, with the results they have now. Prefixed names keep their
present code until `plugin-prefixed-controller-templates` moves them, since each caller treats them
differently today and no single result would be the same for all.

Each side builds the context its own way: the index from its AST, the others from the PSI. A test
checks that both give the same names for the same code, as `ExpandedTemplateNamesTest` does for
expanded names.

### 3. The directories

`TemplateRoots` gives the directories for a plugin, or for the app, in one order: the app's override
directory, the plugin, the app, the themes, the framework. `viewCallResolution` and
`cellCallResolution` each build that list now, and use this one, with the same results. The themes
stay left out for a prefixed name.

The themes stay last, although CakePHP looks there first. The lookup does not know whether a theme is
set, and `MissingCell` takes the first file that exists.

**The other plugins are a fallback.** When a name has no file in any of these directories, the other
configured plugins are looked in, since one of them may be the theme. A theme is always a plugin on 3 to
6, so nothing else needs looking in. On 4 and 5 it can also be a directory of `plugins/` that is not
configured. The fallback leaves those out, and `detect-themes` finds them by name. They are kept apart from the
other candidates in `ViewCallResolution`, so that:

- A file in an unrelated plugin is not a target beside the one CakePHP renders.
- They are never a place to create a file.
- `MissingCell` does not read them.

Calls in a view file get the fallback too, which ends the false warning for an element of such a theme.
The cost is that a name only an unrelated plugin has is not reported. `detect-themes` makes a theme
named in the code a known one. The fallback stays after it, for a name known only at run time.

### 4. Controllers and cells

`controllerTemplateNames`, the marker, the toggle action and goto declaration look up the names of
step 2 in the directories of step 3, and get a `ViewCallResolution`. This is the change in behaviour:

- A plugin's controller finds templates in the override directory and the app.
- A new file is offered in the plugin first, then in the app.
- An app controller finds a template that only a plugin has through the fallback of step 3, and no
  longer finds a plugin's template of the same name beside its own.

`TemplateRoots` takes one kind of templates directory, and an app can have more than one, such as
`templates` beside `src/Template` during an upgrade. `AllTemplatePaths` handles that, so the lookup
runs for each kind the class can render from.

This is an approximation, and a deliberate one. CakePHP looks only in the directories of
`App.paths.templates`, in order (`testSecondAppTemplatesPathIsLookedIn`,
`testFirstAppTemplatesPathWinsOverTheSecond`). A directory of the other kind that merely exists is not
looked in (`testTemplatesDirectoryOfTheOtherKindIsNotLookedIn`). The plugin does not read that setting,
so it looks in each kind that exists. A template that is only in a directory the app does not use is
then found, and not reported as missing. `AllTemplatePaths` does the same today, so nothing changes
here.

A controller gets no marker now when the app has no templates directory. Keep that.

Goto declaration still gives nothing in a cell class. `cell-template-goto` changes that.

### 5. The marker and the popup

The marker and the toggle action work from `AllViewPaths`, a default with other and data view paths.
Build it from the resolutions in one function, as `ViewFileLineMarker` does with `allViewPathsOf`, so
the popup itself does not change. The labels stay as they are: the template's name, or the full path
when one name can be created in several places.

`allViewPathsOf` leaves the data view paths empty, and the popup builds its "Create JSON View File"
actions from them alone. A controller keeps them:

- For each data view extension in the settings, the action's default name is looked up again with the
  extension as a subdirectory, as in `Widgets/json/index`
  (`testTemplateUnderSubDirIsFoundInTheSubdirectory`). The names function gives these names, and they
  are looked for in the directories of step 3.
- The paths they can be created at are the data view paths, labelled `JSON` and `XML` as now. The
  files that exist stay targets of the marker.
- Only the default name has them, and a cell has none, as now.
- They stay out of the index's keys. `ViewFileIndexService` takes the data view directory off a file's
  key when it looks one up.

An action's own template stays the default of its marker. It is an ordinary name in the context.

This is the part most likely to change something by accident, so it is a commit of its own, after the
lookup of step 4 works for the inspection.

### 6. What goes

Once nothing uses them: `allViewPathsFromController`, `allViewPathsFromPluginTemplate`,
`allViewPathsFromElementPath`, `allViewPathsFromPluginElementPath`, `viewFilesFromAllViewPaths`,
`viewFilesFromPluginViewPaths`, `TemplatePathResolution` and `PluginLookupResult`.

Two other users have to move first. `ElementGotoDeclarationHandler` and `CellGotoDeclarationHandler`
use these for a call outside a view file, such as in a helper. They take the app's directories, with
no plugin for an unprefixed name.

The prefixed names in `TemplateGotoDeclarationHandler` still need `PluginLookupResult` and
`allViewPathsFromPluginTemplate`. Those two go on `plugin-prefixed-controller-templates`.

### 7. Tests

Cake5 first, then the other versions:

- The three rows of the table, for the inspection, the marker, the toggle action and goto declaration,
  with the plugin's source directory named as the app's and not.
- A plugin controller's missing template offers the plugin's path, then the app's.
- A theme's template is still found from a controller, with the theme in the theme settings and with
  it only in the plugin settings.
- An element that only a theme in the plugin settings has is not reported, and has the cake icon.
- With the same template in the app and in an unrelated plugin, only the app's is a target.
- With it only in an unrelated plugin, no new file is offered there.
- An app with both `templates` and `src/Template` finds a template in either.
- The index and the PSI side give the same names for each kind of call.
- The popup of a controller action offers a data view file for each extension in the settings, at the
  path it has now, in the app and in a plugin. Also with an extension added to the settings and with one
  removed. This test is written against the code as it is, before step 5.
- In `AllIndexesRebuildTest`: a change of the detected namespace, app directory or version rebuilds
  the indexes once while the plugin is enabled, and not while it is disabled. The tests there now still
  pass.
- Where no rebuild is requested: `isModified()` on each of the three forms, `apply()` with nothing
  changed, `loadState` on a copy, and a project opened with saved settings that are not the defaults.
- Where one is, and only one: `apply()` on each form with a setting it checks changed, and on
  `ConfigForm` with only the major version changed. The forms call `requestAllIndexesRebuild`
  directly, so they need a way for a test to count the requests, as `rebuildIndexesIfNewlyEnabled`
  has.

An existing test may expect a plugin's template beside the app's, or a view file's call not to find one
in another plugin. Change such a test only for the fallback of step 3, or where an assumption test pins
the new result. Any other failure is a regression.

### 8. Changelog

A "Fixed" entry under 1.2.0: templates of a plugin's controller are found in the app and its override
directory, and those of an unrelated plugin are no longer offered beside the app's.

## What stays separate

- **`render()` in a view file.** The path depends on the controller rendering the file. A call has the
  directory of its own file as its context, as now, and the index cannot know more.
- **Elements.** They use the directories of step 3, but are not underscored, have no template path and
  are looked for under routing prefixes first.
- **From a file to its key.** `canonicalizeFilenameToKey` goes the other way, and cannot tell a data
  view's directory from an ordinary one.

## What builds on this

Each has a branch and a plan of its own, in the order they should merge:

1. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md) adds prefixed
   names to step 2.
2. [`plugin-controller-slash-names`](plugin-controller-slash-names.md) applies the same rule to a
   plugin's own names.
3. [`detect-themes`](detect-themes.md) reads the themes the code sets, so that a theme is known
   without being in the theme settings. It comes after the first, which completes the themes in the
   list of directories.
4. [`cell-template-goto`](cell-template-goto.md),
   [`normalize-view-index-keys`](normalize-view-index-keys.md) and
   [`data-view-slash-names`](data-view-slash-names.md), in any order.

All of these are for 1.2.0, and the release waits for them. This branch and the first two come first,
since the inspection can report an existing template until all three are in.

Between this branch and `detect-themes`, a template that is in both the app and a theme known only as a
plugin has the app's file as its only target from a controller.

## Implementation Progress

### Session #1

The plan only. It started as a refactor with no change in behaviour. Reading the two lists of
directories showed that they give different results, so step 4 says what changes.

### Session #2

Still the plan only. Step 4 would have lost the templates of a theme that is only in the plugin
settings, since an app controller was to stop looking in the plugins. Step 3 now has the other plugins
as a fallback, and reading the themes from the code has a branch of its own.

### Session #3

No plugin code yet. The plan said that no assumption tests were needed, but what it says about themes
and about several templates directories was pinned only for elements, cells and prefixed names. The
tests of step 1 were written, on all five versions.

One of them failed as first written. A theme naming a plugin that is not loaded was expected to fail
everywhere. On 4 and 5 it is found by its directory in `plugins/`, so the test is split by version.

### Session #4

Still no plugin code. Two points from a review of the plan:

- Step 5 would have lost the data view actions of the controller popup. It now says where they come
  from, and step 7 has a test for them.
- The tests for several templates directories added the second one to the configuration. A new test
  pins that a directory which only exists is not looked in, and step 4 says that looking in it is an
  approximation.

Step 2 now has the indexes rebuilt when the detected values change. It first said that no settings
change rebuilds them, which was wrong: the settings pages do. Only a change of `composer.json` or
`config/app.php` was missing.

A second review found that a rebuild requested in `Settings.loadState` would run for a copy and for a
project that opens. That design was gone by then, but the plan did not say what replaces it for those
cases. Step 2 now does, and step 7 tests `isModified()`, `apply()` and a project that opens.

### Session #5

The plugin code, on cake5 first.

- **Step 2, the rebuild.** `AllIndexes.kt` records the enabled versions, the major version, the
  namespace and the app directories as the indexed state, under a new key. The old key is read once and dropped: a project it
  recorded as disabled is rebuilt if the plugin is now enabled, as the old code would have done. `allIndexesRebuildRequester` lets
  `SettingsFormsRebuildTest` count the requests the forms make.
- **Step 2, the names.** `templateKeysOf` in `view/TemplateLookup.kt` takes a name and a
  `TemplateContext`. The context has no `TemplateDirStructure` or controller name: the names of an
  unprefixed name need neither, and the lookup takes the structure from each kind of templates
  directory. The indexer uses it for `render()`, `setTemplate()` and `$this->view`. Prefixed
  names keep their present code there.
- **Step 3.** `TemplateRoots.lookUp` builds the list of `viewCallResolution` and
  `cellCallResolution`. `ViewCallResolution.fallbackCandidates` holds the other plugins, which
  `files()` reads only when no candidate has a file. On CakePHP 2 there is no fallback, since a
  theme there is not a plugin.
- **Step 4.** `ClassTemplateLookup` serves the inspection, the marker, the toggle action and goto
  declaration. A plugin with no templates directory of its own uses the app's kinds. The marker and
  the toggle action still collect a method's names with `actionNamesFromControllerMethod`, and each
  name's key comes from `templateKeyOf`. A prefixed name there now names no file under the
  controller's directory, where it never had one.
- **Step 5.** `actionViewFiles` builds the `AllViewPaths`, data views included. The inspection
  counts an existing data view of a name as its file, as the old lookup did
  (`test a render of a template only a data view has is not highlighted`).
- **Step 6.** The element and cell goto handlers use `outsideViewResolution` outside a view file.
  `viewFilesFromPluginViewPaths` stays with `PluginLookupResult` and
  `allViewPathsFromPluginTemplate`, since goto declaration's prefixed names use it.

Four cake5 tests expected an unrelated plugin's element or cell template not to be reached. With the
fallback it is reached when nothing else has the file, so they now say that, and each has a
companion test where the app has the file too. The new tests are in `cake5/ClassTemplateLookupTest`.

The same four tests in cake3, cake4 and cake6 changed the same way. `ClassTemplateLookupTest` has
copies in every version. On cake2 a theme is a directory of `View/Themed`, not a plugin, so its
copy tests that a template only another plugin has is not found and is offered in the app, and it
has no cases for a plugin source directory named unlike the app's. The toggle action has
no test of its own here: it builds its popup with the same `actionViewFiles` as the marker.

### Session #6

Three points from a review of the PR:

- Replacing the key skipped the rebuild the old code requested on startup for a project recorded as
  disabled. The old key is now migrated (`AllIndexesRebuildTest`).
- Goto declaration still needed the template paths beside the class, so a plugin with no templates
  directory could not go to the app's template. They are now read only for a prefixed name.
- The popup kept one data view action per label, which hid the app's path for a plugin controller.
  It now has an action for each path, with the path in the title when a label repeats. The tests
  check the popup's actions, not only the paths it is given.

