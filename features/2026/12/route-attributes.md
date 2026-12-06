# CakePHP 6 route attributes

## Context

CakePHP 6 lets a controller declare its own routes with PHP attributes, instead of (or as well
as) connecting them in `config/routes.php`:

```php
#[Scope('/api', namePrefix: 'api:')]
#[Middleware('auth')]
class ArticlesController extends AppController
{
    #[Get('/articles/{id}', name: 'articles:view', patterns: ['id' => '\d+'])]
    public function view(int $id) { ... }
}
```

The routes are connected when `config/routes.php` calls `$routes->connectAttributes()`.

Today the plugin knows nothing about these attributes. The route support it has
(`routing/`, `cake/CakeRoutes.kt`) is about route target arrays and strings: completing and
navigating `controller`, `action`, `plugin` and `prefix` in `connect()` and in URL-building
calls. An attribute route has no target to complete, because the target is the method the
attribute sits on. What it adds instead is a set of strings of its own (route names, path
placeholders, middleware names, route classes), and a second place a route name or a URL can
be declared.

## How CakePHP connects attribute routes

Read from the pinned 6.x commit (`9328d551`, the same on the current `6.x` head):
`src/Routing/Attribute/*` and `src/Routing/AttributeRouteConnector.php`. This is a reading of
the source, not yet pinned by assumption tests; see the list below.

The attributes, all in `Cake\Routing\Attribute`:

| Attribute | Target | Repeatable | Arguments |
|---|---|---|---|
| `Route` | method | yes | `path`, `name`, `methods`, `patterns`, `defaults`, `pass`, `persist`, `host`, `routeClass` |
| `Get`, `Post`, `Put`, `Patch`, `Delete`, `Head`, `Options` | method | yes | As `Route` without `methods`; each extends `Route` |
| `Scope` | class | yes | `path`, `namePrefix`, `defaults`, `patterns`, `host` |
| `Prefix` | class | no | `name`, `path` |
| `Resource` | class | no | `path`, `only`, `actions`, `map`, `prefix`, `id`, `inflect`, `connectOptions` |
| `RouteClass` | class | no | `className` |
| `Middleware` | class, method | yes | Variadic middleware names or closures |
| `Extensions` | class, method | no | `extensions` |

How the connector turns them into routes:

- `RouteBuilder::connectAttributes($config = 'default')` asks the `AttributeResolver` for every
  supported attribute. Which files are scanned is the resolver's configuration
  (`paths`, such as `src/Controller/**/*.php`, expanded against the app and every loaded
  plugin), not something the connector decides.
- A class is only connected if its name contains `\Controller\`, ends in `Controller`, and is
  instantiable. The controller name is the short class name without the suffix. The namespace
  segments between `Controller\` and the class become the prefix, slash-joined
  (`Admin/Reports`), and a path prefix, dasherized (`/admin/reports`). The plugin is the one
  the resolver found the file in.
- `#[Prefix]` on the class itself replaces the namespace-derived prefix name, and the path
  prefix as well when it gives a `path`. A `#[Prefix]` on a parent class is ignored.
- Class-level attributes are collected from the parent classes down to the class. `#[Scope]`
  accumulates: paths and name prefixes concatenate, defaults and patterns merge. `#[RouteClass]`
  and `#[Extensions]` replace, `#[Middleware]` merges.
- A method route is connected for each `Route` attribute on a public method whose name does
  not start with `__`, including methods a parent class declares. Its path is
  prefix path + scope path + the attribute's path, normalized to one leading slash. Its
  defaults are the scope defaults, the attribute's `defaults`, then `plugin`, `controller` and
  `action` from the class and method, which a `defaults` argument cannot override.
- `name` becomes `_name`, with the scope `namePrefix`es in front. The route builder's own name
  prefix applies on top, as for any `connect()`.
- `pass` defaults to the `{placeholder}` names of the whole path, in order. Either way the
  route gets an `_argsByName` default mapping each name to its position.
- `#[Resource]` connects `$routes->resources($controller, ...)` inside a scope for the prefix
  and scope paths, so its routes are the usual `index`, `view`, `add`, `edit` and `delete`,
  narrowed by `only` and extended by `map`.
- `methods` becomes `_method`, a string for one method and a list for several.

## Candidate features

Ordered by how much each is worth against how much it costs. The first group is the proposal
for this branch; the rest are recorded so they are not lost.

### Proposed

1. **Route names from attributes.** `name:` on a route attribute declares a named route. The
   plugin's `_name` key is a plain string today, with no completion or navigation anywhere.
   - Complete and navigate `'_name' => '...'` in URL arrays, to the attribute that declares
     it, with the `Scope` name prefixes applied.
   - Include the names `connect()` declares in `routes.php` (`['_name' => ...]`), since a
     name completion that only knows half the names is worse than none. That part works on
     CakePHP 3 to 5 as well.
   - Find usages / rename from the `name:` argument is a possible follow-up, not in scope.

