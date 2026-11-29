# Route controller and action string completion for CakePHP 2

## Context

The CakePHP 2 follow-up to
[route-controller-action-completion](route-controller-action-completion.md), which added
completion and navigation for the `controller`, `action`, `plugin` and `prefix` strings of a
route target on CakePHP 3, 4 and 5. That branch left CakePHP 2 out because it differs in every
naming rule, and named this branch and the seam for it: the pattern, contributor and handler
work on a `RouteTarget` and a list of candidate controllers, so CakePHP 2 adds its own
resolution and fixtures and changes little else.

What is there today (`cake/CakeRoutes.kt`, `routing/RouteTarget*.kt`):

- `RouteTarget`, `RouteScope`, `RouteContextController` and `ResolvedRouteTarget` model a
  target, the scope closures around it and the request it is built in.
- `routeTargetPositionOf` classifies a string literal as an array key, a `Controller::action`
  string or a `resources()` name, for route builder calls (`RouteBuilder` receiver, scope
  closure parameter or static `Router::`) and URL-building calls.
- `routeControllerNameFromClass`, `controllerClassFqn`, `matches` and `routeTargetControllers`
  map between a target and namespaced controller classes; `routeActions` lists a controller's
  actions as `Controller::isAction()` does on 3+.
- `getControllerSubclasses` in `Classes.kt` returns nothing unless `cake3Enabled`, and the
  contributor and handler return early unless `cake3Enabled`.

## How CakePHP 2 resolves a route target

Pinned by the CakePHP 2 `RouteTargetTest` in `src/test/php/cake2` on 2.10.24 (see the CakePHP 2
table in `src/test/php/README.md`). Session #1 below lists what the tests added to the first
reading of the sources.

- Routes are connected with the static `Router::connect('/path', array(...))` in
  `app/Config/routes.php`. There is no route builder and no `scope()`, `prefix()` or
  `plugin()` closure, so there is no enclosing scope to walk.
- `controller` is conventionally underscored, `'controller' => 'blog_posts'`, and the
  `Dispatcher` camelizes it to `BlogPostsController`. The CamelCase spelling `'BlogPosts'`
  dispatches too, but a URL array writes the key into the URL as given, `/BlogPosts/...`, and
  compares it as written with the request's controller.
- `plugin` is underscored too, `'plugin' => 'debug_kit'`, camelized to the `DebugKit` plugin.
  `'DebugKit'` dispatches from `Router::connect()`, but in a URL array it builds
  `/DebugKit/...`, which the default routes do not parse back to the plugin. `'plugin' => null`
  and `false` both target the app, in a route and in a URL array. A `plugin` key with no
  `controller` key in `Router::connect()` names the controller of the plugin's own name. A
  `plugin` key never reaches an app controller, nor a target without one a plugin controller.
- There is no prefix namespace. `Routing.prefixes` in `core.php` lists the prefixes, and a
  target selects one with `'admin' => true` or `'prefix' => 'admin'`. The action method is the
  prefix, `_` and the action: `'action' => 'index'` with `'admin' => true` runs `admin_index()`.
  A prefixed method requested without its prefix is a private action, so `admin_index` is not
  an action of an unprefixed route, and a prefixed route never reaches an unprefixed method.
  A `prefix` key in `Router::connect()` naming a prefix that is not configured registers it;
  a `'{name}' => true` flag for one does not.
- `action` is a public method of the controller, inherited ones from the app's base classes
  included, that `Controller` and `CakeObject` do not declare and whose name does not start
  with `_`. It is matched case-insensitively.
- Controllers are global classes: the app's `PostsController extends AppController`, and a
  plugin's `PostsController extends DebugKitAppController` in
  `app/Plugin/DebugKit/Controller/`. A plugin is told apart by the file's location, not the
  class name, so an app and a plugin controller may share a name.
- `Router::url()`, `$this->Html->link()`, `$this->Html->url()`, `$this->Form->postLink()`,
  `$this->Form->postButton()` and a controller's `$this->redirect()` take the same array. A
  key left out is filled from the current request: the controller, the plugin, and the prefix
  unless the array sets it to `false`; the action is the request's when the controller is,
  and `index` otherwise. A URL array selects a prefix with `'admin' => true`; the `prefix`
  key is only read by `Router::connect()`, and a request routed by the `prefix` key alone
  does not pass its prefix on to the URLs built in it. `'action' => 'admin_edit'` builds the
  same URL as `'edit'` when the prefix is set or inherited.
