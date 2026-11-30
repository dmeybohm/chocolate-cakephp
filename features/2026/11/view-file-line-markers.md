# Line markers in view files for navigating to and creating other view files

Issue: [#95](https://github.com/dmeybohm/chocolate-cakephp/issues/95)

## Context

A controller has gutter icons for its views. `ControllerMethodLineMarker` puts a cake icon beside
an action, a `$this->render()` call, a `viewBuilder()->setTemplate()` chain and a `$this->view`
assignment. Clicking it opens the view file, and when the file is missing the icon is a plus that
opens a "Create View File" popup (`NavigateToViewPopupHandler`, `CreateViewFileAction`).

A view file has none of this. A template, element or layout that names another view file offers
goto declaration when the file exists, and nothing when it does not, so creating
`element/sidebar.php` from `$this->element('sidebar')` means working out the path by hand.

This feature gives view files the same gutter icons for `element()` and `render()`, and then a
keyboard route to the same create action, in view files and controllers both.

`$this->extend()` is not part of it. Nothing in the plugin reads `extend()` today, and supporting
it means new index entries and a design for the reverse direction, which is its own feature and
is not planned here.

## What exists today

| Call in a view file | Goto declaration | Gutter icon | Create |
|---|---|---|---|
| `$this->element('name')` | Yes, `ElementGotoDeclarationHandler` | No | No |
| `$this->render('name')` | No. `TemplateGotoDeclarationHandler.navigateToViews` needs `controllerPathFromControllerFile`, which a view file fails | No | No |
| `$this->cell('Name')` | Yes, `CellGotoDeclarationHandler` | No | No |

`ControllerMethodLineMarker.collectNavigationMarkers` returns early unless `viewOwnerPathFromFile`
finds a controller or a cell class, so it never runs in a view file and a second provider cannot
double up with it.

The pieces that can be reused as they are:

- `ElementMethodPattern`, `RenderMethodPattern` and `templateArgumentFromLiteral` /
  `templateNamesFromExpression` for recognizing the calls, ternaries and `match` included.
- `parseAndLookupPlugin` for splitting a `Plugin.name` prefix, and
  `AllTemplatePaths.pluginTemplatePaths` for one plugin's template roots.
- `viewFileOf`, which gives a view file's `TemplateDirStructure`, template key and plugin, and so
  says whether the file is a template, an element, a layout or a cell template, and which
  directory it is in.
- `NavigateToViewPopupHandler` and `createViewActionPopupFromAllViewPaths` for the click, and
  `CreateViewFileAction` for the creation. `AllViewPaths.defaultViewPath` is the file created by
  default, which already has the right extension for the version (`.ctp` or `.php`).

Two pieces cannot be reused as they are, because of where they look. See "Which template roots
an unprefixed name searches" below.

- `allViewPathsFromElementPath`, which the element goto handler uses for an unprefixed name,
  searches `AllTemplatePaths.allPaths`: the main roots and those of every configured plugin and
  theme. An unprefixed `element('sidebar')` in an app template therefore navigates to an unrelated
  plugin's `sidebar`, which the framework never reaches
  (`testAppTemplateDoesNotReachPluginElementUnprefixed`).
- `allTemplatePathsFromTopSourceDirectory` takes its main roots from the calling file.
  `topSourceDirectoryFromSourceFile` walks up to the first directory holding the app directory
  name, and on CakePHP 3 to 5 a plugin has its own `src`, so for a plugin's view file the main
  root is the plugin's `templates` and the app's root is not in the set at all. This is from
  reading the code; step 3 starts with a failing test for it.

## Behaviour

- In a template, element, layout or cell template, each `$this->element()` and `$this->render()`
  call with a literal name gets a gutter icon on its line.
- When the named file exists, the icon is the cake icon. Clicking it opens the file, or a chooser
  when several files match (the app's and the rendering plugin's, say). Ctrl-click opens the
  create popup, as in a controller.
- When no file matches, the icon is the plus, and clicking it opens the create popup with the
  default path first and "Create Custom View File" after it.
- An unprefixed name in a view file a plugin's controller renders can be created in more than one
  place, and nothing is picked silently. The create popup asks, with one entry per place. See
  "Creating an unprefixed name" below.
- A name inside a ternary or `match` gives one marker for the call, listing every branch's files,
  as a controller's `render()` does.
- A call whose name is not a literal gets no marker.
- `$this->render()` in a view file also gains goto declaration, so the marker and Ctrl-B agree.

`$this->cell()` is left out. Its target is a class and a template together, and creating one is a
different action from creating a view file.

## How CakePHP resolves the names

The element rules are pinned by `ElementResolutionTest`, and `render()` called from a view file by
`ViewToViewResolutionTest`, on 2.10, 3.10, 4.6 and 5.4 (see the catalogue in
`src/test/php/README.md`). The rules are the same on all four versions.

- **`element('name')`** is `<templates>/element/name`, not underscored.
- **`render('name')` from a view file** goes through the same `_getTemplateFileName` (3:
  `_getViewFileName`) as a controller's render. A name with no slash is underscored and looked up
  in the view's `templatePath`, which is the rendering controller's template directory and not
  the directory of the file making the call. A name with a slash is relative to `templatePath`
  and not underscored, and a leading `/` makes it relative to the templates root.
- **`Plugin.name`** selects the plugin's paths in both, and falls back to the app's when the
  plugin lacks the file (`testPrefixedElementFallsBackToAppElement`,
  `testPrefixedRenderFromTemplateFallsBackToAppTemplate`).
- **An unprefixed name** resolves in the plugin of the rendering controller and then in the app.
  The plugin the calling file is in plays no part: an app controller rendering `Probe.inner`
  resolves that template's unprefixed element in the app
  (`testElementInPrefixedTemplateResolvesInControllerPlugin`), a plugin controller rendering
  another plugin's template resolves it in the controller's plugin
  (`testElementInOtherPluginTemplateResolvesInControllerPlugin`), and an app template a plugin
  controller falls back to resolves it in that plugin
  (`testElementInFallbackTemplateResolvesInControllerPlugin`). `render()` from a view file follows
  the same rule, pinned by the `testRenderFromPluginTemplate...`,
  `testRenderFromFallbackTemplate...` and `testRenderFromPrefixedPluginTemplate...` rows.
- **The app's override directory** for a plugin wins over the plugin's own file, for elements as
  for templates (`testAppOverrideWinsOverPluginElement`, `testAppOverrideWinsForPrefixedElement`).
- **A theme's file** shadows the app's of the same name, for elements and for names passed to
  `render()` (`testThemeElementShadowsAppElement`, `testRenderFromTemplateFindsThemeTemplate`).
- **A controller that overrides its template path** moves relative names with it
  (`testRelativeRenderFromTemplateFollowsOverriddenTemplatePath`).

### The controller's directory is not the file's directory

`templatePath` belongs to the request, not the file, so a view file does not say where its own
unprefixed `render('other')` lands. The marker and goto declaration use the calling file's own
directory:

- For a template at `templates/Movie/index.php`, `render('other')` is `templates/Movie/other.php`.
  This is right whenever the template is rendered by its own controller, which is nearly always.
- For a cell template, the directory is `cell/<Name>`, which is the cell's `templatePath`.
- For an element or a layout, `render('other')` has no directory to assume, so an unslashed name
  gets no marker there. A `/Dir/name` form still does.

The alternative is using the directory of each controller `RenderingControllers` finds. That is
exact for a shared template, but it makes the create path ambiguous for the common case to serve a
rare one, so it is left out unless the simple rule proves wrong in practice.

### Which template roots an unprefixed name searches

Both the directory question above and this one come from the same fact: the request decides, not
the file. For the directory the file's own is a good stand-in. For the plugin it is not, since the
three tests above are all ordinary uses of a plugin, and the plugin already knows the answer:
`RenderingControllers.of(viewFile)` gives the controllers and cells that render a view file,
through the files that include it, and is cached.

The **rendering plugins** of a view file are the plugins of those controllers and cells. When
nothing renders the file yet, which is the usual state of a file just created, they are the plugin
the file is in, the one-hop rule `ViewFileResolution.directlyReaches` already uses.

The roots a name searches are then built explicitly instead of taken from `allPaths`:

| Name | Roots |
|---|---|
| Unprefixed | Each rendering plugin's roots, with the app's override directory for it, then the app's roots, then each configured theme's |
| `Plugin.name` | That plugin's roots, with the app's override directory for it, then the app's roots |

- No other configured plugin is searched, so an unrelated plugin's file is neither a gutter
  target nor a reason to show the cake icon over the plus.
- The app's roots come from the app's own source directory, not from the directory above the
  calling file, so a plugin's view file reaches the app's fallback.
- Themes stay in, because which theme is active is decided at runtime, as for assets.
- Every row of the table is pinned by an assumption test, listed under "How CakePHP resolves the
  names". The order within a row is the framework's, but navigation offers every existing file
  as a target and does not pick the winner.
- The existing prefixed lookup stops at the plugin, and gains the framework's fallback to the app.

`ElementGotoDeclarationHandler` moves onto the same roots, which changes navigation that exists
today: an unprefixed element stops navigating into unrelated plugins, and a plugin's view file
starts reaching the app's element. Both are corrections, and each gets a goto declaration test.

**Known limit until `extend()` is supported.** `RenderingControllers` walks back through the
references the view file index holds, and the index does not record `extend()`. A parent reached
only through `extend()` looks as if nothing renders it, and falls back to its own plugin. That is
wrong for an app parent a plugin controller's template extends, whose unprefixed element is the
plugin's: its marker searches the app's roots alone. This is from reading the framework's
sources and is not pinned, since the `extend()` assumption tests went with the rest of it.

### Creating an unprefixed name

A missing unprefixed name can rightly be created wherever the lookup would find it, so the create
popup offers the same roots the lookup searches, one entry each, with the path spelled out so the
entries can be told apart:

- each rendering plugin's own templates directory;
- the app's templates directory;
- "Create Custom View File", as now, with the first entry's path filled in.

Every entry is a file the call will use for at least one controller that renders it. A plugin's
view file that only an app controller renders is offered the app's directory alone, and an app
template a plugin's controller falls back to is offered that plugin's directory as well.

The app's override directory for a plugin (`templates/plugin/Name/...`) is not offered. It is for
overriding a file the plugin already has, and remains reachable through the custom entry. Theme
directories are not offered either.

The prompt appears only when there is a choice. A view file only app controllers render has one
place for an unprefixed name. A `Plugin.name` prefix offers its plugin's directory and no prompt:
the app's fallback is where the name lands when the plugin lacks the file, but the prefix says
where the author means it to be.

This applies to `element()` and `render()` alike. The existing controller markers are left as they
are; a plugin controller's markers could adopt the same prompt later.

### A relative `render()` in a view file and the controllers behind it

`render()` in a view file is already in the view file index, keyed by the calling file's
directory (`viewPathPrefixFromSourceFile`). An indexer sees one file at a time, so it cannot key
the name by the rendering controller's directory, which is where the framework looks
(`testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory`). In that test
`Shared/outer` renders `other`, `NestingController` renders `Shared/outer`, and the template
reached is `Nesting/other`; `Shared/other` is never used. The index entry points at
`Shared/other`, so today `RenderingControllers` reports `NestingController` as rendering a file
it never renders, and Related Symbol lists `Shared/outer` on it.

The roots in this feature come from `RenderingControllers`, so the wrong link is fixed here. The
missing one is a stated limit.

- **No wrong link.** A name is directory-relative when it is a `render()` name in a view file
  with no leading `/`. The walk reads that from the call it already resolves for each reference,
  so the index does not change. A hop made by such a name carries only the controllers and cells
  whose own template directory is the directory of the calling file, checked where the walk
  reaches the class, beside the existing check on pending plugins. `NestingController`, whose
  directory is `Nesting`, is then not a rendering controller of `Shared/other`. Elements and
  leading-slash names are not directory-relative and are unaffected. A relative `render()` in an
  element or layout is keyed under the element or layout directory, which no controller's
  directory equals, so it carries nothing, which is right.
- **Overridden template paths.** A controller that overrides its template path renders relative
  names from the override, so comparing its own directory is wrong both ways. The check also
  requires that the class does not override its template path: no `setTemplatePath()` call, and
  on CakePHP 2 no `viewPath` assignment or declaration, anywhere in the class. A class that does
  carries no directory-relative hops at all. This is per class and not per action on purpose,
  since the override may sit in `beforeFilter()` or `initialize()` and apply to every action.
- **A missing link, on purpose.** `Nesting/other` does not learn that `Shared/outer` renders it.
  Finding that would need the index keyed by bare name and every candidate caller's controllers
  resolved in turn, which is a design for the reverse direction and not part of this feature.

The outcome is that a link through a directory-relative name is right or absent, as far as the
class says. What stays out of sight is a template path set somewhere the walk does not read: a
parent class, a component or an event listener. Such a controller can still give a wrong link,
and no test claims otherwise. This matches the forward direction, which uses the calling file's
directory, so a file and the files it names still agree in both directions.

Related Symbol and the toggle action present an entry as a real relationship, so the wrong link
is filtered there too. `ViewFileResolution.directlyReaches` accepts a directory-relative
reference from a calling file only when one of that file's rendering controllers passes the check
above, or when nothing renders the calling file at all. The second case is a file with no known
request, where the calling file's directory is the only reading there is, and it is the same
fallback the forward direction uses. `RenderingControllers` is cached per view file and these are
commands the user invokes.

Everything that reads `RenderingControllers` sees the change: helper lookup in view files
(`ViewHelperReceivers`) and the route rules (`CakeRoutes`, `CakeTwoRouteRules`) stop counting a
controller for a file it does not render.

## Scope

CakePHP 5 first, then 4, 3 and 2.

### 1. Assumption tests

Done in Sessions #1 to #6. `ViewToViewResolutionTest` on all four versions, and more rows in
`ElementResolutionTest`, each in the catalogue.

### 2. The relative-link check (`view/RenderingControllers.kt`, `view/ViewFile.kt`)

As described under "A relative `render()` in a view file and the controllers behind it". It comes
first because step 3 reads the rendering plugins from the same walk.

- `RenderingControllers.Search`: a `Step` carries the directories its relative hops require,
  beside `pending`. Where the walk reaches a class it requires the class's template directory
  (`ControllerPath.viewPath`, or the cell's) to equal each of them, and the class not to override
  its template path.
- `ViewFileResolution.directlyReaches`: the filter for Related Symbol and the toggle action.

Tests in a `RelativeRenderLinkTest`:

- `Shared/other` has no rendering controllers when only `NestingController` renders
  `Shared/outer`;
- `Shared/other` does not list `Shared/outer` under Related Symbol or the toggle action in that
  case, and does list it when nothing renders `Shared/outer`;
- a template rendered by a relative name from its own controller's directory keeps its
  controllers;
- a controller that calls `setTemplatePath()` in the action, and one that calls it in
  `initialize()`, carries no relative hop to a template in its own directory; on cake2 the same
  for a `viewPath` assignment and a declared `$viewPath`;
- `Nesting/other` does not list `NestingController` through `Shared/outer`, with a comment naming
  it as the limit, so a later fix has a test to turn around.

### 3. Candidate paths for a call in a view file (`cake/CakeView.kt`)

One function both the marker and goto declaration use, taking the calling file's `ViewFile`, the
method (`element` or `render`) and the literal, and returning a `TemplatePathResolution` or null
when the call resolves nowhere (an unslashed `render()` in an element). It answers two separate
questions.

The path under a templates root, with the rules applied in this order:

1. A `Plugin.` prefix is split off first.
2. A `render()` name with a leading `/` is a template from the templates root, in every kind of
   file.
3. `element`: under the element directory, not underscored.
4. `render`: the template key's directory joined with `renderedTemplateName(name)`.

The roots that path is looked for in, from the table under "Which template roots an unprefixed
name searches", with the subset the create popup offers.

It starts with two failing goto declaration tests for today's roots: an unprefixed element in an
app template must not reach an unrelated plugin's element, and one in a plugin's template must
reach the app's. `ElementGotoDeclarationHandler` then moves onto the function, so the two cannot
drift apart.

### 4. `ViewFileLineMarker` (`view/ViewFileLineMarker.kt`)

A `RelatedItemLineMarkerProvider` registered beside `ControllerMethodLineMarker`. It returns
early unless `viewFileOf` recognizes the file, anchors on the `$this` leaf of the call as the
controller markers do, and builds the marker from the step 3 resolution with
`NavigateToViewPopupHandler`. The gutter builder code in
`ControllerMethodLineMarker.relatedItemLineMarkerInfo` (cake icon with targets, or plus with
none) is extracted to a shared function rather than copied.

`createViewActionPopupFromAllViewPaths` offers only `defaultViewPaths.first()` and collapses the
rest by label. It gains a way to list every create location, which the step 3 resolution fills
with the rendering plugins' paths and the app's for an unprefixed name, and with one path
otherwise.

The create popup's labels come from `ViewPath.label`. For an element that is the bare name, so
the entry would read "Create sidebar"; the element paths get a label naming the file
("Create element/sidebar.php").

### 5. Goto declaration for `render()` in view files

`TemplateGotoDeclarationHandler.handleRenderCall` falls back to the step 3 resolution when the
file is a view file and not a controller.

### 6. Keyboard route: a quick fix for a missing view file

The issue's alternative. A `LocalInspectionTool`, "Missing view file", at weak warning level,
reporting the string literal of a call whose resolution has candidates but no existing file, with
a `LocalQuickFix` that creates the default path, or shows the same popup of places when there is
more than one. It covers the view file calls above and the controller forms the line marker
already handles (`render()`, `setTemplate()`, `$this->view`), so Alt-Enter works in both.

It is its own commit after the markers, since it is the part most likely to produce noise: a file
only a theme or an unconfigured plugin provides would be reported as missing. An action's implicit
template is not reported, because many actions redirect or return a response and never render.

### 7. Tests

`ViewFileLineMarkerTest` on cake5, modelled on `CellMethodLineMarkerTest` (`calculateLineMarkers`
and `gotoRelatedItems`): an existing element, a missing element with the create path it offers, a
plugin-prefixed element, `render()` in a template, an unslashed `render()` in an element giving no
marker, and a ternary. For the roots: an unrelated plugin's same-named element is not a target; a
missing unprefixed element in a plugin's template rendered by its own controller offers the
plugin's path and the app's; the same template rendered only by an app controller offers the
app's alone; and an app template a plugin's controller falls back to offers that plugin's path
too. Goto declaration cases for `render()` go in `TemplateGotoDeclarationTest`. Then the same for
cake4, cake3 and cake2, and the inspection's own test with `myFixture.enableInspections`.

## Open questions

- **`RenderingControllers` in the line marker pass.** It is cached per view file, but the cache
  drops on any PHP change, so editing a view recomputes it for that file on the next pass. The
  helper type provider already pays the same cost in view files. If it shows up in profiling, the
  marker can fall back to the one-hop rule for the icon and keep the exact answer for the click.
- **Is the inspection wanted in this branch?** The issue says "maybe". The markers stand on their
  own, so step 6 can be a follow-up branch if the false positives need more thought.

## Implementation Progress

### Session #1

Step 1. `ViewToViewResolutionTest` has 16 assumptions, each passing on CakePHP 2, 3, 4 and 5 with
no version differences. A `NestingController` on each version renders templates under `Nesting`,
with decoys in `Shared` and same-named templates beside the element and layout parents, so each
assertion says which file was reached and not only that one was.

Every rule the plan read from the sources held:

- `render()` and `extend()` from a template resolve in the rendering controller's directory, also
  when the calling file is somewhere else (`Shared/outer` rendered by `NestingController` reaches
  `Nesting/other`, not `Shared/other`). This is the limit of using the calling file's directory.
- `render()` from an element resolves in the controller's directory as well, which confirms there
  is no directory to assume for an unslashed name in an element.
- Unslashed names are underscored for templates, and not for elements or layouts. Names with a
  slash are never underscored.
- `extend()` in an element reaches an element and in a layout a layout, ahead of a template of
  the same name.

### Session #2

Three points from a review of the log, each checked before changing the plan.

1. **Unprefixed lookups searched every configured plugin, and a plugin's view file lost the app
   root.** Both confirmed by reading `allViewPathsFromElementPath`, `AllTemplatePaths.allPaths`
   and `topSourceDirectoryFromSourceFile`. The plan no longer reuses those for the roots; see
   "Which template roots an unprefixed name searches". Not yet shown by a plugin test, which
   step 2 begins with.
2. **The file's plugin stood in for the rendering controller's.** Confirmed against the existing
   `ElementResolutionTest` rows, and the earlier claim that a view file in the app never has a
   choice was wrong for the same reason. The create popup and the targets now go by the rendering
   plugins from `RenderingControllers`, with the file's own plugin only when nothing renders it.
3. **Leading-slash `extend()` in an element or layout.** The behaviour section and step 2
   disagreed. Two more assumptions, `testExtendNameWithLeadingSlashFromElementIsATemplate` and
   `testExtendNameWithLeadingSlashFromLayoutIsATemplate`, pass on all four versions with decoys at
   `element/Common/parent` and `layout/Common/parent`: the name is a template from the root. Step
   2 now lists its rules in order, with this one ahead of the kind of the calling file.

### Session #3

The corrections to existing element navigation go ahead, on the condition that every rule the new
roots rely on is pinned by an assumption test. Fourteen more were needed, and all pass on CakePHP
2, 3, 4 and 5 with no version differences beyond where a theme lives.

- `ElementResolutionTest`: the app's override directory wins over a plugin's own element, also
  for a `Plugin.name` element; a theme's element shadows the app's, and an element the theme
  lacks is the app's.
- `ViewToViewResolutionTest`: `render()` and `extend()` from a view file under a plugin
  controller find the plugin's template and fall back to the app's; in an app template a plugin
  controller falls back to, they resolve in the plugin; in a plugin's template an app controller
  renders, they resolve in the app; and under a theme they find the theme's template.

Nothing in the plan changed as a result. Step 2 is next.

### Session #4

Two more points from the second review, both confirmed.

1. **`RenderingControllers` cannot see through `extend()`.** `ViewFileDataIndexer` looks for
   `render`, `element` and `cell` calls only, so a parent reached by `extend()` alone has no
   references. Rather than document the limit, the plan adds `extend()` to the index (step 2a),
   since the roots of exactly these files depend on it. One assumption pins the case the reviewer
   described: `testElementInExtendedParentResolvesInControllerPlugin`.
2. **The `Plugin.name` fallback to the app was pinned for `element()` only.** Added
   `testPrefixedRenderFromTemplateFallsBackToAppTemplate` and
   `testPrefixedExtendFromTemplateFallsBackToAppTemplate`, with
   `testPrefixedRenderFromAppTemplateFindsPluginTemplate` so a found prefixed target is pinned for
   `render()` as it already was for `extend()`.

All four pass on CakePHP 2, 3, 4 and 5, and the whole assumption suite passes on each.

### Session #5

One point from the third review, confirmed: keying an unslashed `extend()` by the calling file's
directory connects `Shared/extending` to the decoy `Shared/parent` and misses `Nesting/parent`,
which the existing assumption tests show is the file reached. The index cannot do better, since
an indexer sees one file and the directory belongs to the request.

Of the reviewer's two options the plan takes the second, limiting and testing the effects, with
one addition that removes the wrong half: the controller walk drops a directory-relative hop
unless the controller's directory is the calling file's. See "The key is the calling file's
directory, and the walk checks it" under step 2a. No new assumption tests were needed; the two
`...OutsideControllerDirectory...` tests already pin the framework's side.

`render()` in a view file has had the same wrong link since it was first indexed, and gets the
same check.

### Session #6

Two points from the fourth review, both taken.

1. **`setTemplatePath()` could still give a wrong link.** The plan had filed these controllers
   under missing links only. Two assumptions confirm the reviewer's case on all four versions: a
   relative `render()` or `extend()` follows the overridden path, so a controller in the calling
   file's directory that overrides its path reaches a parent somewhere else. The check now
   excludes a class that overrides its template path, and the guarantee is narrowed to what the
   class itself says.
2. **The decoy in Related Symbol and the toggle action.** Now filtered, by running the same
   check from `directlyReaches`. The cost objection was wrong: the lookup is cached and the
   commands are user-invoked.

### Session #7

`extend()` is taken out of this branch, with no log of its own until the plugin has more
fundamental support for it to build on. Nothing in the plugin reads `extend()` today, and
Sessions #4 to #6 were almost all about what indexing it would mean for the reverse direction,
which is a design of its own and was being settled as a side effect of a line marker.

What changed in the plan above:

- The markers, goto declaration and the candidate-path function cover `element()` and `render()`
  only. The earlier sessions describe `extend()` steps that are no longer in this branch.
- The relative-link check stays, for `render()` in a view file, which is already indexed and has
  the wrong link today. It is step 2, ahead of the roots that read the same walk. It needs no
  index change, since the walk can read whether a name is relative from the call itself.
- A parent reached only through `extend()` falling back to its own plugin's roots is a stated
  limit of this branch.

### Session #8

The `extend()` assumption tests are removed as well, with their templates, controller actions and
catalogue rows: 19 from `ViewToViewResolutionTest` and one from `ElementResolutionTest`, on each
version. Sessions #1 to #6 name tests that no longer exist. What remains is 14 `render()`
assumptions in `ViewToViewResolutionTest` and the four override and theme rows added to
`ElementResolutionTest`, and the whole suite passes on CakePHP 2, 3, 4 and 5.

### Session #9

Step 2, the relative-link check, on all four versions.

- `relativeRenderDirectory` (`view/ViewFile.kt`) says whether a reference is directory-relative
  by reading the `render()` call's first argument again, since the index key no longer shows a
  leading slash. A call with a leading-slash branch reaching the same file, in a ternary say, is
  not relative. A `render()` call's second argument, a layout, uses the same element and is not
  mistaken for one, because a relative name must also produce the key being looked up.
- The walk's `Step` carries the required directories. `RenderingControllers.rendersRelativeNamesIn`
  compares them with `viewOwnerPathFromFile(...).viewPath` and looks in the class for an own
  `viewPath` field, a `$this->viewPath =` assignment or any `setTemplatePath()` call, on every
  version alike.
- A `cell()` hop resets the directories as it resets the pending plugins, but only when each of
  them is the cell template's own directory, since past that hop the controller reached does not
  decide the cell template's directory.
- `ViewFileResolution.directlyReaches` applies the filter for Related Symbol and the toggle
  action.

`RelativeRenderLinkTest` on cake2, 3, 4 and 5 covers the cases listed under step 2, plus a
leading-slash `render()`, an element, and the ternary. On cake5, five of its tests fail without
the change.

Not handled, from reading the code: a calling file in the app's override directory or under a
data view subdirectory such as `json/` is indexed under a different directory from its template
key, so its relative names are not recognized and keep the old behaviour.

CakePHP 3's older `viewBuilder()->templatePath('X')` setter now counts as an override too, when it
is given an argument. `testRelativeRenderFromTemplateFollowsOlderTemplatePathSetter` pins it on
3.10, where it still works behind a deprecation warning.

### Session #10

Step 3 on cake5. The two goto declaration tests the plan starts with, and four more for the
roots, failed against the old lookup as expected, and pass now.

What differs from the plan as written:

- The function is `viewCallResolution` in a new `view/ViewCallResolution.kt` rather than in
  `cake/CakeView.kt`, since it reads `ViewFile` and `RenderingControllers`. It returns a
  `ViewCallResolution` rather than a `TemplatePathResolution`, which is tied to
  `AllTemplatePaths.allPaths`: the existing candidates, each a `ViewPath` under a templates
  directory, in the framework's order, and the create paths, the default first.
- A create path does not need its templates directory to exist, so a plugin with only `src` so far
  is still offered `plugins/Name/templates/...`. The candidates the lookup searches are the
  existing directories only.
- Roots are only of the calling file's kind (CakePHP 2, 3 or 4+), since the element directory
  name and the extension follow from it.
- A plugin's roots come from its configuration and from the conventional `plugins/Name` (and on
  CakePHP 2, the units `cakeTwoUnits` finds), since rendering plugins are often not configured.
- A plugin prefix is split with `TemplateDirStructure.resolveName`, as the index splits it, rather
  than `parseAndLookupPlugin`, which only knows configured plugins.
- `RenderingControllers` records each renderer's plugin, and gains `pluginsOf`.
- `ElementGotoDeclarationHandler` uses the function in view files. In any other file it keeps the
  old lookup.

`virtualFilesToPsiFiles` now keeps the order it is given, in its own commit. It collected into a
`HashSet`, so targets came out in an order that could change between runs, which flaked
multi-target assertions.

Tests: the six new `ElementGotoDeclarationTest` cases and `ViewCallResolutionTest`, on cake5
only. The other versions come with step 7.

### Session #11

Step 4 on cake5.

- `viewFileGutterMarker` (`controller/ViewFileGutterMarker.kt`) is the gutter builder taken out of
  `ControllerMethodLineMarker`, in its own commit, and both markers use it.
- `ViewFileLineMarker` is registered beside the controller marker. It checks the PSI shape first
  (the `$this` leaf of an `element()` or `render()` call) and only then the file, so most
  elements cost nothing. A controller's `render()` gets no second marker, since
  `viewCallResolution` returns null outside view files.
- `createViewActionPopupFromAllViewPaths` did not need to change. It already lists every
  `otherViewPaths` entry, and only collapses entries with the same label. The marker puts each
  name's create paths in it, the first as the default. When one name can be created in more than
  one place it labels them with their full paths, so none collapse. Otherwise the label is the
  path under the templates directory, such as `element/sidebar.php`.
- A ternary or `match` gives one marker: the targets of every branch, and the create paths of
  each branch in order.
- A call with no create path at all gets no marker. That is a prefixed name whose plugin has no
  directory to create in.

`ViewFileLineMarkerTest` covers the cases listed under step 7, plus a non-literal name and a
controller `render()`. All the existing tests that compute line markers still pass.

### Session #12

Step 5 on cake5. `TemplateGotoDeclarationHandler.handleRenderCall` keeps the controller lookup,
and when the file is not a controller it falls back to `viewCallResolution` with the clicked
branch's literal. The marker and Ctrl-B therefore use the same lookup. Five cases in
`TemplateGotoDeclarationTest`: a render in a template, a leading slash from an element, an
unslashed render in an element going nowhere, a ternary branch, and a prefixed render with its
fallback to the app. The existing template goto tests pass on all four versions.

### Session #13

Step 6, the "Missing view file" inspection, is skipped for now and left for a follow-up branch,
as the open question allowed. The markers stand on their own, and the inspection's false
positives (a file only a theme or an unconfigured plugin provides) need more thought.

Step 7: `ViewFileLineMarkerTest`, `ViewCallResolutionTest`, and the new `ElementGotoDeclarationTest`
and `TemplateGotoDeclarationTest` cases are ported to cake4, cake3 and cake2. The cake5 goto cases
were first made to create their own files, since the fixtures each version loads differ. The ports
are mechanical path substitutions. On cake2, which has no configured plugin in its tests, the
prefixed cases use the conventional `app/Plugin/Blog` plugin, and the cell template case is left
out. All pass, and no plugin code changed for them.

### Session #14

From a review of the PR: a name with a prefix naming no plugin the project has, such as
`UnknownPlugin.sidebar`, was split anyway. It reached the app's `sidebar` as the fallback, and on
CakePHP 3 to 5 it offered a create path under `plugins/UnknownPlugin`. CakePHP keeps an unloaded
plugin's prefix as part of the file name (`testPrefixOfUnloadedPluginIsPartOfFileName`), but only
the runtime knows whether a plugin is loaded. A composer-installed plugin the settings don't name
would then get a create entry for `element/Vendor.sidebar.php` in the app.

Such a name is now left alone: no targets, no create path, no marker. This matches the existing
"unknown plugin returns no results" tests in `PluginSupportTest`. A plugin is known when it is
configured, when its directory is where plugins conventionally are, or when the app has an
override directory for it, since nobody overrides a plugin they do not use. In a view file,
`ElementGotoDeclarationHandler` no longer falls back to the old lookup when the resolution is
null, which would have found a file literally named `UnknownPlugin.sidebar.php`.

The index still splits any capitalized prefix, so Related Symbol can still link such a name to
the app's file. That is unchanged by this branch.

A second point from the review: a configured plugin whose directory is missing counts as known
but has no create root, so a prefixed name in it had no create path and lost its marker, even
when the app's fallback file exists for Ctrl-B to reach. Such a name now offers the app's path,
where CakePHP resolves it when the plugin lacks the file. Nothing is offered under the
configured path itself, which usually means the package is not installed or the path is wrong.
A plugin with a directory still offers only its own path.
