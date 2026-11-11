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

To be pinned by a CakePHP 2 `RouteTargetTest` before the plan settles (step 1). The list below
is from the previous feature log and a reading of the 2.10.24 sources (`Router`, `Dispatcher`,
`Controller`, `CakeRoute`, `FormHelper`); each item is an assumption until a test says
otherwise.

- Routes are connected with the static `Router::connect('/path', array(...))` in
  `app/Config/routes.php`. There is no route builder and no `scope()`, `prefix()` or
  `plugin()` closure, so there is no enclosing scope to walk.
- `controller` is conventionally underscored, `'controller' => 'blog_posts'`, and the
  `Dispatcher` camelizes it to `BlogPostsController`. Whether the CamelCase spelling
  `'BlogPosts'` dispatches and builds the same URL needs a test.
- `plugin` is underscored too, `'plugin' => 'debug_kit'`, camelized to the `DebugKit` plugin.
  `'plugin' => null` (and `false`?) targets the app.
- There is no prefix namespace. `Routing.prefixes` in `core.php` lists the prefixes, and a
  target selects one with `'admin' => true` or `'prefix' => 'admin'`. The action method is the
  prefix, `_` and the action: `'action' => 'index'` with `'admin' => true` runs `admin_index()`.
  A prefixed method requested without its prefix is a private action, so `admin_index` is not
  an action of an unprefixed route.
- `action` is a public method of the controller that `Controller` does not declare and whose
  name does not start with `_`. Whether 2.x matches it case-insensitively needs a test.
- Controllers are global classes: the app's `PostsController extends AppController`, and a
  plugin's `PostsController extends DebugKitAppController` in
  `app/Plugin/DebugKit/Controller/`. A plugin is told apart by the file's location, not the
  class name, so an app and a plugin controller may share a name.
- `Router::url()`, `$this->Html->link()`, `$this->Html->url()`, `$this->Form->postLink()`,
  `$this->Form->postButton()` and a controller's `$this->redirect()` take the same array. A
  key left out is filled from the current request: the controller, the plugin, and the prefix
  unless the array sets it to `false`; the action is the request's when the controller is,
  and `index` otherwise. A URL array selects a prefix with `'admin' => true`; the `prefix`
  key is only read by `Router::connect()`.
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
- `cakeTwoRouteControllerName(settings, phpClass)`: the plugin from `cakeTwoPluginName` on the
  class's file, no prefix, and the class name without `Controller`. The `controller` key is
  spelled as step 1 decides, likely `Inflector::underscore` of that name.
- Resolving a controller by name looks through the index by short name, `\{Name}Controller`,
  and filters by plugin with `cakeTwoPluginName`, since the FQN cannot tell an app controller
  from a plugin one of the same name. Plugin names compare after camelizing.

### 3. Target model for CakePHP 2

- `routeTargetFromArray` also reads the CakePHP 2 prefix forms: `'prefix' => 'admin'` already
  maps to `prefix`, and a `'{prefix}' => true` key for each name in `Routing.prefixes` maps to
  `prefix`; `'{prefix}' => false` is an explicit none. The prefix list comes from the
  `Configure::write('Routing.prefixes', array(...))` call in `core.php` when it is a literal,
  and otherwise from the `admin_`-style method names the controllers declare.
- Route builder calls on CakePHP 2 resolve with no scope (`RouteScope()`), which is what
  `routeScopeOf` already returns outside a closure.
- `routeContextOf` already handles a controller class and view files; for CakePHP 2 its
  candidates get the plugin from the file location and a prefix from an `admin_`-style
  enclosing method name, with the action unprefixed.
- `routeActions` gains a CakePHP 2 form: public non-static methods, excluding those
  `\Controller` declares and names starting with `_`. With a known prefix it lists only the
  `{prefix}_` methods with the prefix stripped; with none it leaves out every prefixed method.

How CakePHP 2 and 3+ share these functions, a `when` on the version at each call site or a small
resolver interface with an implementation per version, is decided once step 2 shows how many
functions differ.

### 4. Where the arrays are (`routing/RouteTargetPatterns.kt`)

- Route builder calls on CakePHP 2: static `Router::connect()` (already recognized through the
  `Router` class reference by name), plus `Router::redirect()` with the target second.
- `Router::mapResources()` with a controller name first, as a `Resources` position.
- `$this->Html->url()` with the target first, alongside `Html->link()`.
- `array(...)` literals are `ArrayCreationExpression`s like `[...]`, so no change is expected
  for the long array syntax; the tests use it throughout to check.
- The `Controller::action` string position is skipped on CakePHP 2.

### 5. Completion and navigation

- The contributor and handler run when `cake2Enabled` or `cake3Enabled`.
- `controller`: the controllers of the resolved plugin, spelled per step 1, with the class name
  as type text and the plugin, if any, in the type text too, since the class name alone does
  not tell them apart.
- `action`: the actions from step 3's `routeActions`, prefix-stripped when a prefix is set.
- `plugin`: the configured CakePHP 2 plugins and the plugin directory names under `Plugin` and
  `plugins`, spelled per step 1.
- `prefix`: the names from `Routing.prefixes`.
- Navigation: `controller` to the class, `action` to the method (the `{prefix}_` method when a
  prefix is set), and `Router::mapResources()` to the class. `prefix` has no target.

### 6. Tests

`cake2/RouteTargetCompletionTest` and `cake2/RouteTargetGotoDeclarationTest`, with a model
test for the CakePHP 2 naming and action rules if they end up in their own functions.
Fixtures under `src/test/fixtures/cake2`: a second app controller with an `admin_` action and
a plugin controller with the same short name as an app one. Each completion test keeps at
least two candidates in play so the popup appears.

Cases, for completion and goto: controller in `Router::connect()`; action after a controller
key; action with `'admin' => true` and with `'prefix' => 'admin'`; unprefixed action list
leaves out `admin_` methods; `'plugin' => 'probe'` offers only the plugin's controllers;
action with no controller key inside a controller method, and inside an `admin_` method;
`$this->Html->link()` in a view file and in a plugin view; `Router::mapResources()`; nothing
offered for an unrelated method's array.

## Open questions

- A project with both CakePHP 2 and 3+ enabled (`BothVersionsLayoutNavigationTest` covers one
  for layouts): offer both sets of controllers, or pick one per file by its location under
  `cake2AppDirectory`?
- Whether the `controller` key completion should offer the underscored spelling, the
  CamelCase one, or both, depends on step 1.

## Out of scope

- Named routes, `:controller`/`:action` route elements and `Router::parseExtensions()`.
- `requestAction()` URLs, which take the same array but are rare and deprecated in 2.x.
- Inspections flagging an unknown controller or action.
- URL strings (`'/posts/view/1'`).
