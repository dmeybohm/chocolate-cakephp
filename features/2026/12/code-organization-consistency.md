# Code organization: consistency

## Status

Planned 2026-12-24. Both steps are done. This follows
[code-organization-polish](code-organization-polish.md),
[code-organization-objects](code-organization-objects.md) and [cell-package](cell-package.md),
whose steps are merged. It is a plan for two changes, each its own branch and PR, stacked in
the order of the steps. See [Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 60eab7c7, where the main source is 22,493 lines of Kotlin in 181 files and
fifteen packages, the root and fourteen below it, rated the organization 8 of 10. The layers, the
file names and the doc comments hold everywhere. Two things do not:

1. **Nothing checks the formatting, and two styles have grown side by side.** `.editorconfig`
   turns every ktlint rule off but the two for imports. In the main source:

   - 155 branches of an `if` or `else` that runs over several lines have no braces, in 46
     files, beside about 850 that have them. `cake/ClassKinds.kt` has both.
   - 122 lines are longer than 120 characters, in 53 files. 29 are longer than 130, and one is
     longer than 140.
   - 77 smaller slips of whitespace: a blank line before a closing brace, two blank lines
     together, a file with no final newline, a newline before `{` or `else`.
2. **The three table models of the settings pages are Java written in Kotlin.**
   `PluginTableModel`, `ThemeTableModel` and `DataViewTableModel`, with `DataViewColumn`, are
   373 lines in four files. They were converted from Java with the forms and still read like it:
   block bodies that only `return`, parameters named `i`, `i1` and `o`, a `myColumns` field,
   `@JvmStatic`, `RuntimeException("Invalid column")`. Each extends `ListTableModel` and then
   overrides nearly every method of it to do what it already does, over a second copy of the
   rows. The three are the same class three times: with `Theme` and `Plugin` replaced by one
   word, `ThemeTableModel` and `PluginTableModel` differ only in their columns.

## Scope

In scope: the formatting ktlint checks, and the table models of the settings pages with the two
entry classes their rows are.

Out of scope:

- The packages and the check of their layers. No file moves.
- Any change in behaviour but one. The settings pages show the same tables and save the same
  settings. The data views page stops sharing its list of rows with the settings it has applied,
  which step 2 says more of.
- The aesthetics of the tests. Step 1 runs the whitespace rules over them, which ktlint corrects
  itself, and leaves their long lines.
- The forms and dialogs of `ui`, other than the lines that call the table models.

## Plan

### Step 1: a check of the formatting (`code-organization-format-check`)

`.editorconfig` turns on fourteen more ktlint rules, and `./gradlew ktlintFormat` and a pass by
hand bring the source to them. Counts are of violations at 60eab7c7, under the project's own
`.editorconfig` with the rules added:

| Rule | Main source | Tests | Corrected by |
|---|---|---|---|
| `multiline-if-else` | 155 in 46 files | 5 | ktlint |
| `max-line-length`, at 120 | 122 in 53 files | exempt | hand |
| `no-unused-imports` | 0 | 0 | ktlint |
| `no-blank-line-before-rbrace` | 32 | 44 | ktlint |
| `no-consecutive-blank-lines` | 10 | 39 | ktlint |
| `no-trailing-spaces` | 0 | 88 | ktlint |
| `final-newline` | 5 | 18 | ktlint |
| `keyword-spacing` | 8 | 0 | ktlint |
| `curly-spacing` | 6 | 0 | ktlint |
| `colon-spacing` | 6 | 3 | ktlint |
| `op-spacing` | 5 | 4 | ktlint |
| `paren-spacing` | 2 | 1 | ktlint |
| `no-empty-first-line-in-method-block` | 2 | 4 | ktlint |
| `chain-wrapping` | 1 | 0 | ktlint |

The first two are what the review found. `no-unused-imports` costs nothing and is the check
`AGENTS.md` says is missing. The other eleven are whitespace the source nearly keeps to already.

A trial on a copy of the source, with ktlint 2.0.0 as the build pins it: `ktlintFormat` corrected
439 violations and left the long lines. It changed 545 lines in 88 files of the main source and
340 lines in 86 files of the tests, and `build.gradle.kts`, which has one more long line and two
slips of whitespace. The braces push two more lines of the main source past 120, so 124 lines
there and one in `build.gradle.kts` are wrapped by hand.

The step is three commits:

1. `.editorconfig`, and what `ktlintFormat` changes, with nothing by hand.
2. The 125 long lines, wrapped by hand: a chain breaks before its `.`, an argument list goes one
   argument to a line, a long condition gets a name.
3. The words around the check: the descriptions of `ktlintCheck` and `ktlintFormat` in
   `build.gradle.kts`, the name of the CI step in `.github/workflows/build.yml`, which is "Check
   Imports", and the "Imports" section of `AGENTS.md`, which says neither task reports an
   unused import.

The tests are exempt from `max-line-length`, in a section of `.editorconfig` for `src/test`.
They have 1,318 lines longer than 120, 199 longer than 140 and 29 longer than 160, most of them a
fixture path or an expected value in a call, and ktlint does not wrap a line itself.

Rules measured and left off, with their violations in the main source, under the
`intellij_idea` code style:

- They would rewrite how the source wraps, not catch a slip: `argument-list-wrapping` 342,
  `function-signature` 307, `blank-line-between-when-conditions` 220,
  `trailing-comma-on-call-site` 174, `trailing-comma-on-declaration-site` 137, `wrapping` 113,
  `class-signature` 100, `function-literal` 79, `binary-expression-wrapping` 72,
  `parameter-list-wrapping` 62. In the tests `wrapping` and `argument-list-wrapping` are over
  6,300 each.
- `indent`, 79, and 83 after the trial format. Most are the continuation lines of a wrapped
  condition or chain, which the source indents by hand to read.
- `function-expression-body`, 88 in 40 files. It is the house style, and ktlint corrects it, but
  it is a change to 40 files of its own and not whitespace. Step 2 does it for `ui`.
- `no-multi-spaces` 52, `string-template` 53, `statement-wrapping` 29, `semicolon` 16, all in
  `core/JsonScanner.kt`, and the rules with fewer than 16.
- `function-naming`, 6,011 in the tests, for the test names in backticks.

### Step 2: the table models in the house style (`code-organization-table-models`)

The three classes become three functions that make a `ListTableModel`, in one file. The
platform's class already keeps the rows, counts them, reads a cell through its column and fires
the table's events.

| Today | After |
|---|---|
| `PluginTableModel.kt`, 163 lines | `TableModels.kt`: `pluginTableModel(settings)`, |
| `ThemeTableModel.kt`, 116 lines | `themeTableModel(settings)` and |
| `DataViewTableModel.kt`, 84 lines | `dataViewTableModel(settings)`, each a list of columns, |
| `DataViewColumn.kt`, 10 lines | over one private function that makes a column from a name and a lambda |

The callers:

| Today | After |
|---|---|
| `pluginEntries`, `themeEntries`, `viewFiles` | `items` |
| `PluginTableModel.setRow(row, entry)` | `setItem(row, entry)` |
| `themeTableModel.setValueAt(...)`, once for each column | `setItem(row, ThemeEntry.fromThemeConfig(config))` |
| `dataViewTableModel.setValueAt(it, row, 0)` | `setItem(row, it)` |
| `model as PluginTableModel` and `as DataViewTableModel`, in two tests | `as ListTableModel<*>` |

`PluginEntry` and `ThemeEntry` follow, since `setValueAt` was what wrote to them: their
properties become `val`, `@JvmStatic` goes, as no Java is left to call them, and the bodies that
only `return` become expression bodies. `PluginForm.setPluginConfig` adds the leading backslash
of a namespace with `copy`.

What the overrides did that `ListTableModel` does not do by default, and has to be kept:

- **No sorting.** The overrides answer `isSortable()` with false and `getDefaultSortKey()` with
  null. `ListTableModel` takes whether it is sortable from its columns, and its default sort key
  is the first column unless its constructor is given -1. The functions give it -1 and set
  `isSortable = false`.
- **A list the model may add to.** `addRow` adds to the list the constructor was given, so it
  gets a mutable copy of the settings' list, as today.
- **A copy on apply.** `items` is a read-only view of the model's own list. The forms copy it
  into the settings state.

The copy is a fix on the data views page. `DataViewsForm` gives the settings state the model's
own list today, and `Settings.loadState` copies a state with `XmlSerializerUtil.copyBean`, which
sets each property to the value it reads, so the settings and the table then hold one list. A
row added after an apply is in the settings at once, without an apply and without a rebuild of
the indexes, and `isModified` compares the list with itself. `PluginForm` maps its rows to
configs and has never shared a list.

#### Tests

The form tests cover what the pages list and the removal of a row. They do not cover an edit,
which is where this step changes all three forms, or what an apply saves.

The toolbars open a dialog to edit a row, which a headless test cannot show, so the three
functions that put the dialog's answer in the table become `internal` with
`@VisibleForTesting`: `PluginForm.setPluginConfig`, `PluginForm.setThemeConfig` and a new
`DataViewsForm.setExtension`, which is the body of the two lambdas there today. A helper in
`BaseTestCase`, `tableModelsIn(component)`, gives the `ListTableModel` of each table of a page,
for the two tests that cast a model today and for the new ones.

| Test | Checks |
|---|---|
| `PluginFormTest`: an edited plugin is saved | `setPluginConfig` on row 0, `apply`, then `settings.pluginConfigs` |
| `PluginFormTest`: a namespace gains its leading backslash | the same with the namespace `Blog`, for the `copy` |
| `PluginFormTest`: an edited theme is saved | `setThemeConfig` with both values changed, `apply`, then `settings.themeConfigs` |
| `DataViewsFormTest`: an edited extension is saved | `setExtension` on row 0, `apply`, then `settings.dataViewExtensions` |
| `DataViewsFormTest`: a later edit leaves the applied settings | `apply`, a row added to the model, then the settings as they were applied and `isModified` true |
| both: the rows keep the order of the settings | a page whose settings are not in alphabetical order |
| both: the tables do not sort | `isSortable` false and `defaultSortKey` null, for each of the three models |

The order of the rows does not show that sorting is off, since a sortable table that nothing has
sorted lists its rows in order too. The last test is what shows it.

The test of a later edit is expected to fail on `main`. Run it there first, to see that it tests
the sharing and not something else.

What they did that nothing relies on: `setValueAt` threw for a column out of range and
`addRow` for null. No caller is left for the first, and Kotlin types rule out the second.

This is read from `ListTableModel` in `lib/app-client.jar` of IntelliJ IDEA 2023.2, the
`platformVersion` of the build and the oldest the plugin supports, with `javap`. It has
`setItem(int, Item)`, keeps the list its constructor is given, and returns an unmodifiable view
of it from `getItems()`.

### Not planned

- **Naming `view` as a layer.** The review read it as a layer the rules do not name: `cell`,
  `routing`, `viewvariable`, `controller` and `viewhelper` import it, and it imports only
  `core`, `cake` and `viewfileindex`. The rules already say that packages import each other only
  downwards and never in a cycle, and the cycle check holds `view` to that: it cannot import a
  package that imports it. A rule for one package by name would be a special case of that.
- **Folding `viewfileindex` into `view`.** It would undo
  [code-organization-view-siblings](code-organization-view-siblings.md).
- **A limit for the tests' lines.** A limit of 160 there would be 29 lines to wrap by hand.
  Decided: the tests stay exempt, as step 1 has them.
- **The names that drift**: `Dir` beside `Directory`, `get` on some extensions of `PhpIndex`
  and not others, three spellings of an externalizer's name.
- **The long functions**, `ViewFileDataIndexer.map` and `TableLocatorTypeProvider.getType`, and
  `project` and `settings` passed side by side.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` into `view`. Step 1 reformats the file where it is. Whichever
  merges second runs `ktlintFormat`.
- `behavior-support` (#325) changes ten files of the main source and is 581 commits behind
  `main`. `route-attributes` (#362) changes none. After step 1, a branch that merges `main` runs
  `./gradlew ktlintFormat` on its own files.

- `rename-externalizer` (#482) renames one object in two files of `viewfileindex`, which no step
  changes by hand.

Step 1 goes before step 2, so that the new file of step 2 is written under the check.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1: `./gradlew ktlintCheck` passes. It fails for each of: a multi-line `if` without braces,
  a line of 121 characters in the main source, an unused import. A line of 121 characters in a
  test passes. The main source and the tests compile. After commit 1, the diff with whitespace
  ignored has only braces and removed blank lines.
- Step 2: `PluginFormTest`, `DataViewsFormTest`, `EditPluginEntryDialogTest` and
  `EditThemeEntryDialogTest`, in `test/core`, with the seven new tests of step 2. The test of a
  later edit fails on `main` and passes on the branch. `./gradlew ktlintCheck`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-consistency` in the worktree
  `worktree/code-organization-consistency`.
- Changed after review: naming `view` as a layer was step 1 and is dropped. The cycle check
  already keeps `view` below the packages that import it, and a rule for it by name would be a
  special case. The plan is two steps.
- Decided after review: the tests stay exempt from the line limit. The plan has no open question
  left.
- Changed after review: step 2 names its tests. The form tests covered no edit and no saved
  value, and the order of the rows could not show that sorting is off. Looking at what an apply
  saves found that the data views page shares its list with the settings, which the copy fixes.

### Session #2

- Step 1, `code-organization-format-check`: done, as planned. `ktlintFormat` changed 175 Kotlin files,
  and with whitespace and braces taken out each of them reads as it did before.
- ktlint lets a long line be when it is a comment that ends in a URL, so two comments of
  `build.gradle.kts` stay over 120.
- Eight of the long lines were shortened by naming a part of them: in `TemplatePathSetters`,
  `MethodTemplateNames`, `TemplateGotoDeclarationHandler`, `KnownTemplateValues`,
  `ViewVariableIndexService` and `TemplateLookup`. The other wraps change no token but a trailing
  comma, and the route target pattern is now two strings joined.
- `ktlintCheck` failed for a multi-line `if` without braces, for a line of 121 characters in the main
  source and for an unused import, and passed the same long line in a test. The layer check and the
  CakePHP 5 tests pass.
- Step 2, `code-organization-table-models`: done, as planned. A second private function,
  `unsortedTableModel`, holds what the three functions share: the copy of the rows and the two
  settings that keep a table from sorting.
- The new tests were run first over the old models. Only the test of a later edit failed, at the
  settings that had gained the row, and it passes with the copy. The order of the data view rows
  has no new test, since `test lists the extensions` already lists them out of alphabetical order.
- `ktlintCheck`, the layer check and the four targeted test classes pass.
