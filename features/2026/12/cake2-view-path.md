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
| Set to the plugin controller's own name, the name with a slash is at the plugin's templates root again | `testViewPropertyWithSlashInPluginControllerAfterViewPathOfItsOwnNameIsUnderThePluginTemplatesRoot` |
| A `Plugin.name` is under it in that plugin, with a slash or without | `testPluginPrefixedRenderNameAfterViewPathIsUnderThatPathInThePlugin`, `testPluginPrefixedRenderNameWithSlashAfterViewPathIsUnderThatPathInThePlugin` |
| A name starting with a dot is not under it, and a `..` in a name is resolved against it | `testRenderNameStartingWithADotIsUnderTheTemplatesRoot`, `testRenderNameWithParentDirectoryAfterNestedTemplatePath` |
| Set in `beforeFilter()` or declared as a property, it moves the action's template | `testViewPathInBeforeFilterMovesActionTemplate`, `testDeclaredViewPathMovesActionTemplate` |
| Under a `subDir`, the subdirectory goes after it: the action's own template, a name with a slash, a `Plugin.name` with one, and a plugin controller's name with one | `testViewPathAloneUnderSubDirRendersActionTemplateInTheSubdirectoryUnderIt`, `testRenderNameWithSlashAfterViewPathUnderSubDir`, `testPluginRenderNameWithSlashAfterViewPathUnderSubDir`, `testPluginControllerRenderNameWithSlashAfterViewPathUnderSubDir` |

The tests of the row for a dot came with [`normalize-view-index-keys`](normalize-view-index-keys.md),
whose CakePHP 2 actions set the path with `viewPath`. The `subDir` row is what
[`data-view-slash-names`](data-view-slash-names.md) pinned after `setTemplatePath()` on 3 and later.

CakePHP 3 still takes the assignment, with a deprecation, and gives it to `setTemplatePath()`
(`testViewPathAssignmentSetsTheTemplatePath`), so alone in an action it moves the action's own
template (`testViewPathAloneRendersActionTemplateUnderIt`). A cell on CakePHP 3 takes it the same
way, and its template moves out of `Cell/Name/` (`testViewPathInCellActionMovesCellTemplate` in
`CellTest`). That is unlike `$this->view`, which a cell ignores. On CakePHP 4, 5 and 6 it has no
effect (`testViewPathAssignmentHasNoEffect`).

## Plan

A `$this->viewPath` assignment is one more way to set the template path, so it joins the
`setTemplatePath()` calls where they are collected, and everything after that stays as it is.

The two are collected as one kind of record, a place where code sets the template path. What reads
a path reads the records, and no longer picks `setTemplatePath` out by name, which about nine
places do now. Each of them would otherwise need the assignment beside the call. The records are
`TemplatePathSetter` in `CakeController.kt`, and `TemplatePathSetterInfo` in the indexer, which
works on the AST. [`template-render-back-links`](template-render-back-links.md) adds CakePHP 3's
older `templatePath()` setter to the same two collectors.

### 1. Which versions read it

Only CakePHP 2. `TemplateDirStructure` gets `readsViewPathProperty`, true for `CakeTwo` and false
for the rest, and `ofRenderingFile` gives the structure of a controller's file.

CakePHP 3 is left out, though it still takes the assignment. See "Out of scope".

### 2. The index

In `ViewFileDataIndexer`:

- Collect the `viewPath` assignments with `findFieldAssignments`. `FieldAssignmentInfo` does not say
  which method it is in, so it gets `containingMethodStartOffset` and `containingMethodName`, filled
  in as `findViewBuilderCallsRecursive` fills them in.
- Add them to the paths `templatePathCallsByMethod` groups by method. `indexRenderCalls` keeps taking
  only the paths before the call. The map holds `ViewBuilderCallInfo` now, and holds
  `TemplatePathSetterInfo` instead: the values, the offset, and the offset and name of the
  containing method, for a call and an assignment alike.
- `indexViewFieldAssignments` passes no paths to `templateContextOf` today. It takes every path in
  its method, as `setTemplate()` does.
