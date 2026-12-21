# Read `viewPath` in a controller's action

## Problem

A CakePHP 2 controller moves its templates to another directory with `$this->viewPath`, as
`setTemplatePath()` does on later versions. The plugin does not read it. With

```php
$this->viewPath = 'Shared';
$this->view = 'custom';
```

in an action of `MovieController`, the view file index has `Movie/custom` and not `Shared/custom`.
`Shared/custom.ctp` has no link to the action, and `Movie/custom.ctp` is linked if it exists. The
gutter markers and goto declaration read only `setTemplatePath()`, so they have the same gap.

It was found while porting tests in [`cake2-test-parity`](cake2-test-parity.md). The missing view
file inspection gives no false warning, since it skips a class that assigns or declares `viewPath`.

## What CakePHP does

On CakePHP 2 `Controller::$viewPath` is the controller's name unless it is set. `View` reads it when
it renders, so it works as `setTemplatePath()` does. The assumption tests are in
`TemplateResolutionTest`, and pass:

| Behavior | Test |
|---|---|
| Alone in an action, it moves the action's own template | `testViewPathAloneRendersActionTemplateUnderIt` |
| It applies to `$this->view`, set before or after it | `testViewPropertyAfterViewPathIsUnderThatPath`, `testViewPathAfterViewPropertyStillApplies` |
| It applies to a `render()` after it, not to one before it | `testRenderNameAfterViewPathIsUnderThatPath`, `testViewPathAfterRenderDoesNotApplyToIt` |
| A later one replaces an earlier one | `testLaterViewPathReplacesAnEarlierOne`, `testReplacedViewPathIsNotLookedIn` |
| A name with a slash is under it | `testViewPropertyWithSlashAfterViewPathIsUnderThatPath` |
| In a plugin's controller, a name with a slash is under it in the plugin, not at the templates root | `testViewPropertyWithSlashInPluginControllerAfterViewPathIsUnderThatPathInThePlugin` |
| Set in `beforeFilter()` or declared as a property, it moves the action's template | `testViewPathInBeforeFilterMovesActionTemplate`, `testDeclaredViewPathMovesActionTemplate` |

CakePHP 3 still takes the assignment, with a deprecation, and gives it to `setTemplatePath()`
(`testViewPathAssignmentSetsTheTemplatePath`). On CakePHP 4, 5 and 6 it has no effect
(`testViewPathAssignmentHasNoEffect`).

## Plan

A `$this->viewPath` assignment is one more way to set the template path, so it joins the
`setTemplatePath()` calls where they are collected, and everything after that stays as it is.

### 1. Which versions read it

`TemplateDirStructure` gets `readsViewPathProperty`, next to `readsLayoutProperty` and with the same
values: true for CakePHP 2 and 3, false from 4.

### 2. The index

In `ViewFileDataIndexer`:

- Collect the `viewPath` assignments with `findFieldAssignments`. `FieldAssignmentInfo` does not say
  which method it is in, so it gets `containingMethodStartOffset` and `containingMethodName`, filled
  in as `findViewBuilderCallsRecursive` fills them in.
- Add them to the paths `templatePathCallsByMethod` groups by method. `indexRenderCalls` keeps taking
  only the paths before the call.
- `indexViewFieldAssignments` passes no paths to `templateContextOf` today. It takes every path in
  its method, as `setTemplate()` does.
- The action's own name under the path is indexed at the assignment, as `indexViewBuilderCalls` does
  for a `setTemplatePath()` call. That entry's reference has to resolve to the assignment's field.
- Bump the `ViewFileIndex` version.

### 3. The markers, goto declaration and the inspection

In `CakeController.kt`:

- `templatePathsOf`, `templatePathsBefore` and `templatePathsOfContainingMethod` read the
  `viewPath` assignments with the `setTemplatePath()` calls, in the order they run, so the last one is
  the default. They need the version, which they do not take now.
- `actionNamesFromControllerMethod` and `actionNamesFromViewAssignment` give `$this->view` names with
  no paths. They take the method's paths.

`templateExpressionOf` in `ControllerTemplateNames.kt` and `handleViewFieldAssignment` in
`TemplateGotoDeclarationHandler` do the same for `$this->view`.

`templateKeysOf` already applies the templates root rule for a plugin's controller only to a path
equal to the controller's name, so passing it the path is enough for a name with a slash.

### 4. The missing view file inspection

`MissingViewFile` skips a class that assigns `viewPath` anywhere. Once an assignment in the rendering
method is read, only the ones the lookup does not read need skipping, as for `setTemplatePath()`: one
in another method, one whose value is not known, and a declared property.

This makes the inspection warn where it is silent now, so it comes last, in its own commit.

### 5. Tests

CakePHP 2 first, then CakePHP 3, and one test on 4, 5 and 6 that the assignment changes nothing.

- The index: each row of the table above but the last, the path from a variable and from a ternary,
  and a `viewPath` in one action not moving a template named in another. The variable is the test
  `cake2-test-parity` left out of `ViewFileDataIndexerVariableTest`.
- The action marker, the markers on `render()` and `$this->view`, and goto declaration on both names.
- Goto related and view variables from `Shared/custom.ctp`, and neither from `Movie/custom.ctp`
  except as the limit below allows.
- A name with a slash in a plugin's controller, with `viewPath` set to another directory and to the
  controller's own name.
- The inspection: a missing template under a `viewPath` in the action is highlighted. The existing
  tests for `beforeFilter()` and the declared property stay as they are.

### 6. Changelog

One line under "Fixed", in the version it ships in.

## Out of scope

- A `viewPath` declared as a property or set in `beforeFilter()`. Both move every action's template,
  which needs the path of a class, or of its parents, and not of a method. `setTemplatePath()` in
  `beforeFilter()` or `initialize()` is not read either, so the two belong in one change.
- Following branches. As for `setTemplatePath()`, a name is listed under every path of the method and
  under the controller's own directory, so `Movie/custom.ctp` stays linked to the action above.
