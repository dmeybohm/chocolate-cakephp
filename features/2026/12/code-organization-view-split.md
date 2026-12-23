# Code organization: the view split and the large files

## Status

Implemented 2026-12-23. This follows [code-organization](code-organization.md), whose six steps are
merged. It is a plan for a series of small changes, each its own branch and PR, stacked in the
order of the steps. See [Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at 3d417d84, where the main source is 22,866 lines of Kotlin in 161
files, with a median near 90 lines.

1. **`view` has no shape of its own.** Step 5 of the earlier plan moved cells, helpers and
   assets into `view/cell`, `view/helper` and `view/asset`. The 23 files left directly in `view`
   are what was not moved, not one subject: template lookup, view variables, elements, the
   missing view file inspection and the navigation between a controller and its views.
2. **The indexes are placed three ways.** `view/viewfileindex`, `view/viewvariableindex` and
   `view/assetusageindex` repeat the word `view` or `asset` that the path already gives, and
   `assetusageindex` sits beside `view/asset` rather than in it. `configuredmember` keeps its
   index among its other files.
3. **Four files are several times the size of the rest**, and three of them hold more than their
   name says:

   | File | Lines | Holds |
   |---|---|---|
   | `view/viewfileindex/ViewFileDataIndexer.kt` | 1,146 | six record types, the AST scans that fill them (lines 124-660), and the indexing that turns them into keys (662-1146) |
   | `view/viewvariableindex/ViewVariableIndexService.kt` | 890 | the stored types, 330 lines of type resolution inside `RawViewVar`, the service, the reading of names from indirect `set()` calls, and the index keys |
   | `cake/CakeController.kt` | 782 | template name literals, template path setters, the template names of an action, and at the end the lookup of a controller from a view file. No type in it is a controller |
   | `Settings.kt` | 586 | the plugin and theme config types, `SettingsState`, `CakePhpAutoDetector` and `Settings` |

## Scope

In scope: where the files and declarations of `view`, and of the four files above, live, and
what the files and packages are called.

Out of scope:

- Any change in behaviour. The existing tests are the check that nothing changed.
- The layout of the tests and the fixtures. Their imports follow the moves.
- Persisted names: the ids of the indexes and the actions, the `@State`, `@Tag` and `@OptionTag`
  names of the settings, and the names `ViewFileCache` and `VIEW_FILE_KEY` are created with,
  which spell out a package but are only identifiers. `plugin.xml` follows a moved class's
  package and nothing else.
- Renaming declarations. A step that splits a file may make a private member internal so that
  it can be reached from the file beside it, and changes nothing else about it.

## Plan

### Step 1: split `view` (`code-organization-view-split`)

Nothing stays directly in `view`. Each file goes to the package of its subject:

| Package | Subject | Holds |
|---|---|---|
| `view/template` | which template a name in the code stands for, and the reverse | `ViewFile`, `ViewFileCache`, `TemplateLookup`, `ViewCallResolution`, `ControllerTemplateNames`, `RenderingControllers`, `RenderMethodPattern`, `ElementMethodPattern`, `TemplateGotoDeclarationHandler`, `MissingViewFile`, `MissingViewFileInspection`, `CreateViewFileAction`, `CreateViewFileQuickFix` |
| `view/navigation` | going between a controller and its views | `ToggleBetweenControllerAndViewAction`, `NavigateToViewPopupHandler`, `ViewFileLineMarker`, `ViewFileGutterMarker`, `ViewToControllerGotoRelatedProvider` |
| `view/element` | elements | `ElementGotoDeclarationHandler`, `ElementToUsagesGotoRelatedProvider` |
| `view/variable` | view variables | `ViewVariableCompletionContributor`, `ViewVariableTypeProvider`, `UndefinedViewVariableInspectionSuppressor` |

The missing file inspection and the creation of view files stay with `template`, as
`MissingCell` and `CreateCell...` stay in `view/cell`. `view/cell` uses `createProjectFile` from
`CreateViewFileAction`, which is one more reason it is not in `navigation`.

Each index moves under the feature it serves and is called `index`:

| Now | Becomes |
|---|---|
| `view/viewfileindex` | `view/template/index` |
| `view/viewvariableindex` | `view/variable/index` |
| `view/assetusageindex` | `view/asset/index` |

An index keeps its own package, so its indexer, externalizer and service stay together, which
the earlier plan counted as a strength. The top-level `index` package keeps its name: it holds
what the indexes share. `configuredmember` is left as it is, since it has no feature package
above it to nest under.

The split has to leave the subpackages depending on each other one way. Expected, and to be
checked from the imports once the files are moved:

- `template` and `template/index` import from each other now (`ViewFileDataIndexer` uses
  `templateKeysOf`, `viewFileOf` and `endOfRelativeName`; `view` uses the index service in 15
  places). A feature and its own index are one unit, so this is accepted, as it is for `asset`
  and `variable`.
- `navigation`, `element`, `variable`, `cell`, `helper` and `asset` import from `template`, and
  `template` imports from none of them. `CreateViewFileAction` and `NavigateToViewPopupHandler`
  are the pair to look at: if `template` needs the popup handler, the handler moves to
  `template` rather than `template` importing `navigation`.
- `variable/index` imports `TemplateNameContext` and more from `template/index`, one way.

This is a pure move: outside the import lines, the package lines and the class names in
`plugin.xml`, the diff is empty. About 150 test files import from the moved packages and follow.

### Step 2: split `ViewFileDataIndexer.kt` (`code-organization-view-file-indexer`)

The file has one seam, already visible in `map()`: the first half of `map()` scans the AST into
lists of records, and the second half turns the records into index keys. The scans share no
state with the indexing. They take a node and a `TemplateNameContext` and return records.

| File | Holds |
|---|---|
| `ViewReferenceScan.kt` | `MethodCallInfo`, `MethodInfo`, `FieldAssignmentInfo`, and the scans for method calls, method declarations and field assignments, with the small node readers they share (`getMethodName`, `getIdentifierText`, `firstParameterNode`, ...) |
| `ViewBuilderScan.kt` | `ViewBuilderCallInfo`, `TemplatePathSetterInfo`, and the scan for `viewBuilder()` chains |
| `CellReferenceScan.kt` | `CellReferenceInfo` and the scan for `cell()` calls |
| `ViewFileDataIndexer.kt` | `ReferencePluginContext`, `map()` and the `index...` functions, about 500 lines |

The scans become internal top-level functions of the package rather than private members of the
indexer object. That is the one change that is not a move. The tests call
`ViewFileDataIndexer.map` and none of the scans, so they do not change.

Whether the three scan files are the right grain is settled when the shared node readers are
counted: if the view builder and cell scans lean on most of them, two files (`ViewReferenceScan`
and the indexer) are better than four.

### Step 3: split `ViewVariableIndexService.kt` (`code-organization-view-variable-service`)

| File | Holds |
|---|---|
| `RawViewVar.kt` | `VarKind`, `SourceKind`, `VarHandle` and `RawViewVar` with its type resolution, about 370 lines |
| `ViewVariableKeys.kt` | `ViewVariablesKey`, `ViewVariableName`, `VIEW_VARIABLE_INDEX_KEY`, `controllerMethodKey`, `cellActionKey`, `elementDataKey`, `viewSetKey` and their prefixes |
| `ContributingSourceWalk.kt`, which is there already | `ViewVariableSource`, which the walk produces |
| `IndirectViewVariables.kt` | `expandDynamicEntry`, `handleForPsiValue`, `concreteEntries`, `DYNAMIC_KINDS` and the `extract...Names` functions: what a `set($vars)` stands for, read with PSI |
| `ViewVariableIndexService.kt` | `ViewVariableValue`, `ViewVariables`, `ViewVariableCall`, `ViewVariablesWithRawVars`, the two caches and the lookups, about 300 lines |

`RawViewVar` keeps its resolution as members. Taking it out of the data class would change how
it is called, which is a redesign and not this step. The functions that move to
`IndirectViewVariables.kt` become internal top-level functions, as in step 2. Check first that
none of them reads the service's caches.

### Step 4: split `cake/CakeController.kt` (`code-organization-template-names`)

The file stays in `cake`: `cake/KnownTemplateValues.kt` uses `templateNameLiterals`,
`isCalledOnViewBuilder` and `templatePathSetterMethods`, and `cake` may not import from `view`.

| File | Holds |
|---|---|
| `cake/TemplateNameLiterals.kt` | lines 36-300: `ActionName`, `ActionNames`, `addViewFilenameExtension`, `renderedTemplateName`, `inflectedTemplateName`, `TemplateNameLiteral` and the functions that read the names a template argument can take |
| `cake/TemplatePathSetters.kt` | lines 311-580: `TemplatePathSetter`, `templatePathSetterMethods`, the `templatePaths...` functions and the hooks that set a path |
| `cake/MethodTemplateNames.kt` | `GivenTemplateName`, `MethodTemplateNames`, `templateNamesUnderPaths` and the four `actionNamesFrom...` functions |
| `cake/CakeController.kt` | what is about a controller: `viewFilenameToActionName`, `getControllerClassesOfPotentialControllerName`, `controllerMethodFromViewFilename`, `findNavigableControllerMethod`, `conditionalCamelCaseToUnderscore` |

`SetTemplateCall` and `findSetTemplateCalls` are private and used on both sides of the second
and third files. They go with whichever uses them more and become internal. `ActionName` and
`ActionNames` have no users outside the file by name. Check whether they are dead before moving
them.

### Step 5: split `Settings.kt` (`code-organization-settings`)

The files stay in the root package, which the earlier plan left for the settings and the plugin's
wiring. `Settings` is imported across the whole source, so a `settings` package would be a wide
change for no gain in reading.

| File | Holds |
|---|---|
| `PluginConfig.kt` | `ThemeOrPluginConfig`, `StoredPluginConfig`, `PluginConfig` and its three classes, `ThemeConfig`, `defaultPluginConfig`, `defaultThemeConfig`, `effectivePluginName`, `PluginPrefix`, `findPluginConfigByName`, `pluginPrefixOf` |
| `SettingsState.kt` | `SettingsState`, `copySettingsState` and the default constants it uses |
| `CakePhpAutoDetector.kt` | `CakeAutoDetectedValues` and `CakePhpAutoDetector` |
| `Settings.kt` | `Settings`, about 280 lines |

The classes are saved under their `@Tag` names and the fields under their `@OptionTag` and
property names, none of which a move within the package touches. `PluginConfigSerializationTest`
and `SettingsTest` are the check.

### Not planned

- `ConfiguredMemberFieldTypeProvider` stays in the root. The earlier plan put it there on
  purpose: it answers for configured members, view helpers and entities at once.
- `controller/ConfiguredNameCompletionContributor`, the one- and two-file packages
  (`completion`, `files`, `navigation`) and the breadth of `cake` are left for a later look.
- The layout of the tests.

## Ordering against open work

Moves conflict with any branch that touches the moved files. Of the open branches,
`behavior-support` changes `configuredmember`, `model` and a new `behavior` package, and
`route-attributes` has no change to the main source yet. Neither touches `view`, `cake/CakeController.kt`
or `Settings.kt`, so no step waits on them. A branch that starts work in `view` while these
steps are open should start from step 1.

Step 1 goes first because steps 2 and 3 split files it moves. Steps 4 and 5 are independent of
the others and of each other.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1 is a pure move when its diff outside import lines, package lines and `plugin.xml` is
  empty. After it, list the imports between the subpackages of `view` and confirm they go one
  way, other than between a feature and its own index.
- Steps 2 to 5 move declarations between files of one package. Check each by comparing the
  sorted declarations before and after: the same ones exist, with at most `private` changed to
  `internal`.
- Targeted tests: for step 1, the view tests of cake5 first (`TemplateGotoDeclarationTest`,
  `ViewFileLineMarkerTest`, `ViewVariableTest`, `ElementGotoDeclarationTest`,
  `MissingViewFileInspectionTest`, `AssetUsagesTest`). For step 2, `ViewFileDataIndexerVariableTest`,
  `ElementReferenceIndexingTest`, `ExpandedTemplateNamesTest` and `CellReferenceIndexTest`. For
  step 3, `ViewVariableASTDataIndexerTest`, `ViewVariableResolutionTest` and
  `ViewVariableSourcesCacheTest`. For step 4, `TemplateNamePathPartsTest`,
  `ViewBuilderTemplatePathTest` and `ControllerActionMethodTest`. For step 5, `SettingsTest`,
  `PluginConfigSerializationTest` and `AutoDetectionGatingTest`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

#### Step 1: `code-organization-view-split`

- Moved the 23 files of `view` to `view/template`, `view/navigation`, `view/element` and
  `view/variable`, and the three indexes to `view/template/index`, `view/variable/index` and
  `view/asset/index`. Outside the import and package lines, only class names in `plugin.xml` and
  one qualified name in two tests differ.
- `ElementMethodPattern` went to `template`, not `element`. `MissingViewFile` reads `element()`
  calls with it, so `template` would have imported from `element`. It sits beside
  `RenderMethodPattern`, which it mirrors.
- `CreateViewFileAction` does not use the popup handler, so `NavigateToViewPopupHandler` is in
  `navigation` as planned.
- The imports between the subpackages go one way, other than between a feature and its own index.
  `template` imports from no other subpackage. Beside the ones expected, `navigation` imports from
  `cell` and `element`, and `asset` from `element`.
- The id of `ToggleBetweenControllerAndViewAction`, the ids of the indexes and the names of the
  caches keep their old packages.

#### Step 2: `code-organization-view-file-indexer`

- Split `ViewFileDataIndexer.kt` into the four files planned. It is 542 lines, and the scans are
  290, 180 and 150.
- Four files was the right grain. The view builder scan uses three of the shared readers,
  `getMethodName`, `getMethodNameOffset` and `parseMethodDeclaration`, and the cell scan the
  first two. They are in `ViewReferenceScan.kt`.
- `firstParameterNode` and `getIdentifierText` are used by the cell scan alone, so they are private
  to `CellReferenceScan.kt` and not among the shared readers.
- Eight functions became internal: the five scans `map()` calls and the three shared readers. The
  rest are still private.

#### Step 3: `code-organization-view-variable-service`

- Split `ViewVariableIndexService.kt` as planned. It is 238 lines, and `RawViewVar.kt` is 372.
- None of the functions that read indirect `set()` calls uses the service's caches. They need only
  the stored entry and the PSI of its file.
- Only `DYNAMIC_KINDS` and `concreteEntries` became internal, since the service uses nothing else
  of `IndirectViewVariables.kt`.
- `ViewVariableCall` and `ViewVariablesWithRawVars` stay with the service as the plan has it. The
  names of the caches and the id of the index are unchanged.

#### Step 4: `code-organization-template-names`

- Split `CakeController.kt` into the four files planned, all in `cake`. It is 115 lines.
- `SetTemplateCall` and `findSetTemplateCalls` are used only by the functions of
  `MethodTemplateNames.kt`, so they moved there and are still private.
- What the two files do share is `templatePathsOf`, `templatePathsBefore` and `isFieldOfThis`. They
  are in `TemplatePathSetters.kt` and became internal.
- `ActionName` and `ActionNames` stayed in `CakeController.kt` rather than moving to
  `TemplateNameLiterals.kt`. Only `viewFilenameToActionName` uses them, and it is only reached from
  `findNavigableControllerMethod`, which has no callers. So everything left in `CakeController.kt`
  but `conditionalCamelCaseToUnderscore` is dead. It was left for a separate change, since removing
  it is not a move.

#### Step 5: `code-organization-settings`

- Split `Settings.kt` into the four files planned, all in the root package. It is 300 lines.
- `DEFAULT_NAMESPACE`, `DEFAULT_APP_DIRECTORY` and `DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION` are in
  `SettingsState.kt` and became internal, since the detector uses the first two and `Settings` the
  third.
- The `@Tag`, `@OptionTag` and `@State` names are unchanged, and `PluginConfigSerializationTest`
  passes.