- `$this->Form->create($model, array('url' => ...))` fills a missing `controller` key from
  the model name rather than the request.
- `Router::redirect('/from', array(...))` takes a target as its second argument, and
  `Router::mapResources()` a controller name like `resources()`, as `'posts'`,
  `'Plugin.posts'` or an array of either.
- There is no `'Controller::action'` string form.

## Scope

In the order to implement them, each with cake2 tests.

### 1. Assumption tests

Add `RouteTargetTest` to `src/test/php/cake2/app/Test/Case`, with `Routed` controllers in the
app and the `Probe` plugin, an `admin_` action, and routes in `app/Config/routes.php` ahead of
the defaults. `Routing.prefixes` is already `array('admin')` in the suite's `core.php`.

Naming and dispatch:

- `'controller' => 'routed'` and `'controller' => 'Routed'` both dispatch to
  `RoutedController`, or only one does; same for a two-word controller, `'routed_things'`
  against `'RoutedThings'`. This decides the spelling completion offers.
- `'plugin' => 'probe'` and `'Probe'` reach the plugin's controller; `'plugin' => null` and
  `false` reach the app's.
- A `plugin` key with no `controller` key in `Router::connect()` dispatches to the controller
  named after the plugin (`ProbeController`), since the dispatcher defaults the controller to
  the plugin name.
- A `plugin` key does not reach a controller that only the app has, and a target with no
  `plugin` key does not reach one that only the plugin has. This is what lets the `controller`
  completion filter by plugin.
- An app and a plugin controller of the same class name: the `plugin` key picks the file.
  The classes are global, so each case needs `@runInSeparateProcess`, or the class loaded
  first answers both.

Actions:

- An action is matched case-insensitively or not.
- A method `Controller` or `CakeObject` declares (`redirect`, `requestAction`), a protected
  method and a `_`-prefixed method are not actions; an inherited public method from
  `AppController` is.
- An underscored method whose first segment is not a prefix, `view_all`, is an action.
- `'action' => 'admin_index'` without a prefix is a private action.
- `'admin' => true` with `'action' => 'view'` on a controller that has `view()` but no
  `admin_view()` is a missing action: a prefixed route never reaches an unprefixed method.

Prefixes:

- `'admin' => true` and `'prefix' => 'admin'` each run `admin_index()` for
  `'action' => 'index'` in `Router::connect()`.
- `'prefix' => 'manager'` in `Router::connect()`, with `manager` not in `Routing.prefixes`,
  runs `manager_index()`: connecting a route registers its prefix. `'manager' => true` alone
  does not. This decides whether the prefix list can come from `core.php` only.
- The request params of a prefixed request: `action` is `admin_index`, and whether the
  `admin` key is set depends on which of the two forms the route used.

URL building:

- `Router::url(array('action' => 'other'))` in a request to `RoutedController` builds the URL
  for `routed/other`; with no `action` key and another controller it builds `index`, and with
  the request's controller it keeps the request's action.
- The request's controller is compared as written: `'controller' => 'Routed'` with no
  `action` key in a request to `routed` builds `index`, not the request's action.
- In an `admin_` request, `Router::url()` keeps the prefix unless the array has
  `'admin' => false`; `'admin' => null` is tested too. Whether a request routed by
  `'prefix' => 'admin'` alone, with no `'admin' => true`, keeps it as well.
- `Router::url(array(..., 'prefix' => 'admin'))` against the default routes does not select
  the prefix, only `'admin' => true` does. If so, the `prefix` key is completed and resolved
  in `Router::connect()` only.
- `'action' => 'admin_edit'` in a URL array with the prefix set or inherited builds the same
  URL as `'action' => 'edit'`, so navigation resolves both spellings there.
- With no `action` key in an `admin_` request the copied action is the request's with the
  prefix stripped; with `'admin' => false` as well it is the unstripped `admin_index`.
- In a plugin request the plugin is kept unless the array has `'plugin' => null` or `false`,
  both of which target the app. CakePHP 3+ leaves the request's plugin for `false`.
