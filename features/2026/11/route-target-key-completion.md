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

Read from the 3.10, 4.6, 5.4 and 2.10 sources and pinned by `RouteTargetTest` on each version
(see the catalogue in `src/test/php/README.md` and Session #1 below).

### CakePHP 3, 4 and 5

- **Route builder targets** depend on the method, not only on the call kind:
  - `connect()`: `controller`, `action`, `plugin`, `prefix` and `_method` (`Route` validates
    it). `_name`, `_ext`, `_host` and the rest are options, the third argument, not keys of
    the target.
  - The verb methods (`get()`, `post()`, ...): the four target keys only. They overwrite
    `_method` with their own method, `$target['_method'] = $method` in `RouteBuilder`.
  - `redirect()`: the four target keys and the URL-building keys below. `RedirectRoute` keeps
    the target and hands it to `Router::url()` when the route matches.
- **URL-building targets** (`Router::url()` and the helpers that call it): `controller`,
  `action`, `plugin`, `prefix`, and
  - `_name` (a named route), `_ext`, `_full`, `_base`, `?` (query), `#` (fragment) on every
    version;
  - `_host`, `_port`, `_scheme`, matched against the route;
  - `_https` on 4 and 5, and `_ssl` on 3 and 4. `_https` arrived in 4.5.0, and from then on
    `_ssl` is a deprecated alias of it, so 4 offers both to cover 4.0 to 4.4;
  - `_path` (`'Prefix/Controller::action'`) on 4.1+ and 5;
  - `_method`, which `Route::match()` compares with the route's methods.

  The book documents these under "Reserved Route Elements" and "Using `Router::url()`"
  ([5](https://book.cakephp.org/5/en/development/routing.html#reserved-route-elements),
  [4](https://book.cakephp.org/4.x/en/development/routing.html#reserved-route-elements),
  [3](https://book.cakephp.org/3/en/development/routing.html#reserved-route-elements)), all but
  `_path`, which is how `Router::pathUrl()` hands its argument to `Router::url()`. All of them
  are offered, the undocumented and the deprecated ones included.

### CakePHP 2

- **`Router::connect()` defaults**: `controller`, `action`, `plugin`, `prefix`, and a
  `'{prefix}' => true` flag for each routing prefix.
- **`Router::redirect()` targets**: the URL-building keys below, since `RedirectRoute` builds
  the target with `Router::url()`.
- **URL-building targets**: `controller`, `action`, `plugin`, the `'{prefix}' => true` flags,
  and `?`, `#`, `ext`, `full_base`, `base`. The `prefix` key is not a URL key there, which
  `routeTargetPositionOf` already reflects for values.

## Scope

In the order to implement them, each with cake5 tests first, then cake4, cake3 and cake2.

### 1. Assumption tests

Extend `RouteTargetTest` on each version with the keys not yet pinned:

- 3, 4, 5: `Router::url()` with `_name`, `_ext`, `_full`, `?` and `#` builds what the key
  says, as does `'_base' => false`; `_https` on 4 and 5 and `_ssl` on 3 and 4 set the scheme;
  `_path` on 4 and 5 builds the same URL as the equivalent `controller`/`action` array; `_method` in `connect()` limits the route
  to that method, and in `Router::url()` picks the route connected for it.
- 2: `Router::url()` with `?`, `#`, `ext`, `full_base` and `'base' => false`. The
  `'{prefix}' => true` flag is already pinned, in `Router::connect()` and in a URL array
  (`testUrlPrefixFlagSelectsThePrefix`).

Catalogue rows go in `src/test/php/README.md`. A key whose test fails is left out of the
completion list, or limited to the versions where it passed.

### 2. Where the keys are (`routing/RouteTargetPatterns.kt`)

A `routeTargetKeyPositionOf(literal)` beside `routeTargetPositionOf`, returning the target
array, its call and kind, or null. A string literal qualifies in two shapes, since the PSI
changes as the key is typed:

- the **key** of an `ArrayHashElement` in a target array: `['con<caret>' => '']`;
- a **lone value** in a target array, before `=>` is written: `['con<caret>']`. The literal
  sits in a `PhpPsiElement` wrapper whose parent is the `ArrayCreationExpression`.

The lone-value shape is only accepted when it is the only element of the array without a
key, so a string after a positional passed argument (`['controller' => 'Articles', 'action' =>
'view', 5, '<caret>']`) is not taken for a key. The first passed argument written as a string
literal, `['controller' => 'Articles', 'action' => 'view', '<caret>']`, cannot be told apart
from a key being typed, and is offered keys like any other lone value; a typed value that
matches no key shows nothing. `targetArrayCall` is reused as it is, so the calls that
take a target are listed once.

### 3. Completion (`routing/RouteTargetKeyCompletionContributor.kt`)

A separate contributor, registered in `plugin.xml`, gated like `RouteTargetCompletionContributor`
on the version being enabled and `DumbService`.

- The keys offered are the version's keys for the call, from the lists above, as a function
  of `RouteRules` taking the call kind and the method name, so `CakeThreeRouteRules` and
  `CakeTwoRouteRules` each own theirs. The call kind alone is not enough: `connect()`, the
  verb methods and `redirect()` are all route builder calls, and each has its own list.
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
- `connect()` offers the four keys and `_method`, not the URL keys; `get()` offers only the
  four keys; a route builder `redirect()` offers the four keys and the URL keys.
- Version differences: `_https` on 4 and 5, `_ssl` on 3 and 4, `_path` not on 3.
- CakePHP 2: `Router::connect()` offers `prefix` and the prefix flags, `Html->link()` and
  `Router::redirect()` offer the prefix flags but not `prefix`, plus `ext`, `full_base`,
  `base`.
- The lone-value shape after hash elements is accepted, and one after a passed argument (a
  lone `5` or `$id`) is not.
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

### Session #1

Assumption tests for step 1, added to `RouteTargetTest` on each version. All pass, and the
key lists above stand as planned.

- 3, 4, 5: a `keyedUrl` action in `RoutedActionsTrait` builds `Router::url()` from a
  JSON-encoded `target` query key, so each test passes the array it is about. New routes in the
  `/rt` scope: a named route, a route with the `json` extension, a pair of `Other::methoded`
  routes for `POST` and `GET`, and a `/rt/methoded` path connected for `POST` and for any
  method.
- Pinned on 3, 4 and 5: `_name`, `_ext`, `_full`, `?`, `#`, `_host`, `_scheme`, `_port`, and
  `_method` in `Router::url()` (a route connected for a method is only built when the array
  asks for it, `GET` by default) and in `connect()`. `_https` on 4 and 5, `_ssl` on 3, `_path`
  on 4 and 5.
- Added after reading the book: `'_base' => false` on 3, 4 and 5, which the first list had
  missed, and `_ssl` on 4, which builds an https URL with a deprecation warning.
- Pinned on 2: `?`, `#`, `ext`, `full_base` and `'base' => false`.
- Not tested: `_path` on 3, where it is not read.
- The full suite has two errors in `TemplateResolutionTest` on 3, 4 and 5
  (`testPluginLoadedWithExplicitPathRendersItsTemplate`,
  `testComposerInstalledPluginIsFoundUnderTheComposerJsonDirectory`) and a warning in
  `ViewHelperTest` on 4. They fail the same way without this branch's changes, so they are not
  caused by it.

### Session #2

A review of the plan found two contradictions, both fixed above.

- The lone-value rule accepted a string when every other element had a key, yet its example,
  a string after `'action' => 'view'`, was meant to be rejected. The rule is now "the only
  element without a key", with an example after a passed argument. The first passed argument
  as a string literal is the one case left ambiguous, and it gets keys.
- The key list was chosen by call kind, but `connect()`, the verb methods and `redirect()` are
  all route builder calls with different keys. The list now takes the method name too.
  Checking `redirect()` showed that its target goes through `Router::url()`, so it takes the
  URL keys rather than the `connect()` ones. Pinned by `testRedirectTargetTakesTheUrlKeys` on
  3, 4 and 5 and `testRouterRedirectTargetTakesTheUrlKeys` on 2.

### Session #3

Steps 2 to 4 implemented.

- `routeTargetKeyPositionOf` in `RouteTargetPatterns.kt` returns a `RouteTargetKeyPosition`
  (array, call, kind, and whether it is the lone-value shape), reusing `targetArrayCall`.
  `RouteTargetPatterns.keyForCompletion` matches the token inside such a literal.
- `RouteRules.targetKeys(kind, method)` gives each version's keys as `RouteTargetKey`s (name,
  type text, kind of value). `CakeThreeRouteRules` picks `_https`, `_ssl` and `_path` from
  `Settings.cakeMajorVersion`, and marks `_ssl` "deprecated in 4.5" on 4. `CakeTwoRouteRules` builds the
  prefix flags from its prefix list.
- `RouteTargetKeyCompletionContributor` offers the keys not already in the array, the four
  target keys first. In the lone-value shape the insert handler adds the closing quote when
  missing, then ` => ` and a value by the key's kind: an empty string with the caret in it, `[]`
  for `?`, `true` for the prefix flags, `_full`, `_https`, `_ssl` and `full_base`, and `false`
  for `_base` and `base`, the values those keys are written with. The popup reopens only after
  the four target keys, which have value completion.
- `RouteTargetKeyCompletionTest` on cake5, cake4, cake3 and cake2 covers the cases listed in
  step 4. All pass, as do the existing `RouteTarget*` tests.

### Session #4

A review of PR #329 noted that `_path` (4.1) and `_https` (4.5) are offered on every 4.x
release. Minor versions are deliberately not told apart: the plugin only knows the major
version, from the composer.json constraint, and offering a key a release does not read costs
little in completion. The `_ssl` type text now says "deprecated in 4.5", which is right on
every 4.x release.
