# Complete the names in the strings that configure components, helpers, models and associations

Issue: #365

## Problem

Go to declaration works on the strings that load components, helpers and models
(`ControllerComponentsGotoDeclarationHandler`), but nothing completes them. The string
completion contributors cover cells, custom finders, table locator aliases, `contain()` paths,
assets and route targets. The component and helper contributors complete `$this->Name` only.
Typing a name in a configuring string gets no suggestions.

## Where completion is offered

`|` marks the caret.

| Kind | Position | Versions |
|---|---|---|
| Component | `$this->loadComponent('|')` | 3 to 6 |
| Component | `$components = ['|']` in a controller or a component | 2 to 6 |
| Helper | `$this->loadHelper('|')` in a view class | 3 to 6 |
| Helper | `$this->addHelper('|')` in a view class | 4 to 6 |
| Helper | `$this->viewBuilder()->addHelper('|')` | 4 to 6 |
| Helper | `$this->viewBuilder()->setHelpers(['|'])` | 3 to 6 |
| Helper | `$this->viewBuilder()->addHelpers(['|'])` | 4 to 6 |
| Helper | `$this->viewBuilder()->helpers(['|'])` | 3 |
| Helper | `$helpers = ['|']` in a helper | 2 to 6 |
| Helper | `$helpers = ['|']` in a controller | 2 to 6. The framework ignores the property on 4 and later |
| Helper | `$helpers = ['|']` in a cell | 3 to 6. The framework ignores the property on 4 and later |
| Model | `$uses = array('|')` and `$this->loadModel('|')` | 2 |
| Table | `$this->loadModel('|')` | 3, 4 |
| Association | `$this->belongsTo('|')`, `hasOne`, `hasMany`, `belongsToMany` in a table | 3 to 6 |
| Association | `$this->addAssociations(['belongsTo' => ['|']])` in a table | 3 to 6 |
| Association | `$belongsTo = array('|')`, `$hasOne`, `$hasMany`, `$hasAndBelongsToMany` in a model | 2 |
| Association | `$this->bindModel(array('hasMany' => array('|')))` | 2 |

The value of the `className` option is completed too, in the positions that take one:
`'Alias' => ['className' => '|']` in an array of components, helpers or associations, and the
options argument of `loadComponent()`, `loadHelper()`, `addHelper()` and the association
methods. `$uses` and `loadModel()` take no options (`sourcesWithoutOptions` in
`MemberLoad.kt`), so they have no `className` to complete.

The issue lists `loadModel()` under CakePHP 2 only. It exists on CakePHP 3 and 4 as well, where
it takes a table alias, and `TableLocatorCompletionContributor` does not cover it, so it is
included here.

## What is offered

- **Components and helpers:** the classes of that kind in the app, its plugins and the
  framework, named without the `Component` or `Helper` suffix. The lists come from
  `getComponentSubclasses()` and `getViewHelperSubclasses()`, which `$this->Name` completion
  already uses.
- **Tables and associations on CakePHP 3 and later:** the table aliases
  `tableAliasesFromClassFqn()` gives, as `fetchTable('|')` completion offers them.
- **Models and associations on CakePHP 2:** the model class names from `getModelSubclasses()`.
- **Plugin classes** as `Plugin.Name`, and never bare. On CakePHP 3 and later the plugin part
  is the plugin's namespace with `/` separators, as the table aliases are. On CakePHP 2 it is
  the plugin's name.
- **Classes in a sub-namespace** of components and helpers as `Sub/Name`, on CakePHP 3 and
  later.
- **A new entry's name leaves out the names already there:** in an array, the names its other
  entries list; in a class, the aliases it already loads for that kind.
- **A `className` value leaves nothing out.** It names a class, not an alias, and a class can
  be loaded under more than one alias, so a class loaded elsewhere is still a valid value.
- The type text of each item is the class it names.

## Decisions

