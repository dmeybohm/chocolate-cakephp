# Code organization: polish

## Status

Planned 2026-12-23, and implemented the same day in nine stacked PRs, #449 to #457. This follows [code-organization](code-organization.md),
[code-organization-view-split](code-organization-view-split.md),
[view-vocabulary](view-vocabulary.md) and
[code-organization-loose-ends](code-organization-loose-ends.md), whose steps are merged. It is a
plan for nine small changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 49564f0b, where the main source is 22,501 lines of Kotlin in 175 files,
rated the organization 7.5 of 10: the packages, the direction of their dependencies and the file
names about 9, and what a file looks like inside about 6.5. The earlier plans settled where things
are and what they are called. What is left is inside the files:

1. **The import blocks hide the dependencies the earlier plans put right.** 34 files have a
   wildcard import, and the imports of 26 are not in order. 46 files have one or the other.

   | Wildcard | Files |
   |---|---|
   | `com.daveme.chocolateCakePHP.*` | 23 |
   | `com.daveme.chocolateCakePHP.cake.*` | 6 |
   | `com.intellij.codeInsight.completion.*` | 10 |
   | `com.intellij.util.indexing.*` | 4 |
   | `com.jetbrains.php.lang.psi.elements.*`, `com.intellij.openapi.components.*` | 1 each |

   The root package has six files now, so its wildcard mostly stands for `Settings`.
   `ViewFileDataIndexer.kt` imports both `chocolateCakePHP.*` and `chocolateCakePHP.Settings`.
   The other 149 files keep their imports in plain character order, with no blank lines between
   them. Nothing in the repository says so: there is no `.editorconfig`.
2. **`ViewFileDataIndexer` passes one file's values by hand.** `map()` scans the file and then
   calls eight private functions. `indexRenderCalls` and `indexLayoutReferences` take nine
   parameters, and `indexViewFieldAssignments` and `indexViewBuilderCalls` eight. Most of them
   are the same for every call: the result map, the project and its directory, the settings, the
   file, its conventions, its plugin and the template paths of its methods. The locals of
   `map()` carry an `ast` prefix from when there were PSI lists beside them, and four comments
   say what the code used to do.
3. **Some comments still narrate.** The loose ends plan read the five files with the most `//`
   lines. A search for a `//` comment that opens with a verb of the next line (`Check`, `Get`,
   `Find`, `Extract`, `Skip` and the like) finds 60 lines in 22 files, most of them outside those
   five.
4. **`ViewConventions` reads as a list of flags.** Its 22 members come in the order they were
   added, with the abstract and the open ones mixed, and `CakeTwo` overrides them in another
   order. `usesRenderingControllers` is abstract and true in both implementations. The two
   instances of `CakeThreeAndLater` are built with four positional strings between named
   arguments.
5. **`TemplateLookup.kt` holds two things.** Its first 120 lines or so are `TemplateAnchor`,
   `TemplateKey` and the two functions that give a name's keys. The rest is `ClassTemplateLookup`
   and what is built on it.
6. **Framework class names are spelled out where they are used.** Eleven are in more than one
   file, and five in three or more:

   | Class | Files |
   |---|---|
   | `\Cake\ORM\Table` | 5 |
   | `\Cake\Controller\Controller` | 5 |
   | `\Cake\View\View` | 4 |
   | `\Cake\View\Cell` | 3 |
   | `\Cake\View\Helper` | 3 |

   `CONTROLLER_PARENT_CLASS` in `cake/ClassLookups.kt` and `CELL_PARENT_CLASS` in
   `cake/Cells.kt` are public and still spelled out elsewhere. The table, helper and component
   classes are private constants of `CakeThreeAndLaterClassConventions`, and the view class is a
   private constant in two files under two names.
7. **Small things.** A three-space indent in `cake/Actions.kt`, a space before the parenthesis
   of `ThemeConfig`, an unwrapped doc comment and a `//` comment that has drifted off its
   function in `TemplateLookup.kt`, trailing whitespace in three files, and two functions ahead
   of the types they return in `PluginConfig.kt`.
8. **Two pattern conditions are named as questions.** Seven objects are one `PatternCondition`
   each. Five are named for the call they match, as `RenderMethodPattern` is. The two in
   `controller` are `IsControllerPattern` and `IsUpperCaseFieldRefPattern`, and the second gives
   the platform another name again, `IsUppercaseFieldRef`.
