# Shared helpers for the Kotlin tests, second pass

## Status

Planned and implemented 2026-12-06. Follows `features/2026/11/test-helpers.md`, which added the first shared
helpers and converted about a dozen test classes.

## The problem

Most test classes still call `myFixture` directly to write and open files. Counts on `main` at
51576b7d:

| Raw call | Uses | What it is usually doing |
|---|---|---|
| `addFileToProject` | 243 | Writing controllers, templates, cells, helpers and elements by hand |
| `configureByFilePathAndText` | 240 | Copying a fixture, then replacing all of its text |
| `configureByFiles` | 190 | Mostly `setUpTestFiles` copying fixtures in |
| `completeBasic` + `lookupElementStrings` | 165 | What `completions()` already does |
| `configureByText` | 149 | 100 of them write a whole `MovieController.php` at the project root |

- `configureByFilePathAndText` (`Fixture.kt`) copies a fixture and replaces its whole text, so the
  fixture only supplies a path. The call fails if the fixture does not exist, which ties a test to
  a file whose content it never uses.
- `configureByText("MovieController.php", …)` writes the controller at the project root, not in the
  app's controller directory.
- Test classes keep private copies of the same helpers: `configureRoutes` / `routes` /
  `completeRoutes`, `configureController`, `configureTemplate`, `cell` / `lampCell` / `widgetCell`,
  `lampCell` (9), `textOf` (9), `methodName` (10 identical copies), `toggledTemplates` (7).
- Twelve test classes read a fixture off disk with `File("src/test/fixtures/…")` and splice a
  method into it.
- `ControllerSideHelperTest.configureWithCaret` strips `<caret>` and moves the caret by hand, which
  is what `configure()` does.

## Scope

In scope: the Kotlin tests, all four versions and `core`.

Out of scope:

- Upgrading Kotlin for `$$"""` strings. Kotlin stays at 1.9.21.
- Merging the per-version copies of a test file.
- Any change to what a test asserts.
- `setUpTestFiles` and its `configureByFiles` calls. They only copy fixtures in; a `fixtures(...)`
  helper for them is a possible follow-up.

## Plan

### Step 1: shared helpers in `BaseTestCase`

The version base classes gain `sourceDirectory` (`cake5/src5`, `cake2/app`), `appNamespace`
(`App`, null on CakePHP 2) and `routesPath`.

- `sourceClass(path, members = "", parent = null, uses = emptyList(), source = sourceDirectory,
  namespace = appNamespace): PsiFile` writes a class under the source directory. `path` is the
  class's path from there without the extension (`View/Cell/LampCell`), and gives both the class
  name and the namespace under `namespace`. It covers cells, helpers, components, tables and
  entities, including a plugin's, by passing its `source` and `namespace`. `members` is re-indented
  to one level (`trimIndent()` then `prependIndent`), so a call can pass a one-line member, an
  indented one, or a raw string and get the same layout.
- `controller(...)` gains `uses: List<String> = emptyList()`, the same parameter `sourceClass` has,
  written as `use` lines above the class. With the `parent` parameter it already has, a controller
  written as `use Cake\Controller\Controller;` and `extends Controller` converts to
  `controller(uses = listOf("Cake\\Controller\\Controller"), parent = "Controller", …)` and keeps
  both.
- `cell(name, members = "", parent = "\\Cake\\View\\Cell", uses = emptyList())` is
  `sourceClass("View/Cell/${name}Cell", …)`.
- `routes(body): PsiFile` writes the routes file for the version: the `RouteBuilder` closure on
  CakePHP 3 to 5, a bare file on CakePHP 2.
- `fixtureWith(path, members): PsiFile` writes the fixture at `path` with `members` added to the
  end of its class.
- `methodName(file, name)` returns the name identifier of a method, for line marker tests.
- `ViewNavigation.toggledTemplates(file, templatesRoot)` performs the toggle action and returns the
  templates it opened. It goes in `ViewNavigation`, next to the toggle from a view, rather than in
  `BaseTestCase`, which would otherwise import a plugin action that only these tests use.
- `textOf(path)` returns the trimmed text of the project file at `path`, or null if there is none.
  It reads the document, so it sees an edit that is not saved yet. Six of the nine private copies
  do this. The other three read the file's bytes, and convert only if their tests pass unchanged.
- `completionsOrNull()` runs completion and returns the lookup strings without requiring a popup,
  for helpers that return `List<String>?`.

A private helper with the same name and parameters as a shared one does not compile (`routes(body)`
in the `RouteTarget*CompletionTest` classes, and any `cell(...)` that matches). Each shared helper
is added in the same commit that removes the private helpers it collides with, in all four
versions.

`writeFile(path, text)` followed by `configure(...)` stays the way to write a whole file whose text
a test spells out. Tests about the shape of a class (traits, unusual signatures, several methods)
keep their PHP visible this way.

