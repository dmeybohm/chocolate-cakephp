# Agree on which controller methods are actions

## Problem

Whether a public controller or cell method renders a template by default is decided in three
places, with two different lists of the framework's own methods:

| Where | Used by | List |
|---|---|---|
| `cakeSkipRenderingMethods` in `ViewFileDataIndexer.kt` | The view file index, for controllers and cells: a method's default template (`indexImplicitRender`) and its default name under a `setTemplatePath()` | 17 names |
| `isCustomizableViewMethodAST` in `ViewVariableASTDataIndexer.kt` | The view variable index | The same 17, copied |
| `cakeSkipRenderingMethods` and `Method.isCustomizableViewMethod()` in `Classes.kt` | Cell action completion, over the cell's own and inherited methods | 22 names |

The 17 have `implementedEvents` and `constructClasses`, which `Classes.kt` lacks. `Classes.kt`
has `beforeRedirect`, `afterRender`, `__construct`, `components`, `setPlugin`, `getPlugin` and
`enableAutoRender`, which the 17 lack.

Both lists are short of the framework's. Across the four versions `Controller` has 71 public
method names, and the 17 cover none of the other 54: `set`, `log`, `referer`, `viewBuilder`,
`getRequest` and so on. `afterRender` in `Classes.kt` is not a `Controller` method on any
version.

The PSI side checks neither list. `ControllerMethodLineMarker` marks every public method, and
`actionNamesFromControllerMethod` gives each its default template, so a public `beforeRender()`
gets a marker for `<Controller>/before_render`, which the index never has. Since #345 it also
lists `<path>/before_render` for a `setTemplatePath()` in it, which the index adds only for a
method that renders by default. `ToggleBetweenControllerAndViewAction` uses
`actionNamesFromControllerMethod` the same way.

It came up in the review of #345 (`features/2026/12/view-builder-template-path.md`).

## What CakePHP does

Pinned by assumption tests, in `ControllerActionTest` unless another class is named.

### Controllers

The rule is the same on every version: a method is an action when it is public and its name is
not a method of the framework's `Controller`, whether or not the subclass overrides it.

- CakePHP 3, 4 and 5 ask `Controller::isAction()`, which refuses any name that
  `Cake\Controller\Controller` has, and then any method that is not public. CakePHP 2 takes
  the subclass's methods minus `Controller`'s in the constructor, and
  `_isPrivateAction()` refuses the rest.
- A method of the framework's `Controller` is not an action:
  `RouteTargetTest::testBaseControllerMethodIsNotAnAction`, which requests `redirect`.
- Overriding one does not make it an action. A request for an overridden `beforeRender` is
  refused, with `before_render` there to render: `testOverriddenHookIsNotAnAction`.
- The names include those `Controller` takes from its traits, such as `viewBuilder`, `set` and
  `log`: `testOverriddenTraitMethodIsNotAnAction`. Reading only `Controller.php` would miss
  them.
- A protected method is not an action: `testProtectedMethodIsNotAnAction`, and
  `RouteTargetTest::testProtectedMethodIsNotAnAction` on 2.
- The names are not only the public ones. A protected method of `Controller` that the subclass
  overrides as public is still refused, `chooseViewClass` on 4 and 5 and `_viewPath` on 3:
  `testPublicOverrideOfProtectedFrameworkMethodIsNotAnAction`. `Controller` has no private
  methods on any version.
- A public method of the app's own base controller is an action:
  `RouteTargetTest::testInheritedActionDispatches`. Only the framework's class counts, not
  `AppController`.
- The names, for each version: `testFrameworkControllerPublicMethodNames` and
  `testFrameworkControllerNonPublicMethodNames`. A pin move that changes a list fails one of
  them.

| Version | Public names | Only on this version | Names that are not public |
|---|---|---|---|
| 5 | 44 | None | `_templatePath`, `chooseViewClass` |
| 4 | 51 | `fetchModel` | Those two and `_setModelClass` |
| 3 | 49 | `eventManager`, `modelType`, `tableLocator`, `viewOptions` | 7, all starting with `_` |
| 2 | 37 | 15, among them `flash`, `header`, `validate`, `toString` and `constructClasses` | 13, all starting with `_` |

