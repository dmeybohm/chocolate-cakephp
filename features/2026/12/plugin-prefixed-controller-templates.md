# Plugin-prefixed template names in controllers

## Goal

Look up a template name with a plugin prefix, given in a controller or cell, where CakePHP
renders it from. The names are `render('Blog.other')`, `viewBuilder()->setTemplate('Blog.other')`
and `$this->view = 'Blog.other'`. Today the controller gutter marker, goto declaration and the
view file index get this wrong, each in its own way, and the missing view file inspection
(`features/2026/12/missing-view-file-inspection.md`) leaves these names unreported for that
reason. This branch gives them one lookup, used by all of them.

It also makes a prefixed name in a view file look in the themes, which the lookup there leaves out.

The changes it builds on are all merged to `main`:

- The inspection, whose per-name controller lookup (`controllerTemplateNames`) is where the
  lookup plugs in.
- The last `setTemplatePath()` as the default (`features/2026/12/last-template-path-default.md`).
- Names expanded from known variables (`features/2026/12/expand-interpolated-template-names.md`).
  `"$plugin.other"` with a known `$plugin` arrives here as an ordinary prefixed name.

## What CakePHP does

From `View::_getTemplateFileName()` (`_getViewFileName()` on 2 and 3) and `View::_paths()`. Each
rule is pinned by the test named, in `TemplateResolutionTest` unless it says `CellTest`. The
catalogue is in `src/test/php/README.md`.

### The path under a templates directory

- **A name without a slash** is underscored, and under the template path. `render('Blog.viewAll')`
  in `PagesController` is `Pages/view_all` (`testAppControllerRendersPrefixedPluginTemplate`),
  after `setTemplatePath('Gadgets')` it is `Gadgets/view_all`
  (`testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin`), and under a
  routing prefix it is `Admin/Pages/view_all`
  (`testPluginRenderUnderRoutingPrefixIsUnderThePrefixedPathInThePlugin`).
- **A name with a slash** is used as written, and **the root rule** decides what it is under.
  While the template path equals the controller's name, it is under the templates root:
  `render('Blog.Sub/viewAll')` is `Sub/viewAll`
  (`testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot`, and
  `testBuilderPluginSetTemplateNameWithSlashIsUnderThePluginTemplatesRoot` for the builder).
  Otherwise it is under the template path:
  - After `setTemplatePath('Gadgets')` it is `Gadgets/Sub/viewAll`
    (`testPluginRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin`). A path
    that spells the controller's own name is still the root
    (`testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameIsUnderThePluginTemplatesRoot`).
    The two are compared as written, so `setTemplatePath('Pages/')` is not the controller's name,
    and the name is under `Pages/`
    (`testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameWithATrailingSlashIsUnderThatPathInThePlugin`).
  - Under a routing prefix on 3 to 6 it is `Admin/Pages/Sub/viewAll`. On 2 a prefix adds no
    directory, so the root rule holds (`testPluginRenderNameWithSlashUnderRoutingPrefix`).
  - In a cell it is under the cell's directory, `cell/Lamp/Sub/viewAll`, as a cell has no name
    for the path to equal
    (`CellTest::testPluginSetTemplateNameWithSlashInCellActionIsUnderTheCellDirectoryInThePlugin`).
- **A slash right after the prefix**, `'Blog./Sub/viewAll'`, is under the templates root whatever
  the template path is (`testPluginRenderNameWithLeadingSlashIsUnderThePluginTemplatesRoot`).
- **A data view's subdirectory** comes after the template path: `Pages/json/other`
  (`testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin`). For a name under the
  templates root it is `json/Sub/viewAll` on 3 to 6, and is left out on 2
  (`testPluginRenderNameWithSlashUnderSubDir`).
- **`$this->view`** on 2 follows the same rules as `render()`
  (`testViewPropertyWithPluginPrefixIsUnderTheControllerDirectoryInThePlugin`,
  `testViewPropertyWithPluginPrefixAndSlashIsUnderThePluginTemplatesRoot`).

### The order of the templates directories

