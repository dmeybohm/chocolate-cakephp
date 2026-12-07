# Go to declaration from uses, components and helpers declarations

## Problem

Issue #1 asks for navigation from the `$uses`, `$components` and `$helpers` declarations in
controllers, helpers and components to the classes they name, including when the configuration
names a class other than the one the convention gives.

`ControllerComponentsGotoDeclarationHandler` and the configured member index already do this,
but only `$components` and `$uses` in a CakePHP 2 controller were tested. Writing the missing
tests showed one gap: the strings of a controller's `viewBuilder()` helper calls did not
navigate. On CakePHP 3 and later those calls are how a controller configures its helpers, since
its `$helpers` property is ignored there.

## Plan

1. Test go to declaration on the declaration strings that had no tests:
   - `$helpers` in a helper and `$components` in a component, on every version
   - `$helpers` in a CakePHP 2 controller
   - aliases: an alias named after another helper, a plugin prefixed `className`, a class
     constant `className`, and the strings of a `loadHelper()` call
2. Add a `helper(name, members)` test helper to `BaseTestCase`, as `cell(name, members)` is,
   with a `helperParent` setting for the class a version's helpers extend.
3. Navigate from the view builder's helper calls. The handler required a source method to be
   called on `$this`. It now also accepts:
   - `addHelper('Name', [...])` on the view builder: the name and the `className` option
   - `addHelpers([...])`, `setHelpers([...])` and `helpers([...])` on the view builder: each
     entry's name and its `className` option

   The builder's setters return it, so the call can be any number of calls back in a chain
   from `$this->viewBuilder()`, as the indexer already reads it.

The handler resolves the load it reads at the caret directly, without the index, as it does for
`loadComponent()` and `loadHelper()`.

## Assumption tests

The fix relies on a controller's view builder helpers being the ones its templates get, which
`testControllerHelperReachesItsTemplate` asserts. No new framework behaviour is assumed.

## Known limits

- `$uses` has no fallback to the convention when the index has no answer, as `$components` and
  `$helpers` have.
- A CakePHP 2 shell's `$tasks` is not a source.
- CakePHP 3 has no `ViewBuilder::addHelper()`, so its tests cover `setHelpers()` and
  `helpers()` only.

## Implementation Progress

### Session #1

- Added the declaration string tests for `$helpers` and `$components` on CakePHP 2 to 6.
- Added `helper()` and `helperParent` to `BaseTestCase` and used them in the new tests.
- Added the alias tests, and the view builder handling with its tests.