- The same controller name with another `plugin` key and no `action` key copies the
  request's action, as on 3+.
- `'plugin' => 'Probe'` and `'controller' => 'Routed'` in a URL array against the default
  routes: the plugin routes only match the underscored plugin name, and the controller is
  written into the URL as given.

Callers:

- `Html->link()`, `Html->url()`, `Form->postLink()`, `Form->postButton()` and
  `Controller::redirect()` build the array as `Router::url()` does, in an app request and in
  plugin and `admin_` requests.
- `Form->create('Model', array('url' => array('action' => 'add')))` takes the controller from
  the model name, pluralized and underscored, not from the request; with a `false` model it
  takes the request's. The `url` option cannot share the request-context resolution.
- `Router::redirect('/from', array(...))` redirects to the target with no request defaults,
  so a missing `action` key is `index`.
- `Router::mapResources()`: `'routed'` and `'Routed'` connect the same controller,
  `'Probe.routed'` the plugin's, and an array of names each of them.
- An `admin_index` action renders `admin_index.ctp`, if `TemplateResolutionTest` does not
  already pin it in the form needed, so a view file's name gives its candidates' prefix.

Catalogue rows go in a new CakePHP 2 table under `RouteTargetTest` in `src/test/php/README.md`,
which already says CakePHP 2 will get its own.

### 2. Controller classes (`Classes.kt`, `cake/CakeRoutes.kt`)

- `getControllerSubclasses` adds, when `cake2Enabled`, the concrete subclasses of `\Controller`
  that are not `AppController`, a plugin's `{Plugin}AppController`, or the framework's own,
  such as `CakeErrorController`. The app's `PagesController` stays in.
- One location rule, `cakeTwoUnitOf(settings, file)`, says which CakePHP 2 unit a file belongs
  to: the app, a named plugin, or none. It is anchored at the app root the way
  [composer-json-app-root](composer-json-app-root.md) anchors every configured path, with no
  matching by directory name alone:
  - the app directory is `settings.configuredDirectory(cake2AppDirectory)`;
  - a plugin is a child of the app directory's `Plugin` directory, a child of the `plugins`
    directory beside the app directory, or a configured CakePHP 2 plugin's path resolved with
    `settings.configuredDirectory`;
  - a file belongs to the innermost of those directories it is under, and to none otherwise.

  A child of the `plugins` directory that has a `src` directory is a CakePHP 3+ plugin and not
  a unit here, since that directory is also where 3+ keeps its plugins. That only applies to
  a plugin found by its location: a directory configured as a CakePHP 2 plugin is one, with
  or without a `src` directory.
- A controller is a class whose file is directly in the `Controller` directory of a unit.
  Anything else is left out, which covers the controllers the framework ships in
  `lib/Cake/Test/test_app/Controller`, `lib/Cake/Test/test_app/Plugin/TestPlugin/Controller`
  and `lib/Cake/Console/Templates/skel/Controller`. `cakeTwoPluginName` is not used for this:
  it returns null for any file outside a plugin and takes any directory named `Plugin` as a
  plugin root.
- `cakeTwoRouteControllerName(settings, phpClass)`: the plugin from `cakeTwoUnitOf` on the
  class's file, no prefix, and the class name without `Controller`. Completion spells the
  `controller` key as `Inflector::underscore` of that name, `routed_things`, and the `plugin`
  key the same way, `debug_kit`.
- Resolving a controller by name camelizes the key, so `routed_things` and `RoutedThings` both
  find `\RoutedThingsController`, then filters the classes of that name by plugin with
  `cakeTwoUnitOf`, since the FQN cannot tell an app controller from a plugin one of the
  same name. A target with a plugin matches only that plugin's controllers and a target with
  none only the app's. Plugin names compare after camelizing.
- A `Router::connect()` target with a `plugin` key and no `controller` key resolves to the
  controller named after the plugin.

### 3. Target model for CakePHP 2

- Prefix keys depend on the call. In `Router::connect()` both `'prefix' => 'admin'` and a
  `'{prefix}' => true` flag select the prefix, and a false flag is the same as leaving it
  out. In a URL array only the flag selects it, `'{prefix}' => false` or `null` is an
  explicit none, and a `prefix` key is ignored, as the router treats it as a named parameter.
