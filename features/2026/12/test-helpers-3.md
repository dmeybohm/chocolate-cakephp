# Shared helpers for the Kotlin tests, third pass

## Status

Planned and implemented 2026-12-21. Follows `features/2026/11/test-helpers.md` and
`features/2026/12/test-helpers-2.md`. Those two moved the file builders and the completion and
goto helpers into `BaseTestCase`. This pass does the same for the helpers that read line markers,
inspections, goto declaration targets and the view file index. The need came up while working on
`plugin-prefixed-controller-templates`.

## The problem

The newer test classes each write their own small helpers for markers, warnings and the index.
These are copied from class to class and from version to version. Counts of the private copies on
`main` at cf728646, where "files" means the test classes that define the helper and "shapes"
means how many of the copies differ once the version's fixture directory is normalised:

| Helper | Files | Shapes | What it does |
|---|---|---|---|
| `creates` | 34 | 8 | The paths a marker's popup, or a lookup, offers to create |
| `targets` | 23 | 3 | The files a marker goes to, or a lookup finds |
| `markedTemplates` | 18 | 7 | The templates the marker on a controller method goes to |
| `warnings` / `warned` | 18 / 15 | 4 / 2 | One inspection's highlights in a file |
| `markers` / `marker` | 18 / 9 | 3 / 2 | The markers on an element |
| `targetPaths`, `gotoTargetPaths`, `gotoPaths` | 16, 5, 5 | 5, 1, 1 | Goto declaration's target files |
| `declarations` | 14 | 4 | Goto declaration's targets for a string literal in a file |
| `variables` / `exists` | 14 / 9 | 3 / 2 | The view variables the index has for a view file |
| `thisOf` / `thisOfCall` | 10 / 6 | 2 / 2 | The `$this` a call starts with |
| `literal` | 10 | 1 | A string literal in a file, by its contents |
| `completeRoutes` | 10 | 1 | Completions in a routes file |
| `referringPaths` | 9 | 2 | The files the index links to a view file |
| `applyFix` | 9 | 1 | Applying a named intention in a file |
| `declarationTargets` | 8 | 1 | Goto declaration's target classes for components |
| `callMarker` / `methodMarker` | 6 / 5 | 2 / 2 | The controller marker on a call or on a method name |
| `assertNoCompletions(result)` | 6 | 1 | A completion result is null or empty |
| `popup` / `createActions` | 5 / 6 | 1 / 2 | The marker popup's view paths and its create actions |

Most of the shapes differ only in how they turn a file into a path: after `/cakeN/`, after
`/src/cakeN/` (the same text, since the fixtures are under `src/`), or after the templates
directory.

## Scope

In scope: the private helpers in the table, in all five versions.

Out of scope:

- Any change to what a test asserts. A converted test checks the same thing as before.
- Merging the per-version copies of a test file.
- Helpers that only one class has, and those that set up one fixture, such as `blogController`.
  They stay where they are.
- The PHP assumption tests.

## Plan

### Step 1: shared helpers in `BaseTestCase`

Add these. A helper goes into `BaseTestCase` only if the copies it replaces agree. Where they
don't, the shared helper takes the parameter that separates them, or the odd copy stays private
under a name of its own.

- **Paths.** `pathOf(file)` gives the path of a project file under its version's fixture
  directory, such as `templates/Movie/index.php`, using `cakeMajorVersion`. The helpers below
  return paths in this form. A copy that cuts at the templates directory instead is converted only
  where its tests' expected paths can be rewritten to name the same files.
- **Markers.**
  - `controllerMarkers(element)` gives the `ControllerMethodLineMarker` markers on an element.
  - `methodMarker(file, action = "index")` and `callMarker(file)` (on the last `$this`) give the
    single controller marker of a method name or a call.
  - `markerTargets(marker)` gives the paths of the files it goes to.
  - `viewPopup(marker)` gives its `NavigateToViewPopupHandler`'s view paths, and
    `markerCreates(marker)` the paths the popup offers to create, defaults first.
