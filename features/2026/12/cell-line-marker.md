# Line marker on `cell()` calls in view files

## Goal

A view file's `$this->element()` and `$this->render()` calls get a gutter marker that navigates
to the view file they name, or offers to create it. `$this->cell()` calls get none. Add the same
marker to them: navigate to the cell's template, or offer to create it when it is missing.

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
  - `testAppTemplateDoesNotReachPluginCellUnprefixed`,
    `testPluginTemplateDoesNotReachOwnPluginCellUnprefixed`,
    `testPluginTemplateRendersAppCellUnprefixed`: an unprefixed name is always the app's cell,
    whichever template calls it. Unlike elements, the calling file does not matter.

## Existing code to reuse

- `CellMethodPattern` recognises a `cell()` call. `ViewFileLineMarker` already puts markers on
  the `$this` of `element()` and `render()` calls, so the cell marker can be one more branch
  there.
- `parseCellName`, `cellPluginLookupResult` and `allViewPathsFromCellTemplate`
  (`cake/CakeCell.kt`) with `TemplatePathResolution.toFiles` find a cell's template files.
  `CellGotoDeclarationHandler.cellTemplateTargets` already does this for a chained `render()`.
- `ViewFileDataIndexer.indexCellReferences` already names the default template as the
  underscored action, or the chained `render()` names.
- `viewFileGutterMarker` and `AllViewPaths` give the marker and its create actions.

## Plan

1. Kotlin tests first, in a new cake5 `CellCallLineMarkerTest`:
   - `cell('Inventory')` targets `cell/Inventory/display.php`.
   - `cell('Inventory::compact')` targets `compact.php`, and a camelCase action targets the
     underscored file.
   - `cell('Inventory')->render('compact')` targets `compact.php`.
   - A nested cell (`Admin/Report`) targets `cell/Admin/Report/display.php`.
   - A plugin cell (`TestPlugin.Widget`) targets the plugin's template. When the template is
     missing, it offers the plugin path first and then the app path.
   - A missing app template offers `templates/cell/Inventory/display.php`, project-relative.
   - An unknown plugin prefix, and a name that is not a literal, get no marker.
2. Add the `cell` branch to `ViewFileLineMarker`. Take the template names from a chained
   `render()` when there is one. Otherwise use the underscored action, or `display`. Resolve
   the files through `TemplatePathResolution`, as `CellGotoDeclarationHandler` does.
3. Create paths: for an unprefixed cell, the app's templates directory. For a plugin cell, the
   plugin's templates directory first and then the app's, matching the lookup order above
   without the override directory. `allViewPathsFromCellTemplate` gives a path for every
   templates directory, so the create list must be narrowed to these.
4. Put the shared template-name logic in one place, so the marker, the index and go to
   declaration agree.
5. Port the tests to cake4 and cake3. Cake 3 uses `Cell/` and `.ctp`.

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
  written by `ViewFileDataExternalizer`, with the index version bumped. `ViewBuilderCallInfo`
  already knows the containing method's offset, so the indexer only needs its name too.
- Add a lookup to `ViewFileIndexService`: the templates a cell action renders. Find the cell
  class file through `PhpIndex` and `cellClassFqn`, read that file's entries with
  `FileBasedIndex.getFileData`, and keep the keys whose implicit-render entry or `VIEW_BUILDER`
  entry belongs to the action. The marker calls this and never reads the cell class itself.
- A chained `->render('name')` on the call still wins over the action's choice, and needs no
  lookup.

More assumption tests are needed first (CakePHP 3, 4, 5):

- `setTemplate()` in a cell action replaces the underscored action template.
- A chained `->render('name')` wins over a `setTemplate()` in the action. In `Cell::render()`
  the action runs before the explicit template is set, so this is expected, but it should be
  pinned.
- A cell action with no template of its own, and no `setTemplate()`, still renders its
  underscored name. This is already covered by `testCellActionTemplateIsTheUnderscoredActionName`.

If the cell class cannot be found, the marker falls back to the default template.
