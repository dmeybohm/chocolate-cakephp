# Create a cell's missing action with its template

## Goal

Two changes to the create actions of the gutter marker on a `cell()` call:

1. Don't offer "Create Cell..." for a cell whose class exists. A missing template is already
   offered by the marker's create view file entries.
2. When a create view file entry makes the template of an action the cell class lacks, add
   the action method to the class as well, and open the class at the new method rather than
   the template. The user will most likely write the action first, and can go on to the
   template from the method's gutter marker.

Out of scope:

- The `MissingCellInspection` quick fix, which only applies when the class is missing.
- Creating the class from a create view file entry when the class is missing. "Create
  Cell..." does that.

## What exists

- `ViewFileLineMarker` (`view/ViewFileLineMarker.kt`) builds the marker on a `cell()` call. It
  adds `CreateCellAction` when `MissingCell.of(call)?.canCreate == true`, and the create view
  file entries from the call's template resolutions with `createViewActionPopupFromAllViewPaths`
  (`ViewNavigationPopup.kt`). Those are plain `CreateViewFileAction`s: they know only a path.
- `MissingCell.of` returns null when `PhpIndex` finds the class by `cellClassFqn`, so the action
  is left out for an existing class. `test an existing cell class does not offer to create the
  cell` pins that on cake3, cake4 and cake5.
- `CreateCellAction` takes the call when the marker is built, and only checks `MissingCell.of`
  again in `actionPerformed`. It has no `update()`, so once in a popup it is always shown.
- `createMissingCell` (`view/CreateMissingCell.kt`) writes a new class from the `CakePHP
  Cell.php` file template, with the action's parameters from `actionParameters` and `: void`
  when `strictTypes`, and opens it just inside the action's braces with `actionBodyOffset`.
- `cellActions` (`cake/CakeCell.kt`) gives the actions of a cell class, inherited ones
  included.

## Why "Create Cell..." shows for an existing cell

Not yet reproduced: the code already leaves the action out when the class is found. Two
likely causes, to check first:

- A stale marker. A marker built while the class was missing keeps its `CreateCellAction`,
  and nothing hides it once the class exists. The popup still offers it, and choosing it does
  nothing, since `actionPerformed` finds no missing cell.
- A class the lookup misses: `cellClassFqn` builds the FQN from the app namespace setting or
  the plugin's configured namespace, so a class under another namespace is not found.

The fix for the first is an `update()` on `CreateCellAction` that hides it unless
`MissingCell.of(call)?.canCreate == true`. The second would be a lookup bug to fix where it
is, if a reproduction shows it.

## What CakePHP does

Already in the catalogue:

- `testCellWithMissingActionFails`: `cell('Lamp::nope')`, with no `nope()`, throws
  `BadMethodCallException`. So a template alone does not make the call render, and the
  method is needed.
- `testCellWithoutDisplayFailsWhenCalledBare`: the same for a bare name with no `display()`.
- `testCellActionInheritedFromParentCellIsReachable`: an inherited action is reachable, so
  a class that inherits the action needs no method.
- `testCellActionTemplateIsTheUnderscoredActionName`: `cell('Name::showAll')` renders
  `show_all`, so the method is named as the call writes it, and the template as now.
- The data key tests (`testCellDataKeyReachesParameterOfItsName` and the rest): the
  parameters `actionParameters` writes reach the action, as for "Create Cell...".

No new assumption tests are planned. If a reproduction of the first item turns on CakePHP
behaviour, add one for it.

## Plan

1. Reproduce "Create Cell..." on an existing cell. Write a failing test for the cause found.
2. Add `update()` to `CreateCellAction`, hiding it unless the call still names a missing cell
   that can be created. Fix the lookup if that is the cause.
3. A `MissingCellAction`, beside `MissingCell`: a `cell()` call whose class exists but whose
   action is not among `cellActions` of it, with the class, the action name, its parameters
   from `actionParameters`, and whether to write `: void`. Null when the action is not an
   identifier or is a framework method (`isActionName`), as for `MissingCell.canCreate`, or
   when the class file is not in the project.
4. A `CreateCellTemplateAction` for the marker's create view file entries on a `cell()` call.
   It creates the template as `CreateViewFileAction` does, and when the call has a
   `MissingCellAction`, adds the method to the class in the same command and opens the class
   inside the method's braces. Otherwise it opens the template, as now. The custom path entry
   behaves the same.
   - The method goes at the end of the class, made with `PhpPsiElementFactory` and reformatted.
   - Each resolution has its own cell name, and a call with a ternary name has several, so each
     create path keeps the cell name it was made for.
   - The method is checked for again when the action runs, so a stale marker does not add it
     twice.
5. Tests, cake5 first, then cake4 and cake3, in `CellCallLineMarkerTest`:
   - "Create Cell..." is not offered once the class exists, for a marker built before it did.
   - Creating the template of a missing action adds the method and opens it.
   - The method has the parameters of the data array, and `: void` on 4 and 5.
   - A bare name with no `display()` adds `display()`.
   - An existing or inherited action adds no method, and opens the template.
   - An action that is a framework method or not an identifier adds no method.
   - A plugin cell and a nested cell.

## Implementation Progress

### Session #1

Plan only. Read the marker and create code: "Create Cell..." is already left out for a class
`PhpIndex` finds, so the cause in the first item needs a reproduction.
