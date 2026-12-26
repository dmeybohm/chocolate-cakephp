# Code organization: one spelling

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for five changes. Each was planned as its own branch and PR, and they are commits of one
branch and PR instead, `code-organization-spellings`, in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- [code-organization-template-words](code-organization-template-words.md);
- [code-organization-index-scans](code-organization-index-scans.md);
- [code-organization-entry-guards](code-organization-entry-guards.md);
- the things spelled two ways, which is this plan;
- [code-organization-homes](code-organization-homes.md);
- [code-organization-plugin-xml](code-organization-plugin-xml.md).

Five small things are each written two ways, about half and half, and `AGENTS.md` says which for
none of them. The earlier plans had left three of the five as they are, and each was taken up
again: all three change, under [Decisions this changes](#decisions-this-changes).

1. **A directory is `Dir` in half the names and `Directory` in the other half.**

   | Spelling | Declared names | Places in the main source | The most used |
   |---|---|---|---|
   | `Directory` | 40 | 275, in 35 files | `appDirectory` (44), `cellDirectory` (23), `cakeTwoAppDirectory` (20) |
   | `Dir` | 39 | 310 | `projectDir` (62), `templatesDir` (49), `TemplatesDir` (29), `templatesDirOfViewFile` (25) |

   The inside files plan gave the two a meaning: `Dir` is in a name only for a `TemplatesDir`,
   the type, and `Directory` is a `VirtualFile`. The names do not keep to it, and a reader
   cannot see it in them. `projectDir` and `baseDir` are a `VirtualFile`, and `appDirectory`,
   `elementDirectory` and `cellDirectory` are a `String`. The types are
   split the same way: `TemplatesDir` is one, and `TopSourceDirectory`, `AppDirectory` and
   `SrcDirectory`, in `cake/AppDirectories.kt`, the other three. So `templatesDirsOfSourceFile`
   is beside `topSourceDirectoryFromSourceFile`. The word alone is spelled out: `directory` is
   in 230 places, as `TemplatesDir.directory` and as a parameter, and `dir` in 2.
2. **An extension function writes `this.` where it needs none.** 100 places in 22 files, and 63
   of them in three: `core/ASTNodes.kt` (26), `cake/ClassKinds.kt` (22) and `cake/ClassNames.kt`
   (15). 5 of the 100 are needed: two in `core/NavigationPopup.kt`, where a local has the
   member's name, and the `this.title = title` of the three dialogs of `ui`. The other
   files with an extension function name the receiver's members bare.
3. **A list that closes on a line of its own ends with a comma in half the cases.** Of the
   argument and parameter lists whose closing parenthesis has its own line, 267 end with a
   trailing comma and 275 do not. 46 files have only the first, 49 only the second, and 47
   both.
4. **`settings` is the first parameter of three functions in four.** 179 functions take the
   settings: 130 first, and 49 somewhere after, in 25 files. `cake` has 19 of the 49, `view`
   10 and `model` 6. `cake/ViewFile.kt` has `viewFileOf(settings, file)` and
   `isElementFile(file, settings)`, and three functions take `phpIndex, settings` in that order.
5. **What a thing has of its argument is `...Of` in about 100 names and `...From...` in 33.**
   Both are used for the same argument: `templatesDirsOfSourceFile` and
   `defaultPathOfSourceFile` beside `topSourceDirectoryFromSourceFile` and
   `cellDirNameFromSourceFile`, `templatesDirOfViewFile` beside
   `pluginRootDirectoryFromViewFile`, `actionOwnerKindOf(settings, file)` beside
   `actionOwnerPathFromFile(settings, file)`. The 33 are in 167 places in 52 files of the main
   source, and 77 in 14 test files.

One name beside these: `helperBlackList`, in `CakeTwoClassConventions`, is the ten helper classes
of CakePHP 2's own tests, which are left out of the helpers. It does not say what it lists.

## Scope

In scope: the spelling of a directory in a name of several words, the `this.` an extension
function does not need, the trailing commas of the main source, where the settings are in a
parameter list, and the `From` of 33 names.

Out of scope:

- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is.
- What is saved. `ChocolateCakePHP.xml` keeps `appDirectory` and `cake2AppDirectory`, through
  `@OptionTag`.
- What the user reads. The labels of the settings pages say "directory".
- The packages and the check of their layers. Step 1 renames a file of `cake`. No file changes
  its package.
- The names of the tests and of what they declare: `NestedAppDirectoryTest`, and the
  `templatesDirectory` of `BaseTestCase`, which 77 test files read. The tests follow only where
  they name what a step renames.
- The earlier feature logs, which keep the names of their day.
- The `TODO` comments.

## Decisions this changes

| Earlier | Now |
|---|---|
| The inside files plan: "`Dir` is in a name only for a `TemplatesDir`, the type, and `Directory` is a `VirtualFile`". The consistency plan then listed `Dir` beside `Directory` among the names that drift, and did not plan it | A name of several words says `Dir`, and the word alone is `directory`. What a name holds is said by its type. `Dir` is the spelling of the names used most and of the type the vocabulary names, and the one rule leaves no name out |
| The generations plan left the `this.` of an extension function, since ktlint has no rule for it | They go once, and `AGENTS.md` says so. Most rules of `AGENTS.md` have no check either |
| The consistency plan measured `trailing-comma-on-call-site` and `trailing-comma-on-declaration-site` and left them off, with the rules that "would rewrite how the source wraps, not catch a slip" | Both are on for the main source. They add a comma to a list that is wrapped already, and move no line |

## Plan

### Step 1: `Dir` (`code-organization-dir`)

The rule, for the "Names" section of `AGENTS.md`: a name of several words says `Dir`, as
`TemplatesDir`, `projectDir` and `appDir` do. The word alone is `directory`.

The 40 names, each with `Directory` to `Dir` and `Directories` to `Dirs`:

| Kind | Names |
|---|---|
| Types | `TopSourceDirectory`, `AppDirectory`, `SrcDirectory` |
| Settings and what they are read from | `appDirectory`, `cakeTwoAppDirectory`, `rootDirectory`, `configuredDirectory`, `configuredDirectories`, `appDirectoryTextField`, `cakeTwoAppDirectoryTextField` |
| Conventions | `elementDirectory`, `layoutDirectory`, `cellDirectory`, `overrideDirectory`, `dataViewDirectory`, `takesDataViewDirectory`, `hasRoutingPrefixDirectories` |
| Functions | `topSourceDirectoryFromSourceFile`, `appOrSrcDirectoryFromSourceFile`, `appRootDirectoryFromViewFile`, `pluginRootDirectoryFromViewFile`, `pluginRootDirectoryFromTemplatesDir`, `matchesAppDirectory`, `matchesCakeTwoAppDirectory`, `matchesNestedAppDirectory`, `cakeTwoAppDirectoryAbove`, `isCakeTwoPluginDirectory`, `isCakeTwoTemplatesDirectory`, `configuredCakeTwoPluginOfDirectory`, `createDirectoriesIfMissing`, `dataViewDirectoryOf`, `ownDirectoryContext`, `prefixDirectoriesOf` |
| Other properties, parameters and locals | `topSourceDirectory`, `topDirectories`, `templatesDirectory`, `pluginDirectory`, `ownDirectory`, `cakeTwoPluginDirectoryNames`, `cakeThreeOrLaterTemplateDirectoryNames` |

With them, the constant `DEFAULT_APP_DIRECTORY` becomes `DEFAULT_APP_DIR`, and the file
`cake/AppDirectories.kt` becomes `cake/AppDirs.kt`.

What is saved stays:

- `SettingsState.appDirectory` is saved under its own name, so it becomes
  `@OptionTag("appDirectory") var appDir`.
- `SettingsState.cakeTwoAppDirectory` has `@OptionTag("cake2AppDirectory")` already, and keeps
  it.

Five of the new names are in use, each in one file, as a local or a property: `appDir`,
`cellDir`, `pluginDir`, `rootDir` and `topSourceDir`. Where a rename would meet one of them in
the same scope, the two are told apart there by what each is.

What stays as it is: the word alone, in its 230 places, and the platform's own `isDirectory`,
`PsiDirectory` and `guessProjectDir`.

The tests name four of the 40, in 83 places on 78 lines of 25 files: `appDirectory` (53),
`cakeTwoAppDirectory` (14), `rootDirectory` (8) and `cellDirectory` (8). They follow.

The step is a commit for the types and their file, one for the settings with the tag, one for
the conventions, one for the rest, and one for `AGENTS.md`.

#### Tests

Before the rename, check that `SettingsTest` or `PluginConfigSerializationTest` does both of
these for `appDirectory` and `cake2AppDirectory`: reads a saved state that has the options
under those names, and writes a state back with the options under the same names. If a half
is missing, add it first and see it pass.

### Step 2: no `this.` (`code-organization-this`)

The 95 that are not needed go, in 21 files. The 5 that tell a member from a local or a
parameter of the same name stay.

The "Objects and functions" section of `AGENTS.md` gains a line: an extension function names its
receiver's members without `this.`.

With it, in a commit of its own, `helperBlackList` becomes `testHelperNames`, with a line of
comment that says they are the helpers of CakePHP 2's own tests.

### Step 3: the trailing commas (`code-organization-trailing-commas`)

`.editorconfig` gains, for `*.{kt,kts}`:

```ini
ij_kotlin_allow_trailing_comma = true
ij_kotlin_allow_trailing_comma_on_call_site = true
ktlint_standard_trailing-comma-on-call-site = enabled
ktlint_standard_trailing-comma-on-declaration-site = enabled
```

and the section for `src/test` turns the two rules off, as it does `max-line-length`.

`./gradlew ktlintFormat` then adds the commas. The first act of the step is a trial of that, to
read what the two rules of ktlint 2.0.0 change:

- The 275 lists the search found should each gain a comma. The search read parentheses only.
  The rules also cover a `when` entry of several conditions, a destructuring and the parameters
  of a lambda, so ktlint's count will differ.
- If a rule moves a line or joins two, it is the wrong rule for this step, and the step is
  cut down to the other, or dropped and noted here.

The "Formatting" section of `AGENTS.md` gains a line: a list that closes on a line of its own
ends with a comma, except in the tests.

### Step 4: the settings first (`code-organization-settings-first`)

The 49 functions take `settings` as their first parameter. An extension function's receiver
is not a parameter, and stays ahead of it.

| Package | Functions |
|---|---|
| `cake` | 19 |
| `view` | 10 |
| `model` | 6 |
| `configuredmember`, `controller` | 3 each |
| `asset`, `cell`, `viewvariable` | 2 each |
| `routing`, `viewfileindex` | 1 each |

25 of them are private. The tests call six, in about 50 places: `isInConfiguredPlugin`,
`routeTargetControllers`, `templateKeyOfPath`, `isCakeTwoController`, `cakeTwoPluginName` and
`templateKeysOf`.

In each of the 49 the settings are the one parameter of their type, so a call left in the old
order does not compile. A call that names its arguments is not touched.

The line of `AGENTS.md` that says a function that takes the settings takes no `project` beside
them gains: and takes them first.

The step is a commit for each package, and one for `AGENTS.md`.

### Step 5: `Of` (`code-organization-of`)

The rule, for the "Names" section of `AGENTS.md`: what a function gives of its argument says
`Of`, as `viewFileOf` and `templatesDirOfViewFile` do.

The 33 names, each with `From` to `Of`, by where they are declared:

| Package | Names |
|---|---|
| `cake` | `actionOwnerPathFromFile`, `controllerPathFromControllerFile`, `topSourceDirectoryFromSourceFile`, `appOrSrcDirectoryFromSourceFile`, `appRootDirectoryFromViewFile`, `pluginRootDirectoryFromViewFile`, `pluginRootDirectoryFromTemplatesDir`, `cellNameFromCellFile`, `cellNameFromClassFqn`, `cellNameFromPath`, `cellPathFromCellFile`, `cellDirNameFromSourceFile`, `tableClassFqnFromAlias`, `tableClassFqnFromLocatorCall`, `tableAliasesFromClassFqn`, `tableNameFromClassFqn`, `viewHelperClassesFromFieldName`, `componentFieldClassesFromFieldName`, `modelFieldClassesFromFieldName`, `viewHelperTypeFromFieldName`, `componentOrModelTypeFromFieldName`, `templateNamesFromExpression`, `templateArgumentFromLiteral` |
| `view`, `viewfileindex` | `actionNamesFromControllerMethod`, `actionNamesFromCall`, `controllerPathFromPath` |
| `routing` | `routeTargetFromArray`, `routeTargetFromString`, `targetFromArray`, `routeControllerNameFromClass` |
| `core`, `cell`, `viewvariable` | `allAncestorTypesFromFQNs`, `cellCallsFromReceiver`, `variableTypeFromSource` |

Five of them are renamed by step 1 as well, and get both: `topSourceDirOfSourceFile`.
`allAncestorTypesFromFQNs` becomes `allAncestorTypesOfFqns`, since the rest of the source
writes `Fqn`.

14 names keep their `From`, because it belongs to a verb in front of it and not to what is
given: `completeFromClasses`, `completeFromLoadedMembers`, `removeFromStart`, `removeFromEnd`,
`rendersFromUnreadPaths`, `tryToNavigateFromView`, `createViewActionPopupFromLocations`, the two
`show...PopupFromEditor`, the two `resolveExpressionTypeFrom...` and the three
`extract...From...`. The private `projectClassesFrom` keeps it as well: it says where a walk
starts.

The tests follow, in 77 places in 14 files. `actionNamesFromControllerMethod` is 20 of them
and `templateNamesFromExpression` 12.

This is the step with the least to show for its size: 244 places for one word. It goes last,
and the plan stands without it.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **The word `directory` alone as `dir`.** `TemplatesDir.dir` and `dir: VirtualFile` say less
  than what they replace, and the platform spells the word out in `isDirectory`.
- **Where a companion sits.** The generations plan counted ten at the top of their class and
  eight at the bottom, and left each where it is. Nothing has changed since.
- **The other rules of ktlint that wrap.** `function-signature`, `argument-list-wrapping` and
  the rest, which the consistency plan measured, would move lines. They stay off.
- **Trailing commas in the tests.** The tests are exempt from the limit on a line's length for
  the same reason: their aesthetics are their own.
- **A check for steps 2, 4 and 5.** ktlint has no rule for any of them. The lines in
  `AGENTS.md` say them.

## Ordering against open work

- `behavior-support` (#325) and `route-attributes` (#362) are far behind `main`. A branch that
  merges `main` after a step follows its renames in its own files. Steps 1 and 5 are one
  replacement each for most names.
- `move-controller-method-line-marker`, local and not yet a PR, moves a file that names
  `actionNamesFromCall` and `actionNamesFromControllerMethod`, which step 5 renames.
- [code-organization-template-words](code-organization-template-words.md) moves six functions
  of `cake/TemplateNames.kt` to a new file, and steps 1 and 4 change two of them. Its step 2
  goes before these steps, or after them, and not between.
- [code-organization-index-scans](code-organization-index-scans.md) renames a parameter of
  `scanViewReferences`, which step 4 reorders. Either goes first.

Step 1 goes before step 5, which renames five of the same functions. Step 3 changes the most
files, each by a character or two, so it is the one to merge soon after it is opened. Steps 2
and 4 depend on nothing.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: the main source and the tests compile, and `SettingsTest`,
  `PluginConfigSerializationTest`, `ComposerJsonTest`, `ConfigFormTest`, `NestedAppDirectoryTest`,
  `AutoDetectionGatingTest` and `CellActionMethodTest`. A search of the main source for
  `Directory` or `Directories` after a lower case letter finds the two option tags and the
  platform's own names.
- Step 2: the main source compiles, and `ASTParsingTest`, `StringsTest` and `PhpClassesTest`.
  A search of the main source for `this\.` finds the 5.
- Step 3: `./gradlew ktlintCheck` passes, and the main source compiles. The diff has commas and
  nothing else.
- Step 4: the main source and the tests compile, and `AnchoredPluginPathTest`,
  `RouteTargetModelTest`, `ViewVariableDataIndexerTest` and `ClassTemplateLookupTest`.
- Step 5: the main source and the tests compile, and `TemplateNameWalkTest`, `PhpClassesTest`,
  `RouteTargetModelTest`, `ClassConventionsTest` and `ControllerActionMethodTest`. The diff has
  no line that changes by more than the word.
- Every step: `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-spellings`.
- The counts are from `main` at 29a18dca, by search. A declared name is one a `fun`, `val`,
  `var`, `class`, `object` or `interface` declares, or a parameter. The lists of finding 3 are
  those whose closing parenthesis is first on its line.
- The three settled parts were gone through with the author before the plan was written, and
  all three were confirmed as changes.
- Changed after review: the plan was to spell the word out, as `Directory`, with the names built
  on `TemplatesDir` and the platform's `projectDir` left as they are. That rule left out the
  names used most. The author asked which types say `Directory`: three, all in one file and in
  no test. The rule is `Dir` for every name of several words, the settings among them, with the
  tag that keeps what is saved.
- Changed after a review of the six plans: the test of step 1 said to read the saved names. It
  says to write them back as well.

### Session #2

- The five steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used. No earlier branch of the stack had added a name for a step to take in.
- Step 1: done as planned, after a commit that adds the missing test. `PluginConfigSerializationTest`
  read and wrote `cake2AppDirectory` already, and nothing did for `appDirectory`. The new test reads
  both options and writes them back, and passed before the rename and after it. The other thing
  saved of these settings is the state the indexes were built in, which holds their values and not
  their names.
- Two names went with the 40, since the rule covers them and the count had looked for a capital:
  `directoryInTemplatesDir` is `dirInTemplatesDir`, and the local `directoryRow` of `ConfigForm` is
  `dirRow`.
- The tests follow for three names and not four. The `cellDirectory` of `CellActionMethodTest` is a
  property the tests declare, and stays, as do two parameters of `BothVersionsLayoutNavigationTest`.
- No rename met a name in the same scope. `MissingCell.kt` has a local `appDir` made from
  `settings.appDir`, which is qualified, and the `cellDir` of `Cells.kt` is a local of another
  function than the one that reads the property. The other three are in files the renames did not
  bring the name to.
- Step 2: 94 went, in 18 files, and the 5 stay. Three of the 94 are in `Settings` and one in
  `ViewFileLocation`, which are members and not extension functions.
- Step 3: cut down to the call sites, by the rule of the step. The trial of both rules added 282
  commas, and the rule for declarations also moved a line in four places: it puts the `;` after the
  last constant of three enums on a line of its own, in `AssetFiles.kt`, `CakeTwoChainResolver.kt`
  and `ViewCallKind.kt`, and the arrow of a `when` entry of two conditions in `MethodNodes.kt`. So
  `trailing-comma-on-declaration-site` and `ij_kotlin_allow_trailing_comma` are not set, and
  parameter lists are still written both ways. The rule for call sites added 153 commas in 58
  files, one of them `build.gradle.kts`, and moved nothing. The line of `AGENTS.md` speaks of
  argument lists.
- Step 4: the 49 functions, in ten commits and one for `AGENTS.md`. The private class
  `SourceFileReferences` of `ViewFileDataIndexer.kt` takes the settings second, and was left, since
  the step is about functions.
- Step 5: the 33 names, and the 14 and `projectClassesFrom` keep theirs. One import of
  `TemplateGotoDeclarationHandler.kt` moved to stay in order. Every other line changes by the word.
- Verified: the compiled classes of the main source were compared before and after steps 1, 2, 3
  and 5. But for the names that were renamed, and the text of the null checks Kotlin writes, their
  instructions are the same, so no rename or missing `this.` reads anything else. The targeted tests
  of each step pass, for CakePHP 5 and for the other versions' copies. `ktlintCheck` and
  `check-package-layers.sh` pass for each commit of code, and the searches of the Verification
  section find what it says. The full suite was left to CI.
