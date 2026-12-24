# Code organization: three features beside the view package

## Status

Planned 2026-12-23. This follows [code-organization-core](code-organization-core.md), whose steps
are merged. It is a plan for three changes, each its own branch and PR, stacked in the order of
the steps. See [Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at d476907d, where the main source is 22,324 lines of Kotlin in 177
files and ten packages: the root and nine below it.

1. **`view` is 81 files and 10,169 lines, 46% of the main source.** The other packages have
   between 6 and 19 files. The core plan counted that as the price of one level.
2. **Three of its subjects are features of their own.** `view` holds the view variables, the
   assets and the view helpers beside the templates, the cells and the elements. The other 53
   files of `view` use no name those three declare, and none of the three uses a name of
   another:

   | Subject | Files | Lines | Names it uses from the rest of `view` | Names the rest uses from it |
   |---|---|---|---|---|
   | assets | 9 | 854 | 2 | 0 |
   | view helpers | 6 | 557 | 3 | 0 |
   | view variables | 13 | 1,999 | 15 | 0 |

3. **The view helpers are why `view` imports `configuredmember`.** All 16 of its imports from
   that package are in the six `ViewHelper...` files.

The figures come from the names one file of `view` uses that another declares at the top level
and not as private, with comments left out. A name the file declares for itself is not counted,
and a name declared in two files is counted for the file whose parameters the call has. Count
again at each step: the compiler is the check of the names a moved file needs, and the layer
check of the direction.

## The layout

Every package stays one level below the root. `asset`, `viewhelper` and `viewvariable` are
features beside `view`, and import it as `controller` and `routing` do.

| Package | Files | Lines | Imports |
|---|---|---|---|
| `core` | 19 | 2,241 | nothing of the project |
| `cake` | 13 | 1,785 | `core` |
| `configuredmember` | 9 | 1,499 | `core`, `cake` |
| `entity` | 6 | 491 | `core`, `cake`, `configuredmember` |
| `view` | 53 | 6,759 | `core`, `cake` |
| `asset` | 9 | 854 | `core`, `cake`, `view` |
| `viewhelper` | 6 | 557 | `core`, `cake`, `configuredmember`, `view` |
| `viewvariable` | 13 | 1,999 | `core`, `cake`, `view` |
| `controller` | 10 | 1,366 | `core`, `cake`, `configuredmember`, `view` |
| `routing` | 9 | 1,823 | `core`, `cake`, `view` |
| `model` | 14 | 1,375 | `core`, `cake`, `configuredmember`, `controller` |
| `ui` | 14 | 1,253 | `core`, `routing`, the root |
| the root | 2 | 322 | `core`, `cake`, `configuredmember`, `entity`, `view`, `asset`, `viewhelper`, `viewvariable` |

`view` is then 30% of the main source, and no longer imports `configuredmember`. No package is
in a cycle.

## Scope

In scope: which package the 28 files of the three subjects are in.

Out of scope:

- Any change in behaviour. Every step is a move, and the existing tests are the check that
  nothing changed.
- The layout of the tests and the fixtures. Their imports follow the moves.
- The id of the view variable index, `com.daveme.chocolateCakePHP.viewvariableindex.v4`. It is in
  every release since 1.0.0, and names no package of the source.
- The names that stay with `view`: the id of the view file index, the id of the toggle action
  and the cache names of `ViewFile` and `RenderingControllers`.
- Renaming declarations and files. Every file keeps its name, with the prefix the flat `view`
  gave it.
- Visibility. The names that cross to `view` are public or internal already.
- `AGENTS.md` and the layer check. The three packages are features, which the layout there
  already describes, and the script holds them to it as they are.

## The names that spell out a package

Five identifiers of the moved files spell out `view`. The core plan left every such name alone as
persisted. These five are not held by anything a user has, so each follows its class:

| Name | Now | Becomes | Why it can change |
|---|---|---|---|
| The id of the action | `...view.GotoAssetUsagesAction` | `...asset.GotoAssetUsagesAction` | Keymaps name an action by its id, and the action is in no release. The last is 1.1.0 |
| The id of the asset usage index | `...view.assetusageindex.AssetUsageIndex` | `...asset.AssetUsageIndex` | The index is in no release, so no user has its data |
| The key of the rendering aliases | `...view.ViewHelperReceivers.renderingAliases` | `...viewhelper.ViewHelperReceivers.renderingAliases` | It names a `Key` of a cached value, which is in memory only |
| The cache of the sources | `...view.viewvariableindex.ContributingSourceWalk` | `...viewvariable.ViewVariableSourceWalk` | The same. It takes the name the class has had since `code-organization-view-names` |
| The cache of the names | `...view.viewvariableindex.ViewVariableNames` | `...viewvariable.ViewVariableNames` | The same |

Each `...` is `com.daveme.chocolateCakePHP`. None of the five is an import, so none is a
dependency, and the layer check reads none of them. No test and no other file names one.

This holds while 1.2.0 is not released. If it ships before step 1 is merged, the id of the action
and the id of the index stay as they are.

## Decisions this changes

| Earlier | Now |
|---|---|
| The core plan made `view` one package, and left packages inside it unplanned | `view` stays one package with nothing inside it. Three subjects it never reads are packages beside it |
| The view split plan had `view/asset`, `view/helper` and `view/variable`, each above its own `index` package | The same three groups, one level below the root, each with its index among its other files, as `configuredmember` has |
| The core plan kept every name that spells out a package | Five that no user holds follow their class |

These stand: every package is one level below the root, `ConfiguredMemberFieldTypeProvider` and
`AllIndexes.kt` are in the root, and the imports between features go one way.

## Plan

Each step moves its files with `git mv`, changes their package line, adds the imports of the
names of `view` they use, and has `plugin.xml`, the root and the tests follow. No file left in
`view` gains an import. `./gradlew ktlintFormat` puts the changed imports in order.

The names listed in each step are what to expect, and not the list to add from. A moved file
gains an import only for a name the compiler reports as unresolved, since neither ktlint task
reports an unused import. A step whose imports differ from its list says so in its progress.

No step depends on another. They are stacked so that `plugin.xml` and `AllIndexes.kt` are
changed by one branch at a time, the smallest first.

### Step 1: `asset` (`code-organization-asset-package`)

Nine files: `AssetCompletionContributor`, `AssetFiles`, `AssetGotoDeclarationHandler`,
`AssetMethodPatterns`, `AssetToUsagesGotoRelatedProvider`, `AssetUsageDataIndexer`,
`AssetUsageIndex`, `AssetUsages` and `GotoAssetUsagesAction`.

- One file gains imports of `view`: `AssetToUsagesGotoRelatedProvider` uses `viewFileOf` and
  `isElementFile`. The second is internal, and is declared in
  `ElementToUsagesGotoRelatedProvider.kt`. It stays there.
- `AllIndexes.kt` imports `ASSET_USAGE_INDEX_KEY` and follows.
- `plugin.xml` names a class of the nine on five lines, and the `id` of the action follows
  with its `class`.
- The id of the index in `AssetUsageIndex.kt` follows.
- 19 test files import a name of the nine, on 25 lines.

### Step 2: `viewhelper` (`code-organization-viewhelper-package`)

Six files: `ViewHelperGotoDeclarationHandler`, `ViewHelperInViewCompletionContributor`,
`ViewHelperInViewHelperCompletionContributor`, `ViewHelperInViewHelperTypeProvider`,
`ViewHelperInViewTypeProvider` and `ViewHelperReceivers`.

- Four files gain imports of `view`, six lines in all: `viewFileOf` in the goto declaration
  handler and the completion contributor in a view, `ViewFile` and `viewFileOf` in the type
  provider in a view, and `ViewFile` and `RenderingControllers` in `ViewHelperReceivers`.
- `ConfiguredMemberFieldTypeProvider` imports `ViewHelperReceivers` and follows. It is then
  the root's only import of the package.
- `plugin.xml` names a class of the six on five lines.
- The name of the key in `ViewHelperReceivers.kt` follows.
- 8 test files import a name of the six, on 8 lines.

### Step 3: `viewvariable` (`code-organization-viewvariable-package`)

Thirteen files: the ten named `ViewVariable...`, and `RawViewVar`, `IndirectViewVariables` and
`UndefinedViewVariableInspectionSuppressor`.

- Seven files gain imports of `view`, 22 lines in all, of 15 names. Two files have 15 of the
  lines, for what they read of the view file index: `ViewVariableSourceWalk` ten and
  `ViewVariableASTDataIndexer` five.

  | File of `view` | Names | Used by |
  |---|---|---|
  | `ViewFile.kt` | `ViewFile`, `viewFileOf` | `RawViewVar`, the suppressor, the completion contributor, the type provider, `ViewVariableIndexService`, `ViewVariableSourceWalk` |
  | `ViewFileCache.kt` | `ViewFileCache` | `ViewVariableIndexService` |
  | `ViewFileIndexService.kt` | `ViewFileIndexService`, `ViewReference`, `templateKeyOfName` | `ViewVariableASTDataIndexer`, `ViewVariableSourceWalk` |
  | `ViewFileReferences.kt` | `ViewReferenceMatcher`, `RelativeRender`, `relativeRenderOf`, `indexedReferencesTo`, `templatePathsOf` | `ViewVariableSourceWalk` |
  | `ViewFileDataIndexer.kt` | `ReferencePluginContext` | `ViewVariableASTDataIndexer` |
  | `TemplateNameLiterals.kt` | `extractTemplateNames` | `ViewVariableASTDataIndexer` |
  | `TemplateNames.kt` | `resolveTemplateKey` | `ViewVariableASTDataIndexer` |
  | `TemplatePath.kt` | `TemplatePath` | `ViewVariableSourceWalk` |

  One of the names is internal, `extractTemplateNames`, and stays internal.
- Two names look as if they cross and do not. `ViewVariableASTDataIndexer` has private
  `findMethodDeclarations` and `parseMethodDeclaration` of its own, and calls those, not the
  two of `ViewReferenceScan.kt`. `templatePathsOf` is declared in `TemplatePathSetters.kt` too,
  taking a list of setters, and the walk calls the one of `ViewFileReferences.kt`.
- `AllIndexes.kt` imports `VIEW_VARIABLE_INDEX_KEY` and follows.
- `plugin.xml` names a class of the thirteen on four lines.
- The names of the two caches in `ViewVariableIndexService.kt` follow. The id of the index in
  `ViewVariableKeys.kt` stays.
- 32 test files import a name of the thirteen, on 102 lines. `BaseTestCase` is one of them, for
  `ViewVariableIndexService`.

The view variables are found by walking the references the view file index records, so this is
the widest of the three imports of `view`. It is the dependency the feature has, and it goes one
way.

## Not planned

- **A package for the cells.** The 17 cell files and the rest of `view` use each other.
  `ViewFileDataIndexer` uses the scan in `CellReferenceScan.kt`, and `ViewFileLineMarker` uses
  eight names of the cells. The cells use the template names, the lookup and what creates a view
  file. A package beside `view` would be in a cycle with it.
- **A package of what the features share.** What the three use of `view`, with what that uses
  in turn, is 25 files and 4,071 lines: the template names, the lookup and the view file index.
  Eleven of those files each reach all the others, `ViewFile.kt` among them. It would be the
  largest package and not a small shared one. With it, the cells could be a package too, once
  `createViewFile`, `createProjectFile` and `ViewFileCreatedHandler` moved down. That can be
  planned on its own.
- **`ViewFile` in `cake`.** `viewFileOf` is in that group of eleven for one call, of
  `ViewFileIndexService.templateKeyOfPath`, which reads only a `TemplatesDir`, the settings and
  a path. With it and `isElementFile` in `cake`, `asset` would not import `view`, and
  `viewhelper` would import it for `RenderingControllers` alone. It is a move of declarations
  and not of files, and the three packages do not need it.
- **Moving `isElementFile`.** `asset` imports it from the file of a goto related provider. It
  is one line of import, and where the function is declared is a question for `view`.
- **Packages for the elements or the templates.** They are what the rest of `view` is about.
- **The tests.** Each CakePHP version keeps its copy of a test, and the directories stay.

## Ordering against open work

Two branches are open in worktrees. `behavior-support` is 34 commits ahead of `main` and 540
behind, and changes ten files of the main source, none of them in `view`. `route-attributes` is
three commits ahead and changes none. Neither changes a file this plan moves.

Open pull requests were not looked at: `gh` was not logged in.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Every step: the main source and the tests compile, `./gradlew ktlintCheck` passes, and
  `scripts/check-package-layers.sh` passes. The script is the check that `view` imports none of
  the three: such an import is a cycle, since each of them imports `view`.
- Every step is a move when, outside package lines, import lines, `plugin.xml` and the lines
  of the five names, the diff of the main source is empty, and under `src/test` every changed
  line starts with `import`. Those are one line of the main source in step 1, one in step 2 and
  two in step 3. No other line of either source tree names a moved class in full today, outside
  `plugin.xml`. To find any the plan missed, search both trees for
  `com.daveme.chocolateCakePHP.` on a line that is not a package or an import line, before and
  after. No file imports a name of its own package.
- Step 1: the tests make the action themselves, so none reads its id. Look the action up by the
  new id in the IDE that `./gradlew runIde` starts, and see that it has its shortcut.
- Step 1, of cake5: `AssetCompletionTest`, `AssetGotoDeclarationTest`,
  `AssetToUsagesGotoRelatedTest`, `AssetUsagesTest`, `GotoAssetUsagesActionTest` and
  `PluginSupportTest`, with `AllIndexesRebuildTest`.
- Step 2, of cake5: `ConfiguredHelperTest`, `ControllerSideHelperTest`,
  `FrameworkNotIndexedControllerHelperTest` and `DisabledPluginTypeProvidersTest`.
- Step 3, of cake5: `ViewVariableTest`, `ViewVariableASTDataIndexerTest`,
  `ViewVariableCallsTest`, `ViewVariableResolutionTest`, `ViewVariableSourcesCacheTest`,
  `CellViewVariableTest`, `ElementReferenceIndexingTest` and `PluginAwareViewKeysTest`, with
  `ViewVariableASTParsingTest` and `AllIndexesRebuildTest`.
- After step 3, list the packages each package imports and compare with the table of the
  layout.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-view-siblings`, in the worktree
  `worktree/code-organization-view-siblings`.
- Decided before it was written: the three packages are beside `view` and import it, with no
  package of shared code between them, and the cells stay in `view`.
- Changed after review: the five names that spell out `view` and that no user holds follow their
  class. The id of the view variable index stays.
- Changed after a second review: the imports of step 3 are 22 lines of 15 names, not 24 of 17.
  The count took the private `findMethodDeclarations` and `parseMethodDeclaration` of
  `ViewVariableASTDataIndexer` for the two of `ViewReferenceScan.kt`, and `templatePathsOf` for
  the overload of `TemplatePathSetters.kt`. Every other name of the three steps was read again
  at the line that uses it. The plan now says to add imports from what the compiler reports.

### Session #2

Each step's PR is based on the branch of the step before it, in the worktree
`worktree/code-organization-view-siblings`.

- Step 1, `code-organization-asset-package`: done, as planned. The new id of the action was looked
  up in the IDE the tests run in, and not in `runIde`: it finds the action, with its shortcut.
- Step 2, `code-organization-viewhelper-package`: done, as planned. `view` no longer imports
  `configuredmember`.
- Step 3, `code-organization-viewvariable-package`: done, as planned, with the 22 imports of 15
  names. The imports between the packages are those of the layout's table.
