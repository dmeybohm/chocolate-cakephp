# A package for the cells

## Status

Planned and implemented 2026-12-24. This follows
[code-organization-view-siblings](code-organization-view-siblings.md), which left the cells in
`view` because a package for them would have been in a cycle with it. It is a plan for two
changes, made as separate commits of one PR. See
[Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at cc559112, where the main source is 22,437 lines of Kotlin in 179
files and fourteen packages: the root and thirteen below it.

1. **`view` is 40 files and 4,698 lines, 21% of the main source.** The next largest are `cake`,
   with 21 files and 2,665 lines, and `core`, with 19 and 2,240.
2. **Sixteen of its files are about cells**, 1,343 lines: the ones with `Cell` in their name. No
   other package imports a name they declare.
3. **One file keeps them in `view`.**

   | Direction | Names | In |
   |---|---|---|
   | The rest of `view` uses, of the cells | 8 | `ViewFileLineMarker.kt` alone |
   | The cells use, of the rest of `view` | 5 | `CellGotoDeclarationHandler.kt`, `CreateMissingCell.kt`, `MissingCell.kt`, `MissingCellAction.kt` |

   The eight are `CellMethodPattern`, `CellCallTemplates`, `namesItsAction`, `MissingCell`,
   `MissingCellAction`, `CreateCellAction`, `CreateCellActionMethodAction` and
   `CreateMissingCellActionHandler`. The five are `cellCallResolution`, `outsideViewResolution`,
   `createViewFile`, `createProjectFile` and `ViewFileCreatedHandler`.

The earlier plan counted two files of the rest that use the cells. The other was
`ViewFileDataIndexer`, for the scan in `CellReferenceScan.kt`. Both are in `viewfileindex` now,
so the line marker is what is left.

The figures come from the names one file of `view` uses that another declares at the top level
and not as private, with comments, package lines and import lines left out. No name is declared
on both sides. Count again at each step: the compiler is the check of the names a moved file
needs, and the layer check of the direction.

## The cause

`ViewFileLineMarker` gives the gutter icon of three calls in a view file: `element()`,
`render()` and `cell()`. It picks the call with a `when` over the three method patterns, and
from there the `cell()` call goes its own way:

- It finds its templates from the cell's name and the `render()` calls on its result
  (`cellResolutions`), where the other two read a template name.
- It offers to create the missing cell class and the missing action (`cellCreateActions`).
- It adds the action to the class after a template is created (`CreateMissingCellActionHandler`,
  through `cellNamesByCreatePath`).

The three calls share the reading of the call from its `$this`, the checks that the plugin is
enabled and the IDE is not indexing, `locationsOf` and `viewFileGutterMarker`.

## The layout

`cell` is a feature beside `view`, and imports it as `asset`, `viewhelper` and `viewvariable`
do. Every package stays one level below the root.

| Package | Files | Lines | Imports |
|---|---|---|---|
| `view` | 24 | about 3,300 | `core`, `cake`, `viewfileindex` |
| `cell` | 17 | about 1,440 | `core`, `cake`, `view`, `viewfileindex` |

`view` is then 15% of the main source. No package imports `cell`: `plugin.xml` names its
classes. No package is in a cycle.

## Scope

In scope: the line marker of `cell()` calls, and where the cell files live.

Out of scope:

- Any change in behaviour. A `cell()` call keeps its one gutter icon, with the same targets and
  the same offers to create. Which class gives it changes, in step 1.
- The layout of the tests and the fixtures. Their imports follow the moves.
- Persisted names. No string in the cell files spells out the package. The short names of the
  two inspections, their descriptions and the file template `CakePHP Cell.php` do not name it.
  The create actions are made by the marker and the quick fixes, and have no id in `plugin.xml`.
- Renaming declarations, other than the two functions step 1 takes out of the marker.

## Plan

### Step 1: a line marker for `cell()` calls (`cell-call-line-marker`)

This step is not a move. It splits one line marker provider into two, both still in `view`.

| File | Holds |
|---|---|
| `ViewFileLineMarker.kt` | `ViewFileLineMarker`, for `element()` and `render()` calls |
| `CellCallLineMarker.kt`, new | `CellCallLineMarker`, for `cell()` calls, with `cellResolutions`, `cellCreateActions` and `cellNamesByCreatePath` as they are |
| `ViewFileGutterMarker.kt` | gains `callOfThis(element)`: the call a leaf is the `$this` of, or null |
| `ViewFileLocation.kt` | gains `createLocationsOf(resolutions)`, which is `locationsOf` taken out of the marker |

- `plugin.xml` gains a `codeInsight.lineMarkerProvider` line for `CellCallLineMarker`.
- Each marker keeps its own checks that the plugin is enabled and the IDE is not indexing, as
  the other providers do.
- `ViewFileLineMarker` reads the template names of the call's first argument for all three
  calls today and uses them only for `cell()`. That reading goes with the cell marker.
- For one `$this`, at most one of the two markers answers. The three patterns compare the name
  of the method with `element`, `render` and `cell`, so no call matches two of them, and the
  order of the `when` decided nothing.
- CakePHP 2 has no cells. A `cell()` call there gets no icon today, because its conventions
  have no cell directory, and gets none from the new marker for the same reason.

Tests:

- `CellCallLineMarkerTest`, in `cake3` to `cake6`, asks for `CellCallLineMarker` where it asks
  for `ViewFileLineMarker`: one line in each.
- `ExpandedTemplateNamesTest`, in `cake3` to `cake6`, reads the marker of a `cell()` call in two
  tests through its `viewMarker` helper. Those two ask for the cell marker.
- `ViewFileLineMarkerTest` and `RootLevelViewFileLineMarkerTest` have no `cell()` call and do
  not change.
- New, in each `CellCallLineMarkerTest`: `ViewFileLineMarker` gives no marker on a `cell()`
  call, and `CellCallLineMarker` gives none on an `element()` call. This is the check that a
  call never gets two icons.

### Step 2: the package (`cell-package-move`)

Seventeen files move from `view` to `cell`: the sixteen with `Cell` in their name on `main`,
and `CellCallLineMarker.kt` from step 1.

- Four files gain imports of `view`, six lines of the five names:

  | File of `view` | Names | Used by |
  |---|---|---|
  | `ViewCallResolution.kt` | `cellCallResolution` | `CellGotoDeclarationHandler`, `MissingCell` |
  | `TemplateLookup.kt` | `outsideViewResolution` | `CellGotoDeclarationHandler` |
  | `CreateViewFileAction.kt` | `createViewFile`, `createProjectFile`, `ViewFileCreatedHandler` | `CreateMissingCell`, `MissingCellAction` |

- `CellCallLineMarker` gains imports of `view` for what it took from the marker:
  `ViewCallResolution`, `cellCallResolution`, `viewFileGutterMarker`, `callOfThis` and
  `createLocationsOf`. It keeps its import of `ViewFileIndexService` from `viewfileindex`.
- All of those names are public, so no visibility changes.
- `plugin.xml` names a class of the seventeen on six lines.
- 30 test files import nine names of the cells from `view`, on 58 lines, and the eight test
  files of step 1 import `CellCallLineMarker`. None of them is `BaseTestCase`.

This is a pure move: outside package lines, import lines and `plugin.xml`, the diff of the main
source is empty, and under `src/test` every changed line starts with `import`.

## Not planned

- **Moving the cells' data to `cake`, so that `view` reads it from there.** It was looked at as
  the way to break the cycle without splitting the marker, and it breaks half of it:

  | Name the marker uses | Could be in `cake` |
  |---|---|
  | `CellMethodPattern`, `CellCallTemplates`, `namesItsAction` | Yes. They import `cake` and `core` alone |
  | `MissingCellAction` | Yes, with `cellCallTemplatesDir`, `cellStrictTypes`, `isPhpIdentifier` and `actionParameters` of `MissingCell.kt` |
  | `MissingCell` | No. `MissingCell.of` calls `cellCallResolution` |
  | `CreateCellAction` | No. It creates files with `createViewFile` and `createProjectFile` |
  | `CreateMissingCellActionHandler` | No. It is a `ViewFileCreatedHandler` |
  | `CreateCellActionMethodAction` | It imports nothing of `view`, but it is an action of the IDE that edits a class, which is not what `cake` holds |

  The marker would still make the create actions, so `view` would still import `cell`. Once the
  marker is split, nothing in `view` needs any of the eight. Whether the first four read better
  in `cake` is a separate question, and no package needs it answered.
- **Moving `cellCallResolution` to `cell`.** After step 2 only `cell` calls it. It reads
  `TemplateRoots`, `TemplateRootPaths`, `lookUp` and `isKnownPlugin`, which are internal or
  private to the lookup, so it stays beside them.
- **The other cell code.** `CellReferenceScan.kt` stays in `viewfileindex` and
  `cake/Cells.kt` in `cake`. `RenderingControllers`, `ToggleBetweenControllerAndViewAction` and
  `ViewToControllerGotoRelatedProvider` keep what they know of cells: it is about which class
  renders a view file, and they use no name of the seventeen.
- **Packages for the elements or the templates.** They are what the rest of `view` is about.
- **The tests.** Each CakePHP version keeps its copy of a test, and the directories stay.

## Ordering against open work

- `move-controller-method-line-marker`, two commits ahead of `main`, moves
  `ControllerMethodLineMarker` and `RelatedLookupInfo` into `view` and changes the line of
  `plugin.xml` above the one step 1 adds a line after. Whichever merges second has that one
  conflict to settle. It moves no cell file, and the two files it adds to `view` use no name of
  the cells.
- `extract-asset-externalizer` (#480), `behavior-support` and `route-attributes` change no file
  of `view` and not `plugin.xml`.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Both steps: the main source and the tests compile, `./gradlew ktlintCheck` passes, and
  `scripts/check-package-layers.sh` passes. After step 2 the script is the check that `view`
  imports nothing of `cell`: such an import is a cycle.
- Step 1, of cake5: `CellCallLineMarkerTest`, `ExpandedTemplateNamesTest`,
  `ViewFileLineMarkerTest` and `RootLevelViewFileLineMarkerTest`. Of cake3:
  `CellCallLineMarkerTest`, whose templates directories differ.
- Step 2 is a move when its diff is as the step says. To find a name the plan missed, search
  both trees for `com.daveme.chocolateCakePHP.view.` on a line that is not a package or an
  import line, before and after.
- Step 2, of cake5: `CellCompletionTest`, `CellDataKeyCompletionTest`,
  `CellGotoDeclarationTest`, `CellRenderGotoDeclarationTest`,
  `CellTemplateGotoDeclarationTest`, `CellActionMethodTest`, `MissingCellTest`,
  `MissingCellInspectionTest`, `MissingCellActionInspectionTest` and `CellCallLineMarkerTest`.
- After step 2, list the packages each package imports and compare with the table of the
  layout.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `cell-package`, in the worktree `worktree/cell-package`.
  Nothing is implemented.
- Decided before it was written: the cycle is broken by splitting the line marker, not by
  moving the cells' data to `cake`.

### Session #2

Both steps are on the branch `cell-package`, as separate commits of one PR, rather than on the
two stacked branches the plan named.

- Step 1: done, as planned.
- Step 2: done, as planned. The diff of the main source is package lines, import lines and the six
  lines of `plugin.xml`, and the imports between the packages are those of the layout's table.
  `view` has 24 files and 3,302 lines, and `cell` 17 and 1,449.
