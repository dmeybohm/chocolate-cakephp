# One lookup for template names

## Goal

Find the file of a template name in one way, wherever the name is written. CakePHP has one function
that turns a name into a path (`View::_getTemplateFileName()`) and one that lists the directories to
look in (`View::_paths()`). The plugin has several of each, and each has its own gaps. The fixes on
the branches under "What builds on this" would otherwise add a case to every one of them.

This branch is mostly a refactor. It changes behaviour in one place, the directories a controller's
templates are looked for in (step 4), because the two lists of directories there are now cannot both
be kept.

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
  though not its order, which has the themes first.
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

## Plan

### 1. Assumption tests

None are needed. The rows above name the tests that pin each behaviour, and the names of step 2 keep
the rules they have.

### 2. The context and the names

A `TemplateContext` holds what CakePHP's `View` knows when it renders:

- The plugin of the class or view file, or none.
- The template paths the code can have set, as written, the last one first.
- The path that applies when none is set, and the controller's name. A cell has no name.
- The `TemplateDirStructure`, which tells the versions apart.

One function takes a name and a context, and gives the paths under a templates directory that the name
can have, the default first, each with the plugin its prefix names. It is the only place that splits a
prefix, underscores a name, and applies template paths and leading slashes. It reads no files and no
PSI, so the index can use it.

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

### 4. Controllers and cells

`controllerTemplateNames`, the marker, the toggle action and goto declaration look up the names of
step 2 in the directories of step 3, and get a `ViewCallResolution`. This is the change in behaviour:

- A plugin's controller finds templates in the override directory and the app.
- A new file is offered in the plugin first, then in the app.
- An app controller no longer finds a template that only a plugin has.

`TemplateRoots` takes one kind of templates directory, and an app can have more than one, such as
`templates` beside `src/Template` during an upgrade. `AllTemplatePaths` handles that, so the lookup
runs for each kind the class can render from.

A controller gets no marker now when the app has no templates directory. Keep that.

Goto declaration still gives nothing in a cell class. `cell-template-goto` changes that.

### 5. The marker and the popup

The marker and the toggle action work from `AllViewPaths`, a default with other and data view paths.
Build it from the resolutions in one function, as `ViewFileLineMarker` does with `allViewPathsOf`, so
the popup itself does not change. The labels stay as they are: the template's name, or the full path
when one name can be created in several places.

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
- A theme's template is still found from a controller.
- An app with both `templates` and `src/Template` finds a template in either.
- The index and the PSI side give the same names for each kind of call.

An existing test may expect an app controller to find a plugin's template by an unprefixed name. Change
such a test only where an assumption test pins the new result. Any other failure is a regression.

### 8. Changelog

A "Fixed" entry under 1.2.0: templates of a plugin's controller are found in the app and its override
directory, and an app controller's are no longer looked for in the plugins.

## What stays separate

- **`render()` in a view file.** The path depends on the controller rendering the file. A call has the
  directory of its own file as its context, as now, and the index cannot know more.
- **Elements.** They use the directories of step 3, but are not underscored, have no template path and
  are looked for under routing prefixes first.
- **From a file to its key.** `canonicalizeFilenameToKey` goes the other way, and cannot tell a data
  view's directory from an ordinary one.

## What builds on this

Each has a branch and a plan of its own, in the order they should merge:

1. `plugin-prefixed-controller-templates` adds prefixed names to step 2.
2. `plugin-controller-slash-names` applies the same rule to a plugin's own names.
3. `cell-template-goto`, `normalize-view-index-keys` and `data-view-slash-names`, in any order.

1.2.0 waits for this branch and the first two, since the inspection can report an existing template
until all three are in. It does not wait for the rest.

## Implementation Progress

### Session #1

The plan only. It started as a refactor with no change in behaviour. Reading the two lists of
directories showed that they give different results, so step 4 says what changes.
