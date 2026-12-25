# Line marker for attribute-routed actions

Part of [CakePHP 6 route attributes](route-attributes.md), item 4.

## Context

The URL of an attribute route is assembled from several places: the controller's namespace
(or its `#[Prefix]`), the `#[Scope]` paths of the class and its parents, and the attribute's
own path. At the method only the last part is visible.

## Plan

- On a controller method with one or more route attributes, on CakePHP 6, show a gutter icon
  whose tooltip lists each route: its methods and full path, and its full name if it has one.

  ```
  GET /admin/api/articles/{id}   admin:api:articles:view
  POST /admin/api/articles/{id}
  ```

- The path is prefix path + scope paths + attribute path, normalized the way the connector
  does: one leading slash, repeated slashes collapsed, `/` when empty.
- `Route` with no `methods:` shows as any method. The verb subclasses show their verb.
- Clicking navigates to the pieces the path came from: the `#[Scope]` and `#[Prefix]`
  attributes that contributed.
- A plugin's routes are shown without the path its routes file mounts `connectAttributes()`
  under, unless stage 2 of [route names](route-names.md) has already found that call site, in
  which case its scope path can be put in front.

`ControllerMethodLineMarker` already marks actions for their templates. This is a second
`LineMarkerProvider` with its own icon, so either can be turned off in the gutter settings
and an action with both shows both.

`#[Resource]` on the class connects routes for methods that carry no attribute. Marking those
means reproducing `resources()`'s action map, `only`, `map` and `inflect`. Left out at first;
note it as a follow-up if the rest is useful.

Computing a route's full path is shared with the placeholder and name work. Whichever lands
first owns a small model, the routes of a method with their resolved path, name and methods,
and the others use it.

## Assumption tests

In `RouteAttributeTest` on 6:

- The namespace-derived prefix path is dasherized per segment, and the prefix name
  slash-joined.
- `#[Scope]` paths on a parent and child concatenate parent first.
- A path with and without a leading slash, and an empty path, normalize as described.
- `Get` and `Post` on one method connect two routes.
- A route attribute on a method a parent class declares is connected for the child, under the
  child's controller name.
- A private or protected method's attribute connects nothing.

## Kotlin tests

`RouteAttributeLineMarkerTest` in `cake6`, asserting on the tooltip text.
