# Code organization: a core package and a flat view

## Status

Planned 2026-12-23. This follows [code-organization](code-organization.md),
[code-organization-view-split](code-organization-view-split.md),
[code-organization-loose-ends](code-organization-loose-ends.md) and
[code-organization-polish](code-organization-polish.md), whose steps are merged. It is a plan for
five changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at d2cf3e82, where the main source is 22,417 lines of Kotlin in 176
files and 24 packages: the root, 13 below it, 7 under `view`, and an `index` package under three
of those.

1. **Fifteen of the 24 packages are in one import cycle.** The root, `cake`, `completion`,
   `composer`, `configuredmember`, `entity`, `index`, `navigation`, `view/asset` and its index,
   `view/element`, `view/helper`, `view/template` and its index, and `view/variable/index`.
2. **Two packages cause it.** Each holds what everything imports beside what imports upward:

   | Package | Imported by other packages | Imports upward |
   |---|---|---|
   | the root | `Settings`, `SettingsState`, `PluginConfig`, `CakeIcons` | `CakePhpAutoDetector`, which reads `composer` and `index`, and `ConfiguredMemberFieldTypeProvider`, which reads `cake`, `configuredmember`, `entity` and `view/helper` |
   | `index` | the two modification trackers, read by the root, `entity`, `view/helper` and `view/template` | `AllIndexes.kt`, which names the index keys of `configuredmember` and of the three indexes under `view` |

   The rest of the cycle is a feature and its own index importing each other, in `view/template`
   and `view/asset`, which the view split plan accepted as one unit.
3. **The rule for what may import what is not written anywhere, and nothing checks it.** `cake`
   reads as the layer below the features, and `php` and `files` as the layer below that, but
   that is a reading of the imports and not a rule.
4. **The packages are of three depths and several are one or two files.** `completion` and `files`
   have one file each, and `composer`, `navigation`, `view/element` and `view/asset/index` two.
   There are two packages called `navigation` and four called `index`.

The figures come from the import lines, resolved to the file that declares each name, and from
the names one file of a package uses from another. Count again at each step.

## The layout

Every package is one level below the root. `core` holds what the others share and imports
nothing else of the project. `cake` imports only `core`. `view` is one package.

| Package | Files | Lines | Imports |
|---|---|---|---|
| `core` | 19 | 2,259 | nothing of the project |
| `cake` | 13 | 1,785 | `core` |
| `configuredmember` | 8 | 1,474 | `core`, `cake` |
| `entity` | 6 | 491 | `core`, `cake`, `configuredmember` |
| `view` | 81 | 10,279 | `core`, `cake`, `configuredmember` |
| `controller` | 10 | 1,366 | `core`, `cake`, `configuredmember`, `view` |
| `routing` | 9 | 1,823 | `core`, `cake`, `view` |
| `model` | 14 | 1,375 | `core`, `cake`, `configuredmember`, `controller` |
| `ui` | 14 | 1,253 | `core`, `routing`, the root |
| the root | 2 | 312 | `core`, `cake`, `configuredmember`, `entity`, `view` |

The sizes are as measured today, before step 2 moves a function of about 20 lines from `core` to
`configuredmember`. No package is in a cycle. The root is the plugin's wiring:
`ConfiguredMemberFieldTypeProvider` and `AllIndexes.kt`, which each name several features. Only
`ui` imports it.

`core` is these 19 files, in one package:

| From | Files |
|---|---|
| `php` | `ASTNodes`, `PhpClasses`, `PhpNames`, `PhpTypes`, `TypeSignatures`, `VariableAssignments` |
| `files` | `ProjectFiles` |
| the root | `Settings`, `SettingsState`, `PluginConfig`, `CakeIcons`, `CakePhpAutoDetector` |
| `composer` | `ComposerJson`, `JsonScanner` |
| `index` | `PhpFilesModificationTracker`, `CakePhpFilesModificationTracker` |
| `completion` | `Completion` |
| `navigation` | `CakeGotoRelatedItem`, `NavigationPopup` |

The first five rows are what has to be there for the cycle to end. `Settings` reads the
auto-detector, which reads `composer` and the tracker of the Cake files, so they move together.
Leaving any one of those files out brings a cycle back, or has `core` import a package above it.
`completion` and `navigation` are not needed for that. They are folded in because they are one
and two files that import nothing but what is in `core`, once step 2 is done.

## Scope

In scope: the packages of the main source and which of them a file is in.

Out of scope:

- Any change in behaviour. Steps 3 and 4 are moves, and the existing tests are the check that
  nothing changed. Steps 1 and 2 each change one thing that is not a move, named in the step.