### Step 2: mechanical conversions

Done by a script, one version at a time, cake5 first, with the version's tests run after each
shape. One commit per shape per version; a per-class commit is not practical for about 200 files.

1. `myFixture.configureByFilePathAndText(path, text)` becomes `configure(writeFile(path, text))`.
   The text written is the same; only the fixture copy goes. Where the path is a literal under the
   templates directory and the text is a raw string starting with `<?php`, it becomes
   `configure(template("Movie/artist", code))` instead, unless the test compares the file with
   `checkResult` (the builder adds a trailing newline).
2. `myFixture.completeBasic()` + `val x = myFixture.lookupElementStrings` + `assertNotNull(x)`
   becomes `val x = completions()`. Only where the `assertNotNull` is there, so the helper asserts
   nothing new.
3. `myFixture.addFileToProject(path, text)` becomes `template(...)` for a literal template path
   with `<?php` text, and `writeFile(path, text)` otherwise.
4. `myFixture.configureByText("XController.php", text)` becomes `configure(controller(...))` where
   the text is one class with one method. This moves the file from the project root into the
   controller directory, so it is converted last and class by class. A class that fails after the
   move keeps its root-level file, through `configure(writeFile(...))`, and is listed below.

   `controller()` writes its one method as `public function $action()`, with nothing else in the
   class. The script converts a controller only when its text is exactly that: a public,
   non-static method with no parameters and no return type, in a class with no traits,
   properties, constants, `implements` clause, doc comments or attributes. Anything else, such as
   `view($id)` in `LocatorAwareTraitTest`, stays as raw PHP through `configure(writeFile(...))`.
   The builder gains no signature parameters to make more of them fit.

   The converted controller keeps the parent class and the `use` lines of the text it replaces,
   passed as `parent` and `uses`. `controller()` defaults to extending `AppController`, and
   `AssociatedTableTest`, for one, extends `Cake\Controller\Controller`; a test that still passes
   with the default parent has still changed what it tests. Where every controller in a test class
   has the same parent, the class overrides `controllerParent` once instead. The script reads the
   parent and the imports from the original text and refuses a controller whose namespace differs
   from `controllerNamespace`.

Then `Fixture.kt` is deleted.

### Step 3: private helpers

By hand, cake5 first, then the same classes in the other versions:

- Route helpers in the `RouteTarget*Test` classes use `routes(body)`.
- Cell helpers use `cell(...)` / `sourceClass(...)`.
- A wrapper named after a fixture noun goes, and its calls name the fixture as an argument:
  `lampCell(members)` becomes `cell("Lamp", members)` and `movieTemplate(code)` becomes
  `template("Movie/index", code)`. The name then sits next to the `'Lamp::summary'` or
  `Movie/index` the same test asserts on. A wrapper stays only where it fixes more than a name,
  and is named for what it sets up: `blogController` keeps a plugin's directory and namespace, and
  `CellActionMethodTest.lampCell(caretIn)`, which writes one fixed cell with a movable caret,
  becomes `cellWithHook(caretIn)`.
- The `lampCell` helpers in `MissingCellActionInspectionTest` and `CellCallLineMarkerTest` feed
  tests that add a method to the cell and compare the whole file with `textOf`, so the text
  `cell()` writes has to equal what `lampCell` wrote. Their callers pass `members` already
  indented, which is why `sourceClass` normalises the indentation instead of adding to it, and
  `CellCallLineMarkerTest` passes `uses = listOf("Cake\\View\\Cell")` and `parent = "Cell"` to
  keep its import. A test whose expected text would still change keeps its file written out with
  `writeFile`.
- The twelve `File("src/test/fixtures/…")` splices use `fixtureWith`.
- Private `methodName`, `toggledTemplates` and `textOf` copies are deleted.
- `configureWithCaret` and similar manual caret handling use `configure`.

## Verification

- The targeted Gradle tests for a version after each shape is converted in it.
- The number of test methods per file must not change. Compare
  ``grep -cE 'fun (`test|test[A-Z_])'`` before and after, which counts both the backtick names
  and the older `testSimpleMethodDeclarations()` style.
- No full local run once the PR is open; CI runs it.

## Implementation Progress

### Session #1

- Wrote the plan. Revised it after review to keep the parent class and imports of a converted
  controller, to reject controller signatures the builder cannot reproduce, and to count tests
  named in both styles.