3, 4 and 5 together have 56 public names and 9 that are not public. On 2 the `_` rule below
already refuses every one that is not public:
`testFrameworkControllerNonPublicMethodNamesStartWithAnUnderscore`. Where they differ it is old framework API that a later
version dropped: `setAction`, `loadModel`, `requestAction`, `__set` and the like.

CakePHP 2 refuses two more kinds of public method, both already pinned in `RouteTargetTest`:

- One whose name starts with `_`: `testUnderscorePrefixedMethodIsNotAnAction`. On 3, 4 and 5
  such a method is an action and renders the template of its name:
  `testUnderscorePrefixedPublicMethodIsAnAction`.
- A method of `CakeObject`, such as `requestAction`: `testCakeObjectMethodIsNotAnAction`.
  These are in the 37.

### Templates named in a hook

A hook is not an action, but what it sets applies to the action that runs:

- A `setTemplate()` in `beforeRender()` replaces the action's template:
  `testSetTemplateInBeforeRenderReplacesActionTemplate`. On 2 a `$this->view` assignment does:
  `testViewAssignmentInBeforeRenderReplacesActionView`.
- A `render('early')` in `beforeFilter()` renders `early` in place of the action's template,
  on all four versions: `testRenderInBeforeFilterRendersInsteadOfTheAction`, and
  `...OfTheActionView` on 2.
- A `setTemplatePath('Gadgets')` in `beforeFilter()` moves the action's template, so `index`
  renders `Gadgets/index`: `testSetTemplatePathInBeforeFilterMovesActionTemplate`. Nothing
  renders `Gadgets/before_filter`.

### Cells

A cell has no such check. `Cell::render()` invokes whatever method the `cell()` call names, so
`cell('Lamp::initialize')` runs the framework's `initialize()` and renders
`cell/Lamp/initialize`: `CellTest::testCellInvokesAFrameworkMethodNamedAsItsAction`. Which cell
methods the plugin treats as actions is therefore the plugin's choice, not the framework's.

The controller names do not apply to a cell. A cell's own `redirect()` is an ordinary action
and renders `cell/Lamp/redirect`:
`CellTest::testCellMethodNamedLikeAControllerMethodIsAnAction`. Both indexes get this wrong
today, since they apply the controller's 17 names to cell files as well, so a cell method
named `redirect`, `paginate` or `setAction` has no default template in them.

`Cell` has 25 public method names across 3, 4 and 5, 14 of them on 5:
`CellTest::testFrameworkCellPublicMethodNames`, with a list for each version. Of the
controller's 17 it has only `initialize` and `render`.

## Plan

1. One function in one place that says whether a method name can be an action, given the
   kind of class it is in: a CakePHP 2 controller, a CakePHP 3 to 5 controller, or a cell. It
   is used by both indexes, the method marker, the toggle and cell completion, all of which
   handle controller and cell files and already know which they have. Names are compared
   without case as now.
   - For a controller it holds the names pinned by `testFrameworkControllerPublicMethodNames`
     and `testFrameworkControllerNonPublicMethodNames`.
   - For a cell it holds the names pinned by `CellTest::testFrameworkCellPublicMethodNames`,
     and none of the controller's.
2. `actionNamesFromControllerMethod` returns `ActionNames?`. For an action it is as now. For a
   method that is not an action it is built from the templates the method names, the way the
   marker on a single `render()` or `setTemplate()` call already builds one
   (`actionNamesFromTemplateNames`): the first named template takes the `defaultActionName`
   slot and the rest are the others. It is `null` when the method names none.
   `ActionNames` and `AllViewPaths` do not change.
3. `ControllerMethodLineMarker` and `ToggleBetweenControllerAndViewAction` do nothing on
   `null`. For a method that is not an action they pass `convertDefaultCase = false`, and the
   marker `useAltLabel = true`, as the per-call markers do, since the name in the default
   slot is a template name rather than a method name.