9. **Nothing checks the imports.** An `.editorconfig` keeps the IDE to a rule and does not stop
   a commit that breaks it. The test files are in the same state as the main source: of 371, 21
   have imports out of order and 5 have a wildcard, 26 with one or the other.

## Scope

In scope: the import blocks, the comments and the order of declarations in the main source, the
shape of `ViewFileDataIndexer`, the constants for framework class names, the names of two pattern
conditions, and a check of the imports in the build.

Out of scope:

- Any change in behaviour. The existing tests are the check that nothing changed. Steps 5 to 7
  change code and not only its layout, and each says what stays the same.
- The layout of the tests and the fixtures. Step 9 puts the imports of the test files in order,
  and no other step touches them.
- Persisted names, and renaming declarations other than the private constants of step 6 and the
  two conditions of step 8.

## Plan

### Step 1: the small things (`code-organization-small-fixes`)

Started on the tree of `main` before this plan, and carried to the branch:

- `cake/Actions.kt`: `isCakeControllerFile` is indented by four spaces.
- `PluginConfig.kt`: `ThemeConfig(` has no space.
- `view/template/TemplateLookup.kt`: the doc comment of `actionViewFiles` is wrapped.

Still to do:

- `TemplateLookup.kt`: the comment "A key under the default path by its name there, and any
  other by its path from the templates root" sits over the doc comment of
  `ControllerTemplateName`. It describes `labelOf`, 34 lines below, and goes there.
- `PluginConfig.kt`: `defaultPluginConfig` and `defaultThemeConfig` go below the types, with the
  other functions. A move within the file.
- Trailing whitespace: 14 lines of `ViewVariableASTDataIndexer.kt`, 9 of `RawViewVar.kt` and one
  of `ViewReferenceScan.kt`.
- `RawViewVar.kt`: the comments beside the entries of `VarKind` and `SourceKind` do not line up.
  They show the PHP each entry stands for, so they stay, in one column.

### Step 2: explicit imports in order (`code-organization-imports`)

The rule is the one 149 files follow: every import names one declaration, and the imports are in
one block in the IDE's default order. That is character order, capitals first, with `java`,
`javax` and `kotlin` after the rest. No file of the main source imports from both sides of that
line, so plain character order and the IDE's are the same there.

- Replace each of the 45 wildcard lines with the names the file uses. The compiler is the check
  for a missing name. For an unused one, read the names of each replaced wildcard against the
  file, since the compiler does not report it.
- Sort the imports of the 26 files.
- Remove the imports a file does not use. A search for an imported name that is nowhere else in
  its file finds 12, in 7 files.
- Add an `.editorconfig` so the IDE keeps it that way:

  ```ini
  [*.{kt,kts}]
  ij_kotlin_imports_layout = *,java.**,javax.**,kotlin.**,^
  ij_kotlin_name_count_to_use_star_import = 2147483647
  ij_kotlin_name_count_to_use_star_import_for_members = 2147483647
  ij_kotlin_packages_to_use_import_on_demand =
  ```

  The last line is an empty list. Without it the IDE imports some packages on demand whatever the
  counts say, `java.util` among them.

  Check in the IDE that "Optimize Imports" on a file with eleven imports of one package leaves
  them as they are, and that it leaves the imports of `java.util` as they are.

The diff has import lines and the new file, and nothing else.

### Step 3: the comments that narrate (`code-organization-narration`)

The rule is the loose ends plan's: a comment inside a function says why, where the code cannot,
and a comment that shows the PHP a branch handles stays. The 60 lines are a guide to where to
read and not a count to bring to zero. Several of them say why and only start with a verb, as
"Resolve the preceding `$this->FieldReference` by type, so an alias of a table works" does.

| File | Lines |
|---|---|
| `view/variable/index/IndirectViewVariables.kt` | 11 |
| `view/variable/index/ViewVariableASTDataIndexer.kt` | 7 |
| `view/asset/AssetCompletionContributor.kt` | 6 |
| `view/element/ElementToUsagesGotoRelatedProvider.kt` | 5 |
| `view/navigation/ViewToControllerGotoRelatedProvider.kt` | 4 |
| `model/TableLocatorTypeProvider.kt` | 3 |
| `view/asset/AssetGotoDeclarationHandler.kt` | 3 |
| 14 more files | 1 or 2 each |

