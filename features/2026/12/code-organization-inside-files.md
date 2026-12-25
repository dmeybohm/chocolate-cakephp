# Code organization: inside the files

## Status

Planned 2026-12-25. Implemented, in six stacked branches. This follows
[code-organization-consistency](code-organization-consistency.md), whose steps are merged. It is a
plan for six changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at ad07659c, where the main source is 22,564 lines of Kotlin in 178 files
and fifteen packages, the root and fourteen below it. The packages, their layers, the file names,
the doc comments and the formatting hold, and CI checks the layers and the formatting. What is
left is inside the files, and most of it is in the files the earlier plans moved without
rewriting: the scans of the indexes, the type providers of `model` and `RawViewVar.kt`.

1. **A file shows more than other files use.** 18 top-level declarations and 3 member functions
   are public or `internal` and named in no other file, in the main source or the tests. A reader
   of `cake/TemplatesDir.kt` cannot tell `directoryInTemplatesDir`, which one function of the file
   calls, from `templatesDirectoryOfViewFile`, which 37 lines of the project name.
2. **The same code is in two places**, four times:
   - `ConfiguredMemberFieldTypeProvider` and `entity/EntityVirtualFieldTypes.kt` both read
     PhpStorm's field signature. Each declares `CLASS_RECEIVER_KEYS` and `UNRESOLVABLE_SIGNATURE`,
     `classOfReceiver` and `parseFieldSignature`, and each resolves a receiver signature to class
     names with the same three lines. The two `parseFieldSignature` differ in one test, of the
     field name.
   - `viewfileindex/ViewReferenceScan.kt` and `ViewVariableDataIndexer` both find the methods a
     file declares: `findMethodDeclarations`, `findMethodDeclarationsRecursive` and
     `parseMethodDeclaration`, about 50 lines each, the same but for the class they fill,
     `MethodInfo` in one and `MethodDeclarationInfo` in the other.
   - `AssetCompletionContributor.addCompletions` is 93 lines, and lists the files of a directory
     as completions twice, once for the app and once for each plugin.
   - `ReferencePluginContext`, in `ViewFileDataIndexer.kt`, is a class of one function, which
     calls `ViewConventions.resolveName`. `viewvariable` imports it to make one and call it.
3. **44 loops over the children of a node are written out**, in 9 files: `var child =
   node.firstChildNode`, `while (child != null)`, and `child = child.treeNext` at the end. Each
   is four lines around what the loop does, and in a `when` the last of them is easy to leave out
   of a branch. `ViewReferenceScan.kt` has 11, `core/ASTNodes.kt` 7.
4. **Four functions are several functions.** `ViewFileDataIndexer.map` is 101 lines: it scans a
   file for seven kinds of call and assignment, then indexes them.
   `TableLocatorTypeProvider.getType` is 98 lines in three branches, by the name of the method
   called. `templatesDirectoryOfViewFile` is 75, with the CakePHP 2 plugins and themes inside
   the loop that walks up the directories. `RawViewVar` has three `resolve...` functions that open
   with the same eight lines.
5. **Three kinds of name drift.** 21 functions of the project start with `get`, beside several
   hundred that are named for what they give, as `AGENTS.md` asks. `cake/ClassLookups.kt` has
   `getComponentSubclasses` above `componentFieldClassesFromFieldName`. The four externalizers
   are named three ways: `ViewFileDataExternalizer` and `AssetUsageDataExternalizer`,
   `ConfiguredMemberExternalizer`, and `ViewVariableRawVarsExternalizer`.
   `templatesDirectoryOfViewFile` is the one function that gives a `TemplatesDir` and spells the
   word out.
6. **`project` is passed beside `settings`.** `Settings` is a project service and holds its
   project, as `settings.project`. 47 functions and 9 classes, in 26 files, take both. Most of
   them are in `view`, 19, and `cake`, 13. A caller of `viewFileOf(project, settings, file)` has
   to have both to hand and gives the same two arguments everywhere.

The review also found slips too small for a step of their own, which step 1 takes with the
first finding:

- 7 class names are written out in full in the code, where an import would do: 5 in
  `viewvariable/RawViewVar.kt` and 2 in `view/TemplateGotoDeclarationHandler.kt`.
- 11 of the 12 goto declaration handlers override `getActionText` to return null, or to call
  the method they override. `GotoDeclarationHandler` has a default that returns null, and
  `EntityVirtualFieldGotoDeclarationHandler` already relies on it.
- `ElementToUsagesGotoRelatedProvider.computeContainerName` ends in an `if` whose two branches
  both give `parent.name`.
- `ViewReferenceScan.kt` has a private `isMethodDeclaration` that only calls `isClassMethod`.

## Scope

In scope: the visibility of declarations, the four duplications, the loops over child nodes, the
four long functions, the three kinds of name, and the `project` parameter where a function also
takes the settings.

Out of scope:

- The packages and the check of their layers. Step 2 moves declarations into two files of
  `core`, and step 5 renames two files with the objects in them. No file changes its package.
- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is. No index version changes.
- The tests, other than the lines that name what a step renames or changes the parameters of.
  Each CakePHP version keeps its copy of a test, and the directories stay.

## Plan

### Step 1: the small things (`code-organization-tidy`)

What only its own file uses becomes `private`. The counts are from a search of the main source
and the tests for each name, and the compiler has the last word on each:

| File | Becomes private |
|---|---|
| `AllIndexes.kt` | `indexedStateOf`, `scheduleRebuildIfStateChanged` |
| `asset/AssetFiles.kt` | `assetFileName` |
| `cake/ClassKinds.kt` | `isDefinitelyTableRegistryClass` |
| `cake/ClassConventions.kt` | `CakeThreeAndLaterClassConventions` |
| `cake/Tables.kt` | `tableClassFqnFromAlias` |
| `cake/TemplateNames.kt` | `conditionalCamelCaseToUnderscore` |
| `cake/Inflector.kt` | `matchUpperCase` |
| `cake/TemplateNameLiterals.kt` | `TemplateNameNode`, `templateNameNodes` |
| `cake/TemplatesDir.kt` | `pluginRootDirectoryFromViewFile`, `directoryInTemplatesDir` |
| `cell/MissingCellAction.kt` | `addMissingCellAction` |
| `core/NavigationPopup.kt` | `showPsiElementPopupFromEditor`, `CakePhpNavigationPresentationProvider` |
| `view/CreateViewFileAction.kt` | `mnemonicEscape` |
| `view/KnownTemplateValues.kt` | `knownAssignments` |
| `viewvariable/ViewVariablePsiScope.kt` | `enclosingScope` |
| `core/Settings.kt` | `Settings.classifyLegacyPluginConfig` |
| `entity/EntityAccessors.kt` | `EntityAccessors.isFrameworkEntityType`, `isEntityClass` |

The slips go with it: the 7 class names get imports, the 11 overrides of `getActionText` and
`isMethodDeclaration` go, and `computeContainerName` gives `parent.name`.

`AGENTS.md` gains a line under "Objects and functions": a declaration that only its own file
uses is `private`.

### Step 2: one copy (`code-organization-one-copy`)

**The field signature.** It is PhpStorm's format and not CakePHP's, so what reads it goes in
`core/TypeSignatures.kt`, which today holds `keyChar` alone:

| Today, in both files | After, in `core/TypeSignatures.kt` |
|---|---|
| `parseFieldSignature(expression)` | `fieldSignatureParts(expression)`, without the test of the field name |
| `classOfReceiver(receiver)`, `CLASS_RECEIVER_KEYS` | `classOfReceiverSignature(receiver)` |
| the three lines with `lookupCompleteType` | `classesOfReceiverSignature(project, phpIndex, receiver)` |
| `UNRESOLVABLE_SIGNATURE` | `UNRESOLVABLE_FIELD_SIGNATURE` |

Each caller keeps its own test of the field name: the type provider takes a name that starts in
upper case, and `completeEntityField` one that matches `[a-z_][A-Za-z0-9_]*`. The companion of
`ConfiguredMemberFieldTypeProvider` keeps what is its own: `isChainWithinBounds`,
`memberKindsForReceiver` and `isViewClassName`. `AGENTS.md` says a companion holds a format only
its class defines, and this one is defined by PhpStorm and read by two files.

