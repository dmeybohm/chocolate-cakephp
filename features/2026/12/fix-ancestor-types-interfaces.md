# Include interfaces in a class's ancestor types

## Problem

`PhpIndex.getAllAncestorTypesFromFQNs` in `core/PhpClasses.kt` is documented as giving each class
with its parent class, its traits and the interfaces it implements. It collected the interfaces
into a list and then left the list out of the result, so the interfaces were never returned.

Its two callers, `ControllerComponentCompletionContributor` and
`ControllerModelOrTableCompletionContributor`, pass the result to `hasFieldAlready` to skip a
field the controller declares already, by a field or by a `@property` tag. A `@property` tag on
an interface the controller implements was not seen.

The function also looped with `.map`, throwing away the lists it built.

## Plan

1. Add `PhpClassesTest` to the core tests, asserting that the ancestor types of a class with a
   parent, a trait and an interface are all four classes.
2. Add the interfaces to the result, after the traits, in the order the doc comment gives.
3. Loop with `.forEach` in place of `.map`.
4. Loop with `.forEach` in `completeFromClasses` in `core/Completion.kt`, which had the same
   pattern, and test what it offers through a controller's completion.

## Implementation Progress

### Session #1

- Steps 1 to 3 done.
- The test failed before the fix with
  `expected:<[\Lamp, \Light, \Dimming, \Switchable]> but was:<[\Lamp, \Light, \Dimming]>`,
  and passes after it.
- `./gradlew test` passes for `core.PhpClassesTest`, `cake5.Configured*`, `cake5.Controller*`,
  `cake2.Controller*`, `cake2.ConfiguredController*` and
  `cake2.FrameworkNotIndexedControllerTest`: 194 tests.
- `./gradlew ktlintCheck` passes.
- No changelog entry: the effect on completion was not checked in the IDE.

### Session #2

- Step 4 done, with `cake5.DeclaredFieldCompletionTest`.
- Its test of a component the controller declares as a field failed, with the component offered
  twice. `hasFieldAlready` called `findFieldByName(propertyName, true)`, and the second argument
  asks for a constant, so a declared field was never found. It now passes `false`.
- With that, `findFieldByName` finds an interface's `@property` through the controller itself, so
  the interface test passes with or without the interfaces in the ancestor types. With main's
  behaviour for both, the field test and the interface test each fail with the component offered
  twice.
- Added a changelog line under 1.2.0 for the completion fix.
- `./gradlew test` passes: 6106 tests. `./gradlew ktlintCheck` passes.
