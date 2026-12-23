# Code organization

## Status

Planned 2026-12-23. Nothing implemented yet. This is a plan for a series of small moves, each
its own branch and PR, not for one change.

## The problem

The feature packages and the file names are in good shape: `controller`, `model`, `entity`,
`view`, `routing` and `ui` are the framework's own words, a file's name says what kind of
extension it holds, and each index keeps its indexer, externalizer and service together. Three
things work against that. Figures are from `main` at c953d3aa, where the main source is 22,804
lines of Kotlin.

1. **The class conventions of each version are repeated.** `cake2Enabled` and `cake3Enabled`
   are checked in 41 files. In 22 of them it is one guard, `if (!settings.cake3Enabled)`, on a
   feature CakePHP 2 does not have, which says what it means and stays. The repetition is in
   `Classes.kt`, which checks them 22 times: nearly every function there adds the global class
   name when 2 is enabled, and the framework, app and plugin names when 3 is. Three places
   already put a version's rules behind a type: `RouteRules`, `TemplateDirStructure` and
   `ChainResolver`.
2. **The root package is a mix.** It has 17 files and 2,901 lines: plugin wiring, settings,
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
| `cakeThree` in `EditPluginEntryDialog` | `cakeThreeAndLater` |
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
`cakeThree` in `TemplateDirStructure`, and `cakeThreeViewDir`, `cake3Path` and the
`hasCakeThree` that tests the template extension in `CakePaths.kt`.

Before renaming one, check from its body that it covers what its new name says.

Still to decide in this step:

- Words or digits. `CakeTwo`, `cake2` and `Cake2` are all in use, sometimes in one file:
  `cakeTwoViewDir` next to `cake2Path`, `matchesCake2AppDirectory` next to
  `isCakeTwoController`. The tables above use words.
- The settings' `cake3Enabled`, `cake3Detected`, `cake3ForceEnabled` and
  `cake3DetectedMajorVersion`, which mean 3 and later too. `cake3Enabled` is read in 41 files,
  and `SettingsState.cake3ForceEnabled` is saved under its name, so it would need an
  `@OptionTag` to be renamed.

Also in this step: `mneumonicEscape` becomes `mnemonicEscape`.

### Step 3: the root package

Leave `Settings` and the plugin's wiring in the root, and move the rest:

| File | Goes to |
|---|---|
| `ASTNodes`, `PhpType`, `SignatureKeys`, `Files`, `JsonScanner`, `ExpandedNames`, `Completion` | a package for PSI and PHP helpers |
| `Classes` | `cake`, as the lookup of CakePHP classes |
| `Inflector`, and the CakePHP half of `Strings` (`isAnyTableClass`, `tableToEntityClass`, `hasFetchTableMethodCall`, ...) | `cake` |
| the generic half of `Strings` (`removeFromEnd`, `substringOrNull`, ...) | the helpers package |
| `ViewNavigationPopup` | `navigation`, which has one file |
| `AllIndexes`, the two modification trackers | a package for the indexes' shared plumbing |

The name of the helpers package is to be decided in this step.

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

The aim is `cake` below the feature packages, and no feature package importing another in
both directions.

### Step 5: split `view`

`view` has 50 files directly in it. By name, 16 are about cells, 6 about assets and 6 about
view helpers. Move them to `view/cell`, `view/asset` and `view/helper`, the way the indexes are
already nested. `configuredmemberindex` is the only index at the top level, and can nest under
the feature that owns it or stay as shared, to be decided here.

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

To settle in this step's own plan, which it needs before it starts since it changes code
inside functions:

- Whether `ClassConventions` takes over the class names `TemplateDirStructure` holds
  (`appControllerClass`, `frameworkControllerClass`, `viewClassReceivers`), or sits beside it.
- `controllerConventionType`, which is CakePHP 2 only whatever is enabled.
- Whether `ControllerFieldTypeProvider`, `ConfiguredMemberFieldTypeProvider`, `CakeAssets` and
  `CakePaths`, which branch on the version several times each, follow. `CakePaths` already
  has the `TemplatesDir` subtypes.

The single guards on features CakePHP 2 lacks are not part of this step.

### Not planned

`ViewFileDataIndexer.kt` (1,135 lines) and `ViewVariableIndexService.kt` (883 lines) are large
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
