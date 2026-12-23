# Code organization

## Status

Planned 2026-12-23. This is a plan for a series of small moves, each its own branch and PR, not
for one change. The branches are stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

The feature packages and the file names are in good shape: `controller`, `model`, `entity`,
`view`, `routing` and `ui` are the framework's own words, a file's name says what kind of
extension it holds, and each index keeps its indexer, externalizer and service together. Three
things work against that. Figures are from `main` at ca75d949, where the main source is 22,739
lines of Kotlin.

1. **The class conventions of each version are repeated.** `cake2Enabled` and `cake3Enabled`
   are checked in 41 files. In 22 of them it is one guard, `if (!settings.cake3Enabled)`, on a
   feature CakePHP 2 does not have, which says what it means and stays. The repetition is in
   `Classes.kt`, which checks them 22 times: nearly every function there adds the global class
   name when 2 is enabled, and the framework, app and plugin names when 3 is. Three places
   already put a version's rules behind a type: `RouteRules`, `TemplateDirStructure` and
   `ChainResolver`.
2. **The root package is a mix.** It has 17 files and 2,925 lines: plugin wiring, settings,
   generic helpers and CakePHP knowledge side by side.
3. **The packages depend on each other in both directions.** `cake` reads as the layer of
   framework knowledge below the features, but three of its files import from `view`. `view`
   imports from `controller` in six files, and `controller` imports from `view`.

A version in a name is fine where the type is one implementation of a version-neutral
interface, as `CakeTwoRouteRules` is of `RouteRules`. It reads badly on a loose file in a
neutral package, as with `cake/CakeTwoRoutingPrefixes.kt`, and worse when the other version is
the unlabelled default next to it, as in `cake/CakeRoutes.kt`.

## Scope

In scope: where the main source's files, declarations and packages live, and what they are
called.

Out of scope:

- Any change in behaviour. Every step is a move or a rename, and the existing tests are the
  check that nothing changed.
- The layout of the tests and the fixtures.
- Persisted names: the settings' serialized property names, and the ids and class names
  `plugin.xml` registers, other than updating a moved class's package there.

## Plan

The steps are ordered by how much they settle for the ones after. Each can merge on its own.

### Step 1: routing in one package

Routing is split between `cake` and `routing`, and `cake/CakeRoutes.kt` is CakePHP 3 and later
without saying so:

| Declaration in `cake/CakeRoutes.kt` | Used outside the file by |
|---|---|
| `routeContextOf`, `routeControllerNameFromClass`, `routeTargetControllers`, `routeActions`, `routeTargetFromArray` | `CakeThreeRouteRules` only |
| `controllerClassFqn` | nothing |
| `resolveInScope(settings, ...)`, which checks `cakeMajorVersion >= 5` | the 3-and-later path |
| `resolveKey` | `CakeTwoRouteRules` only |
| `routeScopeOf`, `routeTargetFromString`, `isRouteScopeClosure` | `routing`'s contributors, handler and patterns |

`detectedCakeTwoRoutingPrefixes` in `cake/CakeTwoRoutingPrefixes.kt` is used by
`CakeTwoRouteRules` and by `ConfigForm`.

- Move the version-neutral types (`RouteKey`, `RouteTarget`, `RouteScope`, `RouteValue`,
  `ResolvedRouteTarget`, `RouteControllerName`, `RouteAction`, `RouteContextController`) and
  `resolveKey` to `routing/RouteTarget.kt`.
- Move the functions only `CakeThreeRouteRules` uses into it, or beside it in its file, as
  private members.
- Move the prefix detection into `CakeTwoRouteRules`, with `ConfigForm` reading the detected
  prefixes through it.
- Place the remaining functions in `routing`, next to their callers.
- Delete `cake/CakeRoutes.kt` and `cake/CakeTwoRoutingPrefixes.kt`. `CONTROLLER_PARENT_CLASS`,
  which `Classes.kt` uses, moves to where the other class names are.

