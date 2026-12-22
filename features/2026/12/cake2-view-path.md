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

### 1. Which versions read it

CakePHP 2 and 3 read it, and 4 and later do not. `TemplateDirStructure` cannot say that for a class:
a controller's or cell's path does not tell CakePHP 3 from a later version, so `ofRenderingFile`
gives the structure of 4 for both. `readsLayoutProperty` gets by because the layouts of 3 and of 4
are indexed under different directories, and a template path has no such difference.

So one function next to `ofRenderingFile` answers it from the structure and the settings: true for
`CakeTwo`, and otherwise when `settings.cakeMajorVersion` is 3. The major version is already part
of `indexedStateOf`, so the index is rebuilt when it changes.

### 2. The index

In `ViewFileDataIndexer`:

- Collect the `viewPath` assignments with `findFieldAssignments`. `FieldAssignmentInfo` does not say
  which method it is in, so it gets `containingMethodStartOffset` and `containingMethodName`, filled
  in as `findViewBuilderCallsRecursive` fills them in.
- Add them to the paths `templatePathCallsByMethod` groups by method. `indexRenderCalls` keeps taking
  only the paths before the call. The map holds `ViewBuilderCallInfo` now, so it needs a type both
  kinds of path fit.
- `indexViewFieldAssignments` passes no paths to `templateContextOf` today. It takes every path in
  its method, as `setTemplate()` does.
- The action's own name under the path is indexed at the assignment, as `indexViewBuilderCalls` does
  for a `setTemplatePath()` call, with the key going through `resolveViewPath` as that one does.
  That entry's reference has to resolve to the assignment's field.
- `ViewFileIndexService.actionTemplateKeys`, which the marker on a `cell()` call reads, takes an
  action's default template under a path only from a `VIEW_BUILDER` entry named `setTemplatePath`.
  It takes the new entry of the `viewPath` assignment too, so the entry has to carry its containing
  method's name as the view builder's does.
- A cell class goes through the same code, and on CakePHP 3 that is right, so nothing leaves cells
  out. `indexViewFieldAssignments` still indexes a cell's `$this->view`, which is the limit
  [`cell-template-goto`](cell-template-goto.md) recorded and not part of this.
- Bump the `ViewFileIndex` version.

### 3. The markers, goto declaration and the inspection

In `CakeController.kt`:

- `templatePathsOf`, `templatePathsBefore` and `templatePathsOfContainingMethod` read the
  `viewPath` assignments with the `setTemplatePath()` calls, in the order they run, so the last one is
  the default. They need to know whether the version reads it, which they
  do not take now. Step 1's function gives it from the element's file.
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
- The action's own name under a `viewPath` is indexed at the `viewPath` assignment, a
  `FIELD_ASSIGNMENT` that `actionNamesFromViewAssignment` gives no names for. It takes the names of
  the containing method there, as it does for a `VIEW_BUILDER` reference.

`handleViewFieldAssignment` returns early in a cell, and `templatePathsOfContainingMethod` is what
goto declaration in a cell reads for `setTemplate()`, so a cell's `viewPath` on CakePHP 3 is read
there with no change of its own.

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
- A `Plugin.name` in an app controller after a `viewPath`, with a slash and without.
- A name with `..` after a nested `viewPath`, and a name with a leading dot after one.
- On CakePHP 3, a cell action's `viewPath` with a `setTemplate()`, and alone.
- On CakePHP 3, the marker on a `cell()` call whose action has only a `viewPath` goes to
  `Gadgets/<action>.ctp`.
- Data views: the markers and goto declaration offer `Shared/json/custom.ctp` for a name under a
  `viewPath`, and goto related from that file finds the action, for a `$this->view` name, a
  `render()` name and the action's own.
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