- The prefix list is the literal `Configure::write('Routing.prefixes', array(...))` in
  `core.php` plus the literal value of every `prefix` key in a `Router::connect()` call. A
  flag is only read for a name on that list.
- Route builder calls on CakePHP 2 resolve with no scope (`RouteScope()`), which is what
  `routeScopeOf` already returns outside a closure. `Router::redirect()` resolves the same
  way, with no request defaults, so a missing `action` key is `index`.
- `routeContextOf` already handles a controller class and view files; for CakePHP 2 its
  candidates get the plugin from the file location, and the prefix and unprefixed action from
  the enclosing method's name, or from the view file's name, when it starts with a listed
  prefix and `_`. A prefixed candidate is taken to carry the flag, as a request through the
  default routes does; a route connected with the `prefix` key alone does not pass its prefix
  on, which the plugin cannot see from the view or the method.
- Resolving a URL array in a candidate differs from 3+ in three ways: `'plugin' => false` is
  an explicit none like `null`; a missing `action` key copies the candidate's action only
  when the `controller` key is absent or equals the candidate's underscored name exactly; and
  an `action` key written with the resolved prefix, `admin_edit`, is the action `edit`.
- The `url` option of `Form->create()` resolves in the same candidates, except for a missing
  `controller` key, which comes from the call's model: its name without a `Plugin.` part,
  pluralized and underscored. The plugin still comes from the candidate, not the model's
  plugin part. The model is the first argument when it is a string literal. With `false` there
  is none and the controller is the candidate's. With `null`, no arguments, or the options
  array as the only argument, it is the candidate controller's first model: the first entry
  of a literal `$uses` array on the class, none for `$uses = false`, and with no `$uses`
  property of its own the default model, the controller's name singularized. A non-literal
  model argument or `$uses` leaves the controller unknown; that is a choice for the plugin,
  not something the runtime can be asked.
- `routeActions` gains a CakePHP 2 form: public non-static methods, inherited ones included,
  excluding those `\Controller` and its parent `\CakeObject` declare and names starting with
  `_`. With a known prefix it lists only the `{prefix}_` methods with the prefix stripped;
  with none it leaves out every method that starts with a listed prefix and `_`. Looking up
  an action by name is case-insensitive.

Which rules apply to an array is decided by the file it is written in, never mixed. With one
version enabled it is that version's. With both enabled a file in a CakePHP 2 unit, by step 2's
`cakeTwoUnitOf`, gets the CakePHP 2 rules, and any other file gets the 3+ rules, as today.
Discovery and this choice share the one rule, so a file whose controllers are offered as
CakePHP 2 ones is always read by the CakePHP 2 rules. The existing `isCakeTwoController` in
`ViewFileIndexService.kt` is not reused: it only classifies files under a `Controller`
directory, matches the app directory by its trailing names, and knows a plugin in the
`plugins` directory beside the app only when it is configured. Moving it onto the same rule
is a separate change. The controller list follows from the rules, since CakePHP 2
controllers descend from `\Controller` and 3+ ones from `\Cake\Controller\Controller`. The two
versions read the same keys differently (`'plugin' => false`, the `prefix` key, the
`controller` spelling), so a merged list would be half wrong in every file. Deciding from the
code instead, by what `Router::` resolves to or the enclosing class's ancestry, has no answer
for a helper call in a view file and would need the location rule as a fallback anyway.

How CakePHP 2 and 3+ share these functions, a `when` on the version at each call site or a small
resolver interface with an implementation per version, is decided once step 2 shows how many
functions differ.

### 4. Where the arrays are (`routing/RouteTargetPatterns.kt`)

- Route builder calls on CakePHP 2: static `Router::connect()` (already recognized through the
  `Router` class reference by name), plus `Router::redirect()` with the target second.
- `Router::mapResources()` as a `Resources` position: its first argument when it is a string,
  or each string of an array given there. The string may carry a `Plugin.` part.
- `$this->Html->url()` with the target first, alongside `Html->link()`, and
  `$this->Form->postButton()` with the target second, alongside `Form->postLink()`.
