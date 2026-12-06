# Route name completion and navigation

Part of [CakePHP 6 route attributes](route-attributes.md), item 1.

## Context

A named route is declared once and used by name wherever a URL is built:
`Router::url(['_name' => 'articles:view', 'id' => 1])`. The plugin offers `_name` as a key of a
URL array (`CakeThreeRouteRules.urlKeys`), but its value is a plain string: no completion, no
navigation.

A name is declared in two places:

- In a routes file, as the `_name` option of `connect()` and the verb methods, with the
  `_namePrefix` of each enclosing `scope()`, `prefix()` and `plugin()` in front. CakePHP 3
  and later.
- On a route attribute, as its `name:` argument, with the `namePrefix` of each `#[Scope]` on
  the class and its parents in front. CakePHP 6.

The work is in two stages, since the first needs nothing from CakePHP 6 and can be
built and tested on its own.

## Stage 1: names declared in routes files (CakePHP 3 and later)

- Complete the value of `'_name' =>` in a URL array with the names the app's and the plugins'
  routes files declare.
- Navigate from the value to the `_name` option that declares it.
- The same for the first argument of the calls that take a name directly, if the assumption
  tests show any worth covering (`Router::pathUrl()` takes a path, not a name, and is not one).

Collecting the names:

- Walk the routes files the plugin already knows how to find (`cake/CakeRoutes.kt`), and for
  each route builder call with a `_name` option, prepend the `_namePrefix` options of the
  enclosing scopes. `RouteScope` already tracks `plugin` and `prefix` through the same
  closures, so the name prefix is a third thing to carry.
- `resources()` names nothing by default, so it contributes no names.
- A name built from anything but string literals is skipped.
- Start by reading the routes files on demand, cached on PSI modification. Add a file-based
  index only if that is too slow: routes files are few.

Not on CakePHP 2, which has no named routes.

## Stage 2: names declared by route attributes (CakePHP 6)

- Add to the same completion and navigation the `name:` argument of `Route` and its verb
  subclasses, with the class's `#[Scope(namePrefix:)]` values, parents first, in front.
- Navigation goes to the `name:` argument.
- Only controllers count: the class is in a `Controller` namespace and its name ends in
  `Controller`. Any such class with route attributes is taken as routed; the attribute
  resolver's `paths` configuration is not read.
- Attributes are spread over every controller, so this needs an index rather than a walk:
  a file-based index from route name to the file, keyed on the full name where the scope
  prefixes are in the same file, and resolved through the class hierarchy where a parent
  class contributes one.

Open: whether the route builder's own name prefix applies when `connectAttributes()` is called
inside a scope with a `_namePrefix`. The source says it does, as for any `connect()`. If so,
the call site of `connectAttributes()` in the routes file contributes a prefix as well.

## Assumption tests

Stage 1, added to `RouteTargetTest` on 3, 4, 5 and 6:

- `Router::url(['_name' => ...])` builds the URL of the route with that `_name` option.
- A `_namePrefix` on `scope()`, `prefix()` and `plugin()` is prepended, and nested prefixes
  concatenate outermost first.
- A name that no route declares is a `MissingRouteException`.
- Whether a plugin's routes share one namespace of names with the app's.

Stage 2, in a new `RouteAttributeTest` on 6:

- An attribute route's name is the scope name prefixes, parent class first, then `name`.
- `Router::url(['_name' => ...])` builds its URL.
- `connectAttributes()` inside a scope with a `_namePrefix` prepends that as well.
- A class with route attributes and no `connectAttributes()` call declares no names.

## Kotlin tests

`RouteNameCompletionTest` and `RouteNameGotoDeclarationTest`, cake5 first for stage 1 and
cake6 for stage 2, with more than one name in the fixture so the popup appears.