After this `cake` has no routing in it, and a version appears in routing's names only on the
two rule classes. Check whether `controllerClassFqn` is dead before deleting it rather than
moving it.

### Step 2: one spelling for the versions

A name says which versions it covers. A version alone means that version only, and a rule that
holds from a version on says `AndLater`: `CakeThreeAndLater`, `CakeFourAndLater`.
A test of whether one thing is of such a version says `OrLater` instead:
`hasCakeThreeOrLater`. `TemplateDirStructure.CakeThreeAndLater` and `cake3OrLaterPresent`
already follow this. Most names with `CakeThree` in them mean 3 and later and do not say so,
and `CakeFour` always means 4 and later.

Renamed, as they cover 3 and later:

| Now | Becomes |
|---|---|
| `CakeThreeRouteRules` | `CakeThreeAndLaterRouteRules` |
| `CakeThreePluginConfig` | `CakeThreeAndLaterPluginConfig` |
| `Settings.cakeThreePluginConfigs` | `cakeThreeAndLaterPluginConfigs` |
| `cakeThreePluginName`, `cakeThreeTemplateDirectoryNames` in `CakePlugins.kt` | `cakeThreeAndLaterPluginName`, `cakeThreeAndLaterTemplateDirectoryNames` |
| `getCakeThreeClasses` and `cakeThreeClasses` in `ControllerFieldTypeProvider` | `getCakeThreeAndLaterClasses`, `cakeThreeAndLaterClasses` |
| `cakeThreeNames` in `ConfiguredNameCompletionContributor` | `cakeThreeAndLaterNames` |
| `hasCakeThree` where it is `settings.cake3Enabled`, in `CakePaths.kt` | `hasCakeThreeOrLater` |
| `cakeThree` in `EditPluginEntryDialog` | `cakeThreeOrLater` |
| `InitializeChainResolver`, the sibling of `CakeTwoChainResolver` | `CakeThreeAndLaterChainResolver` |

`CakeThreeAndLaterPluginConfig` keeps its `@Tag("CakeThreePluginConfig")`, so saved settings
read as before.

Renamed, as they cover 4 and later:

| Now | Becomes |
|---|---|
| `CakeFourTemplatesDir` | `CakeFourAndLaterTemplatesDir` |
| `cakeFour` in `TemplateDirStructure` | `cakeFourAndLater` |
| `cakeFourViewDir`, `cake4Path`, `hasCakeFour` in `CakePaths.kt` | `cakeFourAndLaterViewDir`, `cakeFourAndLaterPath`, `hasCakeFourOrLater` |

Kept, as they are about CakePHP 3 alone, beside a 4-and-later sibling: `CakeThreeTemplatesDir`,
`cakeThree` in `TemplateDirStructure`, and `cakeThreeViewDir`, `cake3Path` (`cakeThreePath`
once spelled out) and the `hasCakeThree` that tests the template extension in `CakePaths.kt`.

Before renaming one, check from its body that it covers what its new name says.

#### Words, not digits

A version in an identifier is spelled as a word: `CakeTwo`, `CakeThree`, `CakeFour`, and
`CAKE_TWO` in a constant. Both spellings are in use now, sometimes in one file: `cakeTwoViewDir`
next to `cake2Path`, `matchesCake2AppDirectory` next to `isCakeTwoController`. Every digit
spelling in the main source changes, with the `AndLater` and `OrLater` rule applied on the way:

| Now | Becomes |
|---|---|
| `cake2Enabled`, `cake2ForceEnabled`, `cake2Detected`, `cake2Present` | `cakeTwoEnabled`, `cakeTwoForceEnabled`, `cakeTwoDetected`, `cakeTwoPresent` |
| `cake2AppDirectory`, `cake2TemplateExtension`, `cake2RoutingPrefixes` | `cakeTwoAppDirectory`, `cakeTwoTemplateExtension`, `cakeTwoRoutingPrefixes` |
| `cake3Enabled`, `cake3ForceEnabled`, `cake3Detected` | `cakeThreeOrLaterEnabled`, `cakeThreeOrLaterForceEnabled`, `cakeThreeOrLaterDetected` |
| `cake3DetectedMajorVersion`, `cake3OrLaterPresent`, `cake3OrLaterMajorVersion` | `cakeThreeOrLaterDetectedMajorVersion`, `cakeThreeOrLaterPresent`, `cakeThreeOrLaterMajorVersion` |
| `matchesCake2AppDirectory`, `cake2HelperBlackList` | `matchesCakeTwoAppDirectory`, `cakeTwoHelperBlackList` |
| `cake2Path`, `cake3Path` | `cakeTwoPath`, `cakeThreePath` |
| `VIEW_HELPER_CAKE2_PARENT_CLASS`, `MODEL_CAKE2_PARENT_CLASS`, `COMPONENT_CAKE2_PARENT_CLASS`, `COMPONENT_CAKE2_BASE_CLASS` | `..._CAKE_TWO_...` |
| `VIEW_HELPER_CAKE3_PARENT_CLASS`, `MODEL_CAKE3_PARENT_CLASS`, `COMPONENT_CAKE3_PARENT_CLASS` | `..._CAKE_THREE_AND_LATER_...` |
| `DEFAULT_CAKE3_TEMPLATE_EXTENSION`, which is CakePHP 3's alone | `DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION` |
| `DEFAULT_CAKE3_MAJOR_VERSION` | `DEFAULT_CAKE_THREE_OR_LATER_MAJOR_VERSION` |
| `ConfigForm`'s `cake2...` and `cake3...` fields, `updateCake2SettingsVisibility`, `updateCake3SettingsVisibility`, `updateCake3SettingEditability` and its `wasCake...` and `oldCake2...` locals | the same, with `CakeTwo` and `CakeThreeOrLater` |

`cake3Enabled` is the widest of these, named 66 times in 38 files.

Saved settings keep their names. `SettingsState`'s `cake2AppDirectory`,
`cake2TemplateExtension`, `cake2RoutingPrefixes` and `cake3ForceEnabled` are saved under their
property names, so each gets an `@OptionTag` with the name it has now when it is renamed. The
tags already there, `cake2Enabled` and `cake3Enabled`, stay as they are. A test that settings
saved before the rename still load belongs with this step.

Digits stay where they are not an identifier of the main source: the tests' packages, base
classes and fixture directories (`cake5`, `Cake5BaseTestCase`), which are out of scope, and
`cakeMajorVersion`, which has no version in its name.

Also in this step: `mneumonicEscape` becomes `mnemonicEscape`.

### Step 3: the root package

Leave `Settings` and the plugin's wiring in the root, and move the rest to packages named for
what the code is about. There is no `util`, `helpers` or `common` package, and no file named for
the type its functions extend, as `Strings.kt` is. Such a name says nothing about what belongs
there, so anything can be added. A function goes with its subject, or beside its caller when it
has one.

| Package | Subject | Holds |
|---|---|---|
| `php` | reading PHP code through PhpStorm | `ASTNodes`; `PhpTypes` (`lookupCompleteType`); `TypeSignatures` (`keyChar`, `substringOrNull`, which only slices signatures); `PhpNames` (`absoluteClassName`, `startsWithUppercaseCharacter`, `removeFromStart`, `removeFromEnd`); `PhpClasses`, the half of `Classes` that knows nothing of CakePHP (`getAllSubclassesRecursively`, `phpClassesFromType`, `findElementAt`, ...) |
| `cake` | CakePHP's own conventions | the rest of `Classes`; `Inflector`, with the case conversions and `singularize` and `pluralize` beside it; `CakeClassNames` (`isAnyTableClass`, `tableToEntityClass`, ...); `CakeTypes` (`isProbablyControllerClass`, ...); `ViewPaths` (`joinViewPath`, `resolveViewPath`); `ExpandedNames` |
| `composer` | reading `composer.json` | `ComposerJson`, `JsonScanner` |
| `files` | finding and creating the project's files | `Files`, renamed `ProjectFiles` |
| `completion` | adding completions | `Completion` |
| `navigation` | going to a target | `ViewNavigationPopup`, beside the file already there |
| `index` | what the indexes share | `AllIndexes`, the two modification trackers |