- The `url` option of `Form->create()` is its own kind of position, so step 3 can read the
  model argument of the call. The options array is the second argument, or the first when it
  is the only one.
- The keys recognized in a target array are `controller`, `action` and `plugin` everywhere,
  and `prefix` in `Router::connect()` only. The `'{prefix}' => true` flags have no string to
  complete.
- `array(...)` literals are `ArrayCreationExpression`s like `[...]`, so no change is expected
  for the long array syntax; the tests use it throughout to check.
- The `Controller::action` string position is skipped on CakePHP 2.

### 5. Completion and navigation

- The contributor and handler run when `cake2Enabled` or `cake3Enabled`.
- `controller`: the controllers of the resolved plugin, underscored, with the class name as
  type text and the plugin, if any, in the type text too, since the class name alone does
  not tell them apart.
- `action`: the actions from step 3's `routeActions`, prefix-stripped when a prefix is set.
- `plugin`: the configured CakePHP 2 plugins and the plugin directory names under `Plugin` and
  `plugins`, underscored.
- `prefix`, in `Router::connect()` only: the names on the prefix list.
- `Router::mapResources()`: the app's controllers, underscored, and each plugin's as
  `Plugin.name`, with the plugin spelled as its directory is.
- Navigation: `controller` to the class, in either spelling; `action` to the method, matched
  case-insensitively, as the `{prefix}_` method when a prefix is set, and from a URL array
  also when the key already carries the prefix; `Router::mapResources()` to the class.
  `prefix` and `plugin` have no target.

### 6. Tests

`cake2/RouteTargetCompletionTest` and `cake2/RouteTargetGotoDeclarationTest`, with a model
test for the CakePHP 2 naming and action rules if they end up in their own functions.
Fixtures under `src/test/fixtures/cake2`: a second app controller with `admin_` actions, a
two-word controller, a plugin controller with the same short name as an app one, a
`core.php` with `Routing.prefixes`, and view files for a plain and an `admin_` action. Each
completion test keeps at least two candidates in play so the popup appears. A controller under a directory the app
does not load from, as the framework's `test_app` is, checks that it is not offered.

Cases, for completion and goto unless one is named:

- In `Router::connect()`: the controller, offered underscored, and navigated from either
  spelling; the action after a controller key; the action with `'admin' => true` and with
  `'prefix' => 'admin'`; the unprefixed action list leaves out `admin_` methods;
  `'plugin' => 'probe'` offers only the plugin's controllers and no plugin key only the
  app's; the same class name in the app and a plugin navigates to the one the `plugin` key
  picks; a `plugin` key alone navigates nowhere but resolves the action in the plugin's own
  controller; the `prefix` key offers the configured prefix and one registered by another
  route.
- In a URL array: the action with no controller key inside a controller method, and inside
  an `admin_` method, where it offers the `admin_` actions stripped; `'admin' => false`
  there offers the unprefixed ones; `'action' => 'admin_edit'` in an `admin_` method
  navigates to `admin_edit()`; an action key in another case navigates; `'plugin' => false`
  in a plugin controller offers the app's controllers; the `prefix` key offers nothing.
- `$this->Html->link()`, `Html->url()`, `Form->postLink()` and `Form->postButton()` in a view
  file, an `admin_` view file and a plugin view.
- `Form->create('Movie', array('url' => array('action' => ...)))` offers the actions of
  `MoviesController` from another controller's view, and those of the rendering controller
  with `false` as the model. With no model it offers those of the controller of the
  rendering controller's first `$uses` model.
- `Router::mapResources()` with a string, a `Plugin.name` and an array; `Router::redirect()`.
- Nothing offered for an unrelated method's array.
- With both versions enabled, in the style of `BothVersionsLayoutNavigationTest`: a routes
  file under the CakePHP 2 app directory offers only the CakePHP 2 controllers, underscored,
  while 3+ controllers exist in the project. A controller and a view of an unconfigured
  plugin in the `plugins` directory beside the app get the CakePHP 2 rules and offer that
  plugin's controllers, and a 3+ plugin with a `src` directory in the same `plugins`
  directory gets the 3+ rules. A plugin there that has a `src` directory and is configured
  as a CakePHP 2 plugin gets the CakePHP 2 rules.