4. `actionNamesFromControllerMethod` adds the default name under a path only for an action.
5. Cell completion uses the same function with the cell names, in place of
   `isCustomizableViewMethod()`.
6. Bump both index versions.
7. Kotlin tests, cake5 first, then cake4, cake3 and cake2: a public framework hook gets no
   default template in the index, the action marker or the toggle action, with or without a
   `setTemplatePath()`; a template it names is still found, by the marker and by the toggle;
   a hook that names none has no marker and the toggle does nothing in it; and a public
   override of `chooseViewClass` is treated as a hook.
8. Cell regression tests, on cake5, cake4 and cake3: a cell method named `redirect` has its
   default template in the view file index, its variables in the view variable index, a
   marker, a toggle target and a completion, and a cell's `initialize()` has none of them.

## Decisions

- A hook keeps its marker, with only the templates it names explicitly, and has no marker when
  it names none. CakePHP does render a template named in a hook, and the index already
  records a `render()` or `setTemplate()` wherever it is written, so the marker, the toggle
  and the index agree. It needs no new type: `defaultActionName` and
  `AllViewPaths.defaultViewPath` already hold a named template rather than the method's own
  for the marker on a single `render()` call, so they mean "the first one", which is what the
  create-view action and the JSON and XML paths are worked out from. A hook that names
  `early` then offers to create `early`, as the marker on that `render('early')` does now.
- Two lists of controller names, one for CakePHP 2 and one for 3, 4 and 5 together. A single
  list for all four would deny a CakePHP 3 to 5 app plausible action names that only 2's
  `Controller` has, `flash`, `header` and `validate` among them. A list each for 3, 4 and 5
  buys little: the names they do not share are dropped framework API, and the plugin's
  settings do not tell those versions apart. The source file's top directory already says
  whether it is a CakePHP 2 file.
- A `_`-prefixed public method on CakePHP 2 is not an action, in the same function, since the
  dispatcher refuses it. An `admin_` method stays an action: it is refused only without its
  prefix.
- A public cell method is an action unless its name is one of `Cell`'s own public names, with
  one list for 3, 4 and 5, in all five places: both indexes, the marker, the toggle and
  completion. The framework would invoke those methods too, but only because it has no check.
  A cell commonly overrides `initialize()` as a hook, and completion walks inherited methods,
  so treating them as actions would give every such cell an `initialize` template to create
  and offer `set`, `viewBuilder` and `render` after `cell('Lamp::`. None of the names is a
  plausible action name, and `display` is not among them. The controller list does not reach
  a cell, where `redirect` is an ordinary action name. A cell method that is not an action is
  treated as a controller hook is: no default template, and only the templates it names.
- A path set in a hook giving every action a default template under it stays out of scope, as
  decided for #345. The plan only stops the PSI side offering `<path>/before_filter`.

## Implementation Progress

### Session #1

All eight steps of the plan are done.

- `cake/CakeActions.kt` holds the shared check. `isActionName(name, kind)` takes an
  `ActionOwnerKind` (`CakeTwoController`, `Controller` or `Cell`) and compares the name, without
  case, against the names copied from the assumption tests. `isActionMethod(method, kind)` adds
  the public check, and `actionOwnerKindOf(settings, file)` gives the kind of a file.
  `isCakeTwoControllerFile()` is the check `TemplateDirStructure.ofSourceFile()` already made,
  moved there so both use it.
- Both indexes, the marker, the toggle and cell completion use it. The two old lists and
  `Method.isCustomizableViewMethod()` are gone.
- `actionNamesFromControllerMethod(method, isAction)` returns `ActionNames?` as planned.
- The toggle now checks that the method is public, which the marker already did. So the toggle
  in a protected method offers only the templates it names, where before it also offered the
  method's own template, which the index never has.
- The view file index goes to version 33, and the view variable index to version 25.
- Tests: `ControllerActionMethodTest` for cake2 to cake5, and `CellActionMethodTest` for cake3
  to cake5. Against the code before the change, 6 of the 7 cake5 controller tests fail, and 5
  of the 7 cake5 cell tests fail. The ones that pass were already right and guard against
  regressions.
