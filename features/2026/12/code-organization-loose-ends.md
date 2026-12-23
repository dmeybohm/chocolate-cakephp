# Code organization: loose ends

## Status

Implemented 2026-12-23. This follows [code-organization](code-organization.md) and
[code-organization-view-split](code-organization-view-split.md), whose steps are merged. It is a
plan for four small changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of the layout of `main` at 2e708d80, where the main source is 22,409 lines of Kotlin in
176 files, found the packages and the file names in good shape and listed what still reads badly.
Most of what it listed the two earlier plans had already decided, and those decisions stand. They
are under [Not planned](#not-planned), with the reason each was given. What is left is small:

1. **A few declarations have no users.** Seven are named once in the main source and never in
   the tests. Two more are named only in the tests.
2. **Six files of `cake` belong elsewhere**, and `Settings` imports from `cake` while `cake`
   imports `Settings`. `PluginEntry` and `ThemeEntry` are the rows of the settings forms.
   `CakeIcons` is the plugin's own icons. `CakeAssets.kt` is used by `view/asset` and its index
   and by nothing else. `TemplatePath.kt` is used only from `view`, and it is the one user
   `TemplateNames.kt` has in `cake`. `Settings.classConventions` is the one member of `Settings`
   that needs a type of `cake`.
3. **The file names of `cake` do not say what sets them apart.** `Classes.kt`,
   `CakeClassNames.kt`, `CakeTypes.kt` and `ClassConventions.kt` sit side by side. Eight files
   carry a `Cake` prefix the package already gives, and eleven do not. The earlier plan left the
   breadth of `cake` for a later look.
4. **The older files are commented in an older style.** The files written this year state what a
   declaration is in a short doc comment. The older ones have `//` comments where a doc comment
   belongs, comments that narrate the next line, doc comments on one line or with `@param` tags,
   and no comment at all on helpers whose names do not say enough.

## Scope

In scope: where the declarations above live, what their files are called, and the comments of
the main source.

Out of scope:

- Any change in behaviour. The existing tests are the check that nothing changed.
- The layout of the tests and the fixtures, and the copy of each test that every CakePHP version
  keeps. The copies are deliberate. Their imports follow the moves.
- Persisted names: the ids of the indexes and the actions, and the `@State`, `@Tag` and
  `@OptionTag` names of the settings. `plugin.xml` follows a moved class's package and nothing
  else.
- Renaming declarations. Steps 2 and 3 move declarations and rename files.

## Plan

### Step 1: remove what nothing uses (`code-organization-unused`)

Named once in the main source, at their declaration, and nowhere in the tests or `plugin.xml`:

| Declaration | File |
|---|---|
| `isCakeTwoModelClass` | `cake/CakeModel.kt` |
| `componentAndModelClassesFromFieldName` | `cake/Classes.kt` |
| `pathRelativeToProject` | `files/ProjectFiles.kt` |
| `containsPluginSpecificTypeForQueryBuilder` | `model/ChocolateCakeSpecificTypes.kt` |
| `phpClassesFromType` | `php/PhpClasses.kt` |
| `copySettingsState` | `SettingsState.kt` |
| `ViewVariableDataExternalizer`, the whole file | `view/variable/index` |

`copySettingsState` is there for callers in Java, and the source has no Java left.
`componentAndModelClassesFromFieldName` is the one the first plan left for a separate change.

Named only in the tests, three times each: `controllerTypeFromControllerName` in
`cake/Classes.kt` and `ASTNode.isIdentifier` in `php/ASTNodes.kt`. Read the tests before deciding.
A function only its own test calls goes with the test. One that a test uses to check something
else stays.

`src/main/resources/icon/cake.logo.svg` is named nowhere in the source, the build, the scripts or
the README. Delete it unless it is the artwork another icon is made from.

The list comes from counting names, so it misses an unused overload of a name that is used, and
unused members of a class. Run the IDE's unused declaration inspection over the main source
before starting, and add what it finds.

### Step 2: what is in the wrong place (`code-organization-strays`)

| Now | Goes to | Why |
|---|---|---|
| `cake/PluginEntry.kt`, `cake/ThemeEntry.kt` | `ui` | They are the editable rows of the plugin and theme tables. Only `ui` and one test of `ui` build them |
| `Settings.pluginConfigsFromEntryList`, `Settings.themeConfigsFromEntryList` | `ui/PluginForm.kt`, their one caller, as the `map` each one is | With them gone `Settings` does not know the forms' rows |
| `Settings.classConventions` | `cake/ClassConventions.kt`, as `internal val Settings.classConventions` | It reads two public properties of `Settings`. All ten of its uses are in `cake/Classes.kt` |
| `cake/CakeAssets.kt` | `view/asset/AssetFiles.kt` | Its only users are five files of `view/asset` and two of its index. It holds the webroots and the asset files in them, beside `AssetUsages.kt` and `AssetMethodPatterns.kt` |
| `cake/TemplatePath.kt` | `view/template/TemplatePath.kt` | Nothing in `cake` uses `TemplatePath` or `TemplateContext` now. Five files of `view/template` do, with `ViewFileDataIndexer` in its index and `ContributingSourceWalk` in `view/variable/index` |
| `cake/TemplateNames.kt` | `view/template/TemplateNames.kt` | `TemplatePath.kt` is its one user in `cake`, and moves. The rest are two files of `view/template`, one of its index, two of `view/cell` and one of `view/variable/index` |
| `cake/CakeIcons.kt` | the root package | It is the plugin's wiring, which the first plan left in the root. `plugin.xml` names it twice and follows |
| `navigation/ViewNavigationPopup.kt` | `navigation/NavigationPopup.kt` | `view/asset` shows its usages with it, so it is not about views. The name is also what makes the package read as a second `view/navigation` |
| `model/ChocolateCakeSpecificTypes.kt` | `model/QueryBuilderTypes.kt` | It holds the type that marks which table a query was built from, and nothing else |

After this `Settings.kt` imports nothing from `cake`. The root package still does, from
`ConfiguredMemberFieldTypeProvider`, which is in the root on purpose. `cake` goes on importing
`Settings` and the plugin configs, as the first plan settled.

`classConventions` is the one change here that is not a move: a member becomes an extension
property. Its callers read `settings.classConventions` as before.

`AssetFiles.kt` imports five names from `cake`, where it used them unqualified:
`templatesDirectoryOfViewFile`, `pluginRootDirectoryFromTemplatesDir`, `isInConfiguredPlugin`,
`ViewConventions` and `matchesCakeTwoAppDirectory`, which is internal and so still in reach. The
index then imports `AssetKind` and `assetFileNameCandidates` from `view/asset`, which imports the
index key back. A feature and its own index are one unit, as the view split plan has it.
`AssetUsagesTest` for cake2, cake3 and cake4 imports `webrootOfFile` and `isRecognizedAsset` and
follows.

`TemplatePath.kt` imports `ViewConventions` from `cake` once it has moved. The first plan moved
it down into `cake` because `cake/CakeController.kt` read it, and that file is gone. Both
packages that import it from outside `view/template` import from `view/template` already, so no
direction changes. No test names either type.

`TemplateNames.kt` holds how a name in the code becomes a template key, which is the subject the
view split plan gave `view/template`. It imports `ViewConventions` and `camelCaseToUnderscore`
from `cake` once it has moved. `view/cell` reads `renderedTemplateName` and `resolveTemplateKey`
from it, beside the eleven imports it has from `view/template` already. Putting the file directly
in `view` was considered and left out: the split plan keeps nothing there, and `view/template`
would import from its parent. `StringsTest` imports `joinTemplateKey` and `resolveTemplateKey`
and follows.

`showErrorDialog` stays in `navigation/NavigationPopup.kt`. `CreateViewFileAction` calls it, which
is the one import `view/template` has from `navigation`, but so does `openNavigationTargets`
beside it.

### Step 3: the file names of `cake` (`code-organization-cake-files`)

Only files are renamed. Every declaration in them is a top-level function, property or type
that is imported by its own name, so no import changes.

| Now | Becomes | Holds |
|---|---|---|
| `Classes.kt` | `ClassLookups.kt` | the classes and types the PHP index has for a conventional name |
| `CakeClassNames.kt` | `ClassNames.kt` | what kind of class a name is, and the name of the class beside it |
| `CakeTypes.kt` | `ClassKinds.kt` | what kind of class a type is, when the type may be incomplete |
| `CakeModel.kt` | `Tables.kt` | table classes from an alias, a locator call or a class name |
| `CakeActions.kt` | `Actions.kt` | which methods are actions, and which files own them |
| `CakeCell.kt` | `Cells.kt` | cell names, classes and files |
| `CakePlugins.kt` | `Plugins.kt` | which plugin a file belongs to |

Before renaming a file, check from its declarations that it holds what its new name says.
`CakeModel.kt` has `PhpIndex.isCakeTwoModel` beside its table lookups, and `CakeClassNames.kt`
tests method call signatures as well as class names. A declaration that does not fit the new name
is a sign that the name, or the file the declaration is in, is wrong.

### Step 4: one style of comment (`code-organization-comments`)

The rule is the one the newer files follow. A doc comment says what the declaration is, in a
sentence or two, in the multiline form, with no `@param` or `@return`. A comment inside a
function says why, where the code cannot. A helper whose name and signature say everything gets
no comment.

Mechanical, and safe to do first:

- 20 files do not end in a newline, 14 of them in `model`, `ui` and `view/helper`.
- 23 doc comments are on one line, in 9 files: `php/ASTNodes.kt`, `php/VariableAssignments.kt`
  and seven files of `view/variable/index`.
- 10 `@param` and `@return` tags, in `PluginConfig.kt`, `navigation/CakeGotoRelatedItem.kt` and
  `view/template/MethodTemplateNames.kt`.
- `ThemeEntry.kt` is indented by three spaces.

A `//` comment that is the doc comment of a declaration becomes one: the enums and `VarHandle` at
the top of `RawViewVar.kt`, the fields of `SettingsState`, the two constants of
`ChocolateCakeSpecificTypes.kt`, and `// Guesses for incomplete types:` over `CakeTypes.kt`.

Banners and narration go: `// Element type name constants`, `// Extension functions for type
checking` and the comment on each branch of `equalsAlphaIgnoreCase` in `ASTNodes.kt`, and the
empty `//` lines that frame comments in `TableLocatorTypeProvider.kt`.

Public top-level declarations with no doc comment, by package, as a guide to where to read and
not a count to bring to zero:

| Package | Without | Of |
|---|---|---|
| `cake` | 70 | 115 |
| `php` | 40 | 57 |
| `model` | 15 | 19 |
| `view/template/index` | 15 | 21 |
| `view/variable/index` | 14 | 21 |
| `routing` | 0 | 33 |
| `view/template` | 8 | 67 |
| `view/cell` | 4 | 31 |

The files to read first: `php/ASTNodes.kt` (25 of 40), `cake/Classes.kt` (14 of 15),
`cake/CakeClassNames.kt` (12 of 13), `cake/CakeCell.kt`, `cake/CakeTypes.kt`, `php/PhpClasses.kt`,
`cake/Inflector.kt`, `completion/Completion.kt`, `files/ProjectFiles.kt` and
`navigation/ViewNavigationPopup.kt`.

The files with the most `//` lines, to read for narration: `RawViewVar.kt` (50),
`TableLocatorTypeProvider.kt` (34), `ControllerMethodLineMarker.kt` (29),
`AssociatedTableTypeProvider.kt` (28) and `TemplateGotoDeclarationHandler.kt` (23). Many of these
comments show the PHP a branch handles, and those stay.

If the diff grows past what one review can hold, split the step by package: `cake` and `php`
first, then `model`, then `view`.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **A `settings` package.** The view split plan left `Settings` in the root: it is imported
  across the whole source, so the move is wide and reads no better. It would also not end the
  cycle, which is between the settings and `cake` wherever the settings live. Step 2 takes
  `Settings.kt`'s own imports of `cake` away instead.
- **`ConfiguredMemberFieldTypeProvider` in the root.** On purpose: PhpStorm allows one type
  provider for a key, so it answers for configured members, view helpers and entities at once.
- **`ElementMethodPattern` in `view/template`.** On purpose: `MissingViewFile` reads `element()`
  calls with it, and `template` imports from no other subpackage of `view`.
- **`view/template` and its index importing each other.** A feature and its own index are one
  unit.
- **`model` using `ControllerFieldTypeProvider`, and `ConfigForm` using
  `CakeTwoRouteRules.detectedPrefixes`.** Both go one way.
- **Splitting `cake` in two.** With `CakeAssets.kt`, `TemplatePath.kt` and `TemplateNames.kt`
  gone in step 2, six of its files are used only from `view`, apart from one import in
  `controller`: `ActionOwnerPath`, `AppDirectories`, `CakeActions`, `CakeCell`, `TemplatesDir` and
  `ViewConventions`. They could be a package under `view`. Other files of `cake` use each of
  them, so none can follow those three on its own. `CakeCell.kt` is also imported by
  `view/template`, which imports from no other subpackage of `view`. The first plan moved the
  template path types down into `cake` so that `cake` sits below every feature, and a split would
  undo that for about 90 import lines. After steps 2 and 3 `cake` is 13 files whose names say
  what they hold.
- **The one-file packages `completion` and `files`.** The first plan made them, each for one
  subject. A package is not wrong for being small.
- **Folding `navigation` into `view/navigation`.** `view/asset` and `view/element` use it, and
  `view/navigation` imports from `view/template`, `view/cell` and `view/element`. Step 2 renames
  the file that made the two look alike.
- **The size of `view/template` and the names in it.** [view-vocabulary](view-vocabulary.md) has
  just settled those names, and records the questions it left open.
- **The single guards on `cakeTwoEnabled` and `cakeThreeOrLaterEnabled`.** The first plan kept
  them: a guard on a feature one version lacks says what it means.
- **`features/README.md`, and the two idea files beside it.** The index is generated, and the
  ideas are not feature logs.
- **The names of the icon files.** `cakeIcon_dark.svg` has to match `cakeIcon.svg`, and the
  rest is not worth a change.

## Ordering against open work

Of the open branches, `behavior-support` changes `configuredmember`, two files of `model` and a new
`behavior` package, and `route-attributes` has no change to the main source yet. Steps 1 to 3
touch none of those files. Step 4 adds a final newline to the two `model` files
`behavior-support` changes, `CustomFinderCompletionContributor.kt` and
`CustomFinderGotoDeclarationHandler.kt`. Leave those two out of step 4 if `behavior-support` is
still open.

Step 1 goes first so that the later steps do not move or comment what is about to be deleted.
Step 2 goes before step 3 because it takes six files out of `cake`. Step 4 goes last, on the
final file names.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1: the main source and the tests compile. `ClassConventionsTest`, `ASTParsingTest` and
  `SettingsTest` for what was beside the deletions.
- Step 2 is a move but for `classConventions`: outside the import lines, the package lines and
  `plugin.xml`, the diff is that property and the two functions of `Settings`.
  `SettingsTest`, `PluginFormTest`, `EditPluginEntryDialogTest`, `ClassConventionsTest`, and for
  cake5 `ViewFileLineMarkerTest` and `AssetToUsagesGotoRelatedTest`, which reach the icons and
  the popup, and `AssetCompletionTest`, `AssetGotoDeclarationTest`, `AssetUsagesTest` and
  `GotoAssetUsagesActionTest` for the assets, and `TemplateNamePathPartsTest`,
  `ViewBuilderTemplatePathTest` and `RenderBackLinksTest` for the template path, and `StringsTest`,
  `TemplateNameCaseTest` and `CellTemplateGotoDeclarationTest` for the template names.
- Step 3: `git diff --stat -M` shows seven renames at 100% and nothing else.
- Step 4: the diff has only comment lines, blank lines and `ThemeEntry.kt`'s indentation. The
  main source compiles.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-loose-ends` in the worktree
  `worktree/code-organization-loose-ends`.
- Changed step 2 after review: `CakeAssets.kt` moves to `view/asset`, where the first draft
  renamed it in `cake` in step 3, and `TemplatePath.kt` and `TemplateNames.kt` move to
  `view/template`.

### Session #2

- Step 1, `code-organization-unused`: removed the seven declarations of the first table and
  `cake.logo.svg`, a white wordmark that neither `cakeIcon.svg` nor `cake.icon.png` is drawn from.
  - `controllerTypeFromControllerName` was called only by its own test, so it went with those
    assertions, and with `ClassConventions.controllerFqns`, which only it called.
  - `ASTNode.isIdentifier` stays: `ASTParsingTest` reads the shape of the AST with it.
  - The IDE's inspection could not be run outside the IDE. A count of every declared name, members
    included, found two more, both removed: `ControllerMethodLineMarker.findOutermostMethodReference`
    and `ViewFileDataIndexer.logger`. The count does not see an unused overload.
  - `TableAssociationLoad.declaringClassFqn` is set and never read. It is left alone because
    `behavior-support` changes that file.
- Step 2, `code-organization-strays`: moved the files as planned. The wildcard import of `cake` in
  `ElementGotoDeclarationHandler` was unused already, and went.
- Step 3, `code-organization-cake-files`: renamed the seven files, with no other change. The two
  declarations to check stay where they are. The method call tests of `ClassNames.kt` read the same
  strings of a type that the class name tests do, and a CakePHP 2 model is what that version has
  for a table class.
- Step 4, `code-organization-comments`: one branch, with a commit for the mechanical changes, one for
  `cake` and `php`, and one for the rest. Comparing each file before and after with its comments and
  whitespace taken out shows the code is the same.
  - `CustomFinderCompletionContributor.kt` and `CustomFinderGotoDeclarationHandler.kt` still have no
    final newline, since `behavior-support` is open.
  - A `//` comment over a private function that says why it is as it is stays. The newer files use
    them throughout.