- A directory named like the app directory elsewhere in the project, `examples/app/Controller`,
  contributes no controllers and its files get no CakePHP 2 rules.

## Out of scope

- Named routes, `:controller`/`:action` route elements and `Router::parseExtensions()`.
- `requestAction()` URLs, which take the same array but are rare and deprecated in 2.x.
- Inspections flagging an unknown controller or action.
- URL strings (`'/posts/view/1'`).

## Implementation Progress

### Session #1

Wrote `RouteTargetTest` for CakePHP 2 (61 tests, all passing on 2.10.24) with `Routed`,
`RoutedThings` and `Twins` controllers in the app, `Probed`, `Probe` and `Twins` controllers in
the Probe plugin, a `Gadget` model, and `/rt` routes in `app/Config/routes.php` ahead of the
defaults. The tests dispatch through the real `Dispatcher` rather than `ControllerTestCase`,
whose mock generation loads the controller class by its own rule. The four tests about which
file a class name loads from run in separate processes, since the classes are global. The
catalogue rows are in the CakePHP 2 table of `src/test/php/README.md`.

Every assumption in step 1 held except one:

- A CamelCase `plugin` key in a URL array does match the default plugin routes and builds
  `/Probe/probed/other`. That URL does not parse back to the plugin, so the underscored
  spelling is still the only one to offer.

`TemplateResolutionTest::testRoutingPrefixResolvesToPrefixTemplate` already pins that an
`admin_index` action renders `admin_index.ctp`, so no test was added for it.

Steps 2 to 6 were then rewritten for these results: the underscored spelling, the two prefix
forms and where each applies, the prefix list, the URL array rules that differ from 3+, the
`Form->create()` model default and the `Router::mapResources()` forms.

### Session #2

Two gaps from a review of the plan, both closed before implementation:

- Controller discovery was by class name and `cakeTwoPluginName` alone, which would have
  offered the controllers the framework ships under `lib/Cake/Test/test_app` and
  `lib/Cake/Console/Templates/skel`. Step 2 now restricts candidates to the `Controller`
  directories the app loads from.
- Step 3 described `Form->create()` with a `Plugin.Model` name, `null`, no model and a
  non-literal model without tests. Four more tests (65 in `RouteTargetTest`, 113 in the suite,
  all passing) pinned them, and corrected the plan for `null` and no model: the controller is
  not the request's but that of the controller's first model, from `$uses` or the default
  model. Only `$uses = false` or a `false` model argument gives the request's controller. An
  inherited `$uses = array()` on `AppController` does not: the fixtures' `Form->create(null)`
  looked for a `Routed` model until the `Routed` and `Probed` controllers set
  `$uses = false`. The options array may also be the first and only argument.

### Session #3

A second review round found that step 2's discovery rule and step 3's choice of rules for a
project with both versions enabled named different location tests, which could disagree about
which files are CakePHP 2. Both now use one rule, `cakeTwoUnitOf`, anchored at the app root
through `settings.configuredDirectory`. A plugin in the `plugins` directory beside the app is
found without being configured, which `testRootPluginsDirectoryPluginRendersItsTemplate` in
the assumption suite already pins as a place CakePHP 2 loads plugins from.

A third round asked that the `src` check not override a setting, so a configured CakePHP 2
plugin is a unit whatever it contains, with a test for it in step 6.

### Session #4

Implemented steps 2 to 6.

- How the versions share the code: most functions differ, so CakePHP 2 has its own,
  `cake/CakeTwoRoutes.kt` for the model and `routing/CakeTwoRouteTargets.kt` for completion and
  navigation. The contributor and handler decide the rules once per file with
  `usesCakeTwoRouteRules` and hand a CakePHP 2 file to `CakeTwoRouteTargets`; the 3+ path is
  unchanged. Only the `RouteTarget`, `ResolvedRouteTarget`, `RouteContextController` and
  `RouteControllerName` types are shared.
- `routeTargetPositionOf` takes the rules as a parameter, defaulting to the file's. Under the
  CakePHP 2 rules it skips the `Controller::action` string and `resources()`, reads the `prefix`
  key in `Router::connect()` only, and adds `Router::mapResources()`, `Html->url()`,
  `Form->postButton()` and a `Form->create()` given only its options. Those calls are not
  recognized under the 3+ rules; `Form->postButton()` exists on 3+ too and could be added there
  separately.