Beside their callers:

| Function | Goes to |
|---|---|
| `pathNormalize` | `ui`, whose forms are its only users |
| `mnemonicEscape` | `CreateViewFileAction` |
| `removeImmediateParentDir` | `ViewFileIndexService` |
| `conditionalCamelCaseToUnderscore` | `CakeController` |
| `ChocolateCakeSpecificTypes` | `model` |

`removeFromStart` and `removeFromEnd` are the loosest fit. Most calls strip a suffix such as
`Helper` from a class name, but a few strip a file extension or a directory.

### Step 4: dependency direction

- `cake/CakeController.kt` imports `TemplateDirStructure`, `TemplatePath` and `isKnownValue`
  from `view`, and `cake/CakeActions.kt` imports `lookupControllerFileInfo` from
  `view/viewfileindex`. Either the template-path types move down into `cake`, or the parts of
  `cake` that need them move up.
- `view` uses `createViewFile`, `createProjectFile`, `CreateViewFileAction`,
  `ViewFileCreatedHandler`, `controllerTemplateNames`, `viewFileGutterMarker` and
  `allTemplatePathsOfSourceFile` from `controller`. These are about templates rather than
  controllers, and are candidates for a `template` package both depend on.
- `model` uses `ControllerFieldTypeProvider` from `controller` in two type providers.
- `configuredmemberindex` imports `ViewHelperReceivers` from `view`,
  `ViewVariableArgumentParser` from `view/viewvariableindex` and `EntityVirtualFieldTypes` from
  `entity`, and `view` and `entity` import from it.

The aim is `cake` below the feature packages, and no feature package importing another in
both directions.

### Step 5: split `view`

`view` has 50 files directly in it. By name, 16 are about cells, 6 about assets and 6 about
view helpers. Move them to `view/cell`, `view/asset` and `view/helper`, the way the indexes are
already nested.

`configuredmemberindex` is the only index at the top level, and stays there, since no one
feature owns it: 6 files of `controller`, 5 of `view`, 3 of `model` and 1 of `entity` import
from it. It is renamed `configuredmember`, as it holds more than the index: the chain
resolvers, `ConfiguredMemberService`, `MemberLoad` and a type provider. `plugin.xml` names two
of its classes, the index and the type provider, and follows the rename.

### Step 6: class conventions behind a type

The functions of `Classes.kt` share one body. `viewHelperClassesFromFieldName`,
`componentFieldClassesFromFieldName`, `modelFieldClassesFromFieldName`,
`viewHelperTypeFromFieldName`, `componentOrModelTypeFromFieldName`,
`controllerTypeFromControllerName`, `viewType` and the `get...Subclasses` functions each add
CakePHP 2's global class when it is enabled, and the framework's, the app's and each plugin's
namespaced class when 3 is.

Put where a version keeps its classes in one type, `ClassConventions`, with one implementation
for CakePHP 2 and one for 3 and later:

```kotlin
internal sealed class ClassConventions {
    abstract fun helperFqns(settings: Settings, name: String): List<String>
    abstract fun componentFqns(settings: Settings, name: String): List<String>
    abstract fun tableFqns(settings: Settings, name: String): List<String>
    abstract fun controllerFqns(settings: Settings, name: String): List<String>
    abstract fun viewClass(settings: Settings): String
    // the base classes the get...Subclasses functions start from
}

internal object CakeTwoClassConventions : ClassConventions() { ... }
internal object CakeThreeAndLaterClassConventions : ClassConventions() { ... }
```