- The layout of the tests and the fixtures. Their imports follow the moves. The `core`
  directory of the tests holds the tests that depend on no CakePHP version, and is not the tests
  of this package. It keeps its name.
- Persisted names: the ids of the indexes and the actions, the `@State`, `@Tag` and `@OptionTag`
  names of the settings, and the names `ViewFileCache`, `VIEW_FILE_KEY` and the cache keys are
  created with, which spell out a package but are only identifiers. `plugin.xml` follows a
  moved class's package and nothing else.
- Renaming declarations and files. Every file keeps its name.

## Decisions this changes

The earlier plans decided these the other way. They are changed here on purpose, for a layout
with fewer packages and one rule that can be checked.

| Earlier | Now |
|---|---|
| The view split plan gave `view` seven subpackages, and three of them an `index` package | `view` is one package. A feature and its index were already one unit |
| The loose ends plan left `Settings` in the root: the move is wide, and the cycle with `cake` would stay | `Settings` is in `core`. Step 2 of that plan took away its imports of `cake`, so the cycle does end |
| The loose ends plan kept the one-file packages `completion` and `files` | Both are in `core` |
| The loose ends plan kept `navigation` apart from `view/navigation` | It is in `core`, and `view/navigation` is in `view`, so the name is gone |
| The earlier plans left the settings and the wiring in the root | The root is the wiring only |

These stand: `ConfiguredMemberFieldTypeProvider` is in the root on purpose, `cake` is below
every feature, and `model` importing `controller` and `ui` importing `routing` go one way.

## Plan

### Step 1: `AllIndexes` in the root (`code-organization-all-indexes`)

`index/AllIndexes.kt` names the four index keys, so it is wiring, and moves to the root as it
is. `plugin.xml` names `AllIndexesStartupActivity` and follows, as do `ConfigForm`,
`PluginForm`, `DataViewsForm` and `AllIndexesRebuildTest`.

One call then points the wrong way. `CakePhpFilesModificationTracker` calls
`scheduleRebuildIfStateChanged` when composer.json or config/app.php changes, and the tracker
has to be in `core`, since the auto-detector reads it. So the tracker stops knowing about the
indexes: it runs the listeners it has been given after such a change, and
`AllIndexesStartupActivity`, which already checks the indexes when a project opens, gives it
`scheduleRebuildIfStateChanged`. This is the one change of the plan that is more than a move.

No test covers the call today, and none names `AllIndexesStartupActivity`. The rebuild now
depends on two things, so there are two tests:

- A change to the configured composer.json runs a listener given to the tracker.
- After `AllIndexesStartupActivity` has run for a project, such a change reaches the check. The
  first test passes with the registration missing, so it is not enough on its own.

The second needs something to see, since `scheduleRebuildIfStateChanged` returns at once in a
test. `AllIndexes.kt` has one seam of that kind already, `allIndexesRebuildRequester`. The way
the check is scheduled gets one beside it, a `@VisibleForTesting internal var` that the activity
calls on startup and gives to the tracker. The test puts a counter there, runs the activity,
changes composer.json and sees the count go up.

A listener is given with a parent disposable, as a message bus connection is, so that the one a
test adds ends with the test. Check whether the fixture runs the activity itself and keeps the
project between tests, and count from what is already there.

Considered and left out: `AllIndexes.kt` in `core`, asking the platform for the plugin's indexes
through `FileBasedIndexExtension.EXTENSION_POINT_NAME` in place of naming the keys. PhpStorm
2026.2 has that field. `core` would then know about indexes, and tell the plugin's from the
others by class name.

After this `index` holds the two trackers and nothing else.

### Step 2: the completion of loaded members (`code-organization-member-completion`)

`completion/Completion.kt` imports one name from a feature: `MemberTypeResult`, for
`completeFromLoadedMembers`. That function moves to `configuredmember`, in a file of its own,
`MemberCompletion.kt`. It shares `hasFieldAlready` with `completeFromClasses`, which stays, so
`hasFieldAlready` becomes internal. That is the one change that is not a move.

Its four callers follow: the two completion contributors of `controller` for components and for
models and tables, and the two of `view/helper`.

After this `Completion.kt` imports only `removeFromEnd` from `php`.

### Step 3: the `core` package (`code-organization-core-package`)

The 19 files of the table above move to `core`. The packages `php`, `files`, `composer`,
`index`, `completion` and `navigation` are gone, and the root is left with
`ConfiguredMemberFieldTypeProvider` and `AllIndexes.kt`.

- About 130 files of the main source and 176 of the 371 test files import a name that moves.
  The four most imported in the tests are `CakeThreeAndLaterPluginConfig` (96 files),
  `Settings` (81), `CakeTwoPluginConfig` (35) and `ThemeConfig` (27).
