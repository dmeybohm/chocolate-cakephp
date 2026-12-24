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

The `.map` in `completeFromClasses` in `core/Completion.kt` is the same pattern and is left for
a separate change.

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
