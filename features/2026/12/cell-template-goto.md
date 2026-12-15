# Goto declaration for template names in cells

## Goal

Go from a template name in a cell class, as in `$this->viewBuilder()->setTemplate('compact')`, to its
template. The gutter marker already does.

It builds on `unify-template-lookup` and `plugin-prefixed-controller-templates`, whose plans are in
this directory, and is to merge after them.

## What CakePHP does

Pinned in `CellTest`: a cell's template is under `cell/Name/`
(`testSetTemplateInCellActionReplacesActionTemplate`), or under the path of a `setTemplatePath()`
(`testSetTemplatePathInCellActionMovesCellTemplate`). A prefixed name is under the cell's directory
in the plugin (`testPluginSetTemplateInCellActionIsUnderTheCellDirectoryInThePlugin`).

## What the plugin does

`TemplateGotoDeclarationHandler.navigateToViews` gets the directory from
`controllerPathFromControllerFile`, which is null for a class whose name does not end in
`Controller`. So it gives no target in a cell. `ControllerMethodLineMarker` and the inspection use
`viewOwnerPathFromFile`, which knows both.

## Plan

### 1. Assumption tests

None needed. The existing ones cover each kind of name.

### 2. The handler

After `unify-template-lookup`, goto declaration looks names up from a context, as the marker does. The
marker's comes from `viewOwnerPathFromFile`, which knows a cell, and the handler's is still for a
controller only. Build both in the same way, and drop the check for a controller. CakePHP 2 has no
cells, and the function already answers null for one there.

### 3. Tests

Cake5 first, then 3, 4 and 6: a name, a name under a `setTemplatePath()`, a click on that path, a
plugin's cell, a nested cell and a prefixed name.

### 4. Changelog

An "Added" entry under 1.2.0: go to the template from its name in a cell class.
