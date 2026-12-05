# Agree on which controller methods are actions

## Problem

Whether a public controller or cell method renders a template by default is decided in three
places, with two different lists of the framework's own methods:

| Where | Used by | List |
|---|---|---|
| `cakeSkipRenderingMethods` in `ViewFileDataIndexer.kt` | The view file index: a method's default template (`indexImplicitRender`) and its default name under a `setTemplatePath()` | 17 names |
| `isCustomizableViewMethodAST` in `ViewVariableASTDataIndexer.kt` | The view variable index | The same 17, copied |
| `cakeSkipRenderingMethods` and `Method.isCustomizableViewMethod()` in `Classes.kt` | Cell completion | 22 names |

The 17 have `implementedEvents` and `constructClasses`, which `Classes.kt` lacks. `Classes.kt`
has `beforeRedirect`, `afterRender`, `__construct`, `components`, `setPlugin`, `getPlugin` and
`enableAutoRender`, which the 17 lack.

The PSI side checks neither list. `ControllerMethodLineMarker` marks every public method, and
`actionNamesFromControllerMethod` gives each its default template, so a public `beforeRender()`
gets a marker for `<Controller>/before_render`, which the index never has. Since #345 it also
lists `<path>/before_render` for a `setTemplatePath()` in it, which the index adds only for a
method that renders by default. `ToggleBetweenControllerAndViewAction` uses
`actionNamesFromControllerMethod` the same way.

It came up in the review of #345 (`features/2026/12/view-builder-template-path.md`).

## What CakePHP does

To pin before the plan settles, on every version where it applies:

- Which public methods of `Controller` (and `Cell`) the dispatcher refuses as actions. CakePHP
  4 and 5 check `Controller::isAction()`, which rejects methods declared on the framework's
  `Controller` class. CakePHP 3 and 2 have their own checks, to read.
- That a public method a subclass adds, with a name not on `Controller`, is an action.
- That a request for a hook such as `beforeRender` is refused, rather than rendering
  `before_render`.

If the rule is "declared on the framework's `Controller` or `Cell`", the list can be read
from the pinned framework source instead of kept by hand, or at least checked against it.

## Plan

1. Write the assumption tests above.
2. One list of the framework's methods, or one function, in one place, used by both indexes
   and by the PSI side. Pick the names from the assumption tests and the pinned sources, per
   version if they differ.
3. `ControllerMethodLineMarker` and `ToggleBetweenControllerAndViewAction` skip a method that
   is not an action, or give it no default template, as the index does.
4. `actionNamesFromControllerMethod` adds the default name under a path only for an action.
5. Bump both index versions.
6. Kotlin tests, cake5 first, then cake4, cake3 and cake2: a public framework hook gets no
   default template in the index, the action marker or the toggle action, with or without a
   `setTemplatePath()`.

## Open questions

- Whether the marker should disappear from a hook, or stay with only the templates the hook
  names explicitly (a `render()` in `beforeRender()`, for example).
- Whether the list depends on the CakePHP version enough to need one per version.
