# Line marker on `cell()` calls in view files

## Goal

A view file's `$this->element()` and `$this->render()` calls get a gutter marker that navigates
to the view file they name, or offers to create it. `$this->cell()` calls get none. Add the same
marker to them: navigate to the cell's template, or offer to create it when it is missing.

The marker is added in view files only, where the `element()` and `render()` markers are. A
`$this->cell()` call in a `View` subclass such as `AppView` gets none.

Out of scope: creating a missing cell class. Go to declaration on the cell string already
reaches the class and its action method, so the marker targets templates only.

## What CakePHP does

The marker follows what `cell()` renders. Assumption tests in `CellTest` (CakePHP 3, 4 and 5;
cells do not exist in 2):

- New in this branch:
  - `testCellWithoutActionRendersDisplayTemplate`: `cell('Lamp')` renders
    `cell/Lamp/display`.
  - `testCellActionTemplateIsTheUnderscoredActionName`: `cell('Lamp::showAll')` renders
    `cell/Lamp/show_all`, not `showAll`. `CellTrait::cell()` sets the template to
    `Inflector::underscore($action)`.
  - `testNestedCellTemplateIsUnderItsPath`: `cell('Admin/Shelf')` renders
    `cell/Admin/Shelf/display`.
- Already in the catalogue:
  - `testCellRenderNameIsUnderscored`: a chained `->render('viewAll')` renders `view_all`.
  - `testPluginCellRendersTemplateFromPlugin`, `testPluginCellFallsBackToAppTemplate`,
    `testAppOverrideWinsOverPluginCellTemplate`: a plugin cell's template is looked for in the
    app's override directory, then the plugin, then the app.
  - `testAppCellDoesNotReachPluginTemplate`: an app cell's template is looked for in the app
    only, never in a plugin.
  - `testAppTemplateDoesNotReachPluginCellUnprefixed`,
    `testPluginTemplateDoesNotReachOwnPluginCellUnprefixed`,
    `testPluginTemplateRendersAppCellUnprefixed`: an unprefixed name is always the app's cell,
    whichever template calls it. Unlike elements, the calling file does not matter.

## Existing code to reuse

- `CellMethodPattern` recognises a `cell()` call. `ViewFileLineMarker` already puts markers on
  the `$this` of `element()` and `render()` calls, so the cell marker can be one more branch
  there.
- `parseCellName` and `cellClassFqn` (`cake/CakeCell.kt`) read the cell string and name its
  class.
- `TemplateRoots` and `ViewCandidate` (`view/ViewCallResolution.kt`) list the app's, a plugin's
  and the override templates directories in the order the framework looks in them, and give the
  create paths. The `element()` and `render()` markers resolve through them.
- `ViewFileDataIndexer.indexCellReferences` already names the default template as the
  underscored action, or the chained `render()` names.
- `viewFileGutterMarker` and `AllViewPaths` give the marker and its create actions.

Not reused: `TemplatePathResolution` with `allViewPathsFromCellTemplate`, which
`CellGotoDeclarationHandler.cellTemplateTargets` resolves a chained `render()` through. It does
not follow the lookup order above. For a plugin cell it looks only in the plugin's own
directories, so a template in the app's override directory or in the app by fallback is not
found. For an app cell it looks in every templates directory, plugins and themes included, which
`testAppCellDoesNotReachPluginTemplate` says never render.

## Plan

1. Kotlin tests first, in a new cake5 `CellCallLineMarkerTest`:
   - `cell('Inventory')` targets `cell/Inventory/display.php`.
   - `cell('Inventory::compact')` targets `compact.php`, and a camelCase action targets the
     underscored file.
   - `cell('Inventory')->render('compact')` targets `compact.php`.
   - `$cell = $this->cell('Inventory')` followed by `$cell->render('compact')` targets
     `compact.php`.
   - A nested cell (`Admin/Report`) targets `cell/Admin/Report/display.php`.
   - A plugin cell (`TestPlugin.Widget`) targets the plugin's template, the app's override of
     it, and the app's own template when the plugin has none. When the template is missing, it
     offers the plugin path first and then the app path.
   - An app cell does not target a plugin's template of the same path.
   - A missing app template offers `templates/cell/Inventory/display.php`, project-relative.
   - An unknown plugin prefix, and a name that is not a literal, get no marker.

   New fixtures these need: a camelCase action on `InventoryCell` with its underscored
   template, a `WidgetCell` action with no template in the plugin, one with a template only in
   the app, one overridden in the app's override directory, and a plugin template at an app
   cell's path. The `setTemplate()` cases below need an action that calls it.
