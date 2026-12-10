# Default to the last template path

## Goal

When a method sets several template paths, the default place of a template is under the last
one, which is the one CakePHP renders under. Today it is under the first.

It follows on from the `missing-view-file-inspection` branch (PR #363). See session #6 of
`features/2026/12/missing-view-file-inspection.md` for how the inspection came to key its
warnings by literal and default path.

## The problem

`templatePathsOf` lists the values of a method's `setTemplatePath()` calls in source order.
`templateNamesUnderPaths` puts a name under each, then gives the name itself, and the first
of these is the default: the place a view file is created at by default, the file the
"missing view file" warning names, and the first navigation target.

CakePHP keeps one template path, and each `setTemplatePath()` replaces it. So in

```php
$this->viewBuilder()->setTemplatePath('A');
$this->viewBuilder()->setTemplatePath('B');
$this->viewBuilder()->setTemplate('x');
```

it renders `B/x`, and the plugin reports "View file 'A/x.php' not found" and offers to
create `A/x` first.

## What CakePHP does

`render()` renders at once, under the path the view builder has at that moment.
`setTemplate()` only records a name. The action's automatic render reads the name and the
path after the action returns, so a path set after `setTemplate()` still applies.

The assumption tests are in `TemplateResolutionTest`, for CakePHP 3, 4, 5 and 6, and pass on
all four. CakePHP 2 has no view builder.

- A later `setTemplatePath()` replaces an earlier one: after `setTemplatePath('Gadgets')` and
  `setTemplatePath('Trinkets')`, `setTemplate('viewAll')` renders `Trinkets/view_all`
  (`testSetTemplateAfterTwoSetTemplatePathsRendersUnderTheLast`).
- A `render()` between the two renders under the first
  (`testRenderBetweenTwoSetTemplatePathsRendersUnderTheFirst`).
- A replaced path is not looked in, and nor is the controller's own directory: with the last
  path naming a directory that lacks the template, the render fails with
  `MissingTemplateException` though the template exists under the first path and under the
  controller's directory (`testReplacedSetTemplatePathIsNotLookedIn`).
- A `setTemplatePath()` after `setTemplate()` still applies
  (`testBuilderSetTemplatePathAfterSetTemplateStillApplies`), and one after a `render()` does
  not apply to it (`testSetTemplatePathAfterRenderDoesNotApplyToIt`).
- A `setTemplatePath()` in a branch that is not taken leaves the controller's directory
  (`testBuilderSetTemplateWithUntakenSetTemplatePathRendersUnderControllerDirectory`).

## Plan

### 1. The last path first

`templatePathsOf` gives the paths of the last `setTemplatePath()` call first:

```kotlin
viewBuilderCalls.filter { it.methodName == "setTemplatePath" }
    .asReversed().flatMap { it.parameterValues }.distinct()
```

The values of one call, such as the branches of a ternary, keep their order. A path set
again after another comes first, as it is the last.

Everything that reads the paths goes through this function (`templatePathsBefore`,
`templatePathsOfContainingMethod`, `actionNamesBySetTemplateCall`,
`actionNamesFromControllerMethod`), so the create paths, the warning, navigation and the
markers change together. The view file index takes the same names as a set, and is not
affected.

### 2. Chained calls in call order

`findViewBuilderCalls` sorts the calls by where they start. The calls of one chain all start
at its `$this`, so the sort leaves them as the tree gives them, the outermost first. That is
the last call first: `setTemplatePath('A')->setTemplatePath('B')` gives `B`, then `A`, where
two statements give `A`, then `B`. A throwaway test on the current code showed both orders.
Reversing the list would put `A` first for the chain.

The calls are sorted by where they end instead. In a chain each call ends before the one
called on it, and calls in separate statements end in the order they start. The `offset` a
`ViewBuilderCall` carries stays the start, which `templatePathsBefore` and
`actionNamesFromViewBuilderCall` compare against.

### 3. The other paths

The earlier paths stay as other places. The plugin does not follow which branch ran, so a
path set in a branch may not be the one in force:

```php
$this->viewBuilder()->setTemplatePath('A');
if ($cond) { $this->viewBuilder()->setTemplatePath('B'); }
$this->viewBuilder()->setTemplate('x');
```

Here the default is `B/x` and `A/x` is another place. The last path is right whenever the
branch is taken and in all straight-line code.

### 4. Tests

Cake5 first, then CakePHP 3, 4 and 6.

In `ViewBuilderTemplatePathTest` and `MissingViewFileInspectionTest`:

- `setTemplate('x')` after `setTemplatePath('A')` and `setTemplatePath('B')` warns "View file
  'B/x.php' not found", and `MissingViewFile.of` offers `B/x`, `A/x` and `Movie/x`, in that
  order.
- The same with the `setTemplatePath('B')` after the `setTemplate('x')`.
- The same with the three calls in one chain,
  `setTemplatePath('A')->setTemplatePath('B')->setTemplate('x')`.
- A `render('x')` between the two paths warns for `A/x.php`.
- A shared variable gives a warning for each file. With

  ```php
  $name = 'x';
  $this->viewBuilder()->setTemplatePath('A');
  if ($quick) { $this->render($name); }
  $this->viewBuilder()->setTemplatePath('B');
  $this->viewBuilder()->setTemplate($name);
  ```

  `'x'` has two warnings, for `A/x.php` and `B/x.php`, each with its own fix.
- Paths `A`, `B`, then `A` again give `A/x` as the default.
- With `A/x` present and `B/x` absent, `setTemplate('x')` after both paths gives no warning.
  This pins the known limit below.
- `setTemplatePath($cond ? 'A' : 'B')` keeps `A/x` as the default.

An experiment with the change in place passed all of the CakePHP 5 tests, so no existing
test depends on the order.

### 5. Changelog

No entry for the inspection, which is new in 1.2.0. Support for `setTemplatePath()` shipped
in 1.0.0, so the change of default gets one line, under "Fixed" in 1.2.0, which is not
released yet:

- Default to the last `setTemplatePath()` of an action for its templates

### 6. The last template first

A review of PR #367 found that sorting by where calls end changed a chain of two
`setTemplate()` calls: `setTemplate('a')->setTemplate('b')` gave `b` first before, and `a`
after. A method that is not an action takes the first template it names as its default, so it
now preferred `a`. Two separate statements gave `a` first both before and after: the chain
had `b` by the same accident that put its last path first.

CakePHP keeps one template, as it keeps one path, and a later `setTemplate()` replaces an
earlier one, chained or not (`testLaterSetTemplateReplacesAnEarlierOne`,
`testLaterChainedSetTemplateReplacesAnEarlierOne`, on CakePHP 3 to 6). So the templates of
the `setTemplate()` calls come last call first too, as the paths do:

- `actionNamesFromViewBuilderCalls` gives the names of the last `setTemplate()` call first,
  so a method that is not an action defaults to the template it sets last. An action still
  defaults to its own template, and its `render()` calls still come before its
  `setTemplate()` calls.
- The calls of a chain all start at its `$this`, so `actionNamesFromViewBuilderCall` cannot
  tell them apart by their start. A `ViewBuilderCall` also carries where it ends, which
  tells them apart and which `findViewBuilderCalls` sorts by.
- A chain has one gutter marker, on its `$this`. It shows the last `setTemplate()` of the
  chain, the one CakePHP renders, where it showed the first.

A `setTemplate()` in a branch that is not taken has the same limit as a path in one (step 3).

Tests, CakePHP 5 first and then 3, 4 and 6:

- In a method that is not an action, `setTemplate('a')` then `setTemplate('b')` defaults to
  `b`, as statements and as a chain.
- The marker of `setTemplate('a')->setTemplate('b')` gives `b` first.

## Decisions

- **Reordering instead of merging.** This branch was first planned as
  `merge-shared-missing-view-files`: when one literal named the same default file through
  several calls whose other places differed, the quick fix would offer the places of all of
  them. In the example above both calls had the default `A/x`, and the fix lost `B/x`. With
  the last path first, the two calls have different defaults and get a warning each, which
  is what CakePHP does: they look for different files. Two calls can then share a default
  and differ in their other places only when a method sets a path back to an earlier one
  between them, which is not worth the merge.
- **No flow analysis.** Following branches to find the one path in force would say more, and
  is much more than this change.

## Known limit

A file under an earlier path hides a missing file under the last. With `A` then `B` set in
straight-line code, `A/x.php` present and `B/x.php` absent, CakePHP fails
(`testReplacedSetTemplatePathIsNotLookedIn`) and the inspection is silent, because it warns
only when none of a call's places has a file. It was the same before this change, which
only reorders the places.

Closing it means telling a path that must be in force from one that only may be. An
unconditional `setTemplatePath()` replaces those before it, so the earlier ones would stop
being places at all. That is the flow analysis left out above, and it has its own wrong
answers to avoid: a `setTemplate()` followed by a `return` in a branch never renders under a
path set after the branch. The markers and the view file index would need the same rule to
keep agreeing with each other, and the index works on the AST.

The inspection's rule is to warn only for a file that must be missing, so it errs towards
silence here. Left for a change of its own.

## Implementation Progress

### Session #1

- `templatePathsOf` gives the paths of the last `setTemplatePath()` call first, and
  `findViewBuilderCalls` sorts the calls by where they end, so a chain's calls come in the
  order they are called. The `offset` of a `ViewBuilderCall` is still its start.
- The tests of step 4 are in `MissingViewFileInspectionTest`, under "Several template paths",
  for CakePHP 3, 4, 5 and 6. `ViewBuilderTemplatePathTest` checks the default and the other
  names `actionNamesFromViewBuilderCall` gives for two statements and for a chain.
- Against the old code, 4 of the new CakePHP 5 tests fail: those with two paths in separate
  statements, and the shared variable. The chain tests pass on the old code too, as it listed
  a chain's calls last first (step 2), so they guard against reversing the list without
  changing the sort.
- The changelog line is under "Fixed" in 1.2.0.

### Session #2

- Did step 6, after review. The assumption tests `testLaterSetTemplateReplacesAnEarlierOne` and
  `testLaterChainedSetTemplateReplacesAnEarlierOne` pass on CakePHP 3 to 6, and have rows in
  the catalogue in `src/test/php/README.md`.
- `ViewBuilderCall` has an `endOffset`, which `findViewBuilderCalls` sorts by and which
  `actionNamesFromViewBuilderCall` matches the call on. `actionNamesFromViewBuilderCalls`
  gives the last `setTemplate()` call's names first. `findSetTemplateInChain` in the line
  marker returns the chain's last `setTemplate()`.
- `ViewBuilderTemplatePathTest` has the three tests of step 6 for CakePHP 3 to 6. All three
  fail on the code before the step.
- The changelog line now names `setTemplate()` too.