- **No completion on an alias key.** A key with an array value is an alias and can be any
  name. A name being typed is a plain entry until `=>` follows it, so it is completed anyway.
  Once it is a key, completion is not offered on it.
- **The framework's base and abstract classes are left out**, as they cannot be loaded by
  name.
- **The receiver decides the kind.** Go to declaration accepts a source method on any `$this`.
  Completion offers more, so it checks the class: association methods in a table or a
  CakePHP 2 model, `loadComponent()` in a controller or a component, `loadHelper()` and
  `addHelper()` in a view class, `loadModel()` in a controller.
- **A property array is gated by its class too**, not by its name alone. The
  index matches a configuring property by name because it reads one file at a time. Completion
  has the class, so it requires the one the position table gives:

  | Property | Class it must be declared in |
  |---|---|
  | `$components` | A controller or a component |
  | `$helpers` | A helper, a controller or a cell |
  | `$uses` | A CakePHP 2 controller |
  | `$belongsTo`, `$hasOne`, `$hasMany`, `$hasAndBelongsToMany` | A CakePHP 2 model |

  The CakePHP 2 base classes are global and the later ones are namespaced, so the class's
  ancestors say whether it is a CakePHP 2 class, which is all `$uses` and the association
  properties need.
- **No version check on `$helpers`.** CakePHP 4 and later ignore the property on a controller
  or a cell, and completion is offered there anyway. Telling CakePHP 3 from 4 for a class
  needs `settings.cakeMajorVersion`, which does not describe CakePHP 2, alongside the ancestry
  check, and it can disagree with helper resolution, which takes the answer from the layout of
  a view file's templates directory (`readsHelpersProperty`). The check would only keep
  suggestions out of a property that is already dead code, and go to declaration works on
  those strings on every version. Reporting an ignored `$helpers` property is a job for an
  inspection, as a separate feature.
- **`loadModel()` and a view's `addHelper()` need the method on the class.** CakePHP 5 removed
  `loadModel()`, and the view's `addHelper()` came in CakePHP 4. Rather than read the version
  setting, completion checks that the class the call is written in has the method, which
  follows the framework source the project has. A view builder call is checked the same way,
  against `ViewBuilder`.
- **A view class's `$helpers` is not completed**, on any version. The controller's helpers
  replace it, and resolution already ignores it.

## Plan

1. Assumption tests, below, before any plugin code. Done.
2. Move the finding of a configuring string's position out of
   `ControllerComponentsGotoDeclarationHandler` into the `configuredmemberindex` package, so
   the handler and the contributor share it. For a string literal it gives the kind, whether
   the literal is an entry's name, an alias key or a `className` value, and the names its
   array already lists.
3. Extend that to the association positions the handler does not know: the CakePHP 2
   association properties, `addAssociations()` and `bindModel()`. The handler leaves the
   association properties out today (`propertyArrayTargets`), and does not read the other two.
   Go to declaration gains these positions as a result, which is in scope here because the
   position finding is shared. Map the slash of a `Sub/Name` component or helper to a
   namespace separator in `ConfiguredMemberService.classFqn`, so the names completion offers
   also resolve.
4. Add `ConfiguredNameCompletionContributor` for basic and smart completion on a string
   literal, with the prefix taken from the whole literal up to the caret, since a name has `.`
   and `/` in it (as `TableLocatorCompletionContributor.literalPrefix` does).
5. Tests for CakePHP 5 first, then the other versions:
   - each position in the table above offers its kind and nothing of another kind
   - plugin classes are offered as `Plugin.Name` and insert whole
   - names the array or the class already has are left out of a new entry, and not out of a
     `className` value
   - a property of a configuring name in an unrelated class offers nothing
   - `$helpers` in a helper, a controller and a cell offers helpers, and in a view class
     offers nothing
   - `$uses` and `loadModel()` offer nothing in a second argument
   - nothing is offered on an alias key, or in the strings of other calls
   - `insertedCompletion()` for a position with one candidate
