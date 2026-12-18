# Goto declaration for template names in cells

## Goal

Go from a template name in a cell class, as in `$this->viewBuilder()->setTemplate('compact')`, to its
template. The gutter marker already does.

It builds on [`unify-template-lookup`](unify-template-lookup.md) and
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md), and is to merge
after them.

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

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. `cell-template-goto` (this plan): goto declaration for template names in a cell class.
6. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
7. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.
