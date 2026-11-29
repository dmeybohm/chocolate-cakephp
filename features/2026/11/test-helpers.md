# Shared helpers for the Kotlin tests

## Status

Planned 2026-11-29. Steps 1, 2, 2b and the ordered list in step 3 done; see Implementation Progress.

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
- `relatedItemsForMarker(element, Provider::class)` asserts exactly one marker and returns its
  related items. It returns the items rather than a set of file infos, because several tests also
  check the number of items.

### Step 2: PHP source builders

The existing private builders differ mostly in which pieces they take (a body, raw members, a
parent class, a directory, a name), and in what order. Rather than one helper per shape, there is
one builder per kind of file, and every variation is an optional named parameter. Call sites name
the parameters they set, so a reader sees which variation a test uses, and a positional call can't
silently match a different overload.

The builders live in `BaseTestCase`. The version base classes supply what differs by version:
`controllerDirectory`, `controllerNamespace` (null on CakePHP 2), `templatesDirectory` and
`templateExtension`. `controllerParent` (default `AppController`) is the parent class a controller
extends unless the call says otherwise; a test class whose controllers all extend Cake's
`Controller` overrides it once instead of passing `parent` at every call.

- `controller(name = "Movie", body = null, action = "index", members = "", parent = controllerParent,
  namespace = controllerNamespace, directory = controllerDirectory): PsiFile` adds a controller.
  `body` becomes the body of the single `action` method; `members` is written into the class as is,
  for tests that spell out their own methods.
- `template(path, code = "echo 1;", directory = templatesDirectory): PsiFile` adds a template.
  `path` is always relative to `directory` and has no extension. Plugin and vendor templates pass
  their own `directory`.
- Neither builder opens the file. `configure(file)` opens a file in the editor and turns its
  `<caret>` marker into the caret, so opening stays a separate, visible step:
  `configure(controller(body = "\$this-><caret>"))`.
- `completionsInView(path, code)` is `configure(template(path, code))` followed by `completions()`,
  for the tests that only configure a view, complete, and check one string.

One-line bodies passed to the builders use `"\$this"` in ordinary strings, as the newer tests
already do. That removes most of the `${'$'}` escapes without a Kotlin upgrade.

### Step 2b: remove the private builders that shadow the shared ones

A private `controller(...)` or `template(...)` in a test class wins over the shared builder for
calls in that class, because Kotlin prefers the candidate that needs fewer default arguments. So
before converting anything else, remove every private helper with those names, rewriting its calls
as named-argument calls to the shared builders. Where a file-specific shape is worth a name (a
plugin's source directory and namespace, a plugin template's fixed path), keep a wrapper under a
different name that delegates to the shared builder. After this step every `controller(...)` and
`template(...)` call in the tests reaches the shared builder.

The `configureController` and `configureTemplate` helpers do not shadow anything and are converted
with their classes in step 3, except where they do something the builders don't: writing at the
project root (`ConfiguredAssociationTest`), appending to the fixture `MovieController`
(`EntityVirtualFieldTest`), or using the `cake5_nested` layout (`AutoDetectionGatingTest`).

### Step 3: convert the older files

Convert cake5 first, run its targeted tests, then repeat for cake4, cake3 and cake2. One commit per
test class across versions, so that a regression is easy to bisect.

Order, by lines saved:

1. `ViewVariableTest` (41 inline presentation blocks across the four versions)
2. `TemplateGotoDeclarationTest` (72 `val handler =` lines)
3. `AssetGotoDeclarationTest` (41)
4. `ContainGotoDeclarationTest` and `ContainCompletionTest`
5. `ElementGotoDeclarationTest`, and the table locator goto tests (`GetTableLocatorTest`,
   `FetchTableTest`, `StaticTableRegistry*Test`, `TableLocatorPluginNotationTest`)
6. `ControllerLineMarkerTest` (cake3, 948 lines) and the other line marker tests

Keep every assertion a converted test makes. An `assertNotNull` that a shared helper now makes (for
example the one after `lookupElementStrings`, which `completions()` makes) goes; one that guards a
later `x!!` stays, so a null fails as an assertion rather than a `NullPointerException`.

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

## Implementation Progress

### Session #1

- Merged `route-target-key-completion` into the branch first.
- Step 1: added `completions`, `typeTextOf`, `fieldTypeAtCaret`, `gotoTargets<H>`,
  `assertGoesToFilename<H>`, `assertGoesToTableClass<H>`, `assertNoGotoTargets<H>`,
  `relatedItemsForMarker`, `resetSettings` and `updateSettings` to `BaseTestCase`. Deleted the
  private copies of the first four (including the identical `helperTypesAtCaret` and
  `fmtTypesAtCaret`, and `completeStrings`), and the `targets()` / `gotoTargets()` wrappers.
  `tableTypesAtCaret` and `queryTypesAtCaret` differ, so they stay private.
- `typeTextOf` uses `single`. The copies that used `first` or `find` pass with it unchanged.
- Converted every `state.copy()` settings sequence outside `core/SettingsTest` (which tests the
  settings themselves) to `resetSettings` or `updateSettings`, matching the state each one copied.
  Where a block assigns a field from a parameter of the same name, it writes `this.field = field`.
- Step 2: added `controller`, `template` and `configure`, and converted `TemplateNameCaseTest` in
  all four versions to them.
- Step 2b: removed the private `controller` and `template` helpers from `LayoutNavigationTest`,
  `PluginAwareViewKeysTest`, `ViewVariableCallsTest`, `ControllerSideHelperTest` and
  `AnchoredPluginPathTest`. Added `controllerParent` so the classes whose controllers extend Cake's
  `Controller` say so once. Kept `blogController`, `sourceController` and `pluginTemplate` as named
  wrappers over the shared builders. Test counts per class are unchanged.
- Step 3: converted, in order, `ViewVariableTest`, `TemplateGotoDeclarationTest`,
  `AssetGotoDeclarationTest`, `ContainGotoDeclarationTest`, `ContainCompletionTest`,
  `ElementGotoDeclarationTest`, the table locator goto tests, `ControllerLineMarkerTest`,
  `ThemedViewToControllerTest`, `CellTest` and `CellMethodLineMarkerTest`. One commit per class
  across versions; test counts per class are unchanged.
- `template()` and `controller()` write through `writeFile`, which replaces a file that already
  exists. `addFileToProject` refuses to, and several tests rewrite a fixture template that
  `setUpTestFiles` has already copied in.
- Where a test class writes every controller extending Cake's `Controller` (as the copied
  `use Cake\Controller\Controller;` headers do), it overrides `controllerParent` once.
- Left alone: controllers whose text a test compares with `checkResult` (except
  `ContainCompletionTest`'s dotted path test, whose expected text now matches the builder, because
  its private helper already went through it), model `Table` sources, and completions read with
  `.orEmpty()`, which do not require the popup.
- Put back the `assertNotNull` guards in front of a `!!` (20, in `ControllerLineMarkerTest` and
  `ThemedViewToControllerTest`) and the `$cleaned` lookup check in `ViewVariableTest`, which an
  earlier version of this plan said to drop. The asserts that went are the ones a shared helper now
  makes.

