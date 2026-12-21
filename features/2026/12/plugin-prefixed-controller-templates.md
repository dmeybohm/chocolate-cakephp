# Plugin-prefixed template names in controllers

## Goal

Look up a template name with a plugin prefix, given in a controller or cell, where CakePHP
renders it from. The names are `render('Blog.other')`, `viewBuilder()->setTemplate('Blog.other')`
and `$this->view = 'Blog.other'`. Today the controller gutter marker, goto declaration and the
view file index get this wrong, each in its own way, and the missing view file inspection
(`features/2026/12/missing-view-file-inspection.md`) leaves these names unreported for that
reason. This branch adds them to the one lookup that all of these share.

It also makes a prefixed name in a view file look in the themes, which the lookup there leaves out.

It builds on [`unify-template-lookup`](unify-template-lookup.md), which gives the
plugin one function for the names and one for the directories. That and the other changes it
builds on are merged to `main`:

- The inspection, whose per-name controller lookup is `controllerTemplateNames`.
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
  (`testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin`). For a name the root rule
  puts under the templates root it is `json/Sub/viewAll` on 3 to 6, and is left out on 2
  (`testPluginRenderNameWithSlashUnderSubDir`). A name with a slash right after the prefix has
  none on any version (`testPluginRenderNameWithLeadingSlashUnderSubDir`).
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

This is the code on `main`, with `unify-template-lookup` merged. That branch moved unprefixed
names to the one lookup and left prefixed names with the code they had.

- **The names** come from `templateKeysOf` (`view/TemplateLookup.kt`), which gives null for a
  prefixed name. Its `TemplateContext` has the plugin, the template paths and the default path,
  and no controller name, which the root rule needs.
- **The directories** come from `TemplateRoots.lookUp` (`view/ViewCallResolution.kt`). For a
  prefixed name it leaves out the themes and the fallback to the other plugins, and for any name
  a theme's override directory for a plugin. `ClassTemplateLookup.resolution` looks a key up in
  the class's own plugin only.
- **The inspection** leaves the names out, where `controllerTemplateNames` gets the null.
- **The view file index** (`ViewFileDataIndexer`) reads the three kinds of call in two ways:
  - `render()` (`indexRenderCalls`) and `$this->view` (`indexViewFieldAssignments`) split the
    prefix in `templateKeysWithPlugin`, and key the name under the controller's directory, with
    the plugin as `pluginPrefix`. That is right for a name without a slash and with no path set
    (`PluginAwareViewKeysTest`). A name with a slash gets the controller's directory too, and a
    path set before the call is ignored.
  - `setTemplate()` (`indexViewBuilderCalls`) takes the name from
    `renderedTemplateNamesUnderPaths`, which keeps the prefix in the key and records no
    `pluginPrefix`, as in `Pages/Blog.other`. So the plugin's template has no reference to it.
- **The controller marker** (`ControllerMethodLineMarker`) and the toggle action
  (`ToggleBetweenControllerAndViewAction`) do not take their names from `templateKeysOf`. They
  collect them with `actionNamesFromControllerMethod` and the functions for a single call
  (`cake/CakeController.kt`), which apply the template paths themselves and keep a prefix in the
  name. `actionViewFiles` then looks for `Pages/Blog.other.php` in the class's own plugin and
  the app. The marker shows the plus for a template that exists, and offers to create that file.
- **Goto declaration** (`TemplateGotoDeclarationHandler`) splits the prefix in `templateLookups`
  and looks only at the plugin's templates root, through `allViewPathsFromPluginTemplate` and
  `viewFilesFromPluginViewPaths`. It finds no name without a slash, and does not look under a
  template path, in the override directory or in the app. A click on the path in
  `setTemplatePath('Gadgets')->setTemplate('Blog.other')` looks for `Gadgets/Blog.other.php`.
- **In a view file**, `viewCallResolution` and `cellCallResolution` use the same `lookUp`. So
  a prefixed name whose file only a theme has gets the plus, and the inspection reports an
  `element()` or `render()` of it.
