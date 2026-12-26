# Code organization: the index scans

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for seven changes. Each was planned as its own branch and PR, and they are commits of one
branch and PR instead, `code-organization-index-scans`, in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- [code-organization-template-words](code-organization-template-words.md);
- the scans of the indexes, which is this plan;
- [code-organization-entry-guards](code-organization-entry-guards.md);
- [code-organization-spellings](code-organization-spellings.md);
- [code-organization-homes](code-organization-homes.md);
- [code-organization-plugin-xml](code-organization-plugin-xml.md).

The review read `viewfileindex` and `viewvariable` as written in an older hand than the rest:
their verbs, their suffixes and their abbreviations. The generations plan found the same of
`model`, `controller` and `viewhelper`, and brought those up to date. The scans of the two
indexes were split and moved by the earlier plans, and not rewritten.

The earlier plans had decided four parts of this, and each was taken up again: two change,
under [Decisions this changes](#decisions-this-changes), and the other two are under
[Not planned](#not-planned). The verbs are among those: on a second reading they are not a
slip. What is left is eight things:

1. **Five types are named `...Info`.** They are what a scan of one file's syntax tree found, and
   the class that holds them is already called `ScannedReferences`.

   | Type | In | Named in |
   |---|---|---|
   | `MethodCallInfo` | `ViewReferenceScan.kt` | 12 places in 2 files, and 6 in `ASTParsingTest` |
   | `FieldAssignmentInfo` | `ViewReferenceScan.kt` | 10 in 2 |
   | `ViewBuilderCallInfo` | `ViewBuilderScan.kt` | 10 in 2 |
   | `TemplatePathSetterInfo` | `ViewBuilderScan.kt` | 7 in 2 |
   | `CellReferenceInfo` | `CellReferenceScan.kt` | 9 in 2 |

   `TemplatePathSetterInfo` is one word from `TemplatePathSetter`, of `view`, which is the same
   place in the code read from PSI. The private `templatePathSettersOf` of
   `ViewFileDataIndexer.kt` gives the first, and the public `templatePathSettersOf` of `view` the
   second.
2. **The assignments of a file are passed as `ctx`.** The class was `TemplateNameContext` until
   the view vocabulary plan named it `ScopeAssignments`, for what it holds. Its parameters kept
   the old word: 23 of them, with 67 uses in 7 files, and none in the tests.

   | File | Parameters | Uses |
   |---|---|---|
   | `viewfileindex/CellReferenceScan.kt` | 7 | 20 |
   | `viewfileindex/ViewReferenceScan.kt` | 6 | 15 |
   | `cake/TemplateNameLiterals.kt` | 4 | 11 |
   | `viewfileindex/ViewBuilderScan.kt` | 3 | 7 |
   | `viewfileindex/ViewFileDataIndexer.kt` | 1 | 8 |
   | `viewvariable/ViewVariableDataIndexer.kt` | 1 | 4 |
   | `core/VariableAssignments.kt` | 1 | 2 |

3. **22 properties have their comment beside them.** The rest of the source says what a property
   is in a doc comment above it, as `TemplateNameLiteral` and `TemplateContext` do.
   `ViewFileIndexService.kt` has both for one property: `ViewReferenceData.relativeName` has
   "The name as written, of a view file's relative render()" beside it, and
   `ViewReference.relativeName`, 21 lines below, has the same in a doc comment.

   | File | Properties |
   |---|---|
   | `viewfileindex/ViewBuilderScan.kt` | 7 |
   | `viewfileindex/ViewReferenceScan.kt` | 5 |
   | `viewfileindex/CellReferenceScan.kt` | 4 |
   | `viewvariable/RawViewVar.kt` | 3 |
   | `view/MethodTemplateNames.kt` | 2 |
   | `viewfileindex/ViewFileIndexService.kt` | 1 |

4. **A call outside a method has the method offset -1.** `MethodCallInfo` and
   `FieldAssignmentInfo` have `containingMethodStartOffset: Int = -1`, "or -1 outside one".
   `ViewBuilderCallInfo` and `TemplatePathSetterInfo` have the same property with no default,
   and three scans start their walk with `-1`. `templatePathSettersOf` then drops what is
   outside a method with `>= 0`. The property beside it, `containingMethodName: String?`, is
   null for the same case.
5. **`ViewReferenceScan.kt` has a private `isMethodReference(node)` that only calls
   `node.isMethodReference()`**, for one use. The inside files plan took its twin,
   `isMethodDeclaration`, out of the same file.
6. **The keys of the four indexes are declared in three kinds of file.**

   | Index | Its key is in | Its extension is in |
   |---|---|---|
   | asset usages | `AssetUsageIndex.kt` | the same file |
   | configured members | `ConfiguredMemberIndex.kt` | the same file |
   | view files | `ViewFileIndexService.kt`, which reads the index | `ViewFileIndex.kt` |
   | view variables | `ViewVariableKeys.kt`, which builds the keys of its entries | `ViewVariableIndex.kt` |

   Each extension gives its key from `getName()`.
7. **Three objects are named `...Service`, and none is a service.** Each is where an index is
   read, and its doc comment says so: "What renders a template, read from `[ViewFileIndex]`".
   The platform has services, and a reader takes the word for one. The name that says what
   the object is belongs to another class, the extension that registers the index, which is
   named in its own file and in `plugin.xml` and almost nowhere else.

   | Where the index is read | Named in | Its extension | Named in |
   |---|---|---|---|
   | `ViewFileIndexService` | 8 places in 3 files, and 24 in 10 test files | `ViewFileIndex` | 5 in 3 |
   | `ViewVariableIndexService` | 5 in 5, and 72 in 11 test files | `ViewVariableIndex` | 2 in 2 |
   | `ConfiguredMemberService` | 44 in 17, and 27 in 7 test files | `ConfiguredMemberIndex` | 3 in 2 |
   | `assetUsages`, a function | | `AssetUsageIndex` | 2 in 1 |

   No test names an extension.
8. **The three objects hold functions that read no index.** An object is there because it is
   where an index is read. Counted by whether a function reads the index, itself or through a
   function it calls:

   | Object | Functions | Reach the index | Reach none |
   |---|---|---|---|
   | `ConfiguredMemberService` | 17 | 6 | 11 |
   | `ViewVariableIndexService` | 9 | 7 | 2 |
   | `ViewFileIndexService` | 4 | 3 | 1 |

   The 11 are about half of the 283 lines of `ConfiguredMemberService`: how a load names its
   class, the chain of a class and its ancestors, and how the answers of several receivers are
   put together. One of them is public, `loadClasses`, which gives the classes of a load from
   the PHP index and the settings. The object's one constant, `frameworkBaseClasses`, is read
   by two of them and by nothing that reads the index.

   The file around the object has more that is not the index: `ChainMember`,
   `ChainResolution` and `ChainResolver`, which the two chain resolvers are written against
   from their own files, and `controllerConventionType`, a function that is top-level already.

## Scope

In scope: the names of five types and of one private function, the name of one parameter, where
22 comments are written, the type of one property, a wrapper, which file two constants are in,
the names of the three objects that read an index and of the four extensions, and what the
three objects hold.

Out of scope:

- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is. No index version changes: none of the five types is stored, and
  `containingMethodStartOffset` is not written by an externalizer.
- The packages and the check of their layers. Step 6 renames seven files, and step 7 adds two
  to `configuredmember`. No file changes its package.
- The ids of the indexes, which are saved. An id is the string its key is made with, and not
  the name of a class, so step 6 rebuilds no index. See
  [code-organization-plugin-xml](code-organization-plugin-xml.md).
- The tests, other than the six places of `ASTParsingTest` that name `MethodCallInfo` and the
  123 places that name one of the three objects, four of which call `loadClasses`.
- The `TODO` comments.

## Decisions this changes

| Earlier | Now |
|---|---|
| The remainders plan left `ViewFileIndexService.kt` holding the key of its index with the types it stores: "Each index is read in one file, and what it reads is there with it" | The key of an index is declared in the file of its extension, which registers the index under it. Two of the four are there already. The types an index stores stay with what reads it |
| The objects plan kept `ConfiguredMemberService` and `ViewFileIndexService`, since "one place to read an index is worth a name", and the generations plan gave the three a doc comment that says each is where an index is read | The objects stay, and take the name of what they read: `ViewFileIndex`, `ViewVariableIndex` and `ConfiguredMemberIndex`. The four extensions say `IndexExtension`, the platform's word for them. An object holds only what reads its index, and the rest are functions |

## Plan

### Step 1: what a scan found (`code-organization-scanned-types`)

| Today | After |
|---|---|
| `MethodCallInfo` | `ScannedMethodCall` |
| `FieldAssignmentInfo` | `ScannedFieldAssignment` |
| `ViewBuilderCallInfo` | `ScannedViewBuilderCall` |
| `TemplatePathSetterInfo` | `ScannedTemplatePathSetter` |
| `CellReferenceInfo` | `ScannedCellReference` |
| `templatePathSettersOf`, private in `ViewFileDataIndexer.kt` | `scannedTemplatePathSetters` |

The properties of `ScannedReferences` keep their names: `renderCalls`, `elementCalls`,
`viewBuilderCalls`, `cellReferences` and the rest say what was scanned for. The three files keep
their names too.

With it, the private `isMethodReference` goes, and its one caller calls the extension.

`ASTParsingTest` follows, in 6 places.

### Step 2: the assignments by their name (`code-organization-scope-assignments`)

Every `ctx` of the main source becomes `scopeAssignments`: the 23 parameters, their uses, and
the local of `ViewFileDataIndexer.map` that makes the one instance for a file.

`assignments` alone is taken: `ViewFileDataIndexer.kt` has two locals of that name and
`core/VariableAssignments.kt` one, each a list of assignment nodes.

A signature that passes 120 characters with the longer name is wrapped, one parameter to a
line.

### Step 3: the comments above the properties (`code-organization-property-docs`)

Each of the 22 comments becomes a doc comment above its property, in the multiline form, in the
words it has now. Two things are checked while they move:

- A comment that only repeats the name of its property goes.
  `containingMethodName: String? // Name of the containing method, if any` is one.
- `ViewReferenceData.relativeName` and `ViewReference.relativeName` say the same thing in the
  same words.

The comments beside the entries of `VarKind` and `SourceKind`, in `RawViewVar.kt`, stay as they
are. See [Not planned](#not-planned).

### Step 4: no method, no offset (`code-organization-method-offsets`)

`containingMethodStartOffset` becomes `Int?` on the four types that have it, null outside a
method.

- `ScannedMethodCall` and `ScannedFieldAssignment` default it to null.
- The three walks that carry it start with null: those of the method calls, the field
  assignments and the view builder calls.
- `scannedTemplatePathSetters` keeps the setters whose offset is not null.
- The map of `ViewFileDataIndexer.map` that groups the setters by it is keyed by `Int?`. A call
  outside a method finds no setters there, as `-1` finds none today.

#### Tests

The case that can go wrong is a setter and a call that are both outside a method. Today the
setter is dropped by `>= 0`, and the call looks its paths up under `-1` and finds none. If the
change lost the filter, both would be grouped under null, and the call would find the setter.

A path set in another file cannot show this: `ViewFileDataIndexer.map` builds the map of the
setters for one file, and `indexElementCalls` does not read it. So the test is one file, added
before the change and seen to pass:

```php
<?php
$this->viewBuilder()->setTemplatePath('Wrong');
$this->viewBuilder()->setTemplate('target');
```

It asserts that the index has the call under the key of `target` beside the file, and has
nothing under `Wrong/target`.

### Step 5: a key beside its index (`code-organization-index-keys`)

| Constant | From | To |
|---|---|---|
| `VIEW_FILE_INDEX_KEY` | `viewfileindex/ViewFileIndexService.kt` | `viewfileindex/ViewFileIndex.kt` |
| `VIEW_VARIABLE_INDEX_KEY` | `viewvariable/ViewVariableKeys.kt` | `viewvariable/ViewVariableIndex.kt` |

Neither changes its package, so no import changes, and no test names either.

`ViewVariableKeys.kt` is left with `ViewVariablesKey`, `ViewVariableName` and the four
functions that build the key of an entry, which is what its name says.
`ViewFileIndexService.kt` is left with the types the index stores and the object that reads it.

### Step 6: an index by its name (`code-organization-index-names`)

The extensions first, in a commit of their own, which frees the names:

| Today | After | Its file |
|---|---|---|
| `ViewFileIndex` | `ViewFileIndexExtension` | `viewfileindex/ViewFileIndexExtension.kt` |
| `ViewVariableIndex` | `ViewVariableIndexExtension` | `viewvariable/ViewVariableIndexExtension.kt` |
| `ConfiguredMemberIndex` | `ConfiguredMemberIndexExtension` | `configuredmember/ConfiguredMemberIndexExtension.kt` |
| `AssetUsageIndex` | `AssetUsageIndexExtension` | `asset/AssetUsageIndexExtension.kt` |

`plugin.xml` follows, on four lines. Each key goes with its extension's file, where step 5 put
it.

Then the objects, in a second commit:

| Today | After | Its file |
|---|---|---|
| `ViewFileIndexService` | `ViewFileIndex` | `viewfileindex/ViewFileIndex.kt` |
| `ViewVariableIndexService` | `ViewVariableIndex` | `viewvariable/ViewVariableIndex.kt` |
| `ConfiguredMemberService` | `ConfiguredMemberIndex` | `configuredmember/ConfiguredMemberIndex.kt` |

- The two commits keep a name from meaning two things in one diff. Three file names are given
  up by an extension in the first and taken by an object in the second.
- The doc comment of each object says it is "read from" a link to the extension. The link
  follows the rename, and reads `[ViewFileIndexExtension]`.
- What is saved stays: the keys, the strings they are made with, and the version of each
  index.
- `asset` has no object to rename. `assetUsages` is the one reader of its index and a function,
  as the objects plan left it. Its extension takes the suffix so that the four are named
  alike.
- `ConfiguredMemberIndex` is the loosest fit of the three, since half of the object reads no
  index. Step 7 takes that half out.
- The line of `AGENTS.md` that says an object can be where an index is read gains: it is named
  for the index, as `ViewFileIndex` is, and the platform's class is `ViewFileIndexExtension`.

The tests follow in the second commit: `ViewVariableIndexService` in 72 places of 11 files,
`ConfiguredMemberService` in 27 of 7, and `ViewFileIndexService` in 24 of 10.

### Step 7: an object holds what reads its index (`code-organization-index-readers`)

A function stays in its object if it reads the index, itself or through a function it calls,
or reads a cache the object keeps. Each of the rest goes where its subject is. That is the
file of the object only where the function is a part of the reading.

**`ConfiguredMemberIndex`** keeps six: `memberType`, `memberTypeOutsideInitialize`,
`loadedMembers`, `associationLoads`, `loadedAliases` and the private `resolveChain`. What
leaves it is three subjects, and they do not go to one place:

| Subject | Declarations | Goes to | Why there |
|---|---|---|---|
| The class a member has by convention | `loadClasses`, `resolveLoad`, `resolveCakeTwoLoad`, `conventionCandidates`, `classFqn`, `cakeTwoClassFqn`, and `controllerConventionType` from the foot of the file | `configuredmember/MemberConventions.kt`, new, about 110 lines | None of it is about the index. It cannot go to `cake`, which holds the other conventions, since it takes `MemberLoad` and `MemberKind`, and `cake` imports nothing of this package. `MemberLoad.kt` is what the index stores |
| What the chain resolvers are written against | `ChainMember`, `ChainResolution`, `ChainResolver` | `configuredmember/ChainResolver.kt`, new, about 35 lines | `CakeTwoChainResolver.kt` and `CakeThreeOrLaterChainResolver.kt` implement the interface. It is named for neither of them, and not for the index |
| Which keys are read, and how the answers are put together | `classChain`, `isViewChain`, `specificReceivers`, `cakeTwoPluginOfClass`, `combine`, `frameworkBaseClasses` | private functions and a private value of `ConfiguredMemberIndex.kt`, below the object | The chain of a class is the list of keys the object reads, and `combine` makes what it returns. Only the object calls them, so they are private here, and would be internal anywhere else |

In `MemberConventions.kt` three names cross a file, and get a name that stands without the
object in front of it:

| Today | After | Visibility |
|---|---|---|
| `ConfiguredMemberService.loadClasses(project, load)` | `classesOfLoad(project, load)` | public. `entity/EntityAssociations.kt`, the goto declaration handler of the configured names and `EntityAssociationFieldTest` of four versions call it |
| `resolveLoad(phpIndex, settings, load)` | `classFqnsOfLoad` | internal. `resolveChain` hands it to the resolver of CakePHP 3 and later |
| `resolveCakeTwoLoad(load)` | `cakeTwoClassFqnsOfLoad` | internal. `resolveChain` hands it to the resolver of CakePHP 2 |

`conventionCandidates`, `classFqn` and `cakeTwoClassFqn` are private there.
`controllerConventionType` keeps its name, and its two callers import nothing new.

`ConfiguredMemberIndex.kt` is then about 265 lines, down from 381: what the object returns, the
object, and the functions that find its keys.

**`ViewFileIndex`** keeps three: `referencesTo`, `relativeRenders` and `actionTemplateKeys`.
`referencingElement(project, file, data)` makes a `ViewReference` of an entry, from the PSI
alone. `AGENTS.md` gives a companion "the functions that make or find an instance of" its
class, so it becomes `ViewReference.of(project, file, data)`, in the same file, where the class
is. `referencesTo` and `view/ViewFileReferences.kt` call it.

**`ViewVariableIndex`** keeps eight. `sourceEntries` puts the entries of a record in order and
reads nothing. It becomes a private function of the file, below the object: the object's
functions are its only callers, and the record it reads is declared above them.
`forEachContributingSource` reads no index either, but it reads the cache of the sources, which
the object keeps. It stays.

With it:

- The functions keep their bodies and their doc comments, and the ones that stay in a file
  keep their order. The diff is the lines that move, their indent, and the three names.
- A `//` comment above a function that moves is read while it moves. The three above
  `specificReceivers`, `combine` and `classFqn` say why, and stay.
- The line of `AGENTS.md` that step 6 changes gains: the object holds what reads the index,
  itself or through a call, and what reads none is a function, in the file of its subject.

The step is a commit for each object, and one for `ChainResolver.kt`.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **The verbs.** `viewfileindex` has 12 functions that start with `find` or `parse`, and
  `viewvariable` 17 that start with `find`, `parse`, `extract`, `analyze` or `lookup`, beside
  `viewCallResolution` and `assetUsages` elsewhere. The remainders plan left "the long names that
  say what a function does". Looked at again: a verb here says how the answer is got, by a
  search or by reading a shape of syntax, and `core` and `cake` have `findRelativeFile`,
  `parseComposerJson`, `parseCellName` and `extractTemplateNames`. It is not the `get` the inside
  files plan removed, which said nothing. Decided again: they stay.
- **The four `find...Recursive`.** Each is the walk of the `find...` above it, with the list it
  fills. One walk for the four would have to carry the containing method for three of them and
  not for the fourth.
- **`ViewFileReferences` and `ViewVariables` for the three objects.** Names for what they give
  and not for where it is read. Both are taken: the first is a file of `view`, and the second a
  class. Step 6 has the other answer.
- **An object for the asset index.** The objects plan decided it: `assetUsages` is its one
  reader and a function.
- **One place for the conventions of a member's class.** `classFqn` of step 7 writes
  `Controller\Component\...Component`, `View\Helper\...Helper` and `Model\Table\...Table`, and
  `conventionCandidates` looks under the framework, the app and the plugins. So do
  `cake/ClassConventions.kt` and `cake/Tables.kt`, and the completion contributor of the
  configured names has the first two again. Making them one would change which candidates are
  given, and in what order. That is a plan of its own, with tests, and step 7 puts the copy of
  this package in one file, where that plan would find it.
- **`cakeTwoPluginOfClass` in `cake`, beside `cakeTwoUnitOf`.** It takes nothing of this package,
  so it could go. It is four lines with one caller, and a private function of the file that
  calls it says more than a public function of `cake` that one file reads.
- **One walk of a class's ancestors.** `classChain` of step 7 stops at the base classes of the
  framework and gives names, `EntityAccessors` has a `classChain` that stops at the entity class
  and gives classes, and `core` has `allAncestorTypesFromFQNs`. They differ in where they stop
  and in what they give.
- **The comments beside the enum entries of `RawViewVar.kt`.** 15 of them. They show the PHP
  each entry stands for, which the loose ends plan kept and the polish plan lined up.
- **`Var` in `RawViewVar`, `VarKind`, `VarHandle` and `ViewVariablesWithRawVars`.** The rest of
  the package spells the word out. The four are named 111 times in the main source and 126 times
  in ten test files, and they are spelled one way among themselves. Decided here: they stay.
- **`ComposerInfo` and `RelatedLookupInfo`.** The other two `...Info`. The first is what the
  plugin reads of `composer.json`, and its name says that. The second belongs to the line
  marker that [code-organization-homes](code-organization-homes.md) orders against.
- **`...Data` and `...Parts`.** `ViewReferenceData` and `AssetUsageData` are what an index
  stores, and the nine `...Parts` are the parts of a signature. Each suffix has one meaning.
- **`parameterNodes()` for the three loops over a parameter list.** The inside files plan left
  it as a fix, with a test of its own, since it would index a call the scans skip today.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, `behavior-support` (#325) and
  `route-attributes` (#362) change none of the seven files of step 2. A branch that adds a scan
  after step 2 names the parameter `scopeAssignments`.
- `behavior-support` (#325) changes `configuredmember`, and names `ConfiguredMemberService`. After
  step 6 it names `ConfiguredMemberIndex`, by one replacement.
- [code-organization-plugin-xml](code-organization-plugin-xml.md) orders the lines of
  `plugin.xml`, and step 6 renames four of them. Either goes first.
- [code-organization-spellings](code-organization-spellings.md) moves `settings` to the front of
  `scanViewReferences`, which has the parameter of step 2 as well. Either goes first.

Step 1 goes before step 4, which names the types by their new names. Step 3 goes before step
4, so that the comment of `containingMethodStartOffset` is written once. Steps 2 and 5 depend
on nothing. Step 6 goes after step 5, which moves the keys into the files it renames, and
step 7 after step 6, so that the objects are named for their index when they are cut down to it.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: the main source and the tests compile, and `ASTParsingTest`. A search of the main
  source for `Info\b` in a declaration finds `ComposerInfo` and `RelatedLookupInfo`.
- Step 2: the main source compiles, and `ASTParsingTest`, `TemplateNameWalkTest` and
  `ViewVariableASTParsingTest`. A search of the main source for `ctx` as a whole word finds
  nothing.
- Step 3: the main source compiles. The diff has comment lines and the commas and line breaks
  around them, and nothing else.
- Step 4: the new test of the step, and `ViewBuilderTemplatePathTest`,
  `RenderNameTemplatePathTest`, `LayoutNavigationTest`, `CellReferenceIndexTest` and
  `ElementReferenceIndexingTest`, for CakePHP 5 and 2. A search of
  `viewfileindex` for `-1` finds nothing.
- Step 5: the main source compiles, and `CellReferenceIndexTest` and `ViewVariableTest`, which
  read the two indexes under their keys.
- Step 6: the main source and the tests compile after each commit, and a test that reads each
  of the four indexes through its registration: `CellReferenceIndexTest` for the view files,
  `ViewVariableTest` for the view variables, `ConfiguredComponentTest` for the configured
  members and `AssetUsagesTest` for the asset usages. `AllIndexesRebuildTest` counts calls of a
  callback, and `ConfiguredMemberIndexerTest` and `ViewVariableDataIndexerTest` call the indexer
  themselves, so none of the three would see a registration that is lost. A search of the
  source for `Service` as the end of a declared name finds nothing.
- Step 7: the main source and the tests compile after each commit, and
  `ConfiguredComponentTest`, `ConfiguredHelperTest`, `ConfiguredAssociationTest`,
  `EntityAssociationFieldTest`,
  `RenderBackLinksTest`, `ViewVariableResolutionTest` and `ViewVariableSourcesCacheTest`. Each
  function left in an object names the key of its index, or calls a function of the object that
  does, or reads one of its caches.
- Every step: `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-index-scans`.
- The counts are from `main` at 29a18dca. The 22 properties are those declared with `val` or
  `var` and a `//` comment on the same line. The verbs were counted over every function of the
  two packages, private ones among them.
- The review named the verbs first. They are under Not planned, so this plan is smaller than
  the finding.
- The settled parts were gone through with the author before the plan was written. Moving the
  two keys was confirmed, and the `...Service` names and the verbs were kept. `Var` was not
  among what was gone through, and is decided here.
- Changed after review: the `...Service` names were under Not planned, with the reason that the
  names for what the objects give are taken. The author asked whether the objects could be
  named for their index. They can, once the extensions give the names up, and no test names an
  extension. Step 6 is that, with a row under Decisions this changes.
- Changed after review, again: the author asked that what does not need the index leave the
  objects. Step 7 is that. The count of finding 8 follows the calls of each function to the
  place where a key is named.
- Changed after review, a third time: step 7 had every function that leaves an object stay in
  the object's file. The author asked whether they belong there. Each was placed by its
  subject: the conventions of a member's class get a file, the types the chain resolvers share
  get a file, `referencingElement` goes to the companion of the class it makes, and what finds
  the keys of an index stays beside the object, private.
- Changed after a review of the six plans. The test of step 4 had a path set in a controller
  and a call in a view file, which are two files and two maps, so it could not fail. It is one
  file now. The tests of steps 5 and 6 were ones that do not go through a registration, and
  the asset index had none.

### Session #2

- The seven steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used. The names the earlier branches of the stack had changed keep their newer
  form.
- Step 1: done as planned. `ASTParsingTest` declares a `MethodCallInfo` of its own, which has the
  new name too. Two signatures passed 120 characters with the longer names, and are wrapped.
- Step 2: done as planned. Two signatures, a call, a condition and an expression body are wrapped.
- Step 3: of the 22 comments, 20 are doc comments and two are gone, both on
  `containingMethodName`. `ViewReferenceData.relativeName` has the words of
  `ViewReference.relativeName`, which also say when it is null.
- Step 4: the test is in `ViewBuilderTemplatePathTest`, for CakePHP 3 to 6, since CakePHP 2 has no
  view builder. It reads the index with `referringPaths`. It passed before the change and after it.
  With the filter taken out it failed in all four, where nothing should be under `Wrong/target` and
  the calling file was. The comment on the offset of `ScannedViewBuilderCall` did not say what it is
  outside a method, and does now.
- Step 4, changed after review of the PR: the calling file was a template, whose `$this` is a `View`,
  which has no `viewBuilder()` from CakePHP 4 on, and the test required a reference from it. The file
  is a controller now, and the reference required is that of the `setTemplate` in its action. The
  setter and a second `setTemplate` are both outside a method, as the case needs: with the only
  call in the action the test passes without the filter. The second names another template, so that
  it cannot stand in for the action's reference. With the filter taken out it fails in all
  four versions.
- Step 5: done as planned.
- Step 6: done as planned, in two commits. `ViewVariableKeys.kt` says "its ViewFileIndex key" twice,
  and was left: it is a key of the index, and the name is now that of the object that reads it.
- Step 7: done as planned, in four commits. `resolveLoad` took the settings first already, so it is
  `classFqnsOfLoad(settings, phpIndex, load)`. Two branches of the `when` in `ViewReference.of` pass
  120 characters with the deeper indent of a companion, and break after their arrow as the last one
  does. The line of `AGENTS.md` also names a cache the object keeps, which is why
  `forEachContributingSource` stays.
- Verified: the ids of the four indexes, the types of their keys and their versions are the same
  lines before and after the branch, and no externalizer changed. The lines that left the three
  objects are the lines that came, but for their indent, the new names, the imports and the two
  breaks. The targeted tests of each step pass, for CakePHP 5 and for the other versions' copies.
  `ktlintCheck` and `check-package-layers.sh` pass for each commit of code, and the searches of the
  Verification section find what it says. The full suite was left to CI.