1. Under a theme, the theme's override directory for the plugin, then the theme
   (`testThemeOverrideOfPluginWinsOverThemeTemplateForPrefixedRender`,
   `testThemeTemplateWinsForPrefixedRender`). The same goes for a prefixed name in a view file: an
   `element()` (`ElementResolutionTest::testThemeElementWinsForPrefixedElement` and
   `testThemeOverrideOfPluginWinsOverThemeElementForPrefixedElement`), a `render()`
   (`ViewToViewResolutionTest::testPrefixedRenderFromTemplateFindsThemeTemplate`) and a plugin's
   cell (`CellTest::testThemedCellTemplateWinsOverPluginCellTemplate`).
2. The app's override directory for the plugin (`testAppOverrideWinsForPrefixedRender`).
3. The plugin.
4. The app, at the same path (`testPrefixedRenderFallsBackToAppTemplate`,
   `testPluginRenderNameWithSlashFallsBackToTheAppTemplatesRoot`).

The calling controller's own plugin is never looked in
(`testRenderOfOtherPluginDoesNotFallBackToCallingPlugin`).

**A dotted prefix naming no loaded plugin** is part of the name, and is already handled
(`testPrefixOfUnloadedPluginIsPartOfTemplateName` and the rows after it).

## What the plugin does

- **The names** come from `renderedTemplateNamesUnderPaths` (`cake/CakeController.kt`), which the
  markers, the inspection and the index of `setTemplate()` share. It leaves a prefixed name as
  one name, prefix included, and puts it under no path. Its doc comment says that such a name is
  not under the paths, which is wrong.
- **The view file index** (`ViewFileDataIndexer`) reads the three kinds of call differently:
  - `render()` (`setViewPath`) and `$this->view` (`indexViewFieldAssignments`) key the name under
    the controller's directory, with the plugin kept as `pluginPrefix`. That is right for a name
    without a slash and with no path set (`PluginAwareViewKeysTest`). A name with a slash gets
    the controller's directory too, and `render()` ignores a path set before it.
  - `setTemplate()` (`indexViewBuilderCalls`) keeps the prefix in the key and records no
    `pluginPrefix`, as in `Pages/Blog.other`, so the plugin's template has no reference to it.
- **The controller marker** (`ControllerMethodLineMarker`) and the toggle action
  (`ToggleBetweenControllerAndViewAction`) look for `Pages/Blog.other.php`, through
  `actionNamesFromControllerMethod` and the functions for a single call. The marker shows the plus
  for a template that exists, and offers to create that file.
- **Goto declaration** (`TemplateGotoDeclarationHandler`) looks only at the plugin's templates
  root, through `templateLookups` and `resolveTemplateViewPaths`. It finds no name without a
  slash, and does not look under a template path, in the override directory or in the app. A
  click on the path in `setTemplatePath('Gadgets')->setTemplate('Blog.other')` looks for
  `Gadgets/Blog.other.php`.
- **The inspection** leaves the names out in `controllerTemplateNames`.
- **In a view file**, `viewCallResolution` looks in the themes for an unprefixed name only, and
  `cellCallResolution` for an app cell only. So a prefixed name whose file only a theme has gets the
  plus, and the inspection reports an `element()` or `render()` of it. Neither looks in a theme's
  override directory for a plugin, for any name.

## Plan

### 1. Assumption tests

Done, see "Session #1". The rules above are what they found.

### 2. The names

One function in `cake/CakeController.kt`, beside `templateNamesUnderPaths`, gives the paths under
a templates directory that a prefixed name can have. It takes the part after the prefix, the
paths the view builder can have been given, and the template path the controller or cell has
without one, with whether the root rule applies to that path.

- It gives the name under each path, in the order given, then under the controller's own path,
  since a `setTemplatePath()` may be in a branch that is not taken. That is how
  `templateNamesUnderPaths` treats an unprefixed name.
- The root rule is applied to each path on its own: a name with a slash is under the templates
  root for a path equal to the controller's name, and under the path otherwise. It never applies
  in a cell.
- The path is compared with the controller's name as the code gives it, before anything cleans it
  up. `joinViewPath` drops a trailing slash, so it is called only after the root rule is decided.
- The result is never relative to the controller, so the index and the lookup can use it as is.

The paths are the caller's, as for an unprefixed name: `templatePathsBefore` for a `render()`,
`templatePathsOfContainingMethod` for a `setTemplate()`, and none for `$this->view`. The last one
set comes first.

`renderedTemplateNamesUnderPaths` is then only for unprefixed names, and its doc comment is
corrected.

### 3. The lookup