- An import of a name that is now in the file's own package is deleted, not rewritten.
  `JsonScanner.kt` imports `CakePhpAutoDetector` for a link in a doc comment, and that import
  goes.
- `plugin.xml` names `CakeIcons` in the `icon` of the two actions, and follows.
- Four test bodies name `CakeThreeAndLaterPluginConfig` in full, with its package:
  `PluginAwareViewKeysTest` of cake3, cake4, cake5 and cake6. Those four lines follow, and stay
  qualified. The main source names nothing in full outside its strings, which are identifiers
  and stay.
- None of the names the 19 files declare, the private ones included, is declared in two of
  them, and no two of the files share a name.
- The import order changes where a name moves, so run `./gradlew ktlintFormat` after the
  rewrite.

If the diff is too much for one review, the PR can have two commits, the files that move and
then the imports that follow. It cannot be two PRs: `navigation` reads `CakeIcons`, the
auto-detector reads `composer` and the tracker, and `Settings` reads the auto-detector, so a
part of it moved alone has `core` importing the root.

### Step 4: one `view` package (`code-organization-flat-view`)

The 81 files under `view` move to `view` itself, and its ten subpackages are gone.

- 110 import lines between files of `view` name what is now the file's own package, and are
  deleted.
- Outside `view`, `ControllerMethodLineMarker`, the two route rule classes, `AllIndexes.kt` and
  `ConfiguredMemberFieldTypeProvider` import from it and follow. So do 192 of the 371 test
  files.
- `plugin.xml` names a class of `view` on 27 lines.
- Two test bodies cast to `view.navigation.NavigateToViewPopupHandler` by its full name:
  `CellMethodLineMarkerTest` of cake5 and cake6. Those two lines follow, and stay qualified.
- No two of the 81 files share a name. Three names are declared in two files each. Two of the
  pairs are in `view/template` together today: `templateKeysOf` and `templatePathsOf`. The third
  comes together here: `templatePathSettersOf` is public in `TemplatePathSetters.kt`, taking a
  method, and private in `ViewFileDataIndexer.kt`, taking two lists. They are overloads, and
  the compiler is the check. If it reports them, this step does not rename one: say so and
  decide then.

The file names carry what the directories said: `Cell...`, `Asset...`, `ViewVariable...`,
`ViewHelper...`, `Template...`, `Element...`. Read the list of the 81 once they are side by side,
and note any whose subject its name no longer gives. Renaming them is not this step.

### Step 5: check the layers (`code-organization-layer-check`)

A script in `scripts`, with a test beside it as the other scripts have, run in the `validate`
job. It reads the package and import lines of the main source and fails when:

- a file is in a package more than one level below the root,
- a file of `core` imports another package of the project,
- a file of `cake` imports a package of the project other than `core`,
- a file outside `ui` imports the root, or
- the packages import each other in a cycle. `tsort` reports a loop and exits with 1, so the
  pairs of packages can be given to it.

`AGENTS.md` gains a short section on the layout: what `core`, `cake` and the root are for, the
rule for each, and the name of the script.

Imports only show a use of another package, which is all the rule is about.

## Not planned

- **The imports between features that go one way.** `model` reads the signatures of
  `ControllerFieldTypeProvider`, `ControllerMethodLineMarker` reads the template lookup of
  `view`, the route rules read `RenderingControllers`, and `ConfigForm` reads the detected
  prefixes of `CakeTwoRouteRules`. None is in a cycle. What they share cannot go to `core`,
  because it needs `cake`. Moving the signature format to `configuredmember` and the line marker
  to `view` would take two of them away, and can be planned on their own.
- **`cake` in `core`.** It is the layer of what CakePHP does, and `core` knows nothing of
  CakePHP beyond the settings.
- **Splitting `ConfiguredMemberFieldTypeProvider`.** It parses a field signature the same way
  `EntityVirtualFieldTypes` does, and its type logic could sit in `configuredmember`. It is in
  the root on purpose, and this plan leaves it whole.
- **Packages inside `view`.** It is 46% of the main source in one package. That is the price of
  one level, and step 4 says what to look at.
- **The tests.** Each CakePHP version keeps its copy of a test, and the directories stay.

## Ordering against open work

Two branches are open in worktrees. `behavior-support` is 34 commits ahead of `main` and 523
behind, and changes ten files of the main source: six under `configuredmemberindex`, a name `main`
no longer has, two in a new `behavior` package and two in `model`. `route-attributes` is three
commits ahead and changes none. Neither changes a file this plan moves, and both will meet steps 3
and 4 when they are brought up to `main`: the imports they have from a moved package are rewritten
then.

