# Shared helpers for the Kotlin tests

## Status

Planned 2026-11-29. Nothing implemented yet.

## The problem

The Kotlin tests under `src/test/kotlin` (173 files, about 32,000 lines) repeat the same few
sequences of fixture calls in almost every test. The older files spell them out in full each time.
The newer files wrap them in small private helpers, but each file defines its own, so the same
helper exists many times under slightly different names and signatures.

`BaseTestCase` has only a handful of shared helpers today: `calculateLineMarkers`,
`gotoRelatedItems`, `getRelatedItemInfos`, `gotoDeclarationHandlerTargets` and two
`assertGotoDeclarationHandlerGoesTo…` assertions. `Fixture.kt` adds `configureByFilePathAndText`.

Counts of the repeated shapes, taken on `main` at 1675853d:

| Shape | Occurrences | Files |
|---|---|---|
| `myFixture.completeBasic()` then `myFixture.lookupElementStrings` | ~400 | 74 |
| `LookupElementPresentation()` + `renderElement` to read a completion's type text | 60 | 23 |
| `val handler = XGotoDeclarationHandler()` before a goto assertion | 180 | 26 |
| `gotoDeclarationHandlerTargets(handler)` then `assertNotNull` + `isEmpty()` | 38 | |
| `Settings.getInstance` / `getDefaults().state.copy()` / mutate / `loadState` | 52 | 29 |
| `calculateLineMarkers` → `gotoRelatedItems` → `getRelatedItemInfos` | ~30 | 10 |
| `class XController extends …` wrapper written out inside a raw string | 418 | |
| `configureByFiles` → `files.last()` → `saveText` → `openFileInEditor` | 18 | 2 |
| `${'$'}` escapes | 2,779 | 126 |

Private helpers that are already duplicated across files:

| Helper | Copies |
|---|---|
| `controller(...)`, in five different signatures | 20 |
| `template(path, code)` | 14 |
| `fieldTypeAtCaret()` | 14 |
| `completions()` / `completeStrings()` | 13 |
| `typeTextOf(lookupString)` | 10 |
| `targets()` / `gotoTargets()` | 10 |

## Scope

In scope: the Kotlin tests, with the oldest and most verbose files first.

Out of scope:

- The PHP assumption tests in `src/test/php`.
- Merging the per-version copies of a test file (for example `cake4/ViewVariableCallsTest.kt` and
  `cake5/ViewVariableCallsTest.kt`, which differ in 10 of 312 lines) into one shared test. Each
  CakePHP version keeps its own test files. Helpers are shared across versions; test files are not.
- Any change to what a test asserts. A converted test must check the same thing as before. Where an
  old assertion is weaker than the helper's (for example `find` versus `single`), keep the weaker
  form unless the stronger one passes unchanged.
- Upgrading Kotlin to get `$$"""` multi-dollar strings. Kotlin is pinned at 1.9.21.

## Plan

### Step 1: shared helpers in `BaseTestCase`

Add these, then delete the private copies that are identical to them.

- `completions(): List<String>` runs basic completion and returns the lookup strings, failing if
  the popup did not appear. The single-completion case described in `AGENTS.md` (the lookup is
  `null` because the IDE inserted the only candidate) must fail with a message that says so.
- `typeTextOf(lookupString: String): String?` returns the type text of one completion from the
  current lookup.
- `assertGoesToFilename<H>(filename)` and `assertGoesToTableClass<H>(className)`, with the handler
  as a reified type parameter, replace the `val handler = …` line plus the existing assertions.
  The existing assertions stay as the implementation.
- `assertNoGotoTargets<H>()` replaces `assertNotNull` + `isEmpty()`. It accepts either `null` or an
  empty array only if every existing call site already does; otherwise keep two forms.
- `fieldTypeAtCaret(): Set<String>` and the sibling `…TypesAtCaret()` helpers, where the copies are
  identical.