2. Add a `cellCallResolution` next to `viewCallResolution`, giving a `ViewCallResolution` for a
   cell name and the template keys it renders. A key is a path under a templates directory,
   such as `cell/Inventory/compact`. The candidates, in order:
   - An unprefixed cell: the app's templates directory, then the themes'. See Themes below
     for why the themes come last.
   - A plugin cell: the plugin's override directory in the app, the plugin's templates
     directories, then the app's.
   - An unknown plugin prefix: no resolution. The check is `isKnownPlugin`, which
     `viewCallResolution` uses: the plugin is configured, has a directory where plugins
     conventionally are, or has an override directory in the app. It runs before the action
     lookup, since `cellClassFqn` still names a class for a plugin it does not know.

   The create paths are the app's directory for an unprefixed cell, and the plugin's and then
   the app's for a plugin cell. The override directory is not offered.

   The kind of templates directory comes from the calling file, through
   `templatesDirectoryOfViewFile`. When the calling file is not a view file there is no
   resolution, which is what keeps the marker to view files: `CellMethodPattern` also accepts
   a `cell()` call in a `View` subclass, and the marker provider runs on every PHP file.
3. Add the `cell` branch to `ViewFileLineMarker`. The template keys come from, in order:
   - A `render()` chained on the call, when there is one.
   - `render()` calls on the variable the call is assigned to, by the rule the indexer already
     uses for `isOnlyRenderedThroughVariable`. When the variable is also used any other way,
     the action's templates are added.
   - Otherwise the action's templates, from the lookup in the next section.
4. Put the shared template-name logic in one place, so the marker, the index and go to
   declaration agree. Move `CellGotoDeclarationHandler.cellTemplateTargets` onto
   `cellCallResolution`, which fixes its lookup order for a chained `render()`. This changes
   existing go to declaration behaviour, so it is its own commit, with its own tests in
   `CellRenderGotoDeclarationTest`.
5. Port the tests to cake4 and cake3. Cake 3 uses `Cell/` and `.ctp`.

### Themes

A cell template can come from a theme: `testThemedCellTemplateWinsOverAppCellTemplate` renders
the theme's `cell/Lamp/themed` rather than the app's. So the themes are among an unprefixed
cell's candidates, as they are in `viewCallResolution`. A theme under a plugin cell is not
pinned, and is left out, as `viewCallResolution` leaves it out for a prefixed name.

The themes are listed after the app, which is not the order the framework looks in: the active
theme's template wins over the app's. The plugin does not know which theme is active, if any,
so the app's template is the one that certainly can render and a theme's is one that may. The
marker opens a lone existing candidate directly and lists them when there are several, never
picking one from the list itself, so the order only decides how the list reads. `viewCallResolution` lists the themes after the app for the same
reason, and the two should change together if the themes are ever to come first.

## Templates a cell action chooses

A cell action can choose its template with `$this->viewBuilder()->setTemplate()`, which the cell
action marker already follows. The call marker should follow it too, and should get it from the
index rather than parse the cell class.

The view-file index already has most of this. A cell class is indexed like a controller: each
public action gets an implicit-render entry under its default template
(`cell/Inventory/compact`, with `methodName` set to the action). Each `setTemplate()` call gets a
`VIEW_BUILDER` entry under the template it names. The `VIEW_BUILDER` entry does not say which
action it is in, though: its `methodName` is `setTemplate`, and only its offset ties it to the
action.

So:

- Record the containing action on `VIEW_BUILDER` entries: a new field on `ViewReferenceData`,
  written by `ViewReferenceDataExternalizer`, with the index version bumped. `ViewBuilderCallInfo`
  already knows the containing method's offset, so the indexer only needs its name too.
- Add a lookup to `ViewFileIndexService`: the templates a cell action renders. Find the cell
  class file through `PhpIndex` and `cellClassFqn`, read that file's entries with
  `FileBasedIndex.getFileData`, and keep the keys whose implicit-render entry or `VIEW_BUILDER`
  entry belongs to the action. The marker calls this and never reads the cell class itself.
- A chained `->render('name')` on the call still wins over the action's choice, and needs no
  lookup.

### An action with both templates

The index writes the implicit-render entry for every public action, whether or not the action
calls `setTemplate()`. So for `Lamp::chooses` the lookup gives both `cell/Lamp/chosen` and
`cell/Lamp/chooses`. At runtime only `chosen` renders, but a `setTemplate()` is often inside a
condition, and the index does not say whether this one is. The marker therefore:

- navigates to every one of these that exists, the `setTemplate()` templates first;
- offers to create the `setTemplate()` templates first and the default template last.

### `setTemplatePath()` in an action

`Cell::render()` sets the template path only when the view builder has none, so a
`setTemplatePath()` in the action moves the template out of `cell/Name/`.
`testSetTemplatePathInCellActionMovesCellTemplate`: `setTemplatePath('Gadgets')` with
`setTemplate('moved_cell')` in `Lamp::moved` renders `Gadgets/moved_cell`, not
`cell/Lamp/moved_cell`.

The indexer already combines `setTemplatePath()` with the `setTemplate()` after it into a key
from the templates root. This is why the lookup returns keys rather than template names, and
why `cellCallResolution` takes keys: such a key is looked for in the same directories, in the
same order, as one under `cell/Name/`.

### Known limits

- A `setTemplate()` outside the action, such as in `initialize()` or a private method the
  action calls, is not attributed to the action, so the marker shows the default template.
- A `setTemplatePath()` with no `setTemplate()` after it is not indexed, so the marker shows
  the default template under `cell/Name/`.