**The methods a file declares.** One class and one function, in `core/ASTNodes.kt`, beside
`readMethodCall` and `collectMethodCalls`:

| Today | After |
|---|---|
| `MethodInfo(name, isPublic, offset)`, in `viewfileindex` | `MethodDeclaration(node, name, isPublic)`, |
| `MethodDeclarationInfo(name, isPublic, offset, astNode)`, in `viewvariable` | with `offset` read from the node |
| `findMethodDeclarations(node)`, twice | `ASTNode.methodDeclarations()` |
| `parseMethodDeclaration(node)`, twice | `ASTNode.methodDeclaration()`, null for a node that declares no method |

`core/ASTParsingTest` and `core/ViewVariableASTParsingTest` name the old functions and follow.

**The asset completions.** The two loops of `AssetCompletionContributor.addCompletions` become
one private function that adds the files of a directory, given the plugin name to put before
each, or null. The function it leaves is under 50 lines.

**`ReferencePluginContext`.** It goes, with `referencePluginContext`. Its two callers call
`ViewConventions.resolveName(name, settings)`, which is all it did, and `viewvariable` imports
one name less from `viewfileindex`.

### Step 3: one loop over the children (`code-organization-child-loops`)

`core/ASTNodes.kt` gains two functions, and `firstChildWhere(node, predicate)`, which is the
second of them under another name, goes:

```kotlin
/**
 * Calls [action] on each direct child of this node, in order.
 */
inline fun ASTNode.forEachChild(action: (ASTNode) -> Unit) {
    var child = firstChildNode
    while (child != null) {
        action(child)
        child = child.treeNext
    }
}

/**
 * The first direct child of this node that [predicate] accepts.
 */
inline fun ASTNode.firstChildOrNull(predicate: (ASTNode) -> Boolean): ASTNode? {
    forEachChild { if (predicate(it)) return it }
    return null
}
```

The 44 loops become what each one is:

| The loop | After |
|---|---|
| visits each child, or recurses into it | `node.forEachChild { child -> ... }` |
| returns the first child that matches | `node.firstChildOrNull { ... }` |
| collects the children that match | `forEachChild`, with the `if` and the `add` as they are |
| fills two or three variables from a `when` | `forEachChild`, with the `when` as it is |
| reads the first two parameters, and stops | `forEachChild`, with the limit moved into the `if` |

| File | Loops |
|---|---|
| `viewfileindex/ViewReferenceScan.kt` | 11 |
| `core/ASTNodes.kt` | 7 |
| `viewfileindex/ViewBuilderScan.kt` | 5 |
| `viewvariable/ViewVariableDataIndexer.kt` | 5 |
| `configuredmember/ConfiguredMemberDataIndexer.kt` | 5 |
| `viewfileindex/CellReferenceScan.kt` | 4 |
| `core/VariableAssignments.kt` | 4 |
| `asset/AssetUsageDataIndexer.kt` | 2 |
| `viewvariable/ViewVariableArguments.kt` | 1 |

Step 2 takes three of them away first, with the second copy of the method scan.
`getMethodName` and `getMethodNameOffset`, in `ViewReferenceScan.kt`, are the same loop twice,
and become one line each over one private function that finds the identifier.

Both functions are `inline`, so a call compiles to the loop it replaces. The indexers run over
every PHP file of a project, and a sequence of the children would have cost an iterator and two
lambdas for each node walked. This costs nothing, and there is nothing to measure. An inline
lambda can return from the function it is in, which 13 of the loops do. It could not `break` or
`continue` before Kotlin 2.2, and no loop does either.

One loop is not a plain walk. In `parseMethodCall`, in `ViewReferenceScan.kt`, the loop over a
parameter list runs `while (paramChild != null && parameterIndex < 2)`: the first parameter
names the view and the second the layout, and it stops there. `forEachChild` visits every
child, and the body as it is would give a third parameter to `secondParameterValues`. So the
limit goes into the body's condition:

```kotlin
child.forEachChild { parameter ->
    if (parameterIndex < 2 &&
        parameter.elementType != TokenType.WHITE_SPACE &&
        parameter.elementType != PhpTokenTypes.opCOMMA
    ) {
        ...
        parameterIndex++
    }
}
```

The children after the second parameter are visited and nothing is done with them, where
before the loop ended. `extractTemplateNames` is called for the same two nodes.

The count is of loops that start at `firstChildNode`, have no other condition, advance in
their last line and do not read the loop variable afterwards. A script checked each, and the
parameter loop is the one that differs. `AssetUsageDataIndexer.kt` has a third loop that
advances with `treeNext` and starts at `receiver.treeNext`, the node after a receiver. It walks
siblings and not children, and stays, with the other loops of the form `while (x != null)` that
walk up the parents of a node or along its siblings from a point.

### Step 4: the long functions (`code-organization-long-functions`)

| Function | Lines | After |
|---|---|---|
| `ViewFileDataIndexer.map` | 101 | The seven lists it gathers become a private class, made by one function that scans the file, with `isEmpty`. `map` is the guards, the scan, and the calls that index. |
| `TableLocatorTypeProvider.getType` | 98 | A `when` on the method name over three private functions: for `fetchTable()`, for `get()` on a locator or a table, and for every other method. |
| `templatesDirectoryOfViewFile` | 75 | The three `if (enabled) { test } else { false }` become `enabled && test`. What tells a CakePHP 2 templates directory, with its plugins and themes, becomes a private function the loop calls. |
| `RawViewVar.resolveLiteralType` and the two `resolveExpressionTypeFrom...` | 55, 30, 37 | One private function gives the element at the handle's offset, or null. The six `val result = PhpType()`, `result.add(...)`, `return result` become `PhpType().add(...)`. |

The third branch of `TableLocatorTypeProvider.getType` is not for `find()` alone. Whatever the
method is named, it first looks for a receiver whose type this provider gave, and wraps that
type again under the new method name. That is how the table of a query is carried through a
chain, such as `find('ownedBy')->find('list')->where('foo', 'bar')`, and `complete` then asks
whether `where()` returns a query. Only what follows is for `find()` on a table. The function the
branch becomes keeps both parts in that order, and is named for a call on a query or a table,
not for a finder.

Two things are kept as they are, though they read like slips. The `get()` branch returns an
empty type and not null when no receiver type matches, and the `find()` part of the third
branch returns null for an incomplete type under a `TODO`.

### Step 5: the names (`code-organization-names`)

| Today | After | Named in |
|---|---|---|
| `PhpIndex.getViewHelperSubclasses` | `viewHelperSubclasses` | `cake/ClassLookups.kt` |
| `PhpIndex.getModelSubclasses` | `modelSubclasses` | |
| `PhpIndex.getComponentSubclasses` | `componentSubclasses` | |
| `PhpIndex.getCellSubclasses` | `cellSubclasses` | |
| `PhpIndex.getControllerSubclasses` | `controllerSubclasses` | |
| `PhpIndex.getPossibleTableClasses` | `possibleTableClasses` | `cake/Tables.kt` |
| `PhpIndex.getAllSubclassesRecursively` | `allSubclassesRecursively` | `core/PhpClasses.kt` |
| `PhpIndex.getAllAncestorTypesFromFQNs` | `allAncestorTypesFromFQNs` | |
| `PsiElement.getStringifiedClassOrNull` | `stringifiedClassOrNull` | |
| `ClassConstantReference.getStaticClassRefOrNull` | `staticClassRefOrNull` | |
| `MouseEvent.getScreenPoint` | `screenPoint` | `core/NavigationPopup.kt` |
| `getMethodName`, `getMethodNameOffset` | `methodNameOf`, `methodNameOffsetOf` | `viewfileindex`, internal |
| `getReceiverMethodRef`, `getIdentifierText` | `receiverMethodRefOf`, `identifierTextOf` | `viewfileindex`, private |
| `getTableClass` | `tableClassOf` | `TableLocatorTypeProvider`, private |
| `getConfiguredAssociationType` | `configuredAssociationType` | `AssociatedTableTypeProvider`, private |
| `getAllPossibleAssociationTableClassesFromName` | `possibleAssociationTableClasses` | |
| `getCakeThreeAndLaterClasses` | `cakeThreeAndLaterClasses` | `ControllerFieldTypeProvider`, private |
| `getPsiFile` | `psiFileOf` | `ToggleBetweenControllerAndViewAction`, private |
| `getAutoDetectedValues` | `autoDetectedValues` | `Settings`, private |
| `ConfiguredMemberExternalizer` | `ConfiguredMemberDataExternalizer` | its file follows |
| `ViewVariableRawVarsExternalizer` | `ViewVariableDataExternalizer` | its file follows |
| `templatesDirectoryOfViewFile` | `templatesDirOfViewFile` | `cake/TemplatesDir.kt`, 37 lines name it |