- **Data views** of a name are looked for with `dataViewKeyOf`, which puts the subdirectory
  before the last part of the key, whatever the name is.

## Plan

### 1. Assumption tests

Done, see "Session #1" and "Session #5". The rules above are what they found.

### 2. The names

`templateKeysOf` takes a prefixed name too, and no longer gives null. It splits the prefix, and
gives the rest of the name under each template path and then under the default path, as it does
for an unprefixed name. Each key comes with the plugin of its prefix, or none.

`TemplateContext` gets the controller's name, which is null for a cell and for a view file. The
root rule is one condition on it. A name with a slash and a plugin is under the templates root
for a path equal to the controller's name, and under the path otherwise.

- It is applied to each path on its own, the default path included. That one is the controller's
  name unless a routing prefix adds a directory, which it does not on 2. So the rule needs no
  version.
- A path the code sets is compared with the controller's name as written, before anything cleans
  it up. `joinViewPath` drops a trailing slash, so it is called only after the rule is decided.
- A cell's context has no controller name, so the rule never applies there.
- A slash right after the prefix is the leading slash of any other name.

Each key also says how it got to the templates root, if it did: by the root rule, or by a leading
slash. The data views of step 3 differ for the two.

The condition takes the plugin of the prefix only. `plugin-controller-slash-names` extends it to the
plugin of the context.

### 3. The directories

`TemplateRoots.lookUp` loses its `unprefixed` parameter, and treats every name alike. Two things
change in its list, for every caller:

- The themes are looked in for a prefixed name and a plugin's cell. They are left out today.
- A theme's override directory for the plugin comes before the theme, for any name that resolves in
  a plugin.

The themes stay last, for the reasons in `unify-template-lookup`. Its fallback to the other plugins
applies to a prefixed name too, with each one's override directory for the prefix's plugin first, since
any of them may be the theme. On 2 there is no fallback, as now.

For a prefixed name in a controller or a cell, the class's own plugin is not one of those others.
CakePHP never looks there (`testRenderOfOtherPluginDoesNotFallBackToCallingPlugin`,
`testOtherPluginCellDoesNotFallBackToCallingPlugin`), and a template put in the class's plugin
under another's prefix is the likely mistake, which the inspection should report. The cost is a
false report when a theme's own controller renders another plugin's template that only the theme
has, until `detect-themes`.

A view file's calls keep the file's plugin among the others. A theme's template that calls
`element('Blog.sidebar')` with the file in the theme's override directory for `Blog` is ordinary,
and leaving the theme out would report it for any theme known only from the plugin settings.

`ClassTemplateLookup.resolution` takes the plugin of the key. A prefixed name is looked for in the
plugin of its prefix and not in the class's own
(`testRenderOfOtherPluginDoesNotFallBackToCallingPlugin`).

Places to create a missing template, for a name in a controller or cell: the plugin, then the app,
for the first path, and then the same for the others. A plugin with no directory offers the app only.
A view file's calls keep the places they have.

**Data views:** each prefixed name in each of `settings.dataViewExtensions` as well, where step 2
says the subdirectory goes:

- Under a template path, after the path: `Pages/json/other`, `Gadgets/json/Sub/viewAll`.
- Under the templates root by the root rule, first on 3 to 6, and none on 2.
- Under the templates root by a leading slash, none.

A cell has none. An unprefixed name keeps `dataViewKeyOf` until `data-view-slash-names`.

### 4. The inspection

`controllerTemplateNames` stops leaving these names out. A missing one is reported with the plugin's
path as the default place, and the app's as another.

`isReported` already lets a configured prefix through, and the class checks in
`rendersFromUnreadPaths` apply to these names too. They matter more here, since a path set where it
is not read also changes whether the root rule applies. On 2, `$this->theme` is not one of those
checks, so the themes among the directories are what keep a template that only the theme has from
being reported.

### 5. The marker, the toggle action and goto declaration

