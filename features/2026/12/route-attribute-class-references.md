# Class and prefix references in route attributes

Part of [CakePHP 6 route attributes](route-attributes.md), item 3.

## Context

Two route attribute arguments name something by string:

- `routeClass:` on `Route` and its verb subclasses, and `#[RouteClass('...')]` on the class,
  name a route class.
- `#[Prefix('Admin')]` names a routing prefix.

## Plan

### Route classes

- Complete and navigate the string to a subclass of `Cake\Routing\Route\Route`: the
  framework's (`DashedRoute`, `InflectedRoute`, `EntityRoute`, ...), the app's in
  `App\Routing\Route`, and a plugin's as `Plugin.Name`.
- A fully qualified class name in the string resolves as well. `DashedRoute::class` needs
  nothing from the plugin.
- The same strings are the `routeClass` option of `connect()` and the argument of
  `$routes->setRouteClass()` in a routes file, on CakePHP 3 and later. Cover those with the
  same code, since the class list and the name rules are shared; that half does not depend
  on CakePHP 6.

`Classes.kt` already lists subclasses by parent for cells and components; a route class list
is one more of those.

### Prefixes

- Complete `#[Prefix(name:)]` with the prefixes `RouteRules.prefixNames` offers for the
  `prefix` key of a route target.
- No navigation: on a route target the prefix navigates to the namespace's directory, and
  here the class is already in a directory of its own choosing, which the attribute
  overrides.
- `#[Resource(prefix:)]` is a routing prefix as well. Check what it does when the class also
  has a namespace prefix before offering anything for it.

## Assumption tests

In `RouteAttributeTest` on 6:

- `routeClass: 'DashedRoute'` on an attribute, and `#[RouteClass('DashedRoute')]`, use that
  class; the attribute's own wins over the class's.
- An app route class by short name, and a plugin's as `Plugin.Name`.
- `#[Prefix('Admin')]` on a controller outside the `Admin` namespace: which class does the
  route dispatch to? If the prefix name selects the namespace at dispatch, the attribute can
  only name the namespace the class is already in, and completion should offer just that.
- `#[Prefix]` replaces the name, and the path only when `path:` is given.

In `RouteTargetTest` on 3 to 6, if not already pinned: the short and `Plugin.Name` forms of
`connect()`'s `routeClass` option.

## Kotlin tests

`RouteClassCompletionTest` and `RouteClassGotoDeclarationTest`, with a `cake5` copy for the
routes file half and a `cake6` copy adding the attributes. `RoutePrefixAttributeCompletionTest`
in `cake6`.
