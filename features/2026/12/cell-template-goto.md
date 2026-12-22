# Goto declaration for template names in cells

## Goal

Go from a template name in a cell class, as in `$this->viewBuilder()->setTemplate('compact')`, to its
template. The gutter marker already does.

It builds on [`unify-template-lookup`](unify-template-lookup.md),
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md) and
[`plugin-controller-slash-names`](plugin-controller-slash-names.md), which have merged.

## What CakePHP does

Pinned in `CellTest`, on 3, 4, 5 and 6 unless it says otherwise:

- A cell's template is under `cell/Name/` (`testSetTemplateInCellActionReplacesActionTemplate`), or
  under the path of a `setTemplatePath()` (`testSetTemplatePathInCellActionMovesCellTemplate`).
- A prefixed name is under the cell's directory in the plugin
  (`testPluginSetTemplateInCellActionIsUnderTheCellDirectoryInThePlugin`). So is a name with a slash,
  prefixed or in a plugin's cell
  (`testPluginSetTemplateNameWithSlashInCellActionIsUnderTheCellDirectoryInThePlugin`,
  `testSetTemplateNameWithSlashInPluginCellActionIsUnderTheCellDirectory`).
- A theme's template wins over the app's and the plugin's
  (`testThemedCellTemplateWinsOverAppCellTemplate`, `testThemedCellTemplateWinsOverPluginCellTemplate`).
- A `$this->render('explicit')` in a cell's own method renders the name as a `setTemplate()` of it
  does (`testRenderInCellMethodRendersTheNameUnderTheCellDirectory`).
- On 3, a `$this->view = 'chosen'` in a cell action does not change its template
  (`testViewPropertyInCellActionDoesNotChangeItsTemplate`). 3 still reads the property, which is
  CakePHP 2's, but a cell takes the template's name first. 4, 5 and 6 do not read it at all, so
  they have no test.

## What the plugin does

`TemplateGotoDeclarationHandler.navigateToViews` looks the names up with `ClassTemplateLookup`, as
the marker and the inspection do, and that knows a cell. But it first asks
`controllerPathFromControllerFile` for a controller, which is null for a class whose name does not
end in `Controller`. So it gives no target in a cell. That check is all that is left to change.

The check is in front of all three kinds of name the handler knows: a `setTemplate()`, a
`$this->render()` and a `$this->view` assignment. Without it each of them gets targets in a cell.

## Plan

### 1. Assumption tests

Written. The existing ones cover a `setTemplate()` of each kind of name. The two added are for the
other two kinds of name the handler would start to answer in a cell:
`testRenderInCellMethodRendersTheNameUnderTheCellDirectory` and
`testViewPropertyInCellActionDoesNotChangeItsTemplate`.

### 2. The handler

Drop the check for a controller from `navigateToViews`. `ClassTemplateLookup.of` already answers
null outside a controller or a cell, and for a cell on CakePHP 2, which has none.

A `$this->render()` in a cell goes to its template after that, as CakePHP renders it.

A `$this->view` assignment names no template in a cell, so it is to keep no target there. It goes
through `navigateToViews` too, so it would get one once the check is gone. Add a check for a
controller to `handleViewFieldAssignment` itself.

### 3. Tests

Cake5 first, then 3, 4 and 6, in a `CellTemplateGotoDeclarationTest`: a name, a name under a
`setTemplatePath()`, a click on that path, a plugin's cell, a nested cell, a prefixed name, a name
with a slash, a theme's template, a `$this->render()`, and no target for a `$this->view` assignment when both the template it names
and the action's own exist.

### 4. Changelog

An "Added" entry under 1.2.0: go to the template from its name in a cell class.

## Out of scope

- **A `$this->view` assignment in a cell, in the marker and the inspection.** Both take it for a
  template name, as they do in a controller, though CakePHP renders the action's template. It has no
  branch yet.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The first three have merged, and
the last three can merge in any order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. `cell-template-goto` (this plan): goto declaration for template names in a cell class.
5. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
6. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.

## Implementation Progress

### Session #1

Merged main, which has the three branches this one builds on, and reviewed the plan against it.

- Step 2 was written before `unify-template-lookup` settled. The handler already uses the shared
  lookup, so the step is now only the check to drop.
- Dropping it reaches a `$this->render()` and a `$this->view` assignment in a cell, which nothing
  pinned. Step 1 has the two assumption tests for them, with their rows in the catalogue. The first
  is on 3, 4, 5 and 6, and they pass.
- The second one was written as "the property replaces the template" for 3, where
  `ViewVarsTrait::createView()` still reads `$view`. It failed: `Cell::render()` takes the
  template's name from the builder before it creates the view. It is on 3 only, as the property
  is CakePHP 2's and later versions never read it.

No plugin code has changed yet.

### Session #2

Implemented steps 2 to 4.

- `navigateToViews` no longer checks for a controller, and `handleViewFieldAssignment` does. Without
  the second check, the test for a `$this->view` assignment fails.
- `CellTemplateGotoDeclarationTest` is on 3, 4, 5 and 6. A theme's template is a target after the app's,
  as the shared lookup keeps the themes last.