2. **Path placeholders against the action's parameters.** Inside a route attribute:
   - Complete the keys of `patterns:` and the values of `pass:` and `persist:` from the
     `{placeholder}` names in the path, including the ones a `Scope` path contributes.
   - Navigate from a `{placeholder}` in the path to the method parameter of the same name.
   - An inspection for a placeholder with no matching parameter and a required parameter
     with no placeholder is tempting, but depends on how CakePHP 6 binds passed arguments
     (`_argsByName` suggests by name as well as by position). Decide after the assumption
     tests.

3. **Class references in strings.**
   - `routeClass:` and `#[RouteClass]`: complete and navigate route classes. The names are
     the same ones `connect()`'s `routeClass` option takes (`DashedRoute`, `Plugin.Class`,
     or a class name).
   - `#[Prefix(name:)]`: complete the routing prefix, reusing what the `prefix` key of a
     route target offers.

4. **A line marker on routed actions.** A gutter icon on a method with a route attribute,
   whose tooltip gives the resolved method and full path (`GET /api/articles/{id}`): the
   prefix path, scope paths and attribute path are spread over the class, its parents and its
   namespace, so the path a route really has is not visible at the method. The existing
   `ControllerMethodLineMarker` already marks actions for their templates, so this should be
   added to that marker's tooltip or sit beside it, not replace it.

### Later, or not at all

5. **`#[Resource]` awareness.** `only:` and the keys of `map:` and `actions:` name actions of
   the class: complete them, and navigate to the methods. Small, but `Resource` is likely the
   least used of the attributes. A natural follow-up to 3.

6. **Middleware names.** `#[Middleware('auth')]` names middleware registered with
   `$routes->registerMiddleware()` or a middleware group. Completing them means collecting
   registrations from `routes.php` and plugin routes files, which the plugin does not do
   today for `applyMiddleware()` either. Worth doing for both at once, as its own feature.

7. **Route-aware URL arrays.** `Router::url(['controller' => 'Articles', 'action' => 'view'])`
   needs a route to match, and with attribute routes and no fallbacks, an action without an
   attribute has none. Warning about that needs the whole route table, fallbacks and plugin
   routes included, and would be wrong often. Not proposed.

8. **A route list.** A tool window or search contributor ("go to route by URL") over every
   attribute route. PhpStorm has this for Symfony and Laravel. Out of scope here; item 1's
   name index is the piece it would build on.

9. **Other CakePHP 6 attributes.** `#[EventListener]`, `#[Configure]`, `#[RequestToDto]`,
   `#[CollectionOf]` and the container attributes are separate features with their own logs.

## What needs no work

PhpStorm already resolves the attribute classes, completes their named arguments, and reports
an attribute on the wrong target or repeated when it may not be, from the `#[Attribute]`
declaration. Nothing here should duplicate that.

## Gating

Everything above applies only when the project is on CakePHP 6 or later, and in practice only
when `Cake\Routing\Attribute\Route` resolves. The `routes.php` half of item 1 applies from
CakePHP 3.

## Assumption tests to write first

A new `RouteAttributeTest` in `src/test/php/cake6`, each with a row in the README catalogue:

- An attribute route dispatches to the method it is on, with the controller, prefix and plugin
  taken from the class name.
- The namespace-derived prefix is slash-joined and its path dasherized; `#[Prefix]` replaces
  the name, and the path only when given.
- `#[Scope]` on a parent class applies to the child's routes; `#[Prefix]` on a parent does not.
- A route's `_name` is the scope name prefixes followed by `name`, and `Router::url(['_name'
  => ...])` builds its URL.
- `pass` defaults to the path's placeholders in order, scope and prefix placeholders included.
- How a passed argument reaches the action: by position, by parameter name, or both. This
  decides the inspection in item 2.
- `defaults:` cannot override `controller`, `action` or `plugin`.
- `routeClass:` accepts the short names `connect()` accepts.
- A `Get` and a `Post` on one method connect two routes.
- A route attribute on a private or protected method, or on a class outside `Controller\`,
  connects nothing.
- A class with attributes and no `connectAttributes()` call has no routes.

## Open questions

- Which of the proposed items go on this branch. They are independent, so each can be its own
  session, in the order above.
- Whether item 1 should cover `routes.php` names on CakePHP 3 to 5 here, or stay CakePHP 6
  only and leave those for a branch of their own.
- Whether to honour the resolver's `paths` configuration when deciding that a class's
  attributes count, or to treat any controller with route attributes as routed. The second is
  simpler and matches the default configuration.