- The action's own name under each path is indexed at the setter, from the records, with the key
  going through `resolveViewPath` as now. The entry gets an element type of its own,
  `TEMPLATE_PATH`, for a call and an assignment alike, in place of `VIEW_BUILDER` with the method
  name `setTemplatePath`. Its reference resolves to the call, or to the assignment's field.
- `ViewFileIndexService.actionTemplateKeys` is the only reader that picks that entry out by its
  method name. It reads it by the type.
- Bump the `ViewFileIndex` version.

### 3. The markers, goto declaration and the inspection

In `CakeController.kt`:

- One function collects the `TemplatePathSetter` records of a method, the `viewPath` assignments
  with the `setTemplatePath()` calls, in the order they run. `templatePathsOf`,
  `templatePathsBefore` and `templatePathsOfContainingMethod` read from it, so the last one is the
  default. It needs to know whether the version reads the assignment, which they do not take now.
  The structure of the element's file gives it.
- A setter whose value is not known gets a record with no values, so that the inspection can ask
  the records for it.
- `actionNamesFromControllerMethod` and `actionNamesFromViewAssignment` give `$this->view` names with
  no paths. They take the method's paths.

`templateExpressionOf` in `ControllerTemplateNames.kt` and `handleViewFieldAssignment` in
`TemplateGotoDeclarationHandler` do the same for `$this->view`.

`templateKeysOf` already applies the templates root rule for a plugin's controller only to a path
equal to the controller's name, so passing it the path is enough for a name with a slash, and for
a `Plugin.name`. It also keeps a name with a leading slash or dot out from under the path, and
resolves a `..` against it.

A data view needs nothing of its own going out from the controller: `dataViewKey` puts the
extension after the path of a key that is under one, which is where CakePHP 2 puts it after a
`viewPath`. Coming back from the data view file, `templateNamesOf` in `ViewFile.kt` works out the
names of an indexed reference again, to check that one of them has that data view:

- For a `$this->view` reference it calls `actionNamesFromViewAssignment`, which gets the method's
  paths above.
- The action's own name under a `viewPath` is a `TEMPLATE_PATH` reference. It takes the names of
  the containing method, as a `VIEW_BUILDER` reference does. A `FIELD_ASSIGNMENT` reference stays
  as it is.

### 4. The missing view file inspection

`MissingViewFile` skips a class that assigns `viewPath` anywhere. Once an assignment in the rendering
method is read, only the ones the lookup does not read need skipping, as for `setTemplatePath()`: one
in another method, one whose value is not known, and a declared property. `hasUnreadTemplatePath`
asks the records for the second, and no longer looks for `setTemplatePath` itself. That is for
CakePHP 2.
On every other version no assignment is read, so the class is skipped as it is now.

This makes the inspection warn where it is silent now, so it comes last, in its own commit.

### 5. Tests

On CakePHP 2, and one test on each of 3, 4, 5 and 6 that the assignment changes nothing in the index.

- The index: each row of the table above but the last, the path from a variable and from a ternary,
  and a `viewPath` in one action not moving a template named in another. The variable is the test
  `cake2-test-parity` left out of `ViewFileDataIndexerVariableTest`.
- The action marker, the markers on `render()` and `$this->view`, and goto declaration on both names.
- Goto related and view variables from `Shared/custom.ctp`, and neither from `Movie/custom.ctp`
  except as the limit below allows.
- A name with a slash in a plugin's controller, with `viewPath` set to another directory and to the
  controller's own name.
- A `Plugin.name` in an app controller after a `viewPath`, with a slash and without.
- A name with `..` after a nested `viewPath`, and a name with a leading dot after one.
- Data views: the markers and goto declaration offer `Shared/json/custom.ctp` for a name under a
  `viewPath`, and goto related from that file finds the action, for a `$this->view` name, a
  `render()` name and the action's own.
- The inspection: a missing template under a `viewPath` in the action is highlighted. The existing
  tests for `beforeFilter()` and the declared property stay as they are, and on CakePHP 3 a class
  that assigns `viewPath` is still skipped.

### 6. Changelog

