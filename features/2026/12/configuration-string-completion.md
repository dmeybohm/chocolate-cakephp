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
| Helper | `$this->loadHelper('|')` and `$this->addHelper('|')` in a view class | 3 to 6 |
| Helper | `$this->viewBuilder()->addHelper('|')` | 4 to 6 |
| Helper | `$this->viewBuilder()->addHelpers(['|'])`, `setHelpers(['|'])`, `helpers(['|'])` | 3 to 6 |
| Helper | `$helpers = ['|']` in a helper, and in a controller on CakePHP 2 | 2 to 6 |
| Model | `$uses = array('|')` and `$this->loadModel('|')` | 2 |
| Table | `$this->loadModel('|')` | 3, 4 |
| Association | `$this->belongsTo('|')`, `hasOne`, `hasMany`, `belongsToMany` in a table | 3 to 6 |
| Association | `$this->addAssociations(['belongsTo' => ['|']])` in a table | 3 to 6 |
| Association | `$belongsTo = array('|')`, `$hasOne`, `$hasMany`, `$hasAndBelongsToMany` in a model | 2 |
| Association | `$this->bindModel(array('hasMany' => array('|')))` | 2 |

In each of these, the value of the `className` option is completed too:
`'Alias' => ['className' => '|']` in an array, and the options argument of a method call.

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
- **Plugin classes** as `Plugin.Name`. On CakePHP 3 and later the plugin part is the plugin's
  namespace with `/` separators, as the table aliases are. On CakePHP 2 it is the plugin's
  name.
- **Names already there are left out:** in an array, the names its other entries list; in a
  class, the aliases it already loads for that kind.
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
  `addHelper()` in a view class, `loadModel()` in a controller. The property arrays are
  matched by their name, as the index matches them.

## Plan

1. Assumption tests, below, before any plugin code.
2. Move the finding of a configuring string's position out of
   `ControllerComponentsGotoDeclarationHandler` into the `configuredmemberindex` package, so
   the handler and the contributor share it. For a string literal it gives the kind, whether
   the literal is an entry's name, an alias key or a `className` value, and the names its
   array already lists.
3. Extend that to the association positions the handler does not know: the CakePHP 2
   association properties, `addAssociations()` and `bindModel()`. The handler leaves the
   association properties out today (`propertyArrayTargets`), and does not read the other two.
   Go to declaration gains these positions as a result, which is in scope here because the
   position finding is shared.
4. Add `ConfiguredNameCompletionContributor` for basic and smart completion on a string
   literal, with the prefix taken from the whole literal up to the caret, since a name has `.`
   and `/` in it (as `TableLocatorCompletionContributor.literalPrefix` does).
5. Tests for CakePHP 5 first, then the other versions:
   - each position in the table above offers its kind and nothing of another kind
   - plugin classes are offered as `Plugin.Name` and insert whole
   - names the array or the class already has are left out
   - nothing is offered on an alias key, or in the strings of other calls
   - `insertedCompletion()` for a position with one candidate
6. Changelog entry and README line.

## Assumption tests

No assumption test covers how a component, helper or association name is read. They go in a
new `ConfiguredNameTest`, on every version each applies to:

| Behavior the plan relies on | Test method |
|---|---|
| `loadComponent('Plugin.Name')` loads the plugin's component under the alias `Name` | `testPluginComponentLoadsUnderShortAlias` |
| A `Vendor/Plugin.Name` component maps the slash to a namespace separator | `testVendorPrefixedComponentMapsSlashesToNamespace` |
| A bare component name loads the app's class, and the framework's when the app has none | `testBareComponentNameLoadsAppThenCore` |
| A bare component name does not reach a plugin's component | `testBareComponentNameDoesNotReachPlugin` |
| The same four for helpers, through `loadHelper()` or the view builder | `test...Helper...` |
| A component's or helper's `className` option accepts plugin notation and keeps the alias | `testClassNameOptionAcceptsPluginNotation` |
| `belongsTo('Plugin.Name')` targets the plugin's table under the alias `Name` | `testPluginAssociationTargetsPluginTable` |
| An association's `className` option accepts plugin notation and keeps the alias | `testAssociationClassNameAcceptsPluginNotation` |
| `addAssociations()` reads names and `className` the same way | `testAddAssociationsReadsNamesAndClassNames` |
| CakePHP 2: `$uses`, `$components` and `$helpers` accept `Plugin.Name` | `testPluginNotationInPropertyArrays` |
| CakePHP 2: an association's `className` accepts `Plugin.Model` | `testAssociationClassNameAcceptsPluginNotation` |
| CakePHP 3 and 4: `loadModel('Plugin.Name')` loads the plugin's table | `testLoadModelAcceptsPluginNotation` |

`TableLocatorTest` already asserts how a table alias is read (`testPluginAliasLoadsPluginTable`,
`testVendorPrefixedAliasMapsSlashesToNamespace`, `testSlashInTableNameSelectsSubNamespace`).

A failing test here changes what is offered. If a bare name does reach a plugin's class, for
example, the plugin classes are offered bare as well.

## Open questions

- A class in a sub-namespace, such as `Controller\Component\Admin\AuditComponent`. Tables take
  `Admin/Audit`. Whether components and helpers do is for an assumption test to say, and they
  are left out until one does.
- The other options that name a class: `through` and `targetTable` on CakePHP 3 and later, and
  `with` on CakePHP 2. Left for a follow-up.
- CakePHP 2 shell `$tasks` and `$uses`, which go to declaration does not handle either.

## Implementation Progress

Not started.