6. Changelog entry and README line. Steps 2 to 6 done.

## Assumption tests

`ConfiguredNameTest` in `src/test/php`, catalogued in its README. All of it passes on the
pinned releases. What the plan relies on:

| Behavior | Test method | Versions |
|---|---|---|
| `Plugin.Name` loads the plugin's component or helper under the alias `Name` | `testPluginComponentLoadsUnderShortAlias`, `testPluginHelperLoadsUnderShortAlias` | 3 to 6 |
| A `Vendor/Plugin.Name` plugin part is a namespace with `/` separators | `testVendorPrefixedComponentMapsSlashesToNamespace`, `testVendorPrefixedHelperMapsSlashesToNamespace` | 3 to 6 |
| A bare name loads the app's class, or the framework's when the app has none | `testBareComponentNameLoadsAppComponent`, `testBareComponentNameLoadsCoreComponent`, and the helper pair | 3 to 6 |
| A bare name does not reach a class only in a plugin | `testBareComponentNameDoesNotReachPlugin`, `testBareHelperNameDoesNotReachPlugin` | 3 to 6 |
| A slash in the name selects a sub-namespace | `testSlashInComponentNameSelectsSubNamespace`, `testSlashInHelperNameSelectsSubNamespace` | 3 to 6 |
| The `className` option accepts plugin notation | `testComponentClassNameOptionAcceptsPluginNotation`, `testHelperClassNameOptionAcceptsPluginNotation` | 3 to 6 |
| The view builder's helpers array reads names and `className` the same way | `testViewBuilderHelpersReadNamesAndClassNames` | 3 to 6 |
| An association name is read as a table alias: `Plugin.Name` targets the plugin's table, a bare name the app's | `testPluginAssociationTargetsPluginTable`, `testBareAssociationTargetsAppTable`, `testBareAssociationDoesNotReachPluginTable` | 3 to 6 |
| An association's `className` accepts plugin notation | `testAssociationClassNameAcceptsPluginNotation` | 2 to 6 |
| `addAssociations()` reads names and `className` the same way | `testAddAssociationsReadsNamesAndClassNames` | 3 to 6 |
| `loadModel()` takes a table alias, plugin notation included | `testLoadModelAcceptsPluginNotation`, `testBareLoadModelDoesNotReachPluginTable` | 3, 4 |
| CakePHP 2 property arrays and `loadModel()` accept `Plugin.Name` | `testPluginNotationInPropertyArrays`, `testLoadModelAcceptsPluginNotation` | 2 |
| CakePHP 2 association properties and `bindModel()` accept `Plugin.Model` | `testPluginAssociationTargetsPluginModel`, `testBindModelReadsNamesAndClassNames` | 2 |
| CakePHP 2: a bare name does not reach a plugin's class, unless the class is already loaded | `testBareComponentNameDoesNotReachPlugin`, `testBareHelperNameDoesNotReachPlugin`, `testBareModelNameDoesNotReachPluginModel`, `testBareAssociationDoesNotReachPluginModel`, `testBareNamesReachPluginClassesAlreadyLoaded` | 2 |

`TableLocatorTest` already asserts how a table alias is read (`testPluginAliasLoadsPluginTable`,
`testVendorPrefixedAliasMapsSlashesToNamespace`, `testSlashInTableNameSelectsSubNamespace`).

### What the tests changed in the plan

Every assumption the first plan made held. The tests added three things it did not have:

- **Sub-namespaced components and helpers are offered.** This was an open question. `Sub/Name`
  loads `Controller\Component\Sub\NameComponent` and `View\Helper\Sub\NameHelper`, so
  those classes are offered as `Sub/Name`, and as `Plugin.Sub/Name` in a plugin. The alias is
  the whole name with its slash, so `$this->Name` does not reach such a class. That is the
  framework's behavior, and the completion of the string is right either way.
  `ConfiguredMemberService.classFqn` does not map the slash, so go to declaration and the
  types do not resolve `Sub/Name` today. Mapping it there is added to step 3.