- Two settings helpers, because the tests start from two different states and the difference
  matters:
  - `resetSettings { … }` starts from `Settings.getDefaults(project).state`, applies the block, and
    loads it. The version base classes (`Cake2BaseTestCase` … `Cake5BaseTestCase`) use this one, as
    do tests that set up a whole configuration themselves (22 `getDefaults` call sites today). It
    keeps a test from inheriting whatever an earlier test left in the settings.
  - `updateSettings { … }` starts from the current state, applies the block, and loads it. This is
    for a test that adjusts one field on top of its base class's setup (41 `state.copy()` call
    sites today).

  Each call site converts to the helper that matches the state it copies now. None changes from
  one to the other.
- `relatedFilesForMarker(element, Provider::class): Set<RelatedItemInfo>` asserts exactly one
  marker and returns its related files.

### Step 2: PHP source builders

These go on the version base classes, because the paths and the controller superclass differ by
version.

- `configureController(name, body, …)` writes a controller with one action containing `body` and
  opens it in the editor. Before choosing the signature, read the 20 existing `controller(...)`
  helpers and cover the common cases; the unusual ones stay private.
- `template(path, code = "echo 1;"): PsiFile` adds a template file to the project and returns it,
  without opening it in the editor. This is what the existing private `template(path, code)`
  helpers do (`myFixture.addFileToProject`), and tests rely on both properties: they create several
  templates in one test and inspect the returned files. The base class supplies the version's
  template extension. The existing copies do not agree on what `path` is relative to (most take a
  path from the fixture root, `ControllerSideHelperTest` takes one under `cake5/templates`), so
  settle that when implementing and leave the odd ones private.
- `configureTemplate(path, code)` is the separate editor-opening form, for tests that need a caret:
  it writes the template and makes it the fixture's current file.
- `completionsInView(path, code)` is `configureTemplate` followed by `completions()`. It covers the
  85 tests that only configure a view, complete, and assert one string is present.

The same split applies to controllers: where an existing `controller(...)` helper returns a
`PsiFile` without opening it (as in `TemplateNameCaseTest`), the shared replacement must too, and
`configureController` stays the editor-opening form.

One-line bodies passed to the builders use `"\$this"` in ordinary strings, as the newer tests
already do. That removes most of the `${'$'}` escapes without a Kotlin upgrade.

### Step 3: convert the older files

Convert cake5 first, run its targeted tests, then repeat for cake4, cake3 and cake2. One commit per
test class across versions, so that a regression is easy to bisect.

Order, by lines saved:

1. `ViewVariableTest` (41 inline presentation blocks across the four versions)
2. `TemplateGotoDeclarationTest` (72 `val handler =` lines)
3. `AssetGotoDeclarationTest` (41)
4. `ContainGotoDeclarationTest` and `ContainCompletionTest`
5. `ElementGotoDeclarationTest`, `TableLocatorGotoDeclarationTest`
6. `ControllerLineMarkerTest` (cake3, 948 lines) and the other line marker tests

While converting, drop `assertNotNull(x)` where the next line dereferences `x!!` anyway.

## Verification

- After each converted class: the targeted Gradle tests for that class in that version.
- The number of test methods per class must not change. Compare `grep -c 'fun \`test'` before and
  after each conversion.
- Full suite once at the end, before opening the PR; after that, CI runs it.

## Risks

- A helper that asserts more than the code it replaces can turn a passing test into a failing one
  for reasons unrelated to the plugin. Keep each helper's assertions equal to the weakest call site
  it replaces, or leave that call site alone.
- The private helpers with the same name are not all the same. `typeTextOf` uses `first` in one file
  and `single` in another. Check each copy before deleting it.
- A helper that opens a file in the editor is not interchangeable with one that only adds it:
  opening changes `myFixture.file` and the caret, which later lines of a test may depend on.
- Builders hide the PHP under test. Keep the builder's template short and its parameters few, so
  that the test still shows the line that matters.