`controllerTemplateResolution` in `view/ViewCallResolution.kt`, beside `cellCallResolution`, so it
can use `TemplateRoots`. Given a templates directory of the controller, the plugin and the names
of step 2, it returns a `ViewCallResolution`:

- **Candidates:** for each name, the app's override directory for the plugin, the plugin's roots,
  the app, then the themes' override directories for the plugin and the themes. The themes are
  looked in whether or not the code sets one, as they are for an unprefixed name. They come last,
  although CakePHP looks there first, because the lookup does not know whether one is set, and
  `MissingCell` takes the first file that exists.
- **Data views:** each name in each of `settings.dataViewExtensions` as well, after the template
  path. A name under the templates root has the subdirectory first on 3 to 6 and none on 2. A
  cell has none.
- **Create paths:** the plugin's first root, then the app, for the first name, and then the same
  for the others. A plugin with no directory offers the app only. These are the places
  `cellCallResolution` gives. `viewCallResolution` gives a prefixed element the plugin's alone.

A plugin controller and an app controller are looked up alike. The prefix names the plugin.

`viewCallResolution` and `cellCallResolution` take the themes in the same way, for a prefixed name
and a plugin's cell. A name that resolves in a plugin without a prefix gains the themes' override
directories for that plugin. The places a file can be created at do not change. One function in
the same file gives the directories of a plugin in this order, for all three.

### 4. The inspection

`controllerTemplateNames` uses the lookup for a prefixed name, rather than leaving it out. A
missing one is reported with the plugin's path as the default place, and the app's as another.

Nothing else changes there. `isReported` already lets a configured prefix through, and the class
checks in `rendersFromUnreadPaths` apply to these names too. They matter more here, since a path
set where it is not read also changes whether the root rule applies. On 2, `$this->theme` is not
one of those checks, so the themes among the candidates are what keep a template that only the
theme has from being reported.

### 5. The controller marker and the toggle action

Both work out one `AllViewPaths` for every name of a call or method. `ActionNames` keeps the
prefixed names apart from the others, each as its plugin and the names of step 2, and one function
gives the files and create paths of both kinds, for both users:

- The files of the prefixed names join the marker's targets and the toggle's.
- Their create paths join the popup. `createViewActionPopupFromAllViewPaths` drops paths with the
  same label, so the plugin's and the app's are labelled by their full paths.
- A call can give only prefixed names, and `AllViewPaths` needs a default. The default is then the
  first create path of the first name. An action keeps its own template as the default.

### 6. Goto declaration

`templateLookups` gives a prefixed name its lookup of step 3, with the paths it is already given,
in place of `PluginLookupResult.PluginFound`. That covers `render()`, `setTemplate()` and
`$this->view`. `handleViewFieldAssignment` takes a single lookup for each name, which still holds
as it passes no paths.

A click on the path in a chained `setTemplatePath()` uses the same lookup, with the clicked path
as the only one.

`allViewPathsFromPluginTemplate` then has no users but a test in `AnchoredPluginPathTest`, and
goes. That test moves to the lookup's create paths.

### 7. The index

The three kinds of call key a prefixed name by step 2, and all record `pluginPrefix`:

- `render()` and `$this->view` gain the root rule, and `render()` the paths set before it.
- `setTemplate()` drops the prefix from the key, and gains the rest.

The readers of the index need no change. `ViewFileResolution.resolvesTo` already takes a reference
with a `pluginPrefix` to the plugin's file, or to the app's when the plugin has none.

Whether the root rule applies has to come from the file being indexed alone. It does: the file's
path gives the controller's directory, and a directory of one part is the controller's name.

`setViewPath` also indexes `element()` calls and the `render()` calls of view files. Step 2 is for
controllers and cells only, so those keep their keys.

`ViewFileIndex` bumps its version (36 now).

### 8. Tests

Cake5 first, then the other versions:

- Names: the rules of "The path under a templates directory", each kind of call.
- Marker: cake icon for the plugin's `Pages/other`, for the app's when the plugin lacks it, for
  the override directory's and for a theme's. Plus with the plugin's and the app's paths when none
  exists. On the method as on the call.
- Marker: an action with both a prefixed and an unprefixed name has the files of both.
- Toggle: from an action to the plugin's template.
- Goto: the same places as the marker, a slash name at the plugin's root, and a click on the path
  of a chained `setTemplatePath()`.
- Template paths: `setTemplate('Blog.other')` after two `setTemplatePath()` calls defaults to the
  last one, and a `render('Blog.other')` between them is under the first.