- The `url` option of `Form->create()` keeps the `URL_BUILDER` kind rather than getting its own,
  since the 3+ tests and code switch on the kind; the CakePHP 2 code recognizes it by the call
  name `create`, which only `Form->create()` reaches as a URL builder.
- The prefix list reads `Configure::write('Routing.prefixes', ...)` in the app's
  `Config/core.php` and the `prefix` keys of `Router::connect()` calls in each unit's
  `Config/routes.php`, not every file in the project.
- Controller completion shows `Plugin.ClassName` as the type text for a plugin's controller.
- `getControllerSubclasses` adds the CakePHP 2 controllers; the 3+ code still filters them out
  through `routeControllerNameFromClass`, which needs a namespace.
- No separate model test: the naming and action rules are covered through
  `cake2/RouteTargetCompletionTest` (30 tests) and `cake2/RouteTargetGotoDeclarationTest` (17).
  `cake2/BothVersionsRouteTargetTest` (6) covers the choice of rules with both versions enabled.
  New fixtures: `ArticlesController` with `admin_` actions, `BlogPostsController`, the `Probe`
  plugin with its own `ArticlesController`, `Config/core.php`, `Config/routes.php` and views.

### Session #5

Plan: fold the parallel CakePHP 2 pipeline of session #4 into the 3+ one, since it left four
`CakeTwo...` classes and some sixteen `cakeTwo...` functions beside the code they mirror. One
commit per step, with the behaviour and the tests unchanged.

1. Move the location rule (`CakeTwoUnit`, `cakeTwoUnitOf`, `cakeTwoUnits`) to
   `cake/CakePlugins.kt`, next to `cakeTwoPluginName`, which it should replace in time.
2. Remove the duplicates: `cakeTwoResolveKey` is `resolveKey`, `cakeTwoCamelize` and
   `cakeTwoUnderscore` wrap existing string extensions, and the `{prefix}_` check is written three
   times.
3. Share the types: `CakeTwoAction` becomes `RouteAction`, used by every version, and
   `CakeTwoRouteContext` becomes a pair of the existing `RouteContextController` and its class.
   `RouteContextController` does not get the class as a field, as that would change its
   equality for the 3+ code and tests.
4. One `RouteRules` class in `routing/` with an implementation per version,
   `CakeThreeRouteRules` and `CakeTwoRouteRules`, chosen per file by `routeRulesOf`. The
   contributor and the handler work on a `RouteRules` only, so `CakeTwoRouteTargets` and the
   `if (cakeTwo)` branches go, and the CakePHP 2 functions become private members of
   `CakeTwoRouteRules`. The 3+ implementation delegates to the functions in `cake/CakeRoutes.kt`,
   which stay as they are for their tests. `getControllerSubclasses` goes back to the 3+
   controllers only: each implementation lists its own.

Done as planned, one commit per step, with the 186 route target tests (cake2 to cake5) passing
after steps 3 and 4. `cake/CakeTwoRoutes.kt` and `routing/CakeTwoRouteTargets.kt` are gone. What
the branch adds under a CakePHP 2 name is now `CakeTwoRouteRules` and the location rule
(`CakeTwoUnit`, `cakeTwoUnitOf`, `cakeTwoUnits`).

- `RouteRules` has the shared `resolve` and `actionMethodsOf`, and one abstract member for each
  thing the versions do differently: reading and resolving a target, matching and listing
  controllers and actions, the spellings of a controller, and the plugin and prefix names.
- The contributor's `Completion` and the handler have a single path. The `Controller::action`
  string and the prefix directories are 3+ only: the CakePHP 2 rules never produce the first
  position and return nothing for the second.
- `routeTargetPositionOf` keeps its `cakeTwo` parameter; the contributor and handler use its
  default, the file's rules.

### Session #6

Five more tests in `cake2/RouteTargetCompletionTest` (35) for cases of the plan that had none:
`'admin' => null` in a URL array, `Form->create()` with a non-literal model, with and without a
`controller` key, and `Form->create(null)` in a controller with `$uses = false`, beside the same
controller without `$uses`. The last two use a singular `WidgetController`, whose default model
names a controller that does not exist, so the request's controller and the model's are told
apart. `Form->create()` given only its options was already covered by the first `$uses` model
test.

