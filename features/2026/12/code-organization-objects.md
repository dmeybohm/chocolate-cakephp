# Code organization: when a function goes in an object

## Status

Planned 2026-12-24. This follows [code-organization-loose-ends](code-organization-loose-ends.md)
and [code-organization-view-siblings](code-organization-view-siblings.md). It is a plan for one
small change in four steps, each its own branch and PR, stacked in order. See
[Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at 86224e6e, where the main source is 22,410 lines of Kotlin in 177
files.

Code that looks something up is written three ways, and nothing says which to use:

- as a top-level function: `viewCallResolution`, `cellCallResolution`, `assetUsages`,
  `controllerTemplateNames`, `routeTargetFromArray`;
- as a function of an `object`: `ConfiguredMemberService.memberType`,
  `AssociationPathResolver.walk`, `EntityAssociations.propertiesOf`;
- as a function of a companion: `ClassTemplateLookup.of`, `ViewConventions.ofRenderingFile`.

So a reader cannot tell beforehand whether a lookup is `somethingOf(...)`, `Something.of(...)`
or `SomethingService.find(...)`. The view split plan already turned the scans of the two
indexers into top-level functions. The rest was never decided.

## The rule

A function is top-level unless something has to hold it.

1. **A top-level function is the default.** Its name says what it is about without a prefix, as
   `viewCallResolution` and `assetUsages` do.
2. **A companion holds what belongs to its class**: its constants, the functions that make or
   find an instance of it, such as `ClassTemplateLookup.of`, and what reads or writes a format
   only the class defines, such as the signatures of a type provider.
3. **An `object` needs a reason.** There are three:
   - *It is a value something needs.* It implements a type, it is a case of a sealed class, or
     `plugin.xml` names it.
   - *It keeps what it builds.* It holds a cache, a set of patterns or a table of rules.
   - *It is where an index is read.* Each index is read in one file.

A constant that only the object's own functions read is not a reason. Every file of functions
has those at the top level.

The test for an object that claims no type: take away the `object X {` line and its closing
brace. If nothing is lost but the prefix at the call sites, it is functions.

The rule asks a reason of an object and none of a function. A function that keeps a cache under
a key of its own, as `viewFileOf` does, is not against it.

`of` gives what its type is named for: an instance from a companion, and from an object the
things it keeps, as `RenderingControllers.of` gives the controllers that render a view file.

## Where the source stands

The main source has 32 top-level objects and 26 companions.

| Reason | Objects | Count |
|---|---|---|
| A value something needs | the four indexers and the four externalizers of the indexes; the patterns `ElementMethodPattern`, `CellMethodPattern`, `RenderMethodPattern`, `ControllerFieldPattern`, `UpperCaseFieldPattern`, `TableLocatorMethodPattern` and `FindMethodPattern`; `CakeTwoClassConventions` and `CakeThreeAndLaterClassConventions`; `CakeIcons`, which `plugin.xml` names | 18 |
| Keeps what it builds | `RenderingControllers`, `ViewVariableIndexService`, `EntityAccessors` and `ViewHelperReceivers`, each with a cache; `RouteTargetPatterns`, `ContainMethodPatterns` and `AssetMethodPatterns`, each a set of patterns; `Inflector`, with its tables | 8 |
| Where an index is read | `ViewFileIndexService`, `ConfiguredMemberService`. `ViewVariableIndexService` is one too, and is counted above | 2 |
| None | `AssociationPathResolver`, `EntityAssociations`, `EntityVirtualFieldTypes`, `ViewVariableArgumentParser` | 4 |

The four with no reason:

| Object | Holds | Named outside its file |
|---|---|---|
| `model/AssociationPathResolver` | two functions | 3 calls in 2 files of `model` |
| `entity/EntityAssociations` | two public functions and two private | 4 calls in 4 files of `entity`, and one call in each of the four `EntityAssociationFieldTest`s |
| `entity/EntityVirtualFieldTypes` | two public functions, four private, and four constants only they read | 1 call from `ConfiguredMemberFieldTypeProvider` in the root, 1 in `entity` |
| `viewvariable/ViewVariableArgumentParser` | six functions | 4 calls in `ViewVariableASTDataIndexer`, and 2 mentions in comments |

Each of the four index keys is read in one file: `ViewFileIndexService.kt`,
`ViewVariableIndexService.kt`, `ConfiguredMemberService.kt` and `AssetUsages.kt`. `AllIndexes.kt`
names them only to request a rebuild.

The companions follow the rule but for the three under [Not planned](#not-planned).

## Scope

In scope: the four objects with no reason, the two files they leave misnamed, and the rule in
`AGENTS.md`.

Out of scope:

- Any change in behaviour. The existing tests are the check that nothing changed.
- The objects that have a reason, and the companions.
- Renaming anything else. A function is renamed here only when its name leaned on the prefix it
  loses.
- The tests, but for the four that name `EntityAssociations`.

## Plan

A branch and PR for each package and one for `AGENTS.md`, each PR based on the branch of the step
before it:

| Step | Branch |
|---|---|
| 1 | `code-organization-objects`, with this plan |
| 2 | `code-organization-entity-functions` |
| 3 | `code-organization-view-variable-functions` |
| 4 | `code-organization-objects-rule` |

### Step 1: `model`

`AssociationPathResolver` goes, and its two functions join `associationPathPosition`, which is
top-level in the same file already.

| Now | Becomes |
|---|---|
| `AssociationPathResolver.walk` | `associationPathTables` |
| `AssociationPathResolver.targetTables` | `associationTargetTables` |
| `model/AssociationPathResolver.kt` | `model/AssociationPaths.kt` |

The callers are `ContainCompletionContributor` and `ContainGotoDeclarationHandler`, in the same
package, so no import changes.

### Step 2: `entity`

| Now | Becomes |
|---|---|
| `EntityAssociations.propertyName` | `associationPropertyName` |
| `EntityAssociations.propertiesOf` | `associationPropertiesOf` |
| `EntityVirtualFieldTypes.complete` | `completeEntityField` |
| `EntityVirtualFieldTypes.getterType` | `getterType` |

The private functions and the constants of both become private to their files.
`EntityAssociations.kt` and `EntityVirtualFieldTypes.kt` keep their names: each is a plural noun
for what the file holds, and `EntityAssociations.kt` still declares `EntityAssociationProperty`.

`propertiesOf` has no doc comment and gets one as a public top-level function. The doc comment
of the `EntityVirtualFieldTypes` object becomes that of `completeEntityField`.

`ConfiguredMemberFieldTypeProvider` imports `completeEntityField` where it imported the object.
The four `EntityAssociationFieldTest`s, for cake3 to cake6, import `associationPropertyName`.

### Step 3: `viewvariable`

| Now | Becomes |
|---|---|
| `ViewVariableArgumentParser.parseDataArgument` | `parseDataArgument`, internal |
| `ViewVariableArgumentParser.valueHandle` | `valueHandle`, internal as now |
| `parseArrayCreation`, `parseCompactCall`, `parseVariableIndirection`, `analyzeValueSource` | the same names, private |
| `viewvariable/ViewVariableArgumentParser.kt` | `viewvariable/ViewVariableArguments.kt` |

The four that become private are internal now and are named nowhere outside the file, in the
main source or the tests. As internal top-level functions they would put names as wide as
`parseArrayCreation` in reach of the whole package.

The doc comment of the object lists the argument shapes the functions share. It becomes the doc
comment of `parseDataArgument`. The comments in `ViewVariableASTDataIndexer.kt` and
`IndirectViewVariables.kt` that name the object name the function instead.

### Step 4: the rule in `AGENTS.md`

A section after "Package layout":

```markdown
## Objects and functions

A function is top-level unless something has to hold it. Its name
says what it is about without a prefix, as `viewCallResolution` and
`assetUsages` do.

A companion holds what belongs to its class: its constants, the
functions that make or find an instance of it, such as
`ClassTemplateLookup.of`, and what reads or writes a format only the
class defines, such as the signatures of a type provider.

An `object` needs one of these reasons:

- It is a value something needs: it implements a type, it is a case
  of a sealed class, or `plugin.xml` names it.
- It keeps what it builds: a cache, a set of patterns or a table of
  rules.
- It is where an index is read. Each index is read in one file.

A constant that only the object's own functions read is not a reason.
If taking away the `object` line and its closing brace would lose
nothing but the prefix at the call sites, write functions.
```

This goes last, when the source follows it.

### Not planned

- **`ConfiguredMemberService` and `ViewFileIndexService` as functions.** Neither keeps anything,
  and the test above would make them functions. They stay because one place to read an index is
  worth a name: `ConfiguredMemberService` is named 27 times in 16 files of the main source, and
  a caller sees from the name that the answer comes from the index.
- **An object for the asset index.** `assetUsages` is its one reader and a function. The rule
  asks no reason of a function, and an object around one function adds a name and nothing else.
- **`Inflector` as functions.** Its tables are what it is, and it carries the name of the
  CakePHP class it follows.
- **The three sets of patterns as top-level values.** `stringForCompletion` and
  `stringForGotoDeclaration` are in all three, and say nothing without the object.
- **Splitting the objects that keep a cache.** `EntityAccessors` and `ViewHelperReceivers` have
  functions that do not read their cache. They are about the same subject and stay with it.
- **Three companion functions that give something other than an instance.**
  `ViewConventions.pluginOfClassFile` gives a plugin name, `CakeTwoRouteRules.detectedPrefixes` a
  set of prefixes, and `CellDataKeyCompletionContributor.dataKeyPositionOf` a position. Each
  reads as its class's own, and the loose ends plan kept `detectedPrefixes` where `ConfigForm`
  finds it.
- **The provider classes nested in the completion contributors.** They are classes the platform
  needs, and where they are declared is another question.
- **The constants `EntityVirtualFieldTypes.kt` and `ConfiguredMemberFieldTypeProvider` both
  declare.** `CLASS_RECEIVER_KEYS` and `UNRESOLVABLE_SIGNATURE` are in both. Step 2 moves the
  first pair to the top of its file and changes neither.

## Ordering against open work

- `behavior-support` has `configuredmember` at an older path and still names
  `ViewVariableArgumentParser` from its indexer, which `main` no longer does. It has to catch up
  with `main` before it merges, and step 3 adds one name for it to follow. It adds an object,
  `BehaviorMembers`, to read against the rule then.
- `route-attributes` has no change to the main source yet.

The steps touch different packages and can go in any order. Step 4 goes last.

## Verification

- `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`. No package gains an import of
  another: the one import that crosses packages is the root's of `entity`, which it has now.
- `git diff -w` shows, outside the two file renames, only the `object` lines and their closing
  braces, the names in the tables above, the visibility of the four parser functions, and
  comments. The bodies lose four spaces of indentation and nothing else.
- Targeted tests for cake5: `ContainCompletionTest` and `ContainGotoDeclarationTest` for step 1,
  `EntityAssociationFieldTest` and `EntityVirtualFieldTest` for step 2, and
  `ViewVariableASTDataIndexerTest`, `ViewVariableTest` and `ViewVariableResolutionTest` for
  step 3, with `ViewVariableASTParsingTest` in `core`. CI runs the full suite on the PR.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-objects` in the worktree
  `worktree/code-organization-objects`.
- The rule came out of a review of the layout, which found the three forms side by side. Its
  first wording counted any private state as a reason. This plan narrows that to what an object
  keeps, so `EntityVirtualFieldTypes`, whose four constants only its own functions read, joined
  the three objects the review named.

### Session #2

- Changed before implementing: each step is its own branch and PR, stacked, and not a commit of
  one branch.
- Step 1, `code-organization-objects`: done, as planned. `ktlintCheck`, the layer check and the
  two targeted tests for cake5 pass.
- Step 2, `code-organization-entity-functions`: done, as planned but for the doc comment of
  `completeEntityField`, which also names the associations and says what null means.
  `ktlintCheck`, the layer check and the two targeted tests for cake5 pass.
- Step 3, `code-organization-view-variable-functions`: done, as planned. `ktlintCheck`, the layer
  check and the four targeted tests pass.
- Step 4, `code-organization-objects-rule`: done, as planned. The main source has 28 top-level
  objects, each with a reason of the rule.