The eleven public ones are named in 15 lines of the tests, which follow.
`ClassConventions` has members named `modelSubclasses` and `componentSubclasses` already. They
take the index as an argument, and the extensions of `PhpIndex` are what call them, so the two
read as the same thing asked of each version and of all.

After the renames, `Dir` is in a name only for a `TemplatesDir`, the type, and `Directory` is a
`VirtualFile`. `Settings.getInstance` and `Settings.getDefaults` stay: the first is the
platform's name for how a service is found, and the second is its pair. The `get` functions that
override the platform's are not the project's to name.

### Step 6: the project from the settings (`code-organization-settings-project`)

A function that takes the settings reads the project from them, and takes no `project` beside
them. The 47 functions and 9 classes lose the parameter, and their bodies read
`settings.project`.

| Package | Signatures |
|---|---|
| `view` | 19 |
| `cake` | 13 |
| `viewvariable` | 8 |
| `routing` | 4 |
| `asset`, `cell` | 3 each |
| `viewfileindex` | 2 |
| `controller`, `model`, `viewhelper`, the root | 1 each |

15 of the 56 are private. The calls are about 200 lines of the main source and about 196 of the
tests, where `viewFileOf(project, settings, file)` and `templatesDirectoryOfViewFile` are called
in every CakePHP version's copy. The counts are from a search for each name followed by
`project`, and the compiler finds the rest.

It is safe because a `Settings` cannot be without its project: `Settings.getInstance(project)`
gives the service of that project, and `Settings.fromSettings`, which the settings pages use to
compare, makes its copy with `settings.project`. No function is given the settings of one
project and another project.

The step is one commit for each layer, from the bottom: `cake`, then `viewfileindex`, then
`view`, then the features and the root, each with the callers it changes. A function that takes
a `project` and no settings keeps it.

`AGENTS.md` gains a line under "Objects and functions": a function that takes the settings
takes no `project`, and reads `settings.project`.

This is the widest step, and it is last so that the others do not have to be rebased over it.
It can be dropped without loss to the five before it.

### Not planned

- **One guard for the entry points.** 43 files check `DumbService.isDumb`, and
  `Settings.getInstance` is called 99 times, most of them in the first lines of a provider. They
  are not one check: some ask for `enabled`, some for `cakeThreeOrLaterEnabled`, one for a major
  version, in either order, and each returns what its own platform method needs. The first plan
  kept the single guards because a guard on a feature one version lacks says what it means.
- **The openings the platform asks for.** The completion providers and goto declaration handlers
  open alike, with the signature the platform gives them and the same two or three lookups of a
  parent. A base class for them would be a layer over the platform's own.
- **The two goto related providers of `view`.** They open alike and differ in how they group
  and name an item. Step 1 takes the slip in one of them.
- **The types only their own file names.** Twelve, such as `CakeTwoUnit`, `PluginPrefix` and
  `ViewCallName`. Each is what a public function returns, so it is public.
- **The properties of a data class that only its file reads.** A property is part of the value.
- **What is public for the tests.** 24 declarations are named only in their own file and in the
  tests, most of them in `AllIndexes.kt`, `core/ComposerJson.kt` and
  `routing/CakeThreeAndLaterRouteRules.kt`.
