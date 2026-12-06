# Create a cell's missing action with its template

## Goal

Three changes around a `cell()` call whose class exists:

1. Don't offer "Create Cell..." for a cell whose class exists. A missing template is already
   offered by the marker's create view file entries.
2. When a create view file entry makes the template of an action the cell class lacks, add
   the action method to the class as well, and open the class at the new method rather than
   the template. The user will most likely write the action first, and can go on to the
   template from the method's gutter marker.
3. Offer to add the missing action when its template already exists too. Nothing creates a
   template then, so the second change never runs, and the call still fails. The action is
   reported by an inspection with a quick fix, and offered as a create action of the marker.

Out of scope:

- The `MissingCellInspection` quick fix, which only applies when the class is missing.
- Creating the class from a create view file entry when the class is missing. "Create
  Cell..." does that.

## What exists

- `ViewFileLineMarker` (`view/ViewFileLineMarker.kt`) builds the marker on a `cell()` call. It
  adds `CreateCellAction` when `MissingCell.of(call)?.canCreate == true`, and the create view
  file entries from the call's template resolutions with `createViewActionPopupFromAllViewPaths`
  (`ViewNavigationPopup.kt`). Those are plain `CreateViewFileAction`s: they know only a path.
- The marker navigates to the templates when any exist, and shows the create entries on a
  plain click only when none do. With a template, they are behind Ctrl-click, and creating a
  file that exists ends in "File already exists".
- `MissingCell.of` returns null when `PhpIndex` finds the class by `cellClassFqn`, so the action
  is left out for an existing class. `test an existing cell class does not offer to create the
  cell` pins that on cake3, cake4 and cake5. It reads the create actions as the marker was
  built, so it says nothing about a marker built before the class existed.
- `CreateCellAction` takes the call when the marker is built, and only checks `MissingCell.of`
  again in `actionPerformed`. It had no `update()`, so once in a popup it was always shown.
- `createMissingCell` (`view/CreateMissingCell.kt`) writes a new class from the `CakePHP
  Cell.php` file template, with the action's parameters from `actionParameters` and `: void`
  when `strictTypes`, and opens it just inside the action's braces with `actionBodyOffset`.
  `strictTypes` is whether the templates directory of the calling file is not a CakePHP 3 one.
- `MissingCellInspection` reports a `cell()` call whose class is missing on the name literal,
  with `CreateCellQuickFix` when the cell can be created and no fix otherwise.
- `cellActions` (`cake/CakeCell.kt`) gives the actions of a cell class, inherited ones
  included: its public, non-static methods that are not framework methods.

## Why "Create Cell..." shows for an existing cell

Not yet reproduced: the code already leaves the action out when the class is found. Two
likely causes, to check first:

- A stale marker. A marker built while the class was missing keeps its `CreateCellAction`,
  and nothing hides it once the class exists. The popup still offers it, and choosing it does
  nothing, since `actionPerformed` finds no missing cell.
- A class the lookup misses: `cellClassFqn` builds the FQN from the app namespace setting or
  the plugin's configured namespace, so a class under another namespace is not found.

The fix for the first is an `update()` on `CreateCellAction` that hides it unless
`MissingCell.of(call)?.canCreate == true`. `MissingCell.of` reads the PHP index and the file
system, so the action updates on `ActionUpdateThread.BGT`, as
`ToggleBetweenControllerAndViewAction` does, not on the EDT. The second would be a lookup bug
to fix where it is, if a reproduction shows it.

The `update()` is harmless either way, but until a reproduction there is nothing to show it
is the fix for what was seen.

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

Added for the inspection, on a `HoodedCell` with a protected, a private and a static method:

- `testCellStaticMethodIsAnAction`: a static method is an action on every version.
- `testCellProtectedMethodIsAnAction` and `testCellPrivateMethodIsAnAction` (4, 5), and
  `testCellProtectedMethodIsNotAnAction` and `testCellPrivateMethodIsNotAnAction` (3): the
  action is invoked by reflection on every version, which reaches a method that is not
  public on PHP 8.1 and later. So it renders on the PHP 8.3 the tests run 4 and 5 on, and
  throws the `BadMethodCallException` of a missing method on the PHP 7.4 they run 3 on. The
  difference is the PHP version, not the CakePHP one.

So a method of the action's name is never a missing action, whatever its visibility: on a
current PHP the call renders, and on an older one the fix is to make the method public, not
to add one. The inspection does not report it. A call that fails for that reason on PHP 8.0
or earlier goes unreported, which is accepted.