Steps 1 and 2 go first, since step 3 depends on what they leave. Step 3 goes before step 4 so
that the imports of `view` are rewritten once for `core` and deleted once for `view`. Step 5 goes
last, so that its first run reads what every other step leaves.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Every step: the main source and the tests compile, and `./gradlew ktlintCheck` passes.
- Step 1: `AllIndexesRebuildTest`, `PhpFilesModificationTrackerTest`, `SettingsTest`,
  `ConfigFormTest` and `AutoDetectionGatingTest` of cake5, with the two new tests. With the
  registration taken out of the activity, the second fails and the first passes.
- Step 2: `ConfiguredComponentTest`, `ConfiguredHelperTest` and `ConfiguredNameCompletionTest`
  of cake5. The sorted declarations before and after are the same, with `hasFieldAlready`
  internal.
- Steps 3 and 4 are moves when, outside package lines, import lines and `plugin.xml`, the diff
  of the main source is empty. Under `src/test` every changed line starts with `import`, other
  than the four lines of step 3 and the two of step 4 that name a class in full, where only the
  package changes. To find any the plan missed, search both source trees for
  `com.daveme.chocolateCakePHP.` on a line that is not a package or an import line, before and
  after. No file imports a name of its own package.
- Step 3: `SettingsTest`, `PluginConfigSerializationTest`, `ComposerJsonTest`, `JsonScannerTest`,
  `ASTParsingTest`, `ConfigFormTest` and `PluginFormTest`. The serialization test is the check
  that saved settings read as before.
- Step 4: the view tests of cake5 first: `TemplateGotoDeclarationTest`, `ViewFileLineMarkerTest`,
  `ViewVariableTest`, `ElementGotoDeclarationTest`, `MissingViewFileInspectionTest`,
  `AssetUsagesTest`, `CellCompletionTest` and `ControllerSideHelperTest`.
- After step 4, list the packages each package imports and compare with the table of the
  layout.
- Step 5: the script passes on the branch. It fails, and names the file, in each of these
  cases, one at a time:
  - an import of `cake` added to a file of `core`,
  - an import of `view` added to a file of `cake`,
  - a file moved to a package two levels down,
  - an import of the root added to a file of `routing`, which the root does not import, so that
    only the rule about the root can catch it, and
  - an import of `model` added to a file of `controller`. `model` imports `controller` already,
    so this is a cycle, and it breaks none of the other rules.

  Run from a checkout with a nested worktree, it reads no file of the worktree.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-core`.
- Decided in review before it was written: `core` is what has to move to end the cycle, with
  `completion` and `navigation` folded in; `view` is one package; the root is not folded in;
  and `AllIndexes.kt` goes to the root and not to `core`.
- Open pull requests were not looked at: `gh` was not logged in. The open work listed is the
  two branches with worktrees.
- Changed after review: step 1 tests that the startup activity registers the listener, and not
  only that the tracker runs one. Steps 3 and 4 list the six test lines that name a moved class
  in full, and the check of the test diff allows for them.
- Changed after a second review: step 5 is tried against a cycle, and against an import of the
  root, as well as against the other rules.

### Session #2

Each step's PR is based on the branch of the step before it, in the worktree
`worktree/code-organization-core`.

- Step 1, `code-organization-all-indexes`: done, as planned. The seam is
  `indexedStateCheckScheduler`, and the listener the activity adds ends with the tracker. With the
  registration taken out, only the test of the startup activity fails.
- Step 2, `code-organization-member-completion`: done, as planned.
- Step 3, `code-organization-core-package`: done, as planned. Outside package and import lines, the
  diff is the icon of the two actions and the four test lines that name a class in full.
- Step 4, `code-organization-flat-view`: done, as planned. The compiler takes `templatePathSettersOf`
  as overloads, so nothing is renamed. The imports between the packages are those of the layout's
  table. Two files have a name that no longer says what they are about: `ContributingSourceWalk`,
  which finds the sources of view variables, and `ExpandedNames`, which expands template names.
- Step 5, `code-organization-layer-check`: done. The script passes on the branch, and fails and names
  the file in each of the five cases, tried on a copy of the source. An import that goes up from
  `core` or `cake` is reported as a cycle too, since the packages above import them.

### Session #3

- Follow-up, `code-organization-view-names`, based on step 5: `ContributingSourceWalk` is
  `ViewVariableSourceWalk`, for the `ViewVariableSource` it finds, and `ExpandedNames.kt` is
  `ExpandedTemplateNames.kt`, with the names it declares. The cache keeps the name it is created
  with, as the persisted names do.
