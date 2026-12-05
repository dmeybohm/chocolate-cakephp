# Index the template a view builder ends up with

## Problem

`ViewFileDataIndexer.indexViewBuilderCalls` reads the `setTemplatePath()` and `setTemplate()`
calls in a method in source order. It applies a path only to the `setTemplate()` calls that come
after it, and it does not index a path at all unless a `setTemplate()` follows it. Rendering does
not work that way: it uses the path and template the builder holds when the method has finished,
whichever call came first.

Three orders are indexed wrongly:

| Calls in the action | Renders | Indexed as |
|---|---|---|
| `setTemplatePath('Gadgets')` alone | `Gadgets/<action>` | `<default dir>/<action>` |
| `setTemplate('x')`, then `setTemplatePath('Gadgets')` | `Gadgets/x` | `<default dir>/x` |
| `setTemplatePath('Gadgets')`, then `render('x')` in a controller | `Gadgets/x` | `<default dir>/x` |

`<default dir>` is `cell/Name/` in a cell and the controller's template directory in a
controller. The indexer handles both the same way, so the gutter markers of both have the gaps.
It came up in the review of #344 (the `cell()` call marker), whose plan lists it under "Known
limits" (`features/2026/12/cell-line-marker.md`).

The index is not the only place. The controller action marker and the marker on a
`setTemplate()` call do not read the index: they read the method's PSI through
`actionNamesFromControllerMethod` and `actionNamesBySetTemplateCall` in `CakeController.kt`,
which walk the calls in source order the same way. Both sides need the fix. The `cell()` call
marker reads the index, through `ViewFileIndexService.actionTemplateKeys`.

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

Assumption tests for this, on CakePHP 3, 4 and 5. All five passed as first written:

| Test | Class | Pins |
|---|---|---|
| `testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt` | `CellTest` | `setTemplatePath('Gadgets')` alone in `Lamp::pathOnly` renders `Gadgets/path_only` |
| `testSetTemplatePathAfterSetTemplateInCellActionStillApplies` | `CellTest` | `setTemplate('moved_cell')`, then `setTemplatePath('Gadgets')`, in `Lamp::pathAfter` renders `Gadgets/moved_cell` |
| `testBuilderSetTemplatePathAloneRendersActionTemplateUnderIt` | `TemplateResolutionTest` | `setTemplatePath('Gadgets')` alone in `Widgets::builderPathOnly` renders `Gadgets/builder_path_only` |
| `testBuilderSetTemplatePathAfterSetTemplateStillApplies` | `TemplateResolutionTest` | `setTemplate('viewAll')`, then `setTemplatePath('Gadgets')`, renders `Gadgets/view_all` |
| `testRenderNameAfterSetTemplatePathIsUnderThatPath` | `TemplateResolutionTest` | `setTemplatePath('Gadgets')`, then `render('viewAll')`, renders `Gadgets/view_all` |

Each has a decoy template of the same name in the default directory, so a failure would name
what rendered instead.

They settle two things the first draft left open:

- The default template under a custom path is the underscored action name, in a cell and in a
  controller.
- A controller's `render('name')` resolves under the builder's path, so `indexRenderCalls` and
  the PSI side's `render()` handling have the same gap. It has the same cause and the same fix,
  so it is fixed here.

## Plan

1. Write the assumption tests above. Done.
2. Kotlin tests first, in cake5, for each order in a cell and a controller: the index keys, the
   cell action and controller action markers, the `setTemplate()` and `render()` call markers,
   and the `cell()` call marker.
3. Work out per method the paths and templates the builder can end with, instead of applying
   each path only to the templates after it:
   - The paths are the values of every `setTemplatePath()` in the method. With none, keys stay
     relative to the default directory, as now.
   - The templates are the values of every `setTemplate()` and, in a controller, every
     `render('name')`. With none, and at least one path, the template is the underscored
     action name, so a path alone gets an entry.
   - A name with a `Plugin.` prefix or a leading `/` keeps its present handling. Whether the
     builder's path applies to those is not pinned, so they are left alone.
   - Combine every path with every template. Neither side knows which call is conditional, so
     it lists every combination, as the cell marker already lists both the chosen and the
     default template.
4. Apply that in both places:
   - `ViewFileDataIndexer`: `indexViewBuilderCalls` and `indexRenderCalls`. The path-alone
     entry is a `VIEW_BUILDER` entry at the `setTemplatePath()` call, with its
     `containingMethod`, so `actionTemplateKeys` returns it for a cell action.
   - `CakeController.kt`: `actionNamesBySetTemplateCall` and `actionNamesFromControllerMethod`,
     which the controller markers and go to declaration use.
5. Bump the index version, now 31.
6. Port the tests to cake4 and cake3.

## Open questions

- Several `setTemplatePath()` calls in one method, for example in branches: listing every
  path with every template can offer pairs that never occur together. Is that acceptable, as
  it is for templates now?
- A path set in `initialize()` or `beforeRender()` applies to every action. That stays out of
  scope, as for `setTemplate()`.
- The default template in the default directory is still listed for an action that sets a path
  (the `METHOD` entry, and the default `actionTemplateKeys` appends). It only renders when the
  `setTemplatePath()` is conditional, which the index cannot tell. Keep it, or drop it when the
  action has a path?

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
