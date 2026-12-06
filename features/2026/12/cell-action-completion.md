# Complete a cell's actions with its name

## Goal

Completion in `$this->cell('<caret>')` offers each cell by name, and offers its actions only
after the name and `::` have been typed. So reaching `Foobar::custom_view` takes two
completions, and `Foobar` is offered even when `FoobarCell` has no `display()`, which the
bare name calls.

Change the first list so that it offers what each cell can be called with:

- `Foobar`, when `FoobarCell` has a `display` action.
- `Foobar::custom_view` for each of its other actions.
- The same for plugin cells, `Plugin.Name` and `Plugin.Name::action`, and nested ones,
  `Admin/Report::action`.

Completion after `Name::` stays as it is.

Also complete the keys of the data argument on CakePHP 5: in
`$this->cell('Foobar::custom_view', ['<caret>'])`, offer the names of the parameters of
`custom_view()`.

Out of scope:

- Completing the values of the data argument.
- Cells reached through an unconfigured plugin, which the name list does not offer today.

## What exists

`CellCompletionContributor` (`view/CellCompletionContributor.kt`), from the `cell-support`
feature:

- Without `::` in the prefix, it offers a name for each subclass of `Cake\View\Cell` under the
  app's or a configured plugin's `View\Cell` namespace, with `cellNameFromClassFqn`.
- With `::`, it looks the class up by `cellClassFqn` and offers `Name::method` for each of its
  methods that `isActionMethod(method, ActionOwnerKind.Cell)` accepts and that is not static.
  It reads `PhpClass.methods`, which includes inherited methods, so an action declared on a
  parent cell is offered already.

Its only test is `CellCompletionTest` in `cake5`. The `cake3` and `cake4` fixtures have
`InventoryCell` and the plugin's `WidgetCell`, but no nested `Admin/ReportCell`. On every
version `WidgetCell` and `ReportCell` have `display()` alone, and other cell tests share them.

For the data keys:

- `actionParameters` in `view/MissingCell.kt`, from `create-missing-cell`, reads the data
  array the other way: it turns its keys and values into the parameters of a new action.
- `RouteTargetKeyCompletionContributor` completes array keys, and writes ` => ` after a key
  completed where only the key was written.
- `Settings.cakeMajorVersion` is the version composer.json allows, or else the configured
  one, which defaults to 5. The route code already branches on it.
- The cake5 fixture has one action with a parameter, `InventoryCell::compact(int $limit = 5)`.

## What CakePHP does

`CellTrait::cell()` splits the name at `::`, and calls `display` when there is no action.

Already in the catalogue:

- `testCellWithoutActionRendersDisplayTemplate`: `cell('Name')` calls `display`.
- `testCellWithMissingActionFails`: `cell('Lamp::nope')`, with no `nope()`, throws
  `BadMethodCallException`.
- `testFrameworkCellPublicMethodNames`: the framework's public cell methods. `isActionName`
  leaves them out.
- `testCellInvokesAFrameworkMethodNamedAsItsAction`: CakePHP has no such check, so
  `cell('Lamp::initialize')` runs. They are still not offered, as nobody means to call them.
- `testCellDataKeyReachesParameterOfItsName` (5) and
  `testCellDataKeyReachesFirstParameterByPosition` (3, 4): a keyed value reaches the parameter
  of its name on 5, and the first parameter by position on 3 and 4.
- `testCellDataKeyWithoutParameterOfItsNameFails` (5) and
  `testCellDataKeyIsDroppedSoNeedsNoParameter` (3, 4): a key that is no parameter's name
  fails on 5, and is dropped on 3 and 4.
- `testCellDataKeyReachesVariadicParameterUnderItsKey` (5) and
  `testCellDataKeyReachesVariadicParameterWithoutItsKey` (3, 4): a variadic action takes any
  keys.

Written for this feature, on CakePHP 3, 4 and 5:

- `testCellWithoutDisplayFailsWhenCalledBare`: `cell('Framed')`, a cell with actions but no
  `display()`, throws `BadMethodCallException`. This is why the bare name needs `display`.
- `testCellActionInheritedFromParentCellIsReachable`: `cell('Sconce::own')` runs `own()`
  declared on its parent `LampCell`, and renders `cell/Sconce/own`, from the child's
  directory. So inherited actions are offered, in the `::` branch as today and in the name
  list.

## Plan

1. The assumption tests above, with their catalogue rows.
2. A function giving the actions of a cell class: its public, non-static methods, inherited
   ones included, that `isActionMethod` accepts. The `::`
   branch uses it too, so the two lists agree on what an action is.
3. In the name list, for each cell, offer the bare name when `display` is among its actions,
   and `Name::action` for each other action. Action names are written as the method
   declares them, since `Cell` calls the method by name and PHP ignores its case.