The implementations carry the type's name, as `CakeTwoRouteRules` does, rather than nesting as
`CakeTwo` and `CakeThreeAndLater`: `TemplateDirStructure` already nests an object and a class
of those names. Both are stateless objects that take the settings as a parameter, as
`TemplateDirStructure.viewClassReceivers(settings)` does. Nothing is built per lookup, and
nothing is cached, so there is nothing to invalidate when the app namespace, the plugins or
the detected versions change.

Unlike `RouteRules`, a lookup does not choose one version. With both enabled the result is the
union, as it is today. So `Settings` gives the conventions of the enabled versions as a list
of zero, one or two, and a lookup combines them:

```kotlin
fun PhpIndex.viewHelperClassesFromFieldName(settings: Settings, fieldName: String) =
    settings.classConventions
        .flatMap { it.helperFqns(settings, fieldName) }
        .flatMap { getClassesByFQN(it) }
```

The list is two fixed objects filtered by which versions are enabled. A wrapper that hides the
`flatMap` was considered and left out: it is a forwarding method for each lookup, and the
callers are almost all inside `Classes.kt`, behind functions that already have names.

What each version does differently moves into its object: CakePHP 2's helper blacklist and its
`AppComponent` and `Component` double lookup, and the pluralised table name of 3 and later.

Settled before starting:

- `TemplateDirStructure` keeps its class names (`appControllerClass`,
  `frameworkControllerClass`, `viewClassReceivers`), and `ClassConventions` sits beside it. It
  answers for the one version a view file belongs to, whichever versions are enabled, and some
  of its names are null where layouts are not tracked.
- `controllerConventionType` asks `CakeTwoClassConventions` directly when a kind is excluded,
  since only CakePHP 2 configuration excludes kinds.
- `ControllerFieldTypeProvider`, `ConfiguredMemberFieldTypeProvider`, `CakeAssets` and
  `CakePaths` do not follow. The first two choose how to resolve a field, not what its class is
  called, and the other two look up directories.

The single guards on features CakePHP 2 lacks are not part of this step.

### Not planned

`ViewFileDataIndexer.kt` (1,135 lines) and `ViewVariableIndexService.kt` (887 lines) are large
enough to hide structure. Splitting them is a design question about the indexes, not a move,
and belongs in its own feature.

## Ordering against open work

Moves conflict with any branch that touches the moved files. `route-attributes` works in
routing, so step 1 waits for it or goes in ahead of it by agreement. The template lookup and
`template-render-back-links` branches work in `view` and `controller`, so steps 4 and 5 wait for
them. Steps 2 and 3 are renames across many files and are best done when few branches are
open.

## Verification

Each step runs the targeted tests for the packages it touches, and CI runs the full suite on
its PR. A step is a pure move when its diff outside import lines, package lines and
`plugin.xml` is empty, which is worth checking for steps 1, 3 and 5.

## Implementation Progress

### Session #1

#### Step 1: `code-organization-routing`

- `routing/RouteTarget.kt` holds the version-neutral types, `resolveKey`, and the two functions
  that read a target as written, `routeTargetFromArray` and `routeTargetFromString`.
  `routeTargetFromArray` has a second caller the plan's table left out, `routeScopeOf`, so it is
  not beside `CakeThreeRouteRules`.
- `routing/RouteScopes.kt` holds `routeScopeOf` and `isRouteScopeClosure`.
- The functions only `CakeThreeRouteRules` uses are beside it in its file, not private members,
  because the route target model tests call them.
- `controllerClassFqn` is not dead: `routeTargetControllers` calls it in the same file. It moved
  with it.
- The prefix detection is `CakeTwoRouteRules.detectedPrefixes`.
- `CONTROLLER_PARENT_CLASS` is in `Classes.kt`, with the other parent class names.

#### Step 2: `code-organization-version-names`

- Renamed as the tables say, in the main source and where the tests use the names.
- Also renamed, by the same rules: `forceEnableCakePHP3CheckBox` to
  `forceEnableCakeThreeOrLaterCheckBox` in `ConfigForm`, and `CAKE_THREE_VERSION`, whose text is
  "CakePHP 3+", to `CAKE_THREE_AND_LATER_VERSION` in `EditPluginEntryDialog`.