- **`RenderingControllers.find`**, 85 lines. It is one walk, and its queue, its visited set and
  its three counters are read in every branch. Split, it would pass eight things around.
- **`ConfigForm.createComponent`**, 96 lines. It lays out a form, and is as long as the form.
- **The other functions of 50 lines or more.** 20, most of them the `addCompletions` or
  `getGotoDeclarationTargets` of one feature: its guards, then its work. The two type provider
  methods of `AssociatedTableTypeProvider`, of 78 and 65 lines, are the next to look at.
- **`parameterNodes()` for the three loops over a parameter list.** `parseMethodCall`,
  `parseViewBuilderCall` and `firstParameterNode`, of `CellReferenceScan.kt`, each skip the
  whitespace and the commas of a parameter list by hand. `ASTNode.parameterNodes()`, in `core`, does that and
  skips comments too, so with it `render(/* the view */ 'index')` would be indexed, where today
  the comment is taken for the first parameter. That is a fix, with a test of its own, and not a
  step of a plan that changes no behaviour.
- **`ConfiguredNamePosition.kt` in `configuredmember`.** Only
  `controller/ConfiguredNameCompletionContributor` uses it. The view split plan left that
  contributor for a later look, and where the two belong is one question, not a step of this
  plan.
- **`cellCallResolution` and `createProjectFile` in `view`.** Only `cell` calls them. They are
  built on private parts of their files, `ViewCallResolution.kt` and `CreateViewFileAction.kt`.
- **A check for any of this.** ktlint has no rule for a declaration that could be private or for
  a parameter that repeats another. The compiler holds what the steps change, and the two lines
  in `AGENTS.md` say the rest.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` and `RelatedLookupInfo` into `view`. `RelatedLookupInfo` takes
  both a project and the settings, so whichever of it and step 6 merges second makes that change.
- `behavior-support` (#325) is 600 commits behind `main` and changes files of the configured
  member index, under the package name it had then, and the two custom finder files of `model`.
  Step 1 takes `getActionText` out of `CustomFinderGotoDeclarationHandler`, step 3 changes the
  loops of `ConfiguredMemberDataIndexer`, and step 5 renames `ConfiguredMemberExternalizer`.
- `route-attributes` (#362) changes no file of the main source.

After step 5 or step 6, a branch that merges `main` fails to compile at each call it has of a
renamed function or of one that lost its `project`, and the error names the line.

Step 1 goes first, since it is small and touches many files once. Step 2 goes before step 3, so
that the method scan is converted once and not twice. Step 3 goes before step 4, so that the
long functions are split with their loops already short.

## Verification

Each step runs `./gradlew ktlintCheck`, `scripts/check-package-layers.sh` and the targeted tests
for what it touches, and CI runs the full suite on its PR. The tests named are those of `cake5`
unless a directory is given.

- Step 1: the main source and the tests compile. `ElementToUsagesGotoRelatedTest`,
  `TemplateGotoDeclarationTest`, `CustomFinderTest`, `ViewVariableResolutionTest`,
  `EntityVirtualFieldTest`, `MissingCellTest`, and `core/SettingsTest` and
  `core/AllIndexesRebuildTest`.
- Step 2: `ConfiguredComponentTest`, `ConfiguredHelperTest`, `ConfiguredAssociationTest`,
  `DeclaredFieldCompletionTest`, `DisabledPluginTypeProvidersTest`, `EntityVirtualFieldTest` and
  `EntityAssociationFieldTest` for the field signature. `core/ASTParsingTest`,
  `core/ViewVariableASTParsingTest`, `ViewVariableDataIndexerTest` and
  `ViewFileDataIndexerVariableTest` for the method scan. `AssetCompletionTest`, and
  `ElementReferenceIndexingTest` and `PluginAwareViewKeysTest` for `resolveName`.
- Step 3: every test of an index: `ViewVariable*Test`, `ViewFileDataIndexerVariableTest`,
  `CellReferenceIndexTest`, `ElementReferenceIndexingTest`, `ViewBuilderTemplatePathTest`,
  `AssetUsagesTest`, `RenderBackLinksTest`, and `core/ConfiguredMemberIndexerTest`,
  `core/ASTParsingTest`, `core/StringNodesTest` and `core/TemplateNameWalkTest`. The same tests
  in `cake2`, for the scans that only CakePHP 2 reaches.
- Step 4: `FetchTableTest`, `GetTableLocatorTest`, `StaticTableRegistryGetTableLocatorTest`,
  `LocatorAwareTraitTest`, `TableLocatorPluginNotationTest` and `CellFetchTableTest` for the
  type provider, and `CustomFinderTest` for its third branch: its tests complete a finder after
  `find('ownedBy')->find('list')` and after `->where('foo', 'bar')`, and do not offer `ownedBy`
  after `->toArray()`. The index tests of step 3 for `map`.
  `NestedAppDirectoryTest` and `PluginSupportTest`, and the tests of `cake2` and `cake3`, for
  `templatesDirectoryOfViewFile`, whose CakePHP 2 and 3 branches `cake5` does not reach.
  `ViewVariableResolutionTest` and `ViewVariableTest` for `RawViewVar`.
- Step 5: the main source and the tests compile, and the tests that name a renamed function
  pass.
- Step 6: the main source and the tests compile. The tests of `cake5` and `core` are run locally
  before the PR is opened, and CI runs the rest.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-inside-files` in the worktree
  `worktree/code-organization-inside-files`.