If a reproduction of "Create Cell..." on an existing cell turns on CakePHP behaviour, add an
assumption test for it too.

## Design

### The missing action

`MissingCellAction` (`view/MissingCellAction.kt`), beside `MissingCell`: the action a `cell()`
call names for one cell name, when the class exists without it.

- The class is the single class `PhpIndex` finds by `cellClassFqn`. With none, the cell is
  missing rather than its action. With several, the plugin cannot tell which to add to.
- The action is missing when the class has no method of that name, compared without case,
  whatever its visibility and whether or not it is static, and inherited ones included. This
  is wider than "not among `cellActions`" on purpose: adding a method beside a protected or
  static one of the same name would not compile.
- It is not a missing action when the class's parents do not reach `\Cake\View\Cell`, since a
  parent the plugin cannot resolve may define the action.
- `canCreate`, as for `MissingCell`: the action is a PHP identifier and not a framework method
  (`isActionName`), and the class's file is writable and in the project's content.
- It carries the parameters from `actionParameters` and whether to write `: void`. The
  `: void` rule is the one "Create Cell..." uses, moved into a function both call, so the two
  creators agree.

### Adding the method

`addMissingCellAction` adds the method at the end of the class with `PhpPsiElementFactory`,
reformats it, and returns where to open: just inside the method's braces
(`methodBodyOffset`, shared with `createMissingCell`). The missing action is worked out again
when each action runs, so a stale marker or problem does not add the method twice.

It is reached three ways:

- **With a template.** `CreateViewFileAction` takes a `ViewFileCreatedHandler`, passed down
  from `viewFileGutterMarker` through `NavigateToViewPopupHandler` and
  `createViewActionPopupFromAllViewPaths`. It is called in the command that created the file,
  and returns where to open in place of the file. `CreateMissingCellActionHandler` implements
  it for a `cell()` call. A callback rather than a `CreateCellTemplateAction` subclass, since
  the entries are built in one place for every marker, and only what happens after the file
  is created differs.
  - Each resolution has its own cell name, and a call with a ternary name has several, so the
    handler keeps the cell name each create path was made for.
  - The custom path entry is looked up by the path it offers rather than the one typed, so it
    adds the method too.
  - The method is added only when the template was created. When the action exists, or
    cannot be created, the template opens, as before.
- **From the marker.** A `CreateCellActionMethodAction`, "Create Action 'name'...", among the
  marker's create actions, one for each cell name of the call with a missing action that can
  be created. It is ahead of the create view file entries, as "Create Cell..." is, and the two
  never show for the same cell name. It hides itself in `update()` once the action exists, on
  `ActionUpdateThread.BGT`.
- **From the inspection.** `MissingCellActionInspection` (`CakePHPMissingCellAction`) reports
  the name literal of a call with a missing action: "Cell action 'InventoryCell::summary()'
  not found". Its quick fix, `CreateCellActionQuickFix`, shows when the action can be created.
  As for `MissingCellInspection`, only a call with a literal name is reported.

The marker action and the quick fix add the method alone and open it. They do not create the
template: a template can go in more than one place, such as the app's override of a plugin's,
and the marker's create view file entries are where that choice is made.

## Plan

1. Reproduce "Create Cell..." on an existing cell. Write a failing test for the cause found.
2. `update()` on `CreateCellAction`, hiding it unless the call still names a missing cell
   that can be created, on `ActionUpdateThread.BGT`. Fix the lookup if that is the cause.
3. The assumption tests for a protected, a private and a static action, with their
   catalogue rows. Done in session #4.
4. `MissingCellAction` as in the design, with the shared `: void` rule.
5. `addMissingCellAction`, and the `ViewFileCreatedHandler` on the create view file entries.
6. `CreateCellActionMethodAction` on the marker.
7. `MissingCellActionInspection` and its quick fix, registered in `plugin.xml` with a
   description in `inspectionDescriptions`.
8. Tests, cake5 first, then cake4 and cake3.

   In `CellCallLineMarkerTest`:
   - "Create Cell..." is not offered once the class exists, for a marker built before it did.
   - Creating the template of a missing action adds the method and opens it.
   - The method has the parameters of the data array, and `: void` on 4 and 5.
   - The method is separated from the one before it by a blank line.
   - One undo removes both the template and the method.
   - A bare name with no `display()` adds `display()`.
   - An existing or inherited action adds no method, and opens the template.
   - A protected, private or static method of the action's name adds no method.
   - An action that is a framework method or not an identifier adds no method.
   - The custom path entry adds the method.
   - A plugin cell and a nested cell.
   - A missing action whose template exists offers "Create Action...", and it adds the method
     without touching the template.
   - "Create Action..." is not offered for a missing class, or an existing action.

   In a new `MissingCellActionInspectionTest`:
   - A missing action is highlighted, with and without its template.
   - An existing, inherited, protected, private or static action is not, nor a missing class.
   - A class whose parent cannot be resolved is not highlighted.
   - The fix adds the method and opens it.
   - An action that is not an identifier, or a class outside the project, is highlighted
     without a fix.