One line under "Fixed", in the version it ships in.

## Related

[`template-render-back-links`](template-render-back-links.md) reads the template path of an action
for a view file's relative `render()`. This plan lands first, and that one's step 1 reads the
records of step 3 here, so a `viewPath` in the action is picked out in one place. It also adds
CakePHP 3's older `templatePath()` setter to the two collectors. Until it lands,
`overridesTemplatePath` in `RenderingControllers` keeps refusing a relative `render()` from a
class that assigns `viewPath`, and nothing here changes that.

## Out of scope

- CakePHP 3. It still gives the assignment to `setTemplatePath()`, in a controller and in a cell,
  but the property is a deprecated leftover there. Reading it would need the major version from the
  settings, since a class's path does not tell 3 from a later version, and would bring in cells and
  the marker on a `cell()` call. The assumption tests for 3 stay, as the record of what it does.
- A `viewPath` declared as a property or set in `beforeFilter()`. Both move every action's template,
  which needs the path of a class, or of its parents, and not of a method. `setTemplatePath()` in
  `beforeFilter()` or `initialize()` is not read either, so the two belong in one change.
- Following branches. As for `setTemplatePath()`, a name is listed under every path of the method and
  under the controller's own directory, so `Movie/custom.ctp` stays linked to the action above.

## Implementation Progress

### Session #1

No plugin code yet. Merged `main`, which brought the unified lookup's later steps, goto in cells
and the resolved index keys, and went over the plan against them:

- Step 1 no longer puts the flag on `TemplateDirStructure`, which cannot tell a CakePHP 3 class from
  a later one.
- Cells came up as a question, since the indexer and the path helpers serve them too. The assumption
  test was first written as a cell ignoring `viewPath`, as it ignores `$this->view`, and failed:
  CakePHP 3 gives a cell's `viewPath` to `setTemplatePath()`. So cells need no exception.
- Added the assumption tests for a `viewPath` equal to a plugin controller's own name, for a
  `Plugin.name` after a `viewPath`, for `viewPath` alone on CakePHP 3, and for the cell. They pass,
  with the rest of `TemplateResolutionTest` and `CellTest`, on every version.

Merged `main` again for [`data-view-slash-names`](data-view-slash-names.md), which finds the data
view of every name and reads the index back through `templateNamesOf`:

- Step 3 has the `viewPath` reference `templateNamesOf` has to give names for, and step 5 the data
  view tests.
- A review found that the marker on a `cell()` call would miss a cell action's `viewPath`:
  `actionTemplateKeys` reads only `setTemplatePath` entries. Step 2 and step 5 cover it now.
- Added the CakePHP 2 assumption tests for a `viewPath` under a `subDir`, which that branch could
  only pin after `setTemplatePath()`. They pass, with every other assumption test on every version.

Then dropped CakePHP 3 from the plan, to keep it simple. That takes out the version check from the
settings that step 1 had gained, the cells, and the `cell()` call marker the review found. The
notes above about them are what led there.

Then went over this plan with `template-render-back-links`, which reads the same paths. The
assignment and the call are one kind of record now, in step 2 and step 3, where the plan had the
assignment added beside each reading of `setTemplatePath`. The action's own template under a path
gets the element type `TEMPLATE_PATH`, which takes out the case `templateNamesOf` needed for a
`viewPath` reference.

### Session #2

All six steps are in.

- `TemplatePathSetter` holds the expression giving the path beside the literals found in it. A
  ternary with one known branch has a literal, but its value is not known, and the inspection skips
  a class that sets one.
- A compound assignment, `$this->viewPath .= '/Sub'`, gives a setter with no paths.
- `$this->view` takes the `setTemplatePath()` paths of its method too, on CakePHP 3 and later. That
  is right on 3, which gives the property to the view builder. The assumption test for it is
  `testViewPropertyAfterSetTemplatePathIsUnderThatPath`. On 4 and later the property has no effect,
  and the plugin still reads it there as it did before.
- The tests are in `ViewPathTest`, and the ones for the inspection in `MissingViewFileInspectionTest`.