- **On CakePHP 2 a plugin's class is offered as `Plugin.Name` only.** A bare name reaches a
  plugin's component, helper or model only when something has already loaded the class by its
  plugin name in the same request, so whether it works depends on what ran before. For a
  model it does not fail when it misses: the property is silently an `AppModel`. Offering the
  bare name would suggest code that works by accident.
- **An association name is a table alias on CakePHP 3 and later**, so associations take the
  same list as `loadModel()` and `fetchTable()`, with no association-specific naming.

## Open questions

- The other options that name a class: `through` and `targetTable` on CakePHP 3 and later, and
  `with` on CakePHP 2. Left for a follow-up.
- CakePHP 2 shell `$tasks` and `$uses`, which go to declaration does not handle either.

## Known limits

- `$helpers` in a controller or a cell is completed on CakePHP 4 and later, where the
  framework ignores the property.

## Implementation Progress

### Session #1

- Wrote `ConfiguredNameTest` for CakePHP 2 to 6, with its fixture components, helpers and
  models, and catalogued it in `src/test/php/README.md`. The whole assumption suite passes on
  every version.
- Updated the plan for what the tests showed. No plugin code yet.
- Plan review: the `className` option is limited to the positions that take one and is not
  filtered by what is already loaded, and the property arrays are gated by class.
  The `$helpers` rows now include a controller on CakePHP 3 and a cell on CakePHP 3, where the
  property has an effect.
- Second review: `ignoredProperties` needs a view file, so completion cannot use it. Rather
  than add a version check for `$helpers` on a controller or a cell, the property is completed
  on every version and gated by its class only.

### Session #2

- Moved the position finding into `ConfiguredNamePosition.kt` in `configuredmemberindex`. It
  gives the kind, the role of the literal (entry name, alias key or `className` value), the
  syntax that configures it and the names its array already lists. The go to declaration
  handler uses it, and gains the CakePHP 2 association properties, `bindModel()` and
  `addAssociations()`.
- `ConfiguredMemberService` maps the slash of a `Sub/Name` to a namespace separator, and reads a
  `Vendor/Plugin.` prefix with `pluginPrefixOf()`. `loadedAliases()` gives the aliases a class
  chain loads, leaving out the load being typed, for leaving them out of a single-name position.
- Added `ConfiguredNameCompletionContributor`. The class a position is written in is found from
  its ancestry, and decides both the gate and whether the CakePHP 2 names apply. A CakePHP 2
  plugin's class is named from `cakeTwoUnitOf()`, which knows the app directory and its
  plugin directories, rather than from the path up to the project directory.
- Tests for every version in `ConfiguredNameCompletionTest`. All pass.
- Changelog entry and README line.
- CakePHP 2's own components, such as `Session` and `Paginator`, extend `Component` rather than
  `AppComponent`, so `getComponentSubclasses()` did not list them and they were not offered. It
  now lists the subclasses of `Component` too, leaving out `AppComponent`.
- `ConfiguredMemberService.cakeTwoPluginOfClass` names a CakePHP 2 controller's plugin with
  `cakeTwoUnitOf()` too. `ConfiguredMemberResolutionTest` wrote its plugin outside the
  configured app directory, which the path walk accepted, so it now writes it under the app.

### Session #3

- Review on the PR: completion offered tables in `loadModel()` on CakePHP 5 and 6, and helpers in
  a view's `addHelper()` on CakePHP 3, where the pinned framework has neither method. Both are now
  offered only when the class has the method. The position table had both rows wrong.
- Second review: the view builder's helper array methods differ too. CakePHP 3 has `helpers()`
  and no `addHelpers()` or `addHelper()`, and CakePHP 4 to 6 have no `helpers()`. A view builder
  call is now offered only when `ViewBuilder` has the method.
