# Index the template a view builder ends up with

## Problem

`ViewFileDataIndexer.indexViewBuilderCalls` reads the `setTemplatePath()` and `setTemplate()`
calls in a method in source order. It applies a path only to the `setTemplate()` calls that come
after it, and it does not index a path at all unless a `setTemplate()` follows it. Rendering does
not work that way: it uses the path and template the builder holds when the method has finished,
whichever call came first.

Two orders are indexed wrongly:

| Calls in the action | Renders | Indexed as |
|---|---|---|
| `setTemplatePath('Gadgets')` alone | `Gadgets/<action>` | `<default dir>/<action>` |
| `setTemplate('x')`, then `setTemplatePath('Gadgets')` | `Gadgets/x` | `<default dir>/x` |

`<default dir>` is `cell/Name/` in a cell and the controller's template directory in a
controller. The indexer handles both the same way, so the gutter markers of both have the gaps.
It came up in the review of #344 (the `cell()` call marker), whose plan lists it under "Known
limits" (`features/2026/12/cell-line-marker.md`).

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

Assumption tests to write first, on CakePHP 3, 4 and 5, with catalogue rows:

- `testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt`: `setTemplatePath('Gadgets')`
  alone in `Lamp::moved` renders `Gadgets/moved`.
- `testSetTemplatePathAfterSetTemplateInCellActionStillApplies`: `setTemplate('moved_cell')` then
  `setTemplatePath('Gadgets')` renders `Gadgets/moved_cell`.
- The same two for a controller action, in `TemplateResolutionTest`. Whether a controller
  underscores the action name under a custom path is part of what the test should settle.
- A controller's explicit `$this->render('name')` after `setTemplatePath()`: does the relative
  name resolve under the builder's path? If so, `indexRenderCalls`, which always uses the
  controller's directory, has the same gap, and the plan should say whether to fix it here.

## Plan

1. Write the assumption tests above, and change this plan if any of them disagrees.
2. Kotlin tests first, in cake5, for both orders in a cell and a controller: the index keys, the
   cell action and controller action markers, and the `cell()` call marker from #344 once that
   is merged.
3. In `indexViewBuilderCalls`, work out per method the paths and templates the builder can end
   with, instead of applying each path only to later templates:
   - The paths are the values of every `setTemplatePath()` in the method. With none, keys stay
     relative to the default directory, as now.
   - The templates are the values of every `setTemplate()`. With none, and at least one path,
     the template is the action's default name, so a path alone gets an entry.
   - Index every path with every template. The index does not know which call is conditional,
     so it lists every combination, as the cell marker already lists both the chosen and the
     default template.
   - Record the containing method on the new entries too, as #344 does for `setTemplate()`.
4. Bump the index version.
5. Port the tests to cake4 and cake3.

## Open questions

- Several `setTemplatePath()` calls in one method, for example in branches: listing every
  path with every template can offer pairs that never occur together. Is that acceptable, as
  it is for templates now?
- A path set in `initialize()` or `beforeRender()` applies to every action. That stays out of
  scope, as for `setTemplate()`.