The four lines of `ViewFileDataIndexer.kt` are left to step 7, which rewrites the code around
them.

### Step 4: `TemplateKey.kt` (`code-organization-template-key`)

A move and nothing else. `view/template/TemplateKey.kt` takes `TemplateAnchor`, `TemplateKey`,
`templateKeysOf(name, context, settings)` and `unresolvedTemplateKeysOf`, with the imports they
need. `TemplateLookup.kt` keeps `ClassTemplateLookup`, `outsideViewResolution`,
`ActionViewFiles`, `ControllerTemplateName` and the functions on them. Both files are in one
package, so no other file changes.

### Step 5: `ViewConventions` in order (`code-organization-view-conventions`)

The members go in the order below, the abstract and the open ones of a subject together. No
banner comments: the earlier plan took those out. `CakeTwo` and `CakeThreeAndLater` override
them in the same order.

| Subject | Members |
|---|---|
| The view files | `templateExtension`, `templatesDirDepth` |
| Plugins | `pluginOf`, `overridePrefix`, `resolveName`, `dotRootedPath` |
| Directories | `elementDirectory`, `layoutDirectory`, `isLayoutKey`, `cellDirectory`, `isCellKey`, `hasRoutingPrefixDirectories` |
| The template path | `readsViewPathProperty` |
| Layouts | `readsLayoutProperty`, `layoutSetters`, `cellTemplatesNameLayouts`, `appControllerClass`, `frameworkControllerClass` |
| Helpers | `readsHelpersProperty`, `viewClassReceivers`, `fallbackReceivers` |

Two changes that are not a move:

- `usesRenderingControllers` goes. Both implementations set it to true, and its one reader is
  the early return in `ViewHelperReceivers.of`, which goes with it.
  The doc comment of `of` loses "when the conventions use them".
- `three` and `fourAndLater` name every argument: `overrideDirectory`, `elementDirectory`,
  `layoutDirectory` and `cellDirectory` are positional now.

### Step 6: one constant for a framework class (`code-organization-class-names`)

The five classes named in three or more files get one public constant each in
`cake/ClassNames.kt`, which already holds the tests on class names, and every file uses it.

| Constant | Now |
|---|---|
| `CONTROLLER_PARENT_CLASS` | public in `cake/ClassLookups.kt`, and spelled out in 4 other files |
| `CELL_PARENT_CLASS` | public in `cake/Cells.kt`, and spelled out in 2 other files |
| `TABLE_PARENT_CLASS` | private in `CakeThreeAndLaterClassConventions`, and spelled out in 4 other files |
| `HELPER_PARENT_CLASS` | private in `CakeThreeAndLaterClassConventions`, and spelled out in 2 other files |
| `VIEW_CLASS` | private as `CAKE_VIEW_CLASS` in `ConfiguredMemberService.kt` and as `VIEW_CLASS` in `CellMethodPattern.kt`, and spelled out in 2 other files |

`COMPONENT_PARENT_CLASS` moves with the other two of `CakeThreeAndLaterClassConventions`, so
the three stay together. `CakeTwoClassConventions` has private constants of the same names for
`\AppHelper` and `\AppComponent`. They would hide the public ones inside that object, so they
become `APP_HELPER_CLASS`, `APP_MODEL_CLASS` and `APP_COMPONENT_CLASS`, which is what they hold.

The other five classes named in two files each are left: a constant for two uses is no shorter
than the name.

### Step 7: what one file's indexing holds (`code-organization-indexer-collector`)

A private class in `ViewFileDataIndexer.kt` holds what is the same for every reference of one
file: the result map, the project, the project directory, the settings, the file, its rendering
conventions, its plugin and the template paths of its methods. The eight `index...` functions
and `addViewReference` become its members, and each takes only the scan results it reads.

- `map()` keeps the scans and the early returns, builds the object and calls its members. It
  returns the object's map.
- The locals of `map()` lose the `ast` prefix: `renderCalls`, `elementCalls`,
  `viewBuilderCalls`.
- `indexImplicitRender` adds its reference through `addViewReference`, as the others do. It
  spells the same two lines out now.
- The comments "Use AST traversal instead of PSI for method calls", the same for method
  declarations, "Early bailout" and "Skip viewBuilder parsing entirely" go.