**The marker and the toggle action** take their names from `templateKeysOf`, which they do not
yet. Otherwise the root rule would be written twice.

- `actionNamesFromControllerMethod` and the functions for a single call give each name as the code
  writes it, with the template paths of its call. They stop applying the paths and the prefix.
- `actionViewFiles` gets the keys of each name from `templateKeysOf`, as `controllerTemplateNames`
  does, and looks each up with its plugin.
- `renderedTemplateNamesUnderPaths` and `renderedTemplateName` go once nothing uses them.
- The labels of an unprefixed name stay as they are. The places to create a prefixed name at are
  labelled by their full paths, since there are two for one name.

This changes how every name of the marker is collected, so it is a commit of its own, after the
inspection works. Moving only the prefixed names would leave the move for
`plugin-controller-slash-names`, which needs the unprefixed ones under the same rule.

The tests that are there now do not guard the popup. They check the files a controller's marker
goes to, and `ClassTemplateLookupTest` the titles of the data view entries, but nothing checks
the titles and the order of the other entries to create a file. Tests for those come first, in a
commit before the move, and pass on both sides of it.

**Goto declaration** takes the same keys:

- `templateLookups` and the `PluginFound` branch of `filesOf` go from
  `TemplateGotoDeclarationHandler`, and with them `PluginLookupResult`,
  `allViewPathsFromPluginTemplate` and `viewFilesFromPluginViewPaths`. The test of
  `allViewPathsFromPluginTemplate` in `AnchoredPluginPathTest` moves to the lookup's create paths.
- A click on the path in a chained `setTemplatePath()` looks up the names with that path as the only
  one, whether they have a prefix or not.

### 6. The index

The three kinds of call take prefixed names from `templateKeysOf`, and all record `pluginPrefix`.
`templateKeysWithPlugin` and the second branch in `indexViewBuilderCalls` go. `setTemplate()`
stops keeping the prefix in the key.

`indexRenderCalls` also indexes the `render()` calls of view files. Their context has no
controller name, so those keep their keys. `element()` calls are indexed apart, in `setViewPath`.

The readers of the index do not change. `ViewFileResolution.resolvesTo` already takes a reference
with a `pluginPrefix` to the plugin's file, or to the app's when the plugin has none.

They do not follow the order of the directories between the plugin's file and the app's override
of it. `viewFileOf` gives both the same key and plugin, so both are linked to the call, though
CakePHP renders the override (`testAppOverrideWinsForPrefixedRender`). That is so on `main` for
`render('Blog.other')`, for a plugin controller's unprefixed names, for elements and for view
variables, and `setTemplate('Blog.other')` joins them. The plugin's file is linked to the
controller that renders it when the override is gone, so nothing wrong is shown. Telling the two
apart means a change to `ViewFile`, which the view variable index stores too, so it is left for
a branch of its own.

`ViewFileIndex` bumps its version, which is 36 now.

### 7. View files

`element()`, `render()` and `cell()` in a view file get the themes through step 3, with no change of
their own.

### 8. Tests

Cake5 first, then the other versions:

- Names: the rules of "The path under a templates directory", each kind of call.
  `ClassTemplateLookupTest`'s test that the index and the PSI give the same names gets prefixed
  names, with and without a slash and a template path.
- Marker: cake icon for the plugin's `Pages/other`, for the app's when the plugin lacks it, for
  the override directory's and for a theme's. Plus with the plugin's and the app's paths when none
  exists. On the method as on the call.
- Marker, before step 5's move: the titles and the order of the popup's entries to create a file,
  for unprefixed names. An action in an app's controller and in a plugin's, a `render()`, a
  `setTemplate()` under a template path, and an action with two names. On the method as on the
  call, and the toggle action's the same.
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
- Fallback: a prefixed name that only a theme in the plugin settings has is found, in the theme
  and in its override directory for the plugin. With the file in the plugin too, only the plugin's
  is a target, and no new file is offered in the theme.