- Decided before it was written: the loops over child nodes and the `project` parameter, the two
  widest changes, are both in the plan, as steps 3 and 6. The last plan had left the second out.
- Nothing is implemented. The plan is to be reviewed first.
- Changed after review: step 3 was a sequence of the children, with `ViewVariablePerformanceTest`
  run before and after to see what it cost. That test measures no time, as its own comment says.
  The step is two inline functions instead, which cost nothing, and the gate is gone.
- Changed after review: step 4 called the third branch of `TableLocatorTypeProvider.getType` the
  one for a finder. It also carries the table of a query through every other method of a chain,
  and the step now says so and names what `CustomFinderTest` checks of it.
- Changed after review: step 3 counted 45 loops and converted each the same way. One of them, over
  a parameter list in `ViewReferenceScan.kt`, stops after the second parameter, and the step now
  says how the limit is kept. Checking the rest for the same found that one of the 45, in
  `AssetUsageDataIndexer.kt`, walks siblings and not children. It stays, and the count is 44.

### Session #2

- Step 1, on `code-organization-tidy`. The compiler had the last word on two things the plan had
  wrong, and the plan above is corrected. `ViewReferenceMatcher.directlyReaches` is called from
  outside its class, in the same file, so it stays public. `TableAssociationLoad.declaringClassFqn`
  is read by destructuring, in `EntityAssociationProperty.targets`, so it stays.
- Step 2, on `code-organization-one-copy`. `ASTParsingTest` and `ViewVariableASTParsingTest` did
  not name the old functions, as the plan says: each had a private copy of the method scan, and
  tested that. They now test `ASTNode.methodDeclarations()`.
- Step 3, on `code-organization-child-loops`. The project's compiler does not smart cast a local
  that a lambda assigns, inline or not, so `parseMethodCall`, `parseFieldAssignment` and
  `parseViewBuilderCall` read what their loop found into a `val`, or through `let`, before they
  use it.
- Step 4, on `code-organization-long-functions`, as planned. All the tests of `cake2` and
  `cake3` were run for `templatesDirectoryOfViewFile`.
- Step 5, on `code-organization-names`, as planned.
- Step 6, on `code-organization-settings-project`, as planned, with a commit for `cake`,
  `viewfileindex`, `view`, and the features with the root. Five private functions of
  `ControllerMethodLineMarker` took a `project` only to hand it on, and lost it too.
- Changed after review: `ASTNode.isFunction` and `isClosure` were left public, as part of the list
  of tests of a node's type. The rule step 1 adds to `AGENTS.md` has no such exception, so they
  are private, and keep their place in the list. So is `isModifierList`, whose last uses in other
  files went with the second copy of the method scan in step 2.
