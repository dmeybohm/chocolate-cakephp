# Index the template a view builder ends up with

## Problem

`ViewFileDataIndexer.indexViewBuilderCalls` reads the `setTemplatePath()` and `setTemplate()`
calls in a method in source order. It applies a path only to the `setTemplate()` calls that come
after it, and it does not index a path at all unless a `setTemplate()` follows it. Rendering does
not work that way: it uses the path and template the builder holds when the method has finished,
whichever call came first.

Four cases are indexed wrongly:

| Calls in the action | Renders | Indexed as |
|---|---|---|
| `setTemplatePath('Gadgets')` alone | `Gadgets/<action>` | `<default dir>/<action>` |
| `setTemplate('x')`, then `setTemplatePath('Gadgets')` | `Gadgets/x` | `<default dir>/x` |
| `setTemplatePath('Gadgets')`, then `render('x')` in a controller | `Gadgets/x` | `<default dir>/x` |
| `setTemplatePath('Gadgets')`, then `setTemplate('x')` in a branch | `Gadgets/x` or `Gadgets/<action>` | `Gadgets/x` only |

`<default dir>` is `cell/Name/` in a cell and the controller's template directory in a
controller. The indexer handles both the same way, so the gutter markers of both have the gaps.
It came up in the review of #344 (the `cell()` call marker), whose plan lists it under "Known
limits" (`features/2026/12/cell-line-marker.md`).

The index is not the only place. The PSI side walks the calls in source order the same way,
in four places:

| Where | Used by |
|---|---|
| `actionNamesFromControllerMethod` in `CakeController.kt` | The controller and cell action markers |
| `actionNamesBySetTemplateCall` in `CakeController.kt` | The marker on a `setTemplate()` call |
| `actionNamesFromRenderCall` in `CakeController.kt` | The marker on a `render()` call. It does not look at the builder's path at all |
| `handleRenderCall` and `getTemplatePathsPreceding` in `TemplateGotoDeclarationHandler.kt` | Go to declaration on a `render()` or `setTemplate()` name. The first ignores the path, the second takes only the closest path before the name |

The `cell()` call marker reads the index, through `ViewFileIndexService.actionTemplateKeys`.

The PSI collector also loses paths. `findViewBuilderCalls` skips a `setTemplatePath()` that is
chained with a `setTemplate()` and folds it into that call's name, so in
`setTemplatePath('A')->setTemplate('x'); setTemplate('y');` the path `A` is not there to apply
to `y`. The indexer's collector returns each call of a chain separately and does not have this
problem.

## What CakePHP does

From the pinned CakePHP 5 source:

- `Cell::render()` runs the action, applies a `render()` template, then sets the
  `cell/Name` path only if the builder has no path yet, and renders `getTemplate()`. The
  template starts as the underscored action, set by `CellTrait::cell()`.
- `Controller::render()` sets the controller's path only if the builder has no path, then
  falls back to the action name when the builder has no template.

So the path is whatever the last `setTemplatePath()` set, and the template is whatever the last
`setTemplate()` set, or the default.

Already pinned: `testSetTemplatePathInCellActionMovesCellTemplate` (path, then template, in a
cell) and `testBuilderSetTemplateAfterSetTemplatePathIsUnderscored`.

Assumption tests for this, on CakePHP 3, 4 and 5. All seven passed as first written:

| Test | Class | Pins |
|---|---|---|
| `testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt` | `CellTest` | `setTemplatePath('Gadgets')` alone in `Lamp::pathOnly` renders `Gadgets/path_only` |
| `testSetTemplatePathAfterSetTemplateInCellActionStillApplies` | `CellTest` | `setTemplate('moved_cell')`, then `setTemplatePath('Gadgets')`, in `Lamp::pathAfter` renders `Gadgets/moved_cell` |
| `testBuilderSetTemplatePathAloneRendersActionTemplateUnderIt` | `TemplateResolutionTest` | `setTemplatePath('Gadgets')` alone in `Widgets::builderPathOnly` renders `Gadgets/builder_path_only` |
| `testBuilderSetTemplatePathAfterSetTemplateStillApplies` | `TemplateResolutionTest` | `setTemplate('viewAll')`, then `setTemplatePath('Gadgets')`, renders `Gadgets/view_all` |
| `testRenderNameAfterSetTemplatePathIsUnderThatPath` | `TemplateResolutionTest` | `setTemplatePath('Gadgets')`, then `render('viewAll')`, renders `Gadgets/view_all` |
| `testSetTemplatePathWithUntakenSetTemplateInCellActionRendersActionTemplateUnderIt` | `CellTest` | `setTemplatePath('Gadgets')`, then a `setTemplate()` in a branch not taken, in `Lamp::pathConditional` renders `Gadgets/path_conditional` |
| `testBuilderSetTemplatePathWithUntakenSetTemplateRendersActionTemplateUnderIt` | `TemplateResolutionTest` | The same in `Widgets::builderPathConditional` renders `Gadgets/builder_path_conditional` |

Each has a decoy template of the same name in the default directory, so a failure would name
what rendered instead.

They settle three things the first draft left open:

- The default template under a custom path is the underscored action name, in a cell and in a
  controller.
- A controller's `render('name')` resolves under the builder's path, so `indexRenderCalls` and
  the PSI side's `render()` handling have the same gap. It has the same cause and the same fix,
  so it is fixed here.
- A `setTemplate()` in the action does not rule out the action's default name under the path:
  when its branch is not taken, the default name renders there. So the default name under each
  path is always a candidate, not only when the action names no template.

## Plan