- Fallback: `render('Other.x')` in a `Blog` controller with the file only in `Blog` is reported,
  and has no target there. The same for a `Blog` cell. A prefixed `element()` in a plugin's view
  file still reaches that plugin's override directory for the prefix's plugin.
- Index: the plugin's template is linked to a `setTemplate('Blog.other')`, to one under a template
  path, and to a slash name at the plugin's root. The plugin's `Pages/Sub/viewAll` is not linked
  to `render('Blog.Sub/viewAll')`.
- Index: with the plugin's template and the app's override of it both there, both are linked to a
  `setTemplate('Blog.other')` and to a `render('Blog.other')`.
- Root rule: after `setTemplatePath('Pages/')` in `PagesController`, `render('Blog.Sub/viewAll')` is
  the plugin's `Pages/Sub/viewAll`, in the marker and the index.
- Routing prefix and cells: a slash name is under the directory, in the marker and the index. On 2
  a slash name in an `admin_` action is at the root.
- Data views: the popup of an action with `render('Blog.other')` offers the plugin's
  `Pages/json/other`. One with `render('Blog.Sub/viewAll')` offers `json/Sub/viewAll` on 3 to 6
  and none on 2, and one with `render('Blog./Sub/viewAll')` offers none.

Existing tests that meet the change:

- `ViewBuilderTemplatePathTest` has `test setTemplatePath leaves a setTemplate name with a plugin
  prefix alone`, where `setTemplate('TestPlugin.TestController/index')` after
  `setTemplatePath('Gadgets')` reaches `TestController/index` at the plugin's root. It still does,
  as the path that applies when the `setTemplatePath()` is not taken, so only its name is wrong. A
  case with the plugin's `Gadgets/TestController/index` is added, which comes first.
- `AnchoredPluginPathTest` expects `render('Blog.Posts/index')` in `PagesController` to reach the
  plugin's `Posts/index`, which is the root rule.
- `PluginSupportTest` expects a `render()` of a plugin with no template directory to go nowhere.
  It still does, as the app has no such template either.

As on `unify-template-lookup`, a test that expects a prefixed name not to reach another plugin
changes only for the fallback of step 3. Any other failure is a regression.

### 9. Changelog

Under 1.2.0, which is not released yet, one "Fixed" entry for the marker, goto declaration and
the links from a plugin's template. The inspection change rides on the inspection's entry, and the
themes on the entry for the gutter icons of view files, as both are new in 1.2.0.

## Out of scope

Each of these has a branch of its own, with a plan in this directory:

- **A plugin controller's unprefixed name with a slash**
  ([`plugin-controller-slash-names`](plugin-controller-slash-names.md)). CakePHP gives the name the
  controller's plugin before the root rule, so `render('Sub/viewAll')` in a plugin's
  `ThingsController` is the plugin's `Sub/viewAll` and not its `Things/Sub/viewAll`
  (`testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot`). The inspection can
  report a template that exists. It changes unprefixed names, so it is a change of its own.
- **Data views of a name with a slash** ([`data-view-slash-names`](data-view-slash-names.md)). The
  subdirectory is put in the wrong place for an unprefixed name, and a template in one is not linked
  back.
- **`..` and double slashes in the index**
  ([`normalize-view-index-keys`](normalize-view-index-keys.md)). A name with either is keyed as
  written, so its template is not linked back.
- **The app's override in the links from a template.** The plugin's file is linked to a call as
  its override is, though the override is the one rendered. Step 6 says why. It has no branch yet.
- **Goto declaration in a cell class** ([`cell-template-goto`](cell-template-goto.md)). It gives
  nothing for any template name there, prefixed or not.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others. Merged.
2. `plugin-prefixed-controller-templates` (this plan): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
6. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
7. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.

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

### Session #4

Still no plugin code. The lookup moved to `unify-template-lookup`, so steps 2 to 7 now say what
prefixed names add to it. The rules, the assumption tests and the cases of step 8 are the same.