- Inspection: a missing prefixed name is reported, with both places in its fix. One that exists in
  the plugin, the app, the override directory or a theme is not. An unconfigured prefix is still
  not reported.
- Inspection: a missing `"$plugin.other"` with a known `$plugin` is reported on the interpolated
  literal.
- Themes in a view file: a prefixed `element()` and `render()` and a plugin's `cell()` reach a file
  only the theme has, and one in the theme's override directory for the plugin. The marker has the
  cake icon, and the inspection reports neither of the first two. The plugin's file still comes
  first when both exist.
- Index: the plugin's template is linked to a `setTemplate('Blog.other')`, to one under a template
  path, and to a slash name at the plugin's root. The plugin's `Pages/Sub/viewAll` is not linked
  to `render('Blog.Sub/viewAll')`.
- Root rule: after `setTemplatePath('Pages/')` in `PagesController`, `render('Blog.Sub/viewAll')` is
  the plugin's `Pages/Sub/viewAll`, in the marker and the index.
- Routing prefix and cells: a slash name is under the directory, in the marker and the index. On 2
  a slash name in an `admin_` action is at the root.

Existing tests that meet the change:

- `ViewBuilderTemplatePathTest` expects `setTemplate('TestPlugin.TestController/index')` after
  `setTemplatePath('Gadgets')` to reach `TestController/index` at the plugin's root. It still does,
  as the path that applies when the `setTemplatePath()` is not taken. A case with the plugin's
  `Gadgets/TestController/index` is added, which comes first.
- `AnchoredPluginPathTest` expects `render('Blog.Posts/index')` in `PagesController` to reach the
  plugin's `Posts/index`, which is the root rule.

### 9. Changelog

Under 1.2.0, which is not released yet, one "Fixed" entry for the marker, goto declaration and
the links from a plugin's template. The inspection change rides on the inspection's entry, and the
themes on the entry for the gutter icons of view files, as both are new in 1.2.0.

## Out of scope

Each of these has a branch of its own, with a plan in this directory:

- **A plugin controller's unprefixed name with a slash** (`plugin-controller-slash-names`). CakePHP
  gives the name the controller's plugin before the root rule, so `render('Sub/viewAll')` in a
  plugin's `ThingsController` is the plugin's `Sub/viewAll` and not its `Things/Sub/viewAll`
  (`testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot`). The inspection can
  report a template that exists. It changes unprefixed names, so it is a change of its own.
- **Data views of a name with a slash** (`data-view-slash-names`). The subdirectory is put in the
  wrong place for an unprefixed name, and a template in one is not linked back.
- **`..` and double slashes in the index** (`normalize-view-index-keys`). A name with either is
  keyed as written, so its template is not linked back.
- **Goto declaration in a cell class** (`cell-template-goto`). It gives nothing for any template
  name there, prefixed or not.

## Implementation Progress

### Session #1

No plugin code yet. `origin/main` was merged in, the assumption tests were written, and the plan
was read against both. The suite passes on every version.

What the tests and the framework's source changed in the plan:

- The plan had a data view's subdirectory in both branches of the root rule. On 2 it is left out
  of a name under the templates root.
- Themes were missing from the order of the places. They come first.
- A cell never has the root rule, and a slash right after the prefix always means the root.
- The root rule compares the template path with the controller's name, so it is applied to each
  path and not only to a controller that sets none.
- A plugin controller's unprefixed slash name follows the root rule as well. See "Out of scope".

What reading the merged code changed:

- `setTemplate()` is indexed with the prefix in its key. The plan had it keyed like `render()`.
- A `render()` takes only the paths set before it, and an earlier path or the controller's own
  directory stays a fallback. So the `ViewBuilderTemplatePathTest` case keeps its result, where
  the plan had it changing.
- The toggle action reads the same names as the method marker, so it is in step 5.
- The names are worked out once for the index and the lookup (step 2), since the two had drifted
  apart.

### Session #2

Still no plugin code. The root rule compares the template path as written, which a new assumption
test pins, so step 2 says to decide it before the path is cleaned up.

### Session #3

Still no plugin code. The themes of a prefixed name in a view file came into scope, with assumption
tests for `element()`, `render()` and a plugin's cell. The lookup puts the themes last, where the
plan had them first, since `MissingCell` reads the order. The rest of "Out of scope" has branches.
