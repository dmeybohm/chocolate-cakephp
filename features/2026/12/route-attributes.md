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

## Features

Each of the first four has its own branch and feature log, named for the branch. They are
independent and can land in any order.

### Planned

1. **[Route names](route-names.md)** (`route-names`). Complete and navigate
   `'_name' => '...'` in URL arrays. In two stages: names declared by `connect()` in routes
   files, on CakePHP 3 and later, then names declared by a route attribute's `name:` with the
   `Scope` name prefixes applied.

2. **[Path placeholders](route-attribute-placeholders.md)** (`route-attribute-placeholders`).
   Complete the keys of `patterns:` and the values of `pass:` and `persist:` from the
   `{placeholder}` names in the path, and navigate from a placeholder to the method parameter
   of the same name. An inspection for mismatches waits on the assumption tests.

3. **[Class and prefix references](route-attribute-class-references.md)**
   (`route-attribute-class-references`). Complete and navigate `routeClass:` and
   `#[RouteClass]`, along with the `routeClass` option in routes files, and complete
   `#[Prefix(name:)]`.

4. **[Line marker](route-attribute-line-marker.md)** (`route-attribute-line-marker`). A gutter
   icon on a method with route attributes, whose tooltip gives each route's methods, full
   path and name.

### Later, or not at all

5. **`#[Resource]` awareness.** `only:` and the keys of `map:` and `actions:` name actions of
   the class: complete them, and navigate to the methods. Small, but `Resource` is likely the
   least used of the attributes. A natural follow-up to 3 and 4.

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

## Assumption tests

Each feature log lists the ones it relies on. Those about attributes go in a new
`RouteAttributeTest` in `src/test/php/cake6`, which the first branch to need it creates, and
each gets a row in the README catalogue. Two apply to all four features, so that branch
writes them as well:

- An attribute route dispatches to the method it is on, with the controller, prefix and plugin
  taken from the class name.
- A route attribute on a class outside a `Controller` namespace connects nothing.

## Decisions

- All four planned features are done, each on its own branch.
- Route names cover the names routes files declare on CakePHP 3 to 5, not only attributes.
- Any controller with route attributes counts as routed. The attribute resolver's `paths`
  configuration is not read.
- None of this goes in the current release; all of it waits for the next one. CakePHP 6 is
  unreleased and the tests pin a commit on `6.x`, so the attributes can still change before
  6.0. The parts that work on CakePHP 3 to 5, stage 1 of route names and the routes file half
  of class references, are not worth holding the current release for.
