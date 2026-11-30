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

This feature gives view files the same gutter icons for the calls that name another view file, and
then a keyboard route to the same create action, in view files and controllers both.

## What exists today

| Call in a view file | Goto declaration | Gutter icon | Create |
|---|---|---|---|
| `$this->element('name')` | Yes, `ElementGotoDeclarationHandler` | No | No |
| `$this->render('name')` | No. `TemplateGotoDeclarationHandler.navigateToViews` needs `controllerPathFromControllerFile`, which a view file fails | No | No |
| `$this->extend('name')` | No. Nothing in the plugin reads `extend()` | No | No |
| `$this->cell('Name')` | Yes, `CellGotoDeclarationHandler` | No | No |

`ControllerMethodLineMarker.collectNavigationMarkers` returns early unless `viewOwnerPathFromFile`
finds a controller or a cell class, so it never runs in a view file and a second provider cannot
double up with it.

The pieces that can be reused as they are:

- `ElementMethodPattern`, `RenderMethodPattern` and `templateArgumentFromLiteral` /
  `templateNamesFromExpression` for recognizing the calls, ternaries and `match` included.
- `parseAndLookupPlugin`, `allViewPathsFromElementPath` and `allViewPathsFromPluginElementPath`
  for an element's candidate paths, and `TemplatePathResolution.toFiles` for the files among them.
- `viewFileOf`, which gives a view file's `TemplateDirStructure`, template key and plugin, and so
  says whether the file is a template, an element, a layout or a cell template, and which
  directory it is in.
- `NavigateToViewPopupHandler` and `createViewActionPopupFromAllViewPaths` for the click, and
  `CreateViewFileAction` for the creation. `AllViewPaths.defaultViewPath` is the file created by
  default, which already has the right extension for the version (`.ctp` or `.php`).

## Behaviour

- In a template, element, layout or cell template, each `$this->element()`, `$this->render()` and
  `$this->extend()` call with a literal name gets a gutter icon on its line.
- When the named file exists, the icon is the cake icon. Clicking it opens the file, or a chooser
  when several files match (the app's and a plugin's, say). Ctrl-click opens the create popup, as
  in a controller.
- When no file matches, the icon is the plus, and clicking it opens the create popup with the
  default path first and "Create Custom View File" after it.
- An unprefixed name in a plugin's view file can be created in more than one place, and the
  plugin does not pick one silently. The create popup asks, with one entry per place. See
  "Creating an unprefixed name from a plugin's view file" below.
- A name inside a ternary or `match` gives one marker for the call, listing every branch's files,
  as a controller's `render()` does.
- A call whose name is not a literal gets no marker.
- `$this->render()` and `$this->extend()` in a view file also gain goto declaration, so the
  marker and Ctrl-B agree.

`$this->cell()` is left out. Its target is a class and a template together, and creating one is a
different action from creating a view file.

## How CakePHP resolves the names

The element rules were already pinned by `ElementResolutionTest`. `render()` and `extend()` called
from a view file are pinned by `ViewToViewResolutionTest` on 2.10, 3.10, 4.6 and 5.4 (see the
catalogue in `src/test/php/README.md`). The rules are the same on all four versions.

- **`element('name')`** is `<templates>/element/name`, not underscored, with the plugin rules
  already pinned and already implemented by the goto handler.
- **`render('name')` from a view file** goes through the same `_getTemplateFileName` (3:
  `_getViewFileName`) as a controller's render. A name with no slash is underscored and looked up
  in the view's `templatePath`, which is the rendering controller's template directory and not
  the directory of the file making the call. A name with a slash is relative to `templatePath`
  and not underscored, and a leading `/` makes it relative to the templates root.
- **`extend('name')`** depends on what kind of file calls it: a template extends a template (same
  rules as `render()`), an element extends an element, and a layout extends a layout. A leading
  `/` always means a template from the templates root.
- **`Plugin.name`** selects the plugin's paths in all three.

### The controller's directory is not the file's directory

`templatePath` belongs to the request, not the file, so a view file does not say where its own
unprefixed `render('other')` lands. The plan is to use the calling file's own directory:

- For a template at `templates/Movie/index.php`, `render('other')` and `extend('other')` are
  `templates/Movie/other.php`. This is right whenever the template is rendered by its own
  controller, which is nearly always.
- For a cell template, the directory is `cell/<Name>`, which is the cell's `templatePath`.
- For an element or a layout, `render('other')` has no directory to assume, so an unslashed name
  gets no marker there. A `/Dir/name` form still does. `extend()` is unaffected, since an element
  or layout extends its own kind.

The alternative is asking `RenderingControllers` which controllers render the file and using each
one's directory. That is exact for a shared template, but it is an index read per marker and makes
the create path ambiguous, so it is left out unless the simple rule proves wrong in practice.

### Creating an unprefixed name from a plugin's view file

For an unprefixed name the framework looks in the rendering controller's plugin first and then in
the app (`testPluginTemplatePrefersPluginElement`, `testPluginTemplateFallsBackToAppElement`), so a
missing `element('sidebar')` in a plugin's template could rightly be created in either. Which one
is meant is the user's decision: the plugin's own file, or a shared one in the app.

The create popup therefore lists each place as its own entry, with the path spelled out so the
entries can be told apart:

- the plugin's own templates directory, listed first;
- the app's templates directory;
- "Create Custom View File", as now, with the plugin's path filled in.

The app's override directory for the plugin (`templates/plugin/Name/...`) is not offered. It is
for overriding a file the plugin already has, and remains reachable through the custom entry.

The prompt appears only when there is a choice. A view file in the app has one place for an
unprefixed name, since an app template does not reach a plugin unprefixed
(`testAppTemplateDoesNotReachPluginElementUnprefixed`), and a `Plugin.name` prefix names its
plugin, so both keep a single default entry.

This applies to `element()`, `render()` and `extend()` alike. The existing controller markers are
left as they are; a plugin controller's markers could adopt the same prompt later.

## Scope

CakePHP 5 first, then 4, 3 and 2.

### 1. Assumption tests

Done in Session #1. A `ViewToViewResolutionTest` on all four versions, with a row each in the
catalogue:

- `render('other')` from a template renders the controller directory's `other`.
- `render('other')` from a template outside the controller's directory (reached with
  `render('/Shared/outer')`) still resolves in the controller's directory. This pins the limit of
  the approximation above.
- `render('otherView')` from a template is underscored, and `render('Sub/otherView')` is not.
- `extend('parent')` from a template is the controller directory's `parent`, underscored the same
  way, and `extend('/Common/parent')` is from the templates root.
- `extend('parent')` from an element is `element/parent`, and from a layout is `layout/parent`,
  neither underscored.
- `extend('Plugin.parent')` reaches the plugin's file from an app template.
- On CakePHP 2, the same set against `View::extend` and `View::render`. None differ.

### 2. Candidate paths for a call in a view file (`cake/CakeView.kt`)

One function both the marker and goto declaration use, taking the calling file's `ViewFile`, the
method (`element`, `render`, `extend`) and the literal, and returning a `TemplatePathResolution`
or null when the call resolves nowhere (an unslashed `render()` in an element):

- `element`, and `extend` in an element: the existing element paths.
- `extend` in a layout: the same shape under the layout directory.
- `render`, and `extend` in a template or cell template: the template key's directory joined
  with `renderedTemplateName(name)`, or the root for a leading `/`.
- A `Plugin.` prefix narrows to that plugin's template paths, as the element handler does now.

`ElementGotoDeclarationHandler` moves onto it, so the two cannot drift apart.

### 3. `ViewFileLineMarker` (`view/ViewFileLineMarker.kt`)

A `RelatedItemLineMarkerProvider` registered beside `ControllerMethodLineMarker`. It returns
early unless `viewFileOf` recognizes the file, anchors on the `$this` leaf of the call as the
controller markers do, and builds the marker from the step 2 resolution with
`NavigateToViewPopupHandler`. The gutter builder code in
`ControllerMethodLineMarker.relatedItemLineMarkerInfo` (cake icon with targets, or plus with
none) is extracted to a shared function rather than copied.

`createViewActionPopupFromAllViewPaths` offers only `defaultViewPaths.first()` and collapses the
rest by label. It gains a way to list every create location, which the step 2 resolution fills
with the plugin's and the app's paths for an unprefixed name in a plugin's view file, and with
one path otherwise.

The create popup's labels come from `ViewPath.label`. For an element that is the bare name, so
the entry would read "Create sidebar"; the element and layout paths get a label naming the file
("Create element/sidebar.php").

### 4. Goto declaration for `render()` and `extend()` in view files

`TemplateGotoDeclarationHandler.handleRenderCall` falls back to the step 2 resolution when the
file is a view file and not a controller, and gains `extend()` through a new
`ExtendMethodPattern`.

### 5. Keyboard route: a quick fix for a missing view file

The issue's alternative. A `LocalInspectionTool`, "Missing view file", at weak warning level,
reporting the string literal of a call whose resolution has candidates but no existing file, with
a `LocalQuickFix` that creates the default path, or shows the same popup of places when there is
more than one. It covers the view file calls above and the
controller forms the line marker already handles (`render()`, `setTemplate()`, `$this->view`),
so Alt-Enter works in both.

It is its own commit after the markers, since it is the part most likely to produce noise: a file
only a theme or an unconfigured plugin provides would be reported as missing. An action's implicit
template is not reported, because many actions redirect or return a response and never render.

### 6. Tests

`ViewFileLineMarkerTest` on cake5, modelled on `CellMethodLineMarkerTest` (`calculateLineMarkers`
and `gotoRelatedItems`): an existing element, a missing element with the create path it offers, a
plugin-prefixed element, `render()` and `extend()` in a template, `extend()` in an element and a
layout, an unslashed `render()` in an element giving no marker, a ternary, and a missing unprefixed
element in a plugin's template offering both the plugin's path and the app's. Goto declaration
cases for `render()` and `extend()` go in `TemplateGotoDeclarationTest`. Then the same for cake4,
cake3 and cake2, and the inspection's own test with `myFixture.enableInspections`.

## Open questions

- **Is the inspection wanted in this branch?** The issue says "maybe". The markers stand on their
  own, so step 5 can be a follow-up branch if the false positives need more thought.
- **`extend()`** is not in the issue. It is included because it is the more common way for one
  template to name another, and it shares the resolution with `render()`.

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