4. The lookup elements: a name gets the class icon and the class FQN as type text, as now. An
   action gets the method icon, the full `Name::action` as its text so it matches the prefix
   typed so far, and the class name as type text.
5. Tests, cake5 first, then cake4 and cake3, with the `completionsInView` helpers:
   - A cell with `display` and another action offers `Name` and `Name::action`.
   - A cell without `display` offers only `Name::action` entries.
   - Framework methods (`initialize`, `render`) and static methods are not offered.
   - Plugin and nested cells offer `Plugin.Name::action` and `Admin/Report::action`.
   - Typing part of an action, such as `Inventory::com`, still completes through the `::`
     branch.
   - An inherited action is offered, and `display` inherited from a parent cell makes the
     bare name offered.
6. Fixtures:
   - A second action on `WidgetCell` and on `ReportCell`, which the tests of
     `Plugin.Name::action` and `Admin/Report::action` need. It is not named `summary`, which
     `CellRenderGotoDeclarationTest` uses as a template with no action.
   - `test plugin cell names are completed after the plugin prefix` relies on
     `TestPlugin.Widget` being the only candidate, which the IDE inserts. With a second action
     there are two, so it changes to check the list.
   - Nested cell fixtures for `cake3` and `cake4`.
7. The data keys, in a `CellDataKeyCompletionContributor`:
   - It runs in a string literal that is a key, or a value with no key yet, of an array
     literal that is the second argument of a `cell()` call `CellMethodPattern` accepts.
   - It finds the method from the first argument, with `parseCellName`, `cellClassFqn` and
     `actionOrDefault`, and offers the name of each of its parameters without the `$`, with
     the parameter's type as type text.
   - It leaves out a variadic parameter, the parameters the array already has keys for, and
     the leading parameters that positional values before the caret fill.
   - It offers nothing when the first argument is not a plain string, or the method is not
     found.
   - It writes ` => ` after the key when none follows, as `RouteTargetKeyCompletionContributor`
     does.
   - It offers the keys only when `settings.cakeMajorVersion >= 5`. They are named arguments
     on CakePHP 5. On 3 and 4 the keys are dropped and the values go by position, so a key
     there says nothing CakePHP reads.
8. Tests for the data keys on cake5, with a fixture action that has more than one
   parameter, and one test each on cake4 and cake3 that no keys are offered:
   - An action's parameters are offered as keys, and a completed key gets ` => `.
   - A parameter that already has a key is not offered again.
   - A positional value before the caret removes the first parameter.
   - A bare name offers the parameters of `display`.
   - Plugin and nested cells.
   - A variadic parameter, a missing action and a non-literal name offer nothing.

## Implementation Progress

### Session #1

Plan only. Found that completion already offers names, and actions after `::`, so this
feature changes the first list rather than adding a contributor.

### Session #2

Still plan only. Checked the plan against `main`:

- `CellCompletionTest` exists for `cake5` only, and `cake3` and `cake4` lack the nested cell
  fixture.
- The `::` branch already offers inherited actions.
- CakePHP runs a framework method named as an action, so leaving those out is the plugin's
  choice and not the framework's rule.

Added completion of the data argument's keys, which the first plan left out of scope. The
assumption tests it relies on were pinned for `create-missing-cell`. It is for CakePHP 5
only, told by `Settings.cakeMajorVersion`.

### Session #3

Wrote the two assumption tests, with a `SconceCell` that extends `LampCell` and adds nothing.
Both passed as first written on CakePHP 3, 4 and 5, so the plan stands: the bare name needs
`display`, and inherited actions are offered.

### Session #4

From a review of the plan: the plugin and nested cell fixtures have `display()` alone, so the
plan now adds an action to each, and updates the plugin-prefix test that relied on a single
candidate.

### Session #5

Implemented the plan:

- `cellActions` in `cake/CakeCell.kt` gives a cell class's actions. Both lists of
  `CellCompletionContributor` use it.
- The name list offers the bare name when `display` is among the actions, and `Name::action`
  for each other one, with the method icon and the declaring class as type text. The `::`
  branch still shows only the method name.
- `CellDataKeyCompletionContributor` completes the data keys on CakePHP 5. Its type text is
  the parameter's type declaration as written, since `declaredType` came back qualified with
  the class's namespace for `int`.
- Fixtures: `featured()` on each `WidgetCell`, with three parameters on cake5, `monthly()` on
  each `Admin/ReportCell`, and `Admin/ReportCell` for cake3 and cake4.
- Tests: `CellCompletionTest` on cake3, cake4 and cake5, and `CellDataKeyCompletionTest` on
  cake5. The cake3 and cake4 tests check that no data keys are offered there.

With an empty prefix the IDE showed a popup for the single key of `Admin/Report::monthly`
rather than inserting it, so that test checks the list instead.