- **Inspections.** `highlights(file, severity, prefix)` opens the file and gives the text and
  description of each highlight whose description starts with `prefix`. The `warnings` and
  `warned` copies become one-line uses of it, or go.
- **Intentions.** `applyFix(file, name)` opens the file and applies the named intention.
- **Goto declaration.** `gotoPathsAt(handler, file, literal)` opens the file, puts the caret in
  the quoted `literal`, and gives the paths of the target files. `gotoPaths<H>()` gives the target
  file paths at the caret.
- **PSI.** `literal(file, contents)`, and `thisOf(file, methodName)`, which follows the call's
  chain back to its `$this`.
- **Index.** `viewFile(file)`, `viewVariablesOf(file)` and `referringPaths(file)`.
- **Completion.** `completionsInRoutes(body)`, and an `assertNoCompletions(result)` overload.

### Step 2: convert the copies

Convert cake5 first, run its tests, then the other versions. One commit per helper group across
the versions. A copy whose result a test compares as a `Set` keeps the comparison as a `Set`.

A private helper with the same name and parameters as a shared one shadows it, so each copy is
deleted rather than left beside the shared one.

## Verification

- The targeted Gradle tests for a version after each group is converted in it.
- The number of test methods per file must not change, counted with
  ``grep -cE 'fun (`test|test[A-Z_])'``. The suite runs 5,130 tests on `main` at cf728646.
- The full suite runs once at the end, before the PR is opened. After that, CI runs it.

## Risks

- Copies with the same name are not all the same; `markedTemplates` has seven shapes. A copy is
  converted only after it has been compared with the shared helper.
- A shared helper that opens the file in the editor is not interchangeable with one that doesn't.
- Rewriting a test's expected paths into the shared form must not change which files it expects.

## Implementation Progress

### Session #1

- Step 1: added the helpers in the plan to `BaseTestCase`. They take paths from the fixture
  directory through `fixturePath`. `markedTemplates` takes paths from the templates directory
  instead, as every copy did. The routes helper is `completionsInRoutes`, and `gotoClassNames<H>()`
  replaces the eight `declarationTargets` copies. `gotoPathsAt` takes a handler, as
  `gotoDeclarationHandlerTargets` does.
- Step 2: a script deleted the copies that match a shared helper and renamed their calls. It
  matched each copy by its text, so copies with other shapes were left alone. Where a copy gave a
  `Set`, the calls now end in `.toSet()`. The `warnings` and `warned` copies are one-line uses of
  `highlights`, since each class names its own inspection. Unused imports were removed.
- All the changes went into one commit, not one per helper group: the script converted the groups
  together, and most files have more than one group in them.
- `ControllerMarkerPopupTest`'s `callMarker(file, index)` is now `callMarkerAt`. Otherwise
  `callMarker(file)` calls would go to the shared helper, which takes the last `$this`, not the first.
- Left as they were, since each belongs to one test class across the versions or does something
  else: the `ViewFileLineMarker` `markers` and `marker` in `ViewFileLineMarkerTest` and
  `CellCallLineMarkerTest`, the lookup `creates` and `targets` in `PluginPrefixedTemplateTest` and
  `ViewCallResolutionTest`, `TemplateNameCaseTest.markedTemplates(file, method)`,
  `ViewBuilderTemplatePathTest.declarations`, `AssetGotoDeclarationTest.targetPaths`,
  `CellMethodLineMarkerTest`'s `targetPaths` and `thisOfCall`, `ViewVariableCallsTest`'s
  `variables` and `exists`, and the `createActions` helpers.
- The test count in every changed file is the same as before. The changed classes pass on all five
  versions.
- `AGENTS.md` lists the new helpers, and asks for a shared helper in `BaseTestCase` before a
  private one.
