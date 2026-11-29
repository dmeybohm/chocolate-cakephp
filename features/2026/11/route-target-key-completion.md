# Route target key completion

## Context

[route-controller-action-completion](route-controller-action-completion.md) and
[route-completion-cake2](route-completion-cake2.md) complete and navigate the **values** of a
route target array: the strings next to the `controller`, `action`, `plugin` and `prefix` keys,
in route builder calls and in URL-building calls such as `$this->Form->postLink()`. The **keys**
get nothing. Typing `$this->Form->postLink('Delete', ['con` offers no `controller`, and the
special keys (`_name`, `_ext`, `_full`, `?`, `#`, and CakePHP 2's `'admin' => true` prefix
flags) have to be remembered.

PhpStorm does not fill the gap on its own. CakePHP types the `$url` parameters
`array|string|null` without an `#[ArrayShape]`, and `.phpstorm.meta.php` cannot describe the
keys of an array argument.

What is there today (`routing/RouteTargetPatterns.kt`):

- `targetArrayCall(array, cakeTwo)` decides whether an `ArrayCreationExpression` is a route
  target, and in which call: a route builder call (`connect()`, the verb methods, `redirect()`,
  CakePHP 2's `Router::connect()`) or a URL-building call (`Router::url()`, `Url->build()`,
  `Html->link()`, `Form->postLink()`, a controller's `redirect()`, `Form->create()`'s `url`
  option, and CakePHP 2's `Html->url()` and `Form->postButton()`).
- `routeTargetPositionOf` only accepts a string that is the **value** of a hash element, so a
  key string is never claimed by `RouteTargetCompletionContributor` and the two features do not
  overlap.
- `CakeTwoRouteRules` knows the routing prefixes, configured in the settings and detected by
  `detectedCakeTwoRoutingPrefixes`.

## The keys CakePHP reads

From the 3.10, 4.6 and 5.4 sources in `src/test/php/cakeN/vendor` and the 2.10 sources; step 1
pins the ones not already covered by `RouteTargetTest`.

### CakePHP 3, 4 and 5

- **Route builder targets** (the defaults of `connect()` and the verb methods): `controller`,
  `action`, `plugin`, `prefix`, plus `_method` in `connect()` (`Route` validates it; the verb
  methods set it themselves). `_name`, `_ext`, `_host` and the rest are options, the third
  argument, not keys of the target.
- **URL-building targets** (`Router::url()` and the helpers that call it): `controller`,
  `action`, `plugin`, `prefix`, and
  - `_name` (a named route), `_ext`, `_full`, `?` (query), `#` (fragment) on every version;
  - `_host`, `_port`, `_scheme`, matched against the route;
  - `_https` on 4 and 5; `_ssl` on 3, kept on 4 as a deprecated alias;
  - `_path` (`'Prefix/Controller::action'`) on 4.1+ and 5;
  - `_method`, which `Route::match()` compares with the route's methods.

### CakePHP 2

- **`Router::connect()` defaults**: `controller`, `action`, `plugin`, `prefix`, and a
  `'{prefix}' => true` flag for each routing prefix.
- **URL-building targets**: `controller`, `action`, `plugin`, the `'{prefix}' => true` flags,
  and `?`, `#`, `ext`, `full_base`, `base`. The `prefix` key is not a URL key there, which
  `routeTargetPositionOf` already reflects for values.

## Scope

In the order to implement them, each with cake5 tests first, then cake4, cake3 and cake2.

### 1. Assumption tests

Extend `RouteTargetTest` on each version with the keys not yet pinned:

- 3, 4, 5: `Router::url()` with `_name`, `_ext`, `_full`, `?` and `#` builds what the key
  says; `_https` on 4 and 5 and `_ssl` on 3 set the scheme; `_path` on 4 and 5 builds the same
  URL as the equivalent `controller`/`action` array; `_method` in `connect()` limits the route
  to that method, and in `Router::url()` picks the route connected for it.
- 2: `Router::url()` with `?`, `#`, `ext`, `full_base` and `'base' => false`; a
  `'{prefix}' => true` flag in a URL array builds the prefixed URL (the flag in
  `Router::connect()` is already pinned).

Catalogue rows go in `src/test/php/README.md`. A key whose test fails is left out of the
completion list, or limited to the versions where it passed.

### 2. Where the keys are (`routing/RouteTargetPatterns.kt`)

A `routeTargetKeyPositionOf(literal)` beside `routeTargetPositionOf`, returning the target
array, its call and kind, or null. A string literal qualifies in two shapes, since the PSI
changes as the key is typed:

- the **key** of an `ArrayHashElement` in a target array: `['con<caret>' => '']`;
- a **lone value** in a target array, before `=>` is written: `['con<caret>']`. The literal
  sits in a `PhpPsiElement` wrapper whose parent is the `ArrayCreationExpression`.

The lone-value shape is only accepted when the other elements of the array are all hash
elements, so a positional passed argument (`['controller' => 'Articles', 'action' => 'view',
'<caret>']`) is not mistaken for a key. `targetArrayCall` is reused as it is, so the calls that
take a target are listed once.

### 3. Completion (`routing/RouteTargetKeyCompletionContributor.kt`)

A separate contributor, registered in `plugin.xml`, gated like `RouteTargetCompletionContributor`
on the version being enabled and `DumbService`.

- The keys offered are the version's keys for the call kind, from the lists above, as a
  property of `RouteRules` so `CakeThreeRouteRules` and `CakeTwoRouteRules` each own theirs.
  CakePHP 2's prefix flags come from the rules' prefix list.
- Keys the array already has are left out.
- The four target keys come first (higher priority), and the special keys after them, with a
  short type text (`named route`, `query`, `fragment`, `prefix flag`, ...).
- **Insert handler**, lone-value shape only: `controller` becomes `'controller' => '<caret>'`
  and the completion popup reopens, so value completion follows straight away. `?` inserts
  `'?' => [<caret>]`, and a prefix flag `'admin' => true`. In the key shape, where `=>` and a
  value are already there, only the key text is replaced.

### 4. Tests

`cake5/RouteTargetKeyCompletionTest`, then the cake4, cake3 and cake2 copies.
Each test types a prefix that matches at least two keys (`c`/`co` alone may match only
`controller`; use an empty key or `_`), since a single match is inserted without a popup and
`lookupElementStrings` is null. The insert handler tests use `myFixture.type()` or
`finishLookup` on a chosen element and check the text.

Cases:

- `Form->postLink()` and `Html->link()` in a template: the four keys and the URL keys are
  offered, in the key shape and the lone-value shape.
- A key already in the array is not offered again.
- `connect()` offers the four keys and `_method`, not the URL keys; `get()` leaves out
  `_method`.
- Version differences: `_https` on 4 and 5, `_ssl` on 3, `_path` not on 3.
- CakePHP 2: `Router::connect()` offers `prefix` and the prefix flags, `Html->link()` offers
  the prefix flags but not `prefix`, plus `ext`, `full_base`, `base`.
- The lone-value shape after a hash element is accepted, and a lone value after another lone
  value is not.
- Inserting `controller` in the lone-value shape gives `'controller' => ''` with the caret in
  the value.
- Nothing is offered in an unrelated method's array, or in the third argument of
  `postLink()`.

## Out of scope

- Keys of the options arrays (`connect()`'s third argument, `postLink()`'s `$options`).
- Navigation from a key.
- Inspections for unknown keys.
- Passed arguments and named route elements (`:id`, `{id}`) as keys.

## Implementation Progress
