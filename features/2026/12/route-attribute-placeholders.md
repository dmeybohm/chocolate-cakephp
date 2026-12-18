# Path placeholders in route attributes

Part of [CakePHP 6 route attributes](route-attributes.md), item 2.

## Context

```php
#[Get('/articles/{id}/{slug}', patterns: ['id' => '\d+'], pass: ['id', 'slug'])]
public function view(int $id, string $slug) { ... }
```

The `{placeholder}` names in the path are repeated in `patterns:`, `pass:` and `persist:`,
and usually once more as the method's parameters. All of them are strings the IDE does not
connect today.

## Plan

Inside the arguments of `Route` and its verb subclasses on a controller method, on CakePHP 6:

- Complete the keys of `patterns:`, and the values of `pass:` and `persist:`, with the
  placeholder names of the route's whole path: the attribute's own path and the paths of
  the class's `#[Scope]` attributes, parents first.
- Navigate from one of those keys or values to the placeholder in the path, and from a
  placeholder in the path to the method parameter of the same name.
- Complete the keys of `#[Scope(patterns:)]` with the placeholders of the scope's own path.

A placeholder is what the connector's own expression matches, `{name}` with
`[a-z][a-z0-9-_]*`, case-insensitive. The older `:name` form is not a placeholder to the
connector and is not offered.

Navigation into the middle of a string needs a reference with a text range inside the
literal, which `GotoDeclarationHandler` gives through the offset it is passed.

### The inspection, undecided

A warning for a placeholder with no parameter of that name, and for a required parameter
with no placeholder, is only right if CakePHP binds passed arguments by name. `_argsByName`
in the connector suggests it can, but positional binding would make `{id}` with a parameter
`$articleId` perfectly valid. The assumption tests decide this. If binding is positional, the
inspection becomes a count check at most, and may not be worth having.

## Assumption tests

In `RouteAttributeTest` on 6:

- `pass` defaults to the placeholders of the whole path in order, scope placeholders included.
- A placeholder named differently from the parameter in its position: does the action get the
  value, and where?
- Placeholders in a different order from the parameters: are they bound by name or position?
- An explicit `pass:` replaces the default rather than adding to it.
- A `patterns:` key that is not a placeholder is accepted silently.
- A `:name` placeholder in an attribute path is not passed.

## Kotlin tests

`RouteAttributePlaceholderCompletionTest` and `RouteAttributePlaceholderGotoDeclarationTest`
in `cake6`, with paths of two placeholders so completion shows a popup.