1. Write the assumption tests above. Done.
2. Kotlin tests first, in cake5, for each case in a cell and a controller: the index keys, the
   cell action and controller action markers, the `setTemplate()` and `render()` call markers,
   go to declaration on both names, and the `cell()` call marker.
   Each of `setTemplate()` and `render()` also gets a cross-action test: a path in one action
   does not move a template named in another, in the index keys or on the PSI side.
3. Work out per method the paths and templates the builder can end with, instead of applying
   each path only to the templates after it:
   - The paths are the values of every `setTemplatePath()` in the method, chained or not. With
     none, everything stays relative to the default directory, as now.
   - The templates are the values of every `setTemplate()` and, in a controller, every
     `render('name')`, and the underscored action name. The action name is always one of them,
     because the index cannot tell whether a call that names a template is in a branch.
   - Combine every path with every template.
   - A name with a slash or a `Plugin.` prefix keeps its present handling. Whether the
     builder's path applies to those is not pinned, so they are left alone.
   - The action name under a path is added only for a method that renders by default: a public
     method that is not one of the framework's own, the test `indexImplicitRender` already
     applies. A path set in `initialize()` gets no entry of its own.
4. Apply that in the indexer, `ViewFileDataIndexer`:
   - `indexViewBuilderCalls` and `indexRenderCalls`.
   - A render call has to be matched with the paths of its own method, and `MethodCallInfo`
     does not say which method it is in. It gets a `containingMethodStartOffset`, filled in by
     `findMethodCallsRecursive` as it passes each `CLASS_METHOD` node, the way
     `findViewBuilderCallsRecursive` fills in the same field of `ViewBuilderCallInfo`. The
     paths are grouped by that offset, and a render call takes the group with its own offset.
     A call outside any method, as in a view file, has no offset and takes no paths.
   - The action name under a path is a `VIEW_BUILDER` entry at the `setTemplatePath()` call,
     with its `containingMethod`, so `actionTemplateKeys` returns it for a cell action.
5. Apply it on the PSI side:
   - `findViewBuilderCalls` returns the `setTemplatePath()` of a chain as a call of its own and
     stops folding it into the `setTemplate()`, as the indexer's collector does.
   - `actionNamesBySetTemplateCall` and `actionNamesFromControllerMethod` combine as in step 3.
   - `actionNamesFromRenderCall` applies the paths of the method the call is in.
   - `TemplateGotoDeclarationHandler`: `handleRenderCall` applies the method's paths, and
     `getTemplatePathsPreceding` gives way to every path in the method. A name in a chain
     resolves by the same rule as any other, so the chain-specific branches go.
6. Bump the index version, now 31.
7. Port the tests to cake4 and cake3.

## Open questions

- Several `setTemplatePath()` calls in one method, for example in branches: listing every
  path with every template can offer pairs that never occur together. Is that acceptable, as
  it is for templates now?
- A path set in `initialize()` or `beforeRender()` applies to every action. That stays out of
  scope, as for `setTemplate()`.

## Decisions

- The default template in the default directory stays listed for an action that sets a path
  (the `METHOD` entry, and the default `actionTemplateKeys` appends). It renders when the
  `setTemplatePath()` is conditional, which the index cannot tell.

## Implementation Progress

### Session #1

- Rebased onto main after #344 merged, so the cell marker and its `containingMethod` entries
  are here to build on.
- Reviewed the plan against the code. Two additions: the PSI side in `CakeController.kt` has
  the same source-order logic and is what the controller markers use, and `render('name')`
  after a `setTemplatePath()` has the same gap.
- Wrote the five assumption tests on CakePHP 3, 4 and 5, with their catalogue rows. All passed
  as first written, and `CellTest` and `TemplateResolutionTest` pass on the three versions
  (55 tests each).

### Session #2

Review comments on the plan, before any plugin code:

- The plan named two of the PSI functions. The `render()` call marker
  (`actionNamesFromRenderCall`) and go to declaration (`TemplateGotoDeclarationHandler`) have
  the same logic and are now listed.
- `findViewBuilderCalls` folds a chained `setTemplatePath()` into its `setTemplate()`, which
  loses the path for the method's other templates. The collector changes too.
- A `setTemplate()` in a branch leaves the action's default name under the path as a possible
  template. Two more assumption tests pin it, on CakePHP 3, 4 and 5, and both passed as first
  written (`CellTest` and `TemplateResolutionTest`: 57 tests each). The default name under each
  path is now always listed.

A further comment: the plan paired `render()` names with paths per method without saying how
the indexer knows a render call's method. Step 4 now says, and step 2 adds a cross-action test
for `render()` beside the one for `setTemplate()`.

### Where this stands

The plan is reviewed and the assumption tests are in. No plugin code has changed. Step 2 is
started and is the place to pick up:

- `cake5/ViewBuilderTemplatePathTest.kt` (new) and two cases in
  `cake5/CellCallLineMarkerTest.kt` are committed. Six of them fail, as they should until
  steps 4 and 5 are done: four in the first file, and the two new cell cases.
- They were written before the review comments, so they still need:
  - the action's default name under the path wherever a path is set. The tests that expect
    exactly one template stay right only because that default template does not exist in
    them, so add cases where it does;
  - a case for a `setTemplate()` in a branch after a path;
  - a case for a chained path applying to the method's other templates;
  - the cross-action test for `render()`. The one for `setTemplate()` is there.
- Run them with
  `./gradlew test --tests '*cake5.ViewBuilderTemplatePathTest' --tests '*cake5.CellCallLineMarkerTest'`.