- `ReferencePluginContext` stays as it is: `ViewVariableASTDataIndexer` uses it too.

The index stores the same references under the same keys, so its version does not change. Name
the class for what it is when writing it, and check that no member is left with more than four
parameters.

### Step 8: conditions named for what they match (`code-organization-pattern-names`)

| Now | Becomes | Matches |
|---|---|---|
| `IsControllerPattern` | `ControllerFieldPattern` | A field reference on a controller |
| `IsUpperCaseFieldRefPattern` | `UpperCaseFieldPattern` | A field reference whose name starts with a capital |

Each file is renamed with its object, and each object gives the platform its own name as the
condition's name, as the other five do. The two completion contributors of `controller` are the
only users, and no test names either object.

### Step 9: a check of the imports (`code-organization-import-check`)

ktlint, with only its import rules on, run from Gradle and once in CI.

- **The version.** ktlint 2.0.0, released on 7 December. With it the project left Pinterest, and
  its Maven group changed from `com.pinterest.ktlint` to `io.github.ktlint.core`. If 2.0.0 gives
  trouble, 1.8.0 under the old group has the same import rules.
- **No Gradle plugin.** ktlint documents a custom integration: a `ktlint` configuration that
  holds `io.github.ktlint.core:ktlint-cli`, and two `JavaExec` tasks, `ktlintCheck` and
  `ktlintFormat`, whose main class is `io.github.ktlint.core.Main`. Its documentation recommends
  a plugin over this. A plugin is one more thing that has to keep up with the Gradle version and
  with the new coordinates, and two tasks are all this needs. The version goes in
  `gradle/libs.versions.toml`.
- **The files.** `src/**/*.kt`, `build.gradle.kts` and `settings.gradle.kts`. The documented
  pattern is `**/src/**/*.kt`, which from the main checkout would also read every worktree under
  `worktree/`. The two scripts are named, so that no reading of `*.kts` as a pattern for any
  directory can reach the worktrees' scripts, which `ktlintFormat` would then change.
- **The rules.** `.editorconfig` gains three lines under the section of step 2. A rule's own key
  is applied after its rule set's, so the two rules run and nothing else does.

  ```ini
  ktlint_standard = disabled
  ktlint_standard_import-ordering = enabled
  ktlint_standard_no-wildcard-imports = enabled
  ```

  `import-ordering` reads the `ij_kotlin_imports_layout` of step 2. `no-wildcard-imports` allows
  the packages of `ij_kotlin_packages_to_use_import_on_demand`, which step 2 sets to none. The
  default depends on the code style: ktlint's own allows none, and `intellij_idea` allows
  `java.util.*`.
- **Not `no-unused-imports`.** ktlint stopped running it by default in 1.7.0, since removing
  what it reports can leave code that does not compile. Step 2 removes the unused imports of the
  main source by hand, and this step the three in `ASTParsingTest.kt` and `StringsTest.kt`.
- **The tests.** `ktlintFormat` puts the imports of the 21 test files in order. The wildcards
  of the 5 are replaced by hand, as in step 2.
- **CI.** The `validate` job sets up Java 17, the version the project builds with, and Gradle, and
  runs `./gradlew ktlintCheck`. It runs beside the test jobs and is shorter than any of them, so
  the build takes no longer.
  `ktlintCheck` is not made part of `check`, which CI runs five times, once for each CakePHP
  version.
- **`AGENTS.md`.** A short section with the rule and the two tasks.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **The size of `view/template`, and `Template...` beside `ViewFile...` in it.** The view
  vocabulary plan gave the two words different meanings on purpose, and the loose ends plan left
  the size. Step 4 takes the one file there that held two things.
- **The comments beside the enum entries of `RawViewVar.kt`.** They show the PHP each entry
  stands for, which the loose ends plan kept. Step 1 lines them up.
- **The names of the pattern objects.** The review read `FindMethodPattern` beside
  `ContainMethodPatterns` as two spellings of one thing. They are two things: a singular name is
  one `PatternCondition`, and a plural one holds several patterns. Step 8 renames the two that
  start with `Is`.
- **The 176 public declarations with no doc comment.** The loose ends plan read them by package
  and did not mean to bring the count to zero.

## Ordering against open work

