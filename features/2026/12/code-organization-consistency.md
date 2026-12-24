# Code organization: consistency

## Status

Planned 2026-12-24, not started. This follows
[code-organization-polish](code-organization-polish.md),
[code-organization-objects](code-organization-objects.md) and [cell-package](cell-package.md),
whose steps are merged. It is a plan for three changes, each its own branch and PR, stacked in
the order of the steps. See [Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 60eab7c7, where the main source is 22,493 lines of Kotlin in 181 files and
fifteen packages, the root and fourteen below it, rated the organization 8 of 10. The layers, the
file names and the doc comments hold everywhere. Three things do not:

1. **`view` is a layer the rules do not name.** The rules name `core` and `cake`, and call every
   other package a feature. Five features import `view`, and `view` imports no feature:

   | Package | Imported by | Imports |
   |---|---|---|
   | `view` | `cell` (5 files), `routing` (2), `viewvariable` (2), `controller` (1), `viewhelper` (1) | `core`, `cake`, `viewfileindex` |
   | `viewfileindex` | `view` (3 files), `viewvariable` (2), `cell` (1), the root (1) | `core`, `cake` |

   The eleven files import 21 names of `view`, among them `ClassTemplateLookup`,
   `ViewCallResolution`, `RenderingControllers`, `cellCallResolution` and `createViewFile`.
   Nothing but the cycle check keeps `view` below them, and that check fails only once a feature
   `view` imports also imports `view`. An import of `asset` or `model` in `view` passes today.
2. **Nothing checks the formatting, and two styles have grown side by side.** `.editorconfig`
   turns every ktlint rule off but the two for imports. In the main source:

   - 155 branches of an `if` or `else` that runs over several lines have no braces, in 46
     files, beside about 850 that have them. `cake/ClassKinds.kt` has both.
   - 122 lines are longer than 120 characters, in 53 files. 29 are longer than 130, and one is
     longer than 140.
   - 77 smaller slips of whitespace: a blank line before a closing brace, two blank lines
     together, a file with no final newline, a newline before `{` or `else`.
3. **The three table models of the settings pages are Java written in Kotlin.**
   `PluginTableModel`, `ThemeTableModel` and `DataViewTableModel`, with `DataViewColumn`, are
   373 lines in four files. They were converted from Java with the forms and still read like it:
   block bodies that only `return`, parameters named `i`, `i1` and `o`, a `myColumns` field,
   `@JvmStatic`, `RuntimeException("Invalid column")`. Each extends `ListTableModel` and then
   overrides nearly every method of it to do what it already does, over a second copy of the
   rows. The three are the same class three times: with `Theme` and `Plugin` replaced by one
   word, `ThemeTableModel` and `PluginTableModel` differ only in their columns.

## Scope

In scope: the rules of the package layers, the formatting ktlint checks, and the table models of
the settings pages with the two entry classes their rows are.

Out of scope:

- Moving any file. `view`, `viewfileindex`, `viewhelper` and `viewvariable` stay as they are.
- Any change in behaviour. The settings pages show the same tables and save the same settings.
- The aesthetics of the tests. Step 2 runs the whitespace rules over them, which ktlint corrects
  itself, and leaves their long lines.
- The forms and dialogs of `ui`, other than the lines that call the table models.

## Plan

### Step 1: `view` as a layer (`code-organization-view-layer`)

The rules gain two packages between `cake` and the features:

| Package | Holds | May import |
|---|---|---|
| `core` | what the other packages share | nothing of the project |
| `cake` | what CakePHP does | `core` |
| `viewfileindex` | the index of what renders each view file | `core`, `cake` |
| `view` | where a template name leads, and the features of view files themselves | `core`, `cake`, `viewfileindex` |
| a feature, or `ui` | | any of the above, and other features without a cycle |

`viewfileindex` gets a rule of its own because `view` stands on it: without one, an import of a
feature in `viewfileindex` would put that feature below `view` and no check would say so.

- `scripts/check-package-layers.sh` gains two conditions beside those of `core` and `cake`,
  with the messages `viewfileindex imports <package>, and may import only core and cake` and
  `view imports <package>, and may import only core, cake and viewfileindex`.
- `scripts/check-package-layers-test.sh`: the layered source gains a `view` and a
  `viewfileindex` file, and a feature that imports `view`, as new files, so that the line
  numbers the other tests expect stay. New tests: a feature imported in `view` fails, a feature
  imported in `viewfileindex` fails, and `view` imported in `viewfileindex` fails.
- `AGENTS.md`, "Package layout": a bullet for each of the two packages, and "Each other package
  is a feature" then follows them.

The main source passes the new conditions as it is. No Kotlin file changes.

### Step 2: a check of the formatting (`code-organization-format-check`)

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
  it is a change to 40 files of its own and not whitespace. Step 3 does it for `ui`.
- `no-multi-spaces` 52, `string-template` 53, `statement-wrapping` 29, `semicolon` 16, all in
  `core/JsonScanner.kt`, and the rules with fewer than 16.
- `function-naming`, 6,011 in the tests, for the test names in backticks.

### Step 3: the table models in the house style (`code-organization-table-models`)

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
  `isSortable = false`. A new test reads the rows of a page whose plugins are not in
  alphabetical order.
- **A list the model may add to.** `addRow` adds to the list the constructor was given, so it
  gets a mutable copy of the settings' list, as today.
- **A copy on apply.** `items` is a read-only view of the model's own list. The forms copy it
  into the settings state.

What they did that nothing relies on: `setValueAt` threw for a column out of range and
`addRow` for null. No caller is left for the first, and Kotlin types rule out the second.

This is read from `ListTableModel` in `lib/app-client.jar` of IntelliJ IDEA 2023.2, the
`platformVersion` of the build and the oldest the plugin supports, with `javap`. It has
`setItem(int, Item)`, keeps the list its constructor is given, and returns an unmodifiable view
of it from `getItems()`.

### Not planned

- **Folding `viewfileindex` into `view`.** The review offered it as the other way to settle the
  cluster. It would undo [code-organization-view-siblings](code-organization-view-siblings.md),
  and step 1 gets the same clarity from two lines of the check.
- **The names that drift**: `Dir` beside `Directory`, `get` on some extensions of `PhpIndex`
  and not others, three spellings of an externalizer's name.
- **The long functions**, `ViewFileDataIndexer.map` and `TableLocatorTypeProvider.getType`, and
  `project` and `settings` passed side by side.

## Open questions

1. **`configuredmember` is where `viewfileindex` is.** `controller` (6 files), `viewhelper`
   (5), `model` (3), `entity` (1) and the root (2) import it, and it imports only `core` and
   `cake`. Step 1 could name it with the same rule, for one more condition, test and bullet.
   Recommended, since it is the same fact about the same kind of package.
2. **A limit for the tests' lines.** Step 2 exempts them. A limit of 160 there would be 29 lines
   to wrap by hand. Recommended to leave them exempt.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` into `view`. The file imports only `core`, `cake` and `view`
  there, so it keeps to the rule of step 1, and `controller` then imports nothing of `view`.
  Step 2 reformats the file where it is. Whichever merges second runs `ktlintFormat`.
- `behavior-support` (#325) changes ten files of the main source and is 581 commits behind
  `main`. `route-attributes` (#362) changes none. After step 2, a branch that merges `main` runs
  `./gradlew ktlintFormat` on its own files.

- `rename-externalizer` (#482) renames one object in two files of `viewfileindex`, which no step
  changes by hand.

Step 1 changes no Kotlin and can merge at any time. Step 2 goes before step 3, so that the new
file of step 3 is written under the check.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1: `scripts/check-package-layers-test.sh` passes with the new tests, and
  `scripts/check-package-layers.sh` passes on the main source. With an import of `asset` added
  to a file of `view`, it fails and names the file.
- Step 2: `./gradlew ktlintCheck` passes. It fails for each of: a multi-line `if` without braces,
  a line of 121 characters in the main source, an unused import. A line of 121 characters in a
  test passes. The main source and the tests compile. After commit 1, the diff with whitespace
  ignored has only braces and removed blank lines.
- Step 3: `PluginFormTest`, `DataViewsFormTest`, `EditPluginEntryDialogTest` and
  `EditThemeEntryDialogTest`, in `test/core`, with the new test of the order of the rows.
  `./gradlew ktlintCheck`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-consistency` in the worktree
  `worktree/code-organization-consistency`.