- Merged `main` at 51576b7d (cell action creation, #355). It adds
  `MissingCellActionInspectionTest` and extends `CellCallLineMarkerTest` on CakePHP 3 to 5, which
  bring nine `lampCell` and nine `textOf` copies. The suite has 2,852 test methods by the pattern
  under Verification.
- No test code is changed yet.

### Session #2

- Step 1: added `sourceDirectory`, `appNamespace` and `routesPath` to the version base classes, and
  `sourceClass`, `cell`, `uses` on `controller`, `routes`, `fixtureWith`, `methodName`, `textOf`
  and `completionsOrNull` to `BaseTestCase`. `toggledTemplates` went into `ViewNavigation` instead
  (see Step 1). `routes` takes `uses` as well, for the two cake5 classes that import `Router`.
- All nine `textOf` copies converted, including the three that read the file's bytes; their tests
  pass reading the document.
- Step 2, by script, one commit per shape per version:
  1. All 226 `configureByFilePathAndText` calls; the templates among them use `template(...)`.
  2. 27 `completeBasic` / `lookupElementStrings` / `assertNotNull` runs became `completions()`,
     including those with blank lines between and a message on the `assertNotNull`. Nine private
     helpers that returned `lookupElementStrings` right after `completeBasic()` return
     `completionsOrNull()`.
  3. All 242 `addFileToProject` calls.
  4. 74 root-level controllers matched the one-method shape and became `controller(...)`, keeping
     their parent and imports. Where every converted controller in a class shared a parent and
     the class wrote no other controller, the class overrides `controllerParent` instead. The 58
     that did not match stay at the root as `configure(writeFile("XController.php", ...))`. No
     class failed after the move, so none was moved back.

  `Fixture.kt` is deleted.
- Step 3: `movieTemplate` and `lampTemplate` are gone in favour of `template(...)`. The `lampCell`
  helpers in `MissingCellActionInspectionTest` and `CellCallLineMarkerTest`, `cell` in
  `CellCompletionTest` and `ControllerSideHelperTest`, use the shared `cell(...)`;
  `CellCallLineMarkerTest` keeps its `use Cake\View\Cell` import. `CellCompletionTest`'s cells now
  extend `\Cake\View\Cell` rather than importing it, the same class. `widgetCell` in
  `PluginAwareViewKeysTest` stays, since it fixes a plugin's directory and namespace, and is
  written with `sourceClass`. `CellActionMethodTest.lampCell` is renamed `cellWithHook`. The
  twelve fixture splices use `fixtureWith`. `configureWithCaret` and the two cake2
  `configureView` helpers use `configure`.
- Wrappers that fix more than a name stay: `blogController`, `sourceController`,
  `postsController`, `pluginTemplate` and `appController`.
- The suite still has 2,852 test methods by the pattern under Verification, the same count in
  every file. The full suite passed locally before the PR was opened: 2,852 tests, no failures.
- A flaky failure in cake3 `EntityVirtualFieldTest` (`expected:<int> but was:<null>` from
  `typeTextOf`) came from the helper, not the plugin. The PHP plugin's `PhpLookupElement` works out
  its type lazily: the cheap `renderElement` leaves the type text out until `getPhpType()` has run,
  and only the expensive renderer, which the lookup runs in the background, calls it. A probe saw
  the type still unset right after `completeBasic()` in about 1 of 40 to 1 of 200 completions,
  and the full cake3 package failed in 1 of 5 runs. `typeTextOf` now also runs the element's
  expensive renderer, as the lookup does, which gave the type every time in the probe.
- The tests that call `typeTextOf` were timed with the old and the new helper, locally and in CI,
  and showed no slowdown beyond the noise between runs.

### Session #3

- Converted the remaining tests that called `myFixture` for something a helper does:
  - Every `completeBasic` / `lookupElementStrings` run. It became `completions()` where the first
    use of the result already failed on null (`!!`, `assertNotEmpty`, `assertNotNull`), and
    `completionsOrNull()` where a missing popup has to keep passing, as in the `.orEmpty()` forms
    and the tests that check a name is absent.
  - The manual `lookupElements` + `LookupElementPresentation` renders became `typeTextOf`, which
    now asserts the name is offered once where `find` or `first` took the first match.
  - `configureFromExistingVirtualFile(x.virtualFile)` became `configure(x)`, and the helpers
    that moved the caret by `indexOf` after `configureFromTempProjectFile` write a `<caret>`
    marker and use `fieldTypeAtCaret()`.
  - The eight non-controller `configureByText` files in the version tests are written with
    `writeFile` at the same root path.
- `core` keeps its `configureByText(PhpFileType.INSTANCE, ...)` calls, which parse code with no
  app directory around it.
- Updated the Testing section of `AGENTS.md` with the file helpers.

## Risks

- `writeFile` replaces a file that exists, where `addFileToProject` fails. A test that relied on
  that failure would now pass silently; none is expected to.
- A converted controller can silently pick up `AppController` as its parent, and the fixture
  `AppController` brings components and helpers the original class did not have. Step 2.4 keeps
  the original parent for this reason.
- Moving root-level controllers into the controller directory can replace a fixture controller that
  `setUpTestFiles` copied in and that another assertion in the test depends on.
- The script matches source text, so each shape is converted only where it matches exactly and the
  rest is left for step 3 or left alone.
