# Code organization: the remainders

## Status

Planned and implemented 2026-12-25, a PR for each step. This follows
[code-organization-generations](code-organization-generations.md), whose steps are merged. It is a
plan for seven changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 5e499ed9, where the main source is 22,478 lines of Kotlin in 178 files and
fifteen packages, rated the organization 8 of 10 again. The packages, their layers, the file
names, the sizes, the doc comments of the entry points and the formatting hold. The review read
about a third of the source closely and searched the rest.

It gave eight reasons for the missing points. Three were decided by earlier plans, and are under
[Not planned](#not-planned). One was a rule of the first plan that the review read as a slip, and
step 5 replaces the rule. What is left is seven things:

1. **The kind of a view call is a string.** `viewCallResolution` and `viewCallNames` take
   `method: String`, which is `"element"` or `"render"`, and `viewCallResolution` returns null
   for any other. Beside `ViewCallResolution.kt`, the two words are written in 10 files of `view`:

   | File | Writes |
   |---|---|
   | `ElementMethodPattern.kt`, `RenderMethodPattern.kt` | two objects of 24 lines each, the same but for the word |
   | `ViewFileLineMarker.kt`, `MissingViewFile.kt` | the same `when` that turns the pattern that accepts a call into its word |
   | `ElementGotoDeclarationHandler.kt`, `TemplateGotoDeclarationHandler.kt` | the word as an argument |
   | `KnownTemplateValues.kt`, `MissingViewFileInspection.kt` | a set of the two words each, `VIEW_NAME_METHODS` and `METHOD_NAMES` |
   | `MethodTemplateNames.kt`, `TemplatePathSetters.kt` | a test of a call's name against `"render"`, with no test of what it is called on |

   The two objects are `PatternCondition`s, and the objects plan counted them as values
   something needs. Nothing needs them as that: each of their 7 uses calls
   `accepts(call, ProcessingContext())` itself, and neither is given to a platform pattern, as
   `CellMethodPattern`, `FindMethodPattern` and `TableLocatorMethodPattern` are with `.with(...)`.
2. **Three companions hold the private functions of a file.** `AGENTS.md` says a function is
   top-level unless something has to hold it, and that a companion holds the functions that make
   or find an instance. Of the 24 companions, 6 hold the signatures of a type provider and 13
   hold constants or functions that give an instance. The other 5 also hold 16 private functions
   that are neither:

   | Companion | Lines, of the file's | Private functions that make no instance |
   |---|---|---|
   | `view/MissingViewFile` | 197 of 252 | 9, with 4 constants only they read |
   | `cell/MissingCell` | 84 of 221 | 2 |
   | `cell/MissingCellAction` | 67 of 192 | 1 |
   | `cell/CellCallTemplates` | 21 of 74 | 1 |
   | `ConfiguredMemberFieldTypeProvider` | 23 of 173 | 3, with 1 constant |

   The class `MissingViewFile` is 19 lines over a companion of 197. `MissingCell.kt` has it both
   ways in one file: `sourcePath` and `templateOf` are private in the companion, and
   `appTemplatesDir` is private at the top level under it.
3. **Slips of an earlier hand**, each too small for a step:
   - `ViewFileIndex` and `ViewVariableIndex` filter their input with
     `val isEqual = file.fileType.name == "PHP"` and `isEqual` under it. `ConfiguredMemberIndex`
     has the same test on three lines and `AssetUsageIndex` on one.
   - `core/PhpTypes.kt` has two `lookupCompleteType`. The second has no doc comment, a block
     body, and a `return` inside its `return if`.
   - `findRelativeFile`, in `core/ProjectFiles.kt`, splits its path with `"/".toRegex()` into
     `pathPartsList` and `pathPartsArray`. `virtualFilesToPsiFiles`, above it, fills a set in a
     loop of five lines.
   - `viewFileGutterMarker` writes its builder chain of five calls twice, once for each icon.
   - `hasFieldAlready`, in `core/Completion.kt`, has `if (hasField) { return@any true }` and a
     `return@any` on its last line. `completeFromClasses`, above it, and
     `completeFromLoadedMembers` default a parameter to `arrayListOf()`.
   - The two `!!` of the source: `configured!!` in `ConfiguredMemberFieldTypeProvider`, under a
     `determined` that already says `configured != null`, and `it.variable!!` in
     `view/TemplatePathSetters.kt`.
   - Lines wrapped that fit: `val settings =` over `Settings.getInstance(...)` in 6 files, 4 of
     `model` and 2 of `controller`, and `object FindMethodPattern :` over its supertype in the 5
     pattern objects of a method.
   - `AGENTS.md` says an argument list goes one argument to a line. 8 calls put all their
     arguments on one line of their own, in `ViewHelperReceivers` (2),
     `ControllerFieldGotoDeclarationHandler` (2), `ControllerFieldTypeProvider`,
     `ViewHelperInViewTypeProvider`, `ViewFileDataIndexer` and `RawViewVar`. Three more wrap
     after some of them: the call of `lookUp` in `ClassTemplateLookup.resolution`, and those of
     `TemplateContext` and `SourceFileReferences` in `ViewFileDataIndexer.kt`.
   - `{  controllerPathFromPath() }`, with two spaces, in `ViewFileIndexService.kt`, and a closing
     brace on a line of its own after a condition in `isProbablyTableLocatorClass`.
4. **Two functions are several.** `SourceFileReferences` has eight `index...` functions, and
   seven take one kind of call or assignment. `indexLayoutReferences` is 69 lines: five loops over
   five sources of a layout name, each ending in the same `addLayout`, with two `continue`s
   between them that decide which of the later loops run. `unresolvedTemplateKeysOf`, in
   `cake/TemplateKey.kt`, is 37 lines, most of them one expression for three anchors, and
   chooses between `ByRootRule` and `UnderPath` twice in it.
5. **A version that goes on is spelled two ways.** The first plan decided that what holds from a
   version on says `AndLater`, and that a test of whether one thing is of such a version says
   `OrLater`. The source follows it, and `AGENTS.md` does not say it. So the settings have
   `cakeThreeOrLaterEnabled` beside `cakeThreeAndLaterPluginConfigs`, and
   `EditPluginEntryDialog` has `cakeThreeOrLater` beside `CAKE_THREE_AND_LATER_VERSION`. The
   review read the two as one name spelled two ways, and a rule that a reader takes for a slip
   costs more than it gives. Both words mean the same versions.

   | Spelling | Main source | Tests |
   |---|---|---|
   | `AndLater`, `_AND_LATER` | 13 names, on 61 lines of 20 files | 3 of them, on 302 lines of 96 files |
   | `OrLater`, `_OR_LATER` | 18 names | |

   `CakeThreeAndLaterPluginConfig` is 314 of the 367 uses, most of them in the tests, which also
   name `cakeThreeAndLaterPluginConfigs` and `cakeFourAndLater`.
   Two files are named for their class: `CakeThreeAndLaterChainResolver.kt` and
   `CakeThreeAndLaterRouteRules.kt`.
6. **Six names carry more than what the function gives.** Three say when to call them:
   `referencingElementsInSmartReadAction`, `lookupVariablesFromViewPathInSmartReadAction` and
   `lookupVariableTypeFromViewPathInSmartReadAction`. The first has that in its doc comment too,
   and the third has no doc comment. Three say whose type they are about, in
   `model/QueryBuilderTypes.kt`: `wrapInPluginSpecificTypeForQueryBuilder`, `unwrapFrom...` and
   `is...`. Beside them the source has `viewFileOf`, `templateKeysOf` and `RouteRules.resolve`.
7. **`core/ASTNodes.kt` is three subjects.** It is 431 lines and 52 declarations: the tests of a
   node's kind and the loops over its children, to line 105; the calls and declarations of
   methods, to line 240; and the values of strings, to line 400. The inside files plan and the
   template names plan each added a subject to it. `test/core` has `StringNodesTest`,
   `ASTParsingTest` and `ViewVariableASTParsingTest`, and the main source has no `StringNodes.kt`.

## Scope

In scope: the kind of a view call, the private functions of five companions, the slips, the two
long functions, the spelling of the versions, the six names, and the three subjects of
`ASTNodes.kt`.

Out of scope:

- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is. No index version changes.
- The packages and the check of their layers. Step 1 adds a file to `view` and takes two away,
  step 5 renames two files with their classes, and step 7 adds two files to `core`. No file
  changes its package.
- What is saved. `CakeThreeAndLaterPluginConfig` is stored under `@Tag("CakeThreePluginConfig")`,
  which stays, and no other string of the source has either spelling in it.
- The earlier feature logs, which keep the names of their day.
- The tests, other than the lines that name what a step renames or changes the parameters of.
- The `TODO` comments.

## Plan

### Step 1: the kind of a view call (`code-organization-view-call-kinds`)

A new file, `view/ViewCallKind.kt`:

```kotlin
/**
 * A call on `$this` that names a view file: `$this->element('sidebar')` or
 * `$this->render('index')`.
 */
enum class ViewCallKind(val methodName: String) {
    ELEMENT("element"),
    RENDER("render");

    companion object {
        /**
         * The kind of [call], or null when it is neither.
         */
        fun of(call: MethodReference): ViewCallKind? = ...
    }
}
```

`of` tests what the two patterns test: that the first child of the call is the variable `this`,
and the name of the method, ignoring case.

| Today | After |
|---|---|
| `viewCallResolution(settings, callingFile, method: String, name)` | takes `kind: ViewCallKind`, and the test that `method` is one of the two words goes |
| `viewCallNames(settings, callingFile, method: String, call)` | takes `kind` |
| `ElementMethodPattern`, `RenderMethodPattern` | gone, with their files |
| the `when` over the two patterns in `ViewFileLineMarker` and `MissingViewFile.viewMethodOf` | `ViewCallKind.of(call)` |
| `ElementMethodPattern.accepts(x, ProcessingContext())` in `ElementGotoDeclarationHandler` | `ViewCallKind.of(x) == ViewCallKind.ELEMENT` |
| `RenderMethodPattern.accepts(x, ProcessingContext())` in `TemplateGotoDeclarationHandler` and `MethodTemplateNames` | `ViewCallKind.of(x) == ViewCallKind.RENDER` |
| `method == "element"` in `MissingViewFile.allOf` | `kind == ViewCallKind.ELEMENT` |
| `VIEW_NAME_METHODS` in `KnownTemplateValues.kt` | the method names of the entries |
| `METHOD_NAMES` in `MissingViewFileInspection` | the method names of the entries, and `"settemplate"` |
| `it.name == "render"` in `actionNamesFromControllerMethod`, of `MethodTemplateNames.kt` | `it.name == ViewCallKind.RENDER.methodName` |
| `name.equals("render", ignoreCase = true)` in `TemplatePathSetters.kt` | `name.equals(ViewCallKind.RENDER.methodName, ignoreCase = true)` |

`RenderMethodPattern` is read for a controller's `$this->render()` too, in
`MethodTemplateNames.kt`. The kind is of the call and not of the file it is in, as the pattern
was.

The last two rows keep their own test and take only the word from the kind. Neither tests what
the call is on, and the first compares the case, so `ViewCallKind.of` in their place would
change which calls they take.

What stays a string:

- The names the indexers search a file for, `callsOnThis("render")` in `viewfileindex` and
  `isThisCall("element")` in `viewvariable`. `view` imports `viewfileindex`, so the index cannot
  name a type of `view`, and a scan of the text of a file is about the word.
- `ViewReferenceData.methodName`, which the index stores.
- `"render"` in `cell/CellCallTemplates.kt` and `cell/CellGotoDeclarationHandler.kt`. It is the
  `render()` of a cell, called on what `cell()` gives and not on `$this`, and is another method.

#### Tests

No new test class. 21 calls of `viewCallResolution` in the tests pass the word, in 21 files of
five test classes: `ViewCallResolutionTest` and `PluginControllerSlashNameTest` for each of the
five versions, `PluginPrefixedTemplateTest` and `TemplateNamePathPartsTest` for four, and
`RootLevelViewCallResolutionTest` for three. They pass the kind, and the helpers of
`ViewCallResolutionTest` and `RootLevelViewCallResolutionTest` that take `method: String` take
the kind.

Before the change, it is checked whether a test has a call written in another case, as
`$this->Element('sidebar')`. If none has, `ElementGotoDeclarationTest` and
`TemplateGotoDeclarationTest` of CakePHP 5 get one each, and they pass before the change and
after it.

### Step 2: what a companion calls (`code-organization-companion-helpers`)

The 16 private functions become private functions of their files, under the class, and the 5
constants only they read go with them. Each companion keeps what makes an instance:

| Companion | Keeps | To the top level of the file |
|---|---|---|
| `MissingViewFile` | `allOf`, `of` | `callsOf`, `templateArgumentOf`, `knownVariableLiterals`, `viewMethodOf` if step 1 leaves it, `isReported`, `elementOptionsAreUnread`, `rendersFromUnreadPaths`, `hasUnreadTemplatePath`, `setsViewOutsideOf`; `MAX_SUPERCLASSES`, `MAX_ASSIGNMENT_CHAIN`, `VIEW_BUILDER_SETTERS`, `VIEW_FIELDS` |
| `MissingCell` | `of` | `sourcePath`, `templateOf` |
| `MissingCellAction` | the two `of` | `extendsCell` |
| `CellCallTemplates` | `of` | `renderOf` |
| `ConfiguredMemberFieldTypeProvider` | nothing, and goes | `isChainWithinBounds`, `isViewClassName`, `memberKindsForReceiver`; `MAX_CHAIN_LENGTH` |

A name that leaned on its class is checked where it lands. `sourcePath` and `templateOf` are
private to `MissingCell.kt`, which has no other function of those names.

The inside files plan said the companion of `ConfiguredMemberFieldTypeProvider` "keeps what is
its own", when it moved the functions that read a field signature to `core`. That was about
what does not go to `core`. The three functions read no format the class defines, and the
methods of the class call them, so by the rule they are functions of the file.

The six companions of the type providers stay as they are: their private functions write and
read a signature, which is what `AGENTS.md` gives a companion.

`AGENTS.md` gains a line under "Objects and functions", after the paragraph on what a companion
holds: a private function of a companion is held to the same. One that neither makes or finds
an instance nor reads or writes a format only the class defines is a private function of the
file, whether the class calls it or the companion does.

The line does not reach the type providers. `variableSignature` and `variableSignatureParts` of
`ViewVariableTypeProvider` are private, and stay in its companion, because they write and read
its signature. Of the 16 that move, 13 are called by a companion's `of` or `allOf` and the 3 of
`ConfiguredMemberFieldTypeProvider` by the methods of the class, so the line is about what a
function does and not about what calls it.

#### Tests

None change. The functions are private before and after.

### Step 3: the slips (`code-organization-slips`)

| Where | Today | After |
|---|---|---|
| the four indexes | the test of the file type, written three ways | `FileBasedIndex.InputFilter { file -> file.fileType.name == "PHP" }`, on one line, in each |
| `core/PhpTypes.kt` | the second `lookupCompleteType` | a doc comment, and an expression body that calls the first with `PhpIndex.getInstance(project)` |
| `findRelativeFile` | `split("/".toRegex())`, two locals | `childPath.split('/').filter { it.isNotEmpty() }`, spread into the call |
| `virtualFilesToPsiFiles` | a loop that adds what is not null | `files.mapNotNullTo(LinkedHashSet()) { ... }` |
| `viewFileGutterMarker` | the chain twice | the icon and the tooltip chosen first, and the chain once |
| `hasFieldAlready` | two `return@any` | one expression: a field of the name, or a property tag of it |
| `completeFromClasses`, `completeFromLoadedMembers` | `= arrayListOf()` | `= emptyList()` |
| `ConfiguredMemberFieldTypeProvider.fieldTypeOnClass` | `configured!!` | a test of `configured` the compiler can follow |
| `templatePathSettersOf` | `it.variable!!` | `mapNotNull` over the variable |
| 6 files of `model` and `controller` | `val settings =` over its value | one line |
| `CellMethodPattern`, `FindMethodPattern`, `TableLocatorMethodPattern` | `object X :` over its supertype | one line. The other two go in step 1 |
| the 11 calls of the problem, and any other the search finds | several arguments to a line | one argument to a line, or the call on one line where it fits |
| `ViewFileIndexService.kt`, `cake/ClassKinds.kt` | two spaces, and a brace on its own line | as the lines around them |

The search for the argument lists is for a line that continues a call and has a comma with an
argument after it. A list of literals, as the extensions of `AssetFiles.kt` are, is not an
argument list to wrap.

`mapNotNull` over `it.variable` gives the same list: the assignments are filtered by
`isFieldOfThis(it.variable, "viewPath")`, which a null variable does not pass.

The step is a commit for each row or pair of rows that go together.

#### Tests

No test names `findRelativeFile`. The features that read a configured path call it. Before the
rewrite, `test/core` gets a `ProjectFilesTest` for it, with a path that has a leading, a
trailing and a doubled slash, and one that names no file.

### Step 4: the two long functions (`code-organization-layout-names`)

**`indexLayoutReferences`.** The five sources of a layout name become one private function of
`SourceFileReferences` that gives the names, and `indexLayoutReferences` is the guard, the loop
over the conventions, and one loop that adds each name:

```kotlin
/**
 * A layout name a file gives, with the reference to index for it once its plugin prefix is read.
 */
private class LayoutName(val name: String, val reference: (pluginPrefix: String?) -> ViewReferenceData)
```

| Source | Read when |
|---|---|
| the second parameter of a `render()` call | always |
| a view builder call that sets the layout | always |
| `$this->layout()` or `$this->setLayout()` | in a file that is not a controller |
| a `$this->layout =` assignment | in a file that is not a controller, or by conventions that read the property |
| the `layout` field of a class | in a controller, by conventions that read the property |

The last column is what the two `continue`s say today, written as the condition of each source.
The names are given in the order of the table, which is the order they are added in today, so
the list the index stores for a key is the same.

**`unresolvedTemplateKeysOf`.** It becomes a `when` over the three anchors, and the keys under
the template paths and the default path come from a private function, `keysUnderPaths`. The two
places that choose between `ByRootRule` and `UnderPath` stay two. A template path is joined with
`joinTemplateKey`, which drops the empty parts of a path, and the default path is used as it is
written, so one function for both would change a key.

#### Tests

None change. `LayoutNavigationTest` covers the five sources through the index, and
`ViewCallResolutionTest`, `TemplateNamePathPartsTest` and `PluginControllerSlashNameTest` the
keys of a name. What `ViewFileDataIndexer.map` gives for the fixtures of `LayoutNavigationTest`
is logged before the change and after it, and the two logs are the same, lists in their order.

### Step 5: one word for the versions (`code-organization-or-later`)

Every `AndLater` becomes `OrLater`, and every `_AND_LATER` becomes `_OR_LATER`. This replaces the
rule of the first plan: a name that covers a version and those after it says `OrLater`, whatever
it names.

| Today | After |
|---|---|
| `CakeThreeAndLaterPluginConfig` | `CakeThreeOrLaterPluginConfig` |
| `Settings.cakeThreeAndLaterPluginConfigs` | `cakeThreeOrLaterPluginConfigs` |
| `ViewConventions.CakeThreeAndLater` | `ViewConventions.CakeThreeOrLater` |
| `ViewConventions.cakeFourAndLater`, and `fourAndLater` in its companion | `cakeFourOrLater`, `fourOrLater` |
| `CakeThreeAndLaterClassConventions` | `CakeThreeOrLaterClassConventions` |
| `CakeThreeAndLaterChainResolver`, and its file | `CakeThreeOrLaterChainResolver` |
| `CakeThreeAndLaterRouteRules`, and its file | `CakeThreeOrLaterRouteRules` |
| `cakeThreeAndLaterPluginName`, `cakeThreeAndLaterTemplateDirectoryNames` | `cakeThreeOrLaterPluginName`, `cakeThreeOrLaterTemplateDirectoryNames` |
| `cakeThreeAndLaterNames`, `cakeThreeAndLaterClasses` | `cakeThreeOrLaterNames`, `cakeThreeOrLaterClasses` |
| `CAKE_THREE_AND_LATER_VERSION` | `CAKE_THREE_OR_LATER_VERSION` |

None of the 13 new names is in use today, so no two names become one.

The search is for the spelling and not for the list: `AndLater`, `andLater`, `_AND_LATER` and
`and_later`, in `src`, `scripts`, `.github`, the build files, `AGENTS.md` and `README.md`. Today
only the main source and the Kotlin tests have any, and the fixtures, the PHP tests and
`plugin.xml` have none. After the step the search finds nothing outside `features/`.

A comment that says "CakePHP 3 and later" in words stays as it is. It is a sentence, and the
rule is for names.

`AGENTS.md` gains a section, "Names", after "Objects and functions":

- A name says which CakePHP versions it covers. A version alone, as `CakeTwo`, means that
  version only.
- A name that covers a version and those after it says `OrLater`: `cakeThreeOrLaterEnabled`,
  `CakeThreeOrLaterRouteRules`, `CAKE_THREE_OR_LATER_VERSION`. No name says `AndLater`.

The step is three commits: the two files renamed with their classes, the other names, and
`AGENTS.md`.

#### Tests

The 302 lines of the 96 test files that name `CakeThreeAndLaterPluginConfig`,
`cakeThreeAndLaterPluginConfigs` or `cakeFourAndLater` follow. None is added. `PluginConfigSerializationTest` is the check that saved settings are read as before.

### Step 6: the plain names (`code-organization-plain-names`)

| Today | After | Named in |
|---|---|---|
| `ViewFileIndexService.referencingElementsInSmartReadAction` | `referencesTo` | 2 files of the main source, 10 of the tests |
| `ViewVariableIndexService.lookupVariableTypeFromViewPathInSmartReadAction` | `variableType` | 3, and 5 |
| `ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction` | `variables` | 2, and 7 |
| `ViewVariableIndexService.variableExistsInViewPath` | `hasVariable` | 2, and 9 |
| `String.wrapInPluginSpecificTypeForQueryBuilder` | `String.asQueryBuilderType` | 2 files of the main source |
| `String.unwrapFromPluginSpecificTypeForQueryBuilder` | `String.tableOfQueryBuilderType` | 4 |
| `String.isPluginSpecificTypeForQueryBuilder` | `String.isQueryBuilderType` | 3 |

Each of the first four says in its doc comment what its name said: that it is called in a read
action, with the indexes ready. `lookupVariableTypeFromViewPathInSmartReadAction` gets the doc
comment it lacks. The view vocabulary plan left the three of `ViewVariableIndexService` because
"view path" there means a view file, outside the template lookup. They take a `ViewFile` now,
and the new names say nothing of a path.

The private functions of `ViewVariableIndexService` that are named after the public ones follow:
`lookupVariableTypeByKey` and `variableNamesInViewPath`.

The "Names" section of `AGENTS.md`, which step 5 adds, gains a line: a name does not say when to
call the function or whose type it gives. The doc comment does.

The step is a commit for each of the two services, one for the query builder types, and one for
`AGENTS.md`.

#### Tests

The tests that name the four functions of the services follow, 75 lines in 21 files.
None is added.

### Step 7: the three subjects of `ASTNodes.kt` (`code-organization-ast-files`)

| File | Holds | From lines |
|---|---|---|
| `core/ASTNodes.kt` | the tests of a node's kind, `forEachChild`, `firstChildOrNull`, `hashElementKey`, `hashElementValueNode` | 1 to 105, 424 to 431 |
| `core/MethodNodes.kt` | `MethodCallParts`, `parameterNodes`, `readMethodCall`, `collectMethodCalls`, `MethodDeclaration`, `methodDeclarations`, `methodDeclaration`, `isCompactCall` | 106 to 240, 406 to 423 |
| `core/StringNodes.kt` | `stringLiteralValue`, `isInterpolatedString`, `plainStringValue`, `plainVariableName`, `StringPart`, `stringParts`, `joinedParts`, `isConcatenation`, `concatenationOperands`, `plainContents` | 241 to 400 |

The declarations move as they are. A private test of a kind that only the moved functions read,
as `isModifierList` is, moves with them. One that both files read stays in `ASTNodes.kt` and is
`internal`.

`StringNodesTest` then has the file it is named for. `core/VariableAssignments.kt` is a fourth
subject and already its own file.

#### Tests

None change. A test imports a function by its package, and no package changes.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **One guard for the entry points.** 45 lines test `DumbService.isDumb` and 99 call
  `Settings.getInstance`. The inside files plan decided it, and the generations plan again: the
  guards are not one check, and each returns what its own platform method needs.
- **The two completion contributors of `viewhelper` that open alike.** About 30 lines of each
  are the same. The inside files plan left "the openings the platform asks for", and the objects
  plan the provider classes nested in them.
- **The size of `view`.** 24 files and 3,436 lines, with the lookup of a template beside the
  actions and markers that show it. The core plan decided against packages inside it, and the
  view split and view siblings plans say why.
- **The other long functions.** `ViewHelperReceivers.helperMemberType`, of 45 lines, and
  `ConfiguredMemberFieldTypeProvider.fieldTypeOnClass`, of 50, are each one decision with its
  cases, and the comments in them say which case is which.
- **Making the two name tests of step 1 follow `ViewCallKind.of`.** `actionNamesFromControllerMethod`
  compares the case of `render`, where PHP does not, and neither it nor `TemplatePathSetters.kt`
  tests that the call is on `$this`. Step 1 gives them the word and leaves the tests. Changing
  what they take is a fix, with a test of its own.
- **The signatures of `accepts` on four lines.** They fit on one. ktlint's `function-signature`
  would decide it, and the consistency plan left that rule off.
- **The long names that say what a function does**, as
  `extractVariablesFromMixedTupleAssignment` does. Step 6 is for a name that says something else.
- **`ViewFileIndexService.kt` holding the key of its index and the types it stores.** Each index
  is read in one file, and what it reads is there with it.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` into `view`. No step changes that file.
- `behavior-support` (#325) and `route-attributes` (#362) are far behind `main`. A branch that
  merges `main` after steps 5 and 6 follows the renames in its own files. For step 5 that is one
  replacement of `AndLater` by `OrLater` over what the branch adds.

Step 1 goes before step 2, which moves `viewMethodOf` only if step 1 leaves it. Step 3 goes
after both, so that it wraps the lines they leave. Steps 4 to 7 do not depend on each other.
Step 5 changes the most files, 116, and each of them by a word, so it is the one to merge soon
after it is opened.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: `ViewCallResolutionTest`, `ElementGotoDeclarationTest`, `TemplateGotoDeclarationTest`,
  `ViewFileLineMarkerTest`, `RootLevelViewFileLineMarkerTest` and `MissingViewFileInspectionTest`.
  A search of `view` for `"element"` and `"render"` finds them in `ViewCallKind.kt` and nowhere
  else.
- Step 2: `MissingViewFileInspectionTest`, the tests of the missing cell and its action, and
  `ConfiguredHelperTest` and `ConfiguredComponentTest`.
- Step 3: the main source compiles, and after each commit the tests of the file it changes. A
  search for `!!` in the main source finds nothing.
- Step 4: `LayoutNavigationTest`, `ViewFileDataIndexerVariableTest`, `ViewCallResolutionTest`,
  `TemplateNamePathPartsTest` and `PluginControllerSlashNameTest`, for CakePHP 5 and 2.
- Step 5: the main source and the tests compile, and `SettingsTest`,
  `PluginConfigSerializationTest`, `ClassConventionsTest`, `EditPluginEntryDialogTest` and
  `PluginFormTest`. A search of the repository outside `features/` for `AndLater`, `andLater`,
  `_AND_LATER` and `and_later` finds nothing. The diff has no line that changes by more than
  the word.
- Step 6: `ViewVariableTest`, `ViewVariableResolutionTest`, `CustomFinderTest` and the tests
  that name `referencesTo`.
- Step 7: the main source and the tests compile, and `StringNodesTest`, `ASTParsingTest` and
  `ViewVariableASTParsingTest`.
- Every step: `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-remainders` in the worktree
  `worktree/code-organization-remainders`.
- The counts are from `main` at 5e499ed9. The companions were counted by what each holds at its
  own depth: 24 companions in 23 files, `ViewConventions.kt` having two.
- The review that led here raised three things the earlier plans had settled. They are listed
  under Not planned, with the plan that decided each.
- Changed after review: the plan was to write the first plan's rule of `AndLater` and `OrLater`
  into `AGENTS.md`. The rule goes instead. Every `AndLater` becomes `OrLater`, with the forms
  in capitals, as a step of its own, step 5, and the "Names" section says the one word. The
  plain names are step 6 and `ASTNodes.kt` step 7.
- Changed after review: the line step 2 adds to `AGENTS.md` said a private function that a
  companion's functions call goes to the file. That would have taken the signature functions out
  of the companions of the type providers, which the step keeps. The line is now about what the
  function does, and names the two things a companion keeps.
- Changed after review: the search that verifies step 1 could not pass. `TemplatePathSetters.kt`
  compares a name with `"render"` too, and neither it nor `MethodTemplateNames.kt` was in the
  table of the step. Both take the word from `ViewCallKind.RENDER.methodName` and keep their
  test, so the search finds the two words in `ViewCallKind.kt` alone.

### Session #2

- Step 1, `code-organization-view-call-kinds`: done as planned. No test had a call written in
  another case that goto declaration reads, so `ElementGotoDeclarationTest` and
  `TemplateGotoDeclarationTest` of CakePHP 5 got one each first, and both passed before the
  change. `viewMethodOf` goes, so step 2 does not move it. The source is compiled as Kotlin 1.8,
  which has no `entries` on an enum, so the kinds are read with `values()`.
- Step 2, `code-organization-companion-helpers`: done as planned, with 15 functions to move, as step 1
  took `viewMethodOf`. The functions of `MissingViewFile` have their constants above them.
- Step 3, `code-organization-slips`: done as planned. `ProjectFilesTest` passed before
  `findRelativeFile` was rewritten and after it. The search for argument lists found six calls the
  plan did not count, and they are wrapped too: the two of `navigateToViews` in
  `TemplateGotoDeclarationHandler`, the three of `processValues` in the two index services, and that
  of `RawViewVar` in `ViewVariableDataExternalizer`. An arrow with two spaces after it in
  `core/Completion.kt` went with the others.
- Step 4, `code-organization-layout-names`: done as planned, except that `indexLayoutReferences` takes
  the `ScannedReferences` of the file rather than four lists of it, as it passes them all on to
  `layoutNamesOf`. What `ViewFileDataIndexer.map` gives was logged before the step and after it, for
  the 302 files that `LayoutNavigationTest`, `ViewFileDataIndexerVariableTest`,
  `ViewBuilderTemplatePathTest` and `ViewPathTest` index, for every version. The two logs are the
  same.
- Step 5, `code-organization-or-later`: done as planned. The line planned for `AGENTS.md`, "No name says
  `AndLater`", would have been the one thing the search for the spelling finds, so it says "No other
  word is used for this" instead.
- Step 6, `code-organization-plain-names`: done as planned. The two private functions of
  `ViewVariableIndexService` are now `variableTypeFromSource` and `variableNames`.
- Step 7, `code-organization-ast-files`: done as planned. `isModifierList` is the one private test that
  moved, and none had to become `internal`.