- Kept: `cakeFourClasses` and `cakeFiveClasses` in `TableLocatorTypeProvider`. They hold the
  query class each version introduced or replaced, so `cakeFourClasses` is not 4 and later.
- `CakeThreeAndLaterChainResolver`'s comment said CakePHP 3 to 5. `ConfiguredMemberService` uses
  it for every chain that is not CakePHP 2's, so it now says 3 or later.
- `PluginConfigSerializationTest` checks that settings saved before the rename load, and that
  they are still written under the same names.

#### Step 3: `code-organization-root-package`

- Moved as the tables say. Outside the import and package lines, only the class name in
  `plugin.xml` differs.
- `pathNormalize` is in `ui/SettingsPaths.kt`. `underscoreToCamelCaseViewFile` is in
  `cake/ViewPaths.kt`.
- The case conversions are in `Inflector.kt` itself, after the object.
- A first version put the helpers in a `util` package. It was dropped before it was committed,
  for the reason the step gives.
- `completion/Completion.kt` still imports `MemberTypeResult` from `configuredmemberindex`, and
  `cake/Classes.kt` imports `MemberKind` from it. Step 4 covers both.

#### Step 4: `code-organization-dependencies`

`cake` now depends only on `files`, `php` and the settings in the root, and no two feature packages
import from each other.

- `TemplateDirStructure`, `TemplatePath`, `TemplateContext` and `KnownTemplateValues` moved from
  `view` to `cake`, as did `lookupControllerFileInfo` with the functions it uses. Its private
  copy of `matchesCakeTwoAppDirectory` was dropped for the one `cake` already has, which does the
  same.
- There is no `template` package. The code that creates view files and marks them in the gutter
  moved from `controller` and `navigation` to `view`, which was enough: `controller` imports from
  `view`, and `view` from `navigation`, but not the other way.
- `hashElementKey` and `hashElementValueNode` read any PHP array, so they moved from
  `ViewVariableArgumentParser` to `php`.
- `ConfiguredMemberFieldTypeProvider` moved to the root. It answers for configured members, view
  helpers and entities at once, since PhpStorm allows one type provider for a key, and only
  `plugin.xml` uses it.
- `controllerConventionType` takes a set of `MemberKind`, so it moved to `configuredmemberindex`.
- Left as they are, since they go one way: `model` using `ControllerFieldTypeProvider`, and
  `completion` using `MemberTypeResult`.
- `index` and `view` still import from each other. `AllIndexes` lists every index, and the
  modification trackers beside it are used by `view`'s caches.

#### Step 5: `code-organization-view-packages`

- Moved 16 files to `view/cell`, 6 to `view/asset` and 6 to `view/helper`, and renamed
  `configuredmemberindex` to `configuredmember`. Outside the import and package lines, only class
  names in `plugin.xml` differ.
- The id of `GotoAssetUsagesAction` keeps its old package, since keymaps are saved under it, and
  so does the id of `ConfiguredMemberIndex`.
- `view/assetusageindex` stays beside the other indexes.
- `plugin.xml` names one class of `configuredmember`, not two, since step 4 moved the type
  provider.

#### Step 6: `code-organization-class-conventions`

- `cake/ClassConventions.kt` holds the type and its two objects, and `Settings.classConventions`
  lists those of the enabled versions.
- `tableFqns` in the sketch is `modelFqns`. The name it takes is the whole short name of the
  class, with no `Table` added, as `modelFieldClassesFromFieldName` had it.
- `controllerFieldFqns` was added. The type of a controller's field also tries the pluralised
  table name, and only in the app, so it is not `componentFqns` and `modelFqns` together.
- `getCellSubclasses` and `getControllerSubclasses` keep their single guard, as the step says.
- `ClassConventionsTest` was written against the old functions first, and passes before and
  after. It compares types as sets, since `PhpType` does not keep their order.
- `componentAndModelClassesFromFieldName` has no callers. It was left for a separate change.
