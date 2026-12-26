# Code organization: the guards of the entry points

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for two changes. Each was planned as its own branch and PR, and they are commits of one
branch and PR instead, `code-organization-entry-guards`, in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- [code-organization-template-words](code-organization-template-words.md);
- [code-organization-index-scans](code-organization-index-scans.md);
- the guards of the entry points, which is this plan;
- [code-organization-spellings](code-organization-spellings.md);
- [code-organization-homes](code-organization-homes.md);
- [code-organization-plugin-xml](code-organization-plugin-xml.md).

An entry point is a class `plugin.xml` names: a completion contributor, a goto declaration
handler, a type provider, a line marker. Most open the same way. The main source tests
`DumbService.isDumb` 45 times, in 43 files, and calls `Settings.getInstance` 99 times. 35 of the
45 are these seven lines, with one flag or another and one return value or another:

```kotlin
if (DumbService.getInstance(project).isDumb) {
    return PsiElement.EMPTY_ARRAY
}
val settings = Settings.getInstance(project)
if (!settings.cakeThreeOrLaterEnabled) {
    return PsiElement.EMPTY_ARRAY
}
```

42 functions of the main source are longer than 40 lines. A `getGotoDeclarationTargets` or an
`addCompletions` is often one of them, and it starts with these.

The inside files, generations and remainders plans each decided against one guard for the entry
points. That was taken up again, and it changes, under
[Decisions this changes](#decisions-this-changes). The rest of what the earlier plans decided
here stands, under [Not planned](#not-planned). The findings:

1. **The two tests that are the same everywhere are written out everywhere.** What differs
   between the 45 is the flag and the return value:

   | The flag tested | Sites |
   |---|---|
   | `enabled` | 20 |
   | `cakeThreeOrLaterEnabled` | 12, one of them with `cakeMajorVersion < 5` |
   | `enabled` and `cakeThreeOrLaterEnabled` | 4 |
   | none beside the test of dumb mode | 9 |

   | Returned for nothing | Sites |
   |---|---|
   | `return` | 18 |
   | `PsiElement.EMPTY_ARRAY` | 12 |
   | `null` | 9 |
   | `emptyList()` | 4 |
   | `PhpType()`, `false` | 1 each |

   The test of dumb mode and the call of `Settings.getInstance` do not differ.
2. **The order differs.** 35 test dumb mode and then read the settings. 5 test the flags and
   dumb mode in one condition: the four of `entity`, flags first, and
   `ConfiguredMemberFieldTypeProvider`, dumb mode first. `ContainGotoDeclarationHandler` tests
   its flag in one `if` and dumb mode in the next. 4 read no settings near the test. Neither
   test has an effect the other can see, so the order says nothing, and a reader has to check
   that.
3. **Four guards test a flag the next one implies.** The four of `entity` test
   `!settings.enabled || !settings.cakeThreeOrLaterEnabled`. `enabled` is
   `cakeThreeOrLaterEnabled || cakeTwoEnabled`, so the first test never decides.
4. **Two goto declaration handlers return nothing two ways.** `AssetGotoDeclarationHandler` has
   seven `return PsiElement.EMPTY_ARRAY` and four `?: return null`, and
   `ContainGotoDeclarationHandler` eight and two. The other ten handlers return the empty array
   from `getGotoDeclarationTargets` every time. `TemplateGotoDeclarationHandler` and
   `ControllerComponentsGotoDeclarationHandler` return null from private functions, where it
   means "not this kind of call", and that is another thing.

## Scope

In scope: how an entry point gets the settings once the indexes are ready, the flags the four
guards of `entity` test, and what two goto declaration handlers return for nothing.

Out of scope:

- Any change in behaviour. Each entry point answers for the same elements, in the same projects,
  as it does today.
- The packages and the check of their layers. Step 1 adds a function to `core/Settings.kt`. No
  file moves.
- The guards that test no dumb mode, such as the `getType` of a type provider, which reads the
  settings alone.
- The tests, other than the one step 1 adds.
- The `TODO` comments.

## Decisions this changes

| Earlier | Now |
|---|---|
| The inside files plan decided against one guard for the entry points, and the generations and remainders plans again: "the guards are not one check", since some ask for `enabled`, some for `cakeThreeOrLaterEnabled` and one for a major version, in either order, "and each returns what its own platform method needs" | The part that is one check gets one function: the settings of a project, or null while it is indexing. Each entry point still names its own flag and returns its own value. The two reasons were against a guard that hid those, and this hides neither |

The first plan's reason for the single guards stands: a guard on a feature one version lacks
says what it means. The flag stays at the entry point, in a
`takeIf`.

## Plan

### Step 1: the settings of an indexed project (`code-organization-indexed-settings`)

The companion of `Settings` gains a function beside `getInstance`:

```kotlin
/**
 * The settings of [project], or null while its indexes are being built.
 */
fun whenIndexed(project: Project): Settings? =
    if (DumbService.getInstance(project).isDumb) null else getInstance(project)
```

The seven lines above become:

```kotlin
val settings = Settings.whenIndexed(project)?.takeIf { it.cakeThreeOrLaterEnabled }
    ?: return PsiElement.EMPTY_ARRAY
```

and on one line where it fits. A guard with no flag is `Settings.whenIndexed(project) ?: return`.

- A site that tests dumb mode and then reads the settings, with nothing between the two but
  getting the project, becomes this. So do the 5 that test both in one condition, and
  `ContainGotoDeclarationHandler`.
- Six sites turn away what is not theirs between the two tests, and keep their lines as they
  are:

  | Site | Between the two tests |
  |---|---|
  | `AssociatedTableTypeProvider.complete` | `associationToComplete(expression)` |
  | `ViewVariableTypeProvider` | `variableSignatureParts(expression)` |
  | `ViewHelperInViewHelperTypeProvider` | `helperSignatureParts(expression)` |
  | `ViewHelperInViewTypeProvider` | the signature without its prefix |
  | `ControllerFieldTypeProvider` | three kinds of signature, over 13 lines |
  | `ControllerFieldGotoDeclarationHandler` | a pattern on the element |

  Reading a flag is not free: `enabled` and `cakeThreeOrLaterEnabled` ask the detector of
  CakePHP when auto-detection is on. These sites read no settings for a signature or an
  element that is not theirs, and with `whenIndexed` and its flag as their first line they
  would. The rule for a new entry point is the same: what can be turned away without the
  settings is turned away first.
- The sites that read no settings near the test are read one at a time. One that reads the
  settings further down, for something else, keeps its lines.
- The four of `entity` test `cakeThreeOrLaterEnabled` alone.
- A file whose only use of `DumbService` was its guard loses the import.

The step is a commit for the function and its test, and one for each package of entry points.

The name is the open part. `whenIndexed` says when there is an answer, and not when to call it,
which `AGENTS.md` asks a name not to say. `Settings.ofIndexed` and a top-level
`indexedSettings` are the other candidates.

#### Tests

`SettingsTest` gains two cases: `whenIndexed` gives the instance `getInstance` gives, and gives
null in dumb mode.

### Step 2: one way to return nothing (`code-organization-goto-returns`)

The four `?: return null` of `AssetGotoDeclarationHandler.getGotoDeclarationTargets` and the two
of `ContainGotoDeclarationHandler.getGotoDeclarationTargets` return `PsiElement.EMPTY_ARRAY`.

Before the change, read how the platform takes the result, in `GotoDeclarationAction`: the step
relies on a null and an empty array both meaning "no targets from this handler". If they differ,
the step is dropped and noted here.

The private functions that return null to say "not this kind of call" keep it.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **A guard that takes the flag, or a base class for the entry points.** The inside files plan
  left "the openings the platform asks for": a base class would be a layer over the platform's
  own. Decided again. Step 1 shares what is the same and no more.
- **The long `addCompletions` and `getGotoDeclarationTargets`.** The inside files and
  generations plans left them as a feature's guards and then its work. Step 1 takes five lines
  from most of them, and they stay one function each.
- **The two completion contributors of `viewhelper` that open alike**, and **the provider
  classes nested in the contributors.** The remainders and objects plans left them. Nothing has
  changed since.
- **`TableLocatorTypeProvider.complete` returning `PhpType()` in dumb mode**, where the other
  type providers return null. Its `complete` declares a return type that is not nullable. What
  the platform does with an empty type and with null is a question of behaviour, and a change
  would be a fix with a test of its own.
- **`AssetCompletionContributor` testing no dumb mode.** It is the one completion contributor
  that does not. Whether it needs to is the same kind of question.
- **The order of the lookups after the guards.** Each entry point then finds its string literal,
  its parameter list and its method reference, with a return after each. They are what the
  entry point is about.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker`, which has one of the 35. Whichever merges second takes the
  other's change to that file.
- `behavior-support` (#325) and `route-attributes` (#362) are far behind `main`. An entry point
  they add after step 1 opens with `Settings.whenIndexed`.
- [code-organization-homes](code-organization-homes.md) moves two entry points of `controller`
  to `configuredmember`. Either goes first, and the second follows the file.

Step 2 does not depend on step 1. Stacked, it goes second so that the two handlers are changed
once.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: `SettingsTest`, and after each commit the tests of the package it changes. For
  `entity` that is `EntityVirtualFieldTest` and `EntityAssociationFieldTest`, with
  `DisabledPluginTypeProvidersTest` and `AutoDetectionGatingTest` for the flags. A search of the
  main source for `isDumb` finds `Settings.kt`, the six sites of the table, and the sites that
  were read one at a time and kept. `AssociatedTableTest` and `ViewVariableTest` pass with the
  six untouched.
- Step 2: `AssetGotoDeclarationTest` and `ContainGotoDeclarationTest`. A search of the two files
  for `return null` finds nothing.
- Every step: `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-entry-guards`.
- The counts are from `main` at 29a18dca. A site is a line that tests `isDumb`. Its flag is the
  one tested within a few lines of it, and its return value the one of that test.
- One guard for the entry points had been decided against three times. It was gone through
  with the author before the plan was written, and the narrow form of step 1 was confirmed.
- Changed after a review of the six plans: step 1 put `whenIndexed` and the flag at the top of
  every site. Six sites reject a signature or an element before they read the settings, and a
  flag can start the detection of CakePHP, so those six keep their lines.

### Session #2

- The two steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used.
- Step 1: done as planned, in a commit for the function and its test and one for each of ten
  packages, the root among them. The name `whenIndexed` was kept. 38 of the 45 sites, in 37
  files, open with it now. What differed from the plan:
  - Seven guards use `settings` for nothing but the flag: the four of `entity`,
    `ContainGotoDeclarationHandler` and the two of the custom finder. They are the same
    expression without the `val`, which would be a variable nothing reads.
  - `ConfiguredMemberFieldTypeProvider` reads `cakeTwoEnabled` to turn away a field that is not
    its own, and tested dumb mode and `enabled` after that. It takes the settings from
    `whenIndexed` with no flag, and tests `enabled` where it did. With `enabled` in a
    `takeIf` before the first test, a project with CakePHP 2 force-enabled would start the
    detection for fields that are not its own.
  - `ContainCompletionContributor` tested its flag in one `if` and dumb mode in the next too, as
    the plan says of `ContainGotoDeclarationHandler`. It is changed the same way.
  - `MissingCell.of` tested `CellMethodPattern` in the condition of the flag. The pattern is an
    `if` of its own after the settings, in the same order.
  - The second provider of `ControllerModelOrTableCompletionContributor` tests `enabled` and
    `cakeTwoEnabled`, where the second implies the first. The plan names only the four of
    `entity`, so it keeps both.
- Seven sites keep their test of `isDumb`: the six of the table, and
  `TableLocatorTypeProvider.complete`. That one reads the settings further down, for the table
  classes and not for a flag, after the signatures it resolves without them.
- Step 2: done as planned. In the sources of the platform the plugin builds against,
  232.8660.185, `GotoDeclarationAction` asks the handlers through
  `GotoDeclarationUtil.findTargetElementsFromProviders`, which takes a result only if
  `result != null && result.length > 0`. `fromGTDProvidersInner`, in `gtdProviders.kt`, asks them
  too, and goes on to the next handler if `fromProvider.isNullOrEmpty()`. The bytecode of both in
  PhpStorm 2026.2 has the same tests. So null and an empty array mean the same.
- Verified: `SettingsTest` passes. After the change to each package its tests pass, for CakePHP 5
  and then for the copies of 2, 3, 4 and 6, among them all that [Verification](#verification)
  names. `ktlintCheck` and `check-package-layers.sh` pass for each commit of code. A search of
  the main source for `isDumb` finds `Settings.kt` and the seven sites above, and one of the two
  handlers of step 2 for `return null` finds nothing. The full suite was left to CI.