- A `setTemplatePath()` after the `setTemplate()` is not applied to it, so the marker shows the
  template under `cell/Name/`. `Cell::render()` uses the path the builder has when it renders,
  whichever call came first.

These two come from `indexViewBuilderCalls`, which applies a path only to the `setTemplate()`
calls after it in the source, rather than working out what the builder holds at the end. The
indexer does the same for controllers, so their markers have the same gaps. The fix is planned
in `features/2026/12/view-builder-template-path.md`, on its own branch.

Assumption tests for this (CakePHP 3, 4, 5):

- `testSetTemplateInCellActionReplacesActionTemplate`: `setTemplate('chosen')` in
  `Lamp::chooses` renders `chosen`, not `chooses`.
- `testCellRenderNameWinsOverSetTemplateInAction`: `cell('Lamp::chooses')->render('explicit')`
  renders `explicit`. `Cell::render()` runs the action before it sets the explicit template.
- An action with no `setTemplate()` renders its underscored name:
  `testCellActionTemplateIsTheUnderscoredActionName`.
- `testSetTemplatePathInCellActionMovesCellTemplate`: see above.

If the cell class cannot be found, the marker falls back to the default template.

## Implementation Progress

### Session #1

Assumption tests only, no plugin code yet. Added to `CellTest` on CakePHP 3, 4 and 5, with their
catalogue rows:

- `testCellWithoutActionRendersDisplayTemplate`
- `testCellActionTemplateIsTheUnderscoredActionName`
- `testNestedCellTemplateIsUnderItsPath`
- `testSetTemplateInCellActionReplacesActionTemplate`
- `testCellRenderNameWinsOverSetTemplateInAction`

All of `CellTest` passes on the three versions (25 tests each).

### Session #2

Plan review. The plan changed in these ways:

- Files resolve through `TemplateRoots` rather than `TemplatePathResolution`, which did not
  follow the pinned lookup order. The chained-`render()` go to declaration moves with it.
- The lookup returns template keys rather than names, to carry `setTemplatePath()`.
- Decided what the marker shows for an action with both a default and a `setTemplate()`
  template, and for a cell rendered through a variable.
- Two assumption tests are still to write before the Kotlin work:
  `testSetTemplatePathInCellActionMovesCellTemplate` and
  `testThemedCellTemplateWinsOverAppCellTemplate`.

### Session #3

Wrote the two assumption tests, on CakePHP 3, 4 and 5, with their catalogue rows. Both passed as
first written, and all of `CellTest` passes on the three versions (27 tests each):

| Test | Result |
|---|---|
| `testSetTemplatePathInCellActionMovesCellTemplate` | `Gadgets/moved_cell`, with a `cell/Lamp/moved_cell` present |
| `testThemedCellTemplateWinsOverAppCellTemplate` | The theme's `cell/Lamp/themed`, with the app's present |

The themes are now among an unprefixed cell's candidates in step 2.

### Session #4

Plan steps 1 to 3 in cake5, with the `setTemplate()` lookup:

- `cellCallResolution` in `view/ViewCallResolution.kt`, sharing the view path and candidate
  building with `viewCallResolution` through `TemplateRootPaths`.
- `CellCallTemplates` (`view/CellCallTemplates.kt`) works out the template keys of a call: a
  chained `render()`, `render()` on the variable the call is assigned to, and the action's
  templates when a use or a nameless `render()` needs them.
- `ViewReferenceData.containingMethod` records the action a `setTemplate()` is in (index
  version 31). `ViewFileIndexService.actionTemplateKeys` reads them from the cell class's index
  entries, and the marker falls back to the default template when it finds none.
- The tests write their cell classes and templates through the test helpers rather than new
  fixture files, so the shared fixtures are unchanged.

Merged `main` for the project-relative create paths (`fix-element-create-path`). The cell
marker builds its paths through the same `TemplateRoot.path()`, so it gets the fix with no
further change. Two cell cases are added to the cake5 `RootLevelViewCallResolutionTest`.

`CellCallLineMarkerTest` passes (21 tests), and so do the cake5 cell, view builder, index and
layout tests (123 tests).

### Session #5

- Step 4: go to declaration on a cell's `render()` in a view file goes through
  `cellCallResolution`, with the key from `cellRenderTemplateKey`, which the marker uses too.
  Three new cake5 tests in `CellRenderGotoDeclarationTest` failed on the old lookup and pass now:
  the override ahead of the plugin's template, the fallback to the app's, and an app cell not
  reaching a plugin's template. Outside a view file, such as in a helper, the old
  `TemplatePathResolution` lookup is kept, since `cellCallResolution` needs the calling view
  file's templates directory.
- Step 5: `CellCallLineMarkerTest` is ported to cake4 and cake3 (21 tests each).

The cake3 port creates a template before loading the cell classes. `cellDirNameFromSourceFile`
names the cell directory in a cell class's index keys from the templates directory it finds
when the class is indexed, and falls back to `cell` when there is none, so a class indexed
before `src/Template` exists gets `cell/...` keys and its action templates miss `Cell/...`.
This predates the branch and is left as it is.

The cake3 and cake4 cell, view builder, index and view marker tests pass (110 tests).