### Session #7

`Routing.prefixes` may name any prefix, not only `admin`, and an app may write it somewhere other
than a literal in `core.php`, which is all session #4 reads. Plan:

1. Assumption tests for where and how the list can be written.
2. Read the list from `Config/bootstrap.php` as well as `Config/core.php`, in every form the
   tests pin.
3. A CakePHP 2 "Routing Prefixes" setting, added to what is read from the code, for a list that
   is computed at runtime.

Seven tests added to the CakePHP 2 `RouteTargetTest` (72, all passing on 2.10.24), with rows in
the catalogue. The Router reads `Routing.prefixes` only when it loads or reloads. It is not
loaded when `core.php` and `bootstrap.php` run and it is by the time `routes.php` does, so a list
written in the first two counts and one written in `routes.php` does not. The list may be written
as `Configure::write('Routing.prefixes', ...)`, as `Configure::write('Routing', array('prefixes'
=> ...))`, or with either as a key of `Configure::write(array(...))`, and a single prefix may be
a string.

Steps 2 and 3 done in `CakeTwoRouteRules.prefixes` and the settings.

- The list is read from `Config/core.php` and `Config/bootstrap.php`, in each written form the
  tests pin. Every write found adds to the list, though at runtime a later write replaces an
  earlier one: a list written under a condition is then still complete, at the cost of a
  replaced prefix staying on it.
- `SettingsState.cake2RoutingPrefixes` is a comma separated string, shown as "Routing Prefixes"
  in the CakePHP 2 panel of the settings form, and added to the prefixes read from the code.
  The form field has not been looked at in a running IDE.
- Eight tests in `cake2/RouteTargetCompletionTest` (43): the `bootstrap.php` forms, other
  configuration left out, and a prefix of the settings in the `prefix` key list, behind a flag
  and kept out of the unprefixed actions.

### Session #8

From a review of the PR: the prefix list kept every `Routing.prefixes` write, so a prefix a later
write replaced still hid its `{prefix}_` methods from the unprefixed actions.
`testALaterWriteReplacesThePrefixes` (73 in `RouteTargetTest`) pins that a later write replaces
the list and that a `Routing` written without a `prefixes` key empties it. The writes of
`core.php` and then `bootstrap.php` are now read in order: one that is a statement of the file
itself replaces the list, and one inside an `if` or another block adds to it, since it may not
run. The settings' prefixes and the ones `Router::connect()` registers are added after.

The review's second point stands as decided in step 3 of the plan: a view or method named with a
prefix is taken to run with the prefix flag, as a request through the default routes does. A
route connected with the `prefix` key alone does not pass the prefix on, which could be told
apart only by reading the routes that reach the action.

### Session #9

On the follow-up branch `cake2-routing-prefixes-ui`, after `route-completion-cake2` merged: the
"Routing Prefixes" field of the settings form gave no sign of its format or of what the plugin
had already found.

- A "Detected: admin, manager" label under the field shows the prefixes found in the code, or
  "Detected: none", in the style of the form's version labels.
- The field is the platform's `ExpandableTextField`, which expands to one prefix per line. It
  still stores the comma separated string, so `SettingsState` is unchanged.
- The detection moved out of `CakeTwoRouteRules` into `detectedCakeTwoRoutingPrefixes` in
  `cake/CakeTwoRoutingPrefixes.kt`, so the form can show it without the settings' own prefixes.
  The rules add the two together as before.
- `cake2/RoutingPrefixDetectionTest` (4) covers the detection on its own, and
  `cake2/ConfigFormRoutingPrefixesTest` builds the form, checks the label and the field, and
  applies an edit. The form has still not been looked at in a running IDE.

Two review rounds on the follow-up PR, ending where it started. The first found the detected
label stale after the CakePHP 2 app directory is changed, so the label was made to follow the
directory fields as they are edited. The second found that scanning on every keystroke can stall
the form in a large project. A debounce would fix that, but a stale label is a small matter for
a rarely used field, so the refresh was reverted: the label is worked out once, when the form
opens, and is right again the next time it does.
