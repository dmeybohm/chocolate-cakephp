# Completions in a controller test helper

## Status

Planned and done 2026-11-29; see Implementation Progress.

## Context

[test-helpers](test-helpers.md) (#330) gave `BaseTestCase` the `controller(...)` builder,
`configure()` and `completions()`, and a `completionsInView(path, code)` helper that opens a
template and returns its completions. It has no controller counterpart, so a converted test that
completes inside a controller action spells out the pair:

```kotlin
configure(controller("Article", body = """
    ...
""".trimIndent()))

val result = completions()
```

The behavior support work ([behavior-support](../10/behavior-support.md), #325) added
`completionsInController(body, name)` beside `completionsInView()` for its finder tests. This
follow-up converts the existing call sites to it.

## Scope

A scan for a `configure(controller(...))` statement followed directly by `completions()` finds 18,
all in the three `ContainCompletionTest` files (5 on 3, 6 on 4, 7 on 5), all with
`controller("Article", body = ...)`. None of the other 135 `configure(controller(...))` calls has a
`completions()` within ten lines.

Out of scope: any change to what a test asserts, and the other `configure(controller(...))` calls.

## Plan

1. Add `completionsInController(body, name = "Movie")` to `BaseTestCase`, beside
   `completionsInView()`. The text is the same as on `behavior-support`, so the two branches merge
   cleanly in either order; that branch stays independent of this one.
2. Convert the 18 call sites, keeping the `Article` controller name so the tests run in the same
   controller as before.
3. Run the three `ContainCompletionTest` classes and check each keeps its test count.

## Implementation Progress

### Session #1

The helper is in `BaseTestCase`, identical to the copy on `behavior-support`. The 18 call sites
are converted to `completionsInController(name = "Article", body = ...)`, with the name passed so
each test runs in the controller it did before. The three `ContainCompletionTest` classes pass
with the test counts they have on `main`: 23 on 3, 24 on 4 and 25 on 5.

Each of those files also has a private `completeInController(body)`, which looks like a third copy
but is not: it returns `lookupElementStrings.orEmpty()` rather than failing when no popup appears.
Two of its callers depend on that. `contain('Missing.<caret>')` asserts that nothing is offered,
and `contain('Authors.Pro<caret>')` relies on the IDE inserting the only candidate and then checks
the file text. Under #330's rule, a weaker form stays unless the stronger one passes unchanged, so
it is left as it is.