### Session #5

Still no plugin code. `unify-template-lookup` is merged, and `main` was merged in. The plan was read
against the code it left:

- "What the plugin does" describes that code now. Steps 2, 3 and 6 name the functions that change.
- The marker and the toggle action do not take their names from the lookup, as the plan assumed.
  Step 5 moves them to it, as a commit of its own.
- `TemplateContext` came out without the controller's name, which step 2 adds. It needs no
  `TemplateDirStructure`, since the default path already differs on 2.
- The index's `render()` calls of view files go through the same function as a controller's, so
  step 6 says why their keys stay.

One rule was wrong. The plan had the data view subdirectory first for every name under the templates
root. A name with a slash right after the prefix has none, which the framework's source says and
`testPluginRenderNameWithLeadingSlashUnderSubDir` now pins, on all five versions. Step 3 has the
three cases. The suite passes on every version.

### Session #6

Still no plugin code. Two review comments on the plan:

- The fallback of step 3 reached the calling class's plugin for a prefixed name, which CakePHP
  never does. A controller's and a cell's prefixed names leave it out now. A view file's calls keep
  it, for a theme's own templates. Restricting the fallback to the plugins that can be themes
  waits for `detect-themes`.
- Step 6 said the readers of the index need no change. They do not change, but they link the
  plugin's file and the app's override of it alike, on `main` too. The step says so, a test pins
  it, and it is listed as out of scope.

No assumption test was needed. The ones named were already there.

Step 5 keeps the move of the marker and the toggle action to `templateKeysOf` on this branch,
over doing it for prefixed names only or on a branch of its own. The step said the marker tests
guard the labels, which they do not, so tests of the popup's titles and order come before the move.

### Session #7

The plugin code, in the order of the plan's steps:

- **Steps 2, 3, 4, 6 and 7.** `templateKeysOf` gives a `TemplateKey` for every name, with the
  plugin of its prefix and a `TemplateAnchor` saying how it reached its directory. That decides
  the data view subdirectory, in `TemplateKey.dataViewKey`. `TemplateContext` has the
  controller's name. `lookUp` lost `unprefixed`: every name gets the themes and the fallback, a
  theme's or another plugin's override directory for each plugin comes before it, and
  `notFallingBackTo` keeps a controller's or cell's own plugin out of a prefixed name's fallback.
  The index records `pluginPrefix` for the three kinds of call, and is at version 37.
- **Popup tests.** `ControllerMarkerPopupTest` pins the titles and order of the popup's entries
  as they were before the move, and passes after it. Some titles lose their underscores, as
  `other_thing` shows as `otherthing`, since the popup reads an underscore as a mnemonic. That
  is so on `main` too, and is left alone here.
- **Step 5.** The collectors return a `MethodTemplateNames`: the action's own name and the names
  the calls give, each with the template paths of its call. `ClassTemplateLookup.templateKeysOf`
  puts their keys in the popup's order, and `actionViewFiles` labels them as before. Each anchor
  says whether its key came from the default path, which gives the action's own template and lets
  a click on a chained `setTemplatePath()` leave the default path out. Goto declaration takes the
  same keys. `PluginLookupResult`, `allViewPathsFromPluginTemplate`,
  `viewFilesFromPluginViewPaths` and `renderedTemplateNamesUnderPaths` are gone, and the marker
  no longer uses `ActionNames`. `renderedTemplateName` stays, as the cells still use it.
- **Step 8.** `PluginPrefixedTemplateTest` covers the plan's cases on 3 to 6, and the ones that
  apply on 2. The collector tests in `ViewBuilderTemplatePathTest` and
  `ExpandedTemplateNamesTest` check keys now, through `templateKeysIn` in `BaseTestCase`.
  The toggle action's popup has no test, as the action shows it directly. The toggle is tested
  going to the plugin's template.

Many test classes have their own copies of the same marker and warning helpers. Moving them
into `BaseTestCase` is left for a branch of its own.
