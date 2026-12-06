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

Out of scope:

- Completing the data argument, `cell('Foobar', [...])`.
- Cells reached through an unconfigured plugin, which the name list does not offer today.

## What exists

`CellCompletionContributor` (`view/CellCompletionContributor.kt`), from the `cell-support`
feature:

- Without `::` in the prefix, it offers a name for each subclass of `Cake\View\Cell` under the
  app's or a configured plugin's `View\Cell` namespace, with `cellNameFromClassFqn`.
- With `::`, it looks the class up by `cellClassFqn` and offers `Name::method` for each of its
  methods that `isActionMethod(method, ActionOwnerKind.Cell)` accepts and that is not static.

Its tests are `CellCompletionTest` in `cake3`, `cake4` and `cake5`.

## What CakePHP does

`CellTrait::cell()` splits the name at `::`, and calls `display` when there is no action.

Already in the catalogue:

- `testCellWithoutActionRendersDisplayTemplate`: `cell('Name')` calls `display`.
- `testCellWithMissingActionFails`: `cell('Lamp::nope')`, with no `nope()`, throws
  `BadMethodCallException`.
- `testFrameworkCellPublicMethodNames`: the framework's public cell methods, which are not
  actions.

To write first, on CakePHP 3, 4 and 5:

- `testCellWithoutDisplayFailsWhenCalledBare`: `cell('Name')` on a cell with actions but no
  `display()` throws `BadMethodCallException`. This is why the bare name needs `display`.
- `testCellActionInheritedFromParentCellIsReachable`: `cell('Child::shared')` runs `shared()`
  declared on an app parent cell. This decides whether inherited actions are offered.

## Plan

1. The assumption tests above, with their catalogue rows.
2. A function giving the actions of a cell class: its public, non-static methods, inherited
   ones included if the assumption test says so, that `isActionMethod` accepts. The `::`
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
   - An inherited action, depending on the assumption test.

## Implementation Progress

### Session #1

Plan only. Found that completion already offers names, and actions after `::`, so this
feature changes the first list rather than adding a contributor.