Of the open branches, `route-attributes` has no change to the main source yet, so no step leaves a
file out for it.

Step 2 goes before the steps that change code, so that the imports they add follow the rule.
Step 3 goes before step 7 and leaves the indexer to it. Steps 4 to 7 touch different files and
are in order of size. Step 8 changes the imports of two files step 2 has put in order. Step 9
goes last, so that its first run reads what every other step leaves.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1: the main source compiles. The diff has whitespace, comments and the two functions of
  `PluginConfig.kt`. `PluginConfigSerializationTest`.
- Step 2: the main source and the tests compile. Outside `.editorconfig`, every changed line
  starts with `import`.
- Step 3: comparing each file before and after with its comments and whitespace taken out shows
  the code is the same.
- Step 4: `TemplateLookup.kt` and `TemplateKey.kt` together have the declarations
  `TemplateLookup.kt` had, unchanged. For cake5 `ClassTemplateLookupTest`,
  `TemplateNamePathPartsTest` and `ExpandedTemplateNamesTest`.
- Step 5: `ConfiguredHelperTest` and `ControllerSideHelperTest` for cake5, and
  `TemplateHelperTest`, `LayoutHelperTest` and `AppControllerHelperTest` for cake2, which read
  the receivers. `LayoutNavigationTest` and `ClassTemplateLookupTest` for cake5, which read the
  two instances.
- Step 6: `ClassConventionsTest`, and for cake5 `ContainCompletionTest`,
  `ConfiguredNameCompletionTest`, `CellCompletionTest` and `ConfiguredHelperTest`.
- Step 7: for cake5 `CellReferenceIndexTest`, `ElementReferenceIndexingTest`,
  `LayoutNavigationTest`, `PluginAwareViewKeysTest`, `RelativeRenderLinkTest`,
  `RenderBackLinksTest`, `ViewBuilderTemplatePathTest` and `ViewFileDataIndexerVariableTest`, and
  for cake2 `ViewPathTest`, `LayoutNavigationTest` and `ElementReferenceIndexingTest`.

- Step 8: the main source compiles. For cake5 `ConfiguredComponentTest` and for cake2
  `ConfiguredControllerTest`, which complete in a controller.
- Step 9: `./gradlew ktlintCheck` passes. With a wildcard import of a package of the project
  added to one file and `java.util.*` to another, it fails and names both. Run from a checkout
  with a nested worktree, it reads no file of the worktree. The main source and the tests compile, and under `src/test` every changed line
  starts with `import`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-polish` in the worktree
  `worktree/code-organization-polish`.
- Changed after review: the plan's two open questions are decided, and are steps 8 and 9.

### Session #2

Each step's PR is based on the branch of the step before it.

- Step 1, `code-organization-small-fixes`: done, as planned.
- Changed after review: the on-demand import list is set to empty in step 2, and step 9 names the
  two Gradle scripts. In a trial of ktlint 1.8.0 and 2.0.0, `*.kts` read only the scripts at the
  root, and `java.util.*` was let through only with the `intellij_idea` code style.
- Step 2, `code-organization-imports`: done. The check of "Optimize Imports" in the IDE is still
  to be made by hand.
- Step 3, `code-organization-narration`: done, in 19 files. The code is the same with the comments
  and whitespace taken out.
- Step 4, `code-organization-template-key`: done, as planned.
- Step 5, `code-organization-view-conventions`: done, as planned.
- Step 6, `code-organization-class-names`: done, as planned. `ConfiguredNameCompletionContributor`
  uses `COMPONENT_PARENT_CLASS` too, since it is public now.
- Step 7, `code-organization-indexer-collector`: done. The class is `SourceFileReferences`.
  `addCallReferences` had one caller, which passed two of its parameters nothing of use, so it went
  into `indexElementCalls`. `templateNamesUnderPaths` had no other use, and went with it.
- Step 8, `code-organization-pattern-names`: done, as planned.
- Step 9, `code-organization-import-check`: done, with ktlint 2.0.0. With a wildcard import of a
  package of the project in one file and `java.util.*` in another, `ktlintCheck` failed and named
  both, and it read no file of a nested worktree.
- Changed after review: the `validate` job uses Java 17. Running the check in the CakePHP 2 job
  was tried and undone: `validate` took 1m8s with it, less than the test jobs beside it.