9. A changelog entry.

## Implementation Progress

### Session #1

Plan only. Read the marker and create code: "Create Cell..." is already left out for a class
`PhpIndex` finds, so the cause in the first item needs a reproduction.

### Session #2

A work in progress commit, not compiled and with no tests:

- `update()` on `CreateCellAction`, still on the EDT, and without the reproduction of step 1.
- `MissingCellAction` and `addMissingCellAction`. The action is null rather than carrying
  `canCreate`, it does not check that the parents reach `\Cake\View\Cell`, and it takes
  `: void` from `settings.cakeMajorVersion` rather than the rule "Create Cell..." uses.
- The `ViewFileCreatedHandler` on the create view file entries, with
  `CreateMissingCellActionHandler`.

### Session #3

Reviewed the plan against that commit, and revised it:

- Brought a missing action whose template exists into scope, with the marker action and the
  inspection. The plan had tied adding the method to creating a template, which left that
  case with nothing offered.
- Replaced the planned `CreateCellTemplateAction` with the callback the commit uses.
- Changed "not among `cellActions`" to no method of that name at all, as the commit has it.
- Moved the `update()` to a background thread, and named one rule for `: void`.
- Added the assumption tests for a protected and a static action, and tests for the blank
  line, undo, the custom path entry and the same-named method.

No code changed in this session.

### Session #4

Wrote the assumption tests the inspection depends on, rather than leaving its expectations
conditional on them: a protected, a private and a static cell method, on a new `HoodedCell`
fixture for each version. A method of the action's name renders on PHP 8.1 and later whatever
its visibility, so the rule that only a class with no such method has a missing action
stands, and the plan's tests for it are no longer provisional.

### Session #5

Implemented the plan, with tests on cake5, cake4 and cake3.

- "Create Cell..." on an existing cell: reproduced as a stale marker. A `CreateCellAction` built
  while the class was missing still showed once the class existed. Its `update()` now hides it,
  on `ActionUpdateThread.BGT`, and `test create cell is not offered once the class exists for a
  marker built before it did` pins that. The lookup cause was not reproduced, and is left
  unchanged.
- `MissingCellAction` carries `canCreate` rather than being null when the action cannot be
  added, skips a class whose parents do not reach `\Cake\View\Cell`, and takes `: void` from
  `cellStrictTypes`, the rule "Create Cell..." now uses too. `cellCallTemplatesDir` is the
  templates directory both work from. A second `of(call)` reads a literal cell name, for the
  inspection.
- `addMissingCellAction` unblocks the document after adding the method, then reformats from the
  whitespace before it, so the method has a blank line before it. Reformatting before the
  document was unblocked failed with "Document is locked by write PSI operations".
- `CreateCellActionMethodAction` on the marker, `MissingCellActionInspection`
  (`CakePHPMissingCellAction`) with `CreateCellActionQuickFix`, and `createMissingCellAction`
  that both run in one write command.
- One undo removes both the template and the method, as the plan wanted.

The cake4 and cake3 marker tests leave out the nested cell, which only the cake5 class loads.
The inspection test reads "a class outside the project" as a read-only class file, which the
same `canCreate` check refuses.

### Session #6

From review: `CellTrait::cell()` takes an action only when the name splits on `::` into exactly
two parts, on 3, 4 and 5, so `Inventory::` invokes an empty action and
`Inventory::compact::extra` invokes `display`. `parseCellName` reads both differently. Rather
than model these forms, the inspection skips a literal with an empty action or a second `::`.
That removes the false warning, and leaves `Inventory::` unreported, which is accepted: it is a
malformed name, not an action to add. Read from the pinned source, which the plugin no longer
relies on, so no assumption test was added.

The gutter icon read `cell('Lamp::')` as `display` too, offering "Create Action 'display'..."
and adding `display()` with a created template, since it passes the parsed name to
`MissingCellAction.of(call, cellName)`. The parsed name cannot tell an empty action from none,
so the check is `namesItsAction`, on the name as written, used by the inspection and by the
marker before it offers to add an action. The marker's navigation and create view file entries
are unchanged.
