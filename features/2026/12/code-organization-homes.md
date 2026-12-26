# Code organization: the homes

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for two changes. Each was planned as its own branch and PR, and they are commits of one
branch and PR instead, `code-organization-homes`, in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- [code-organization-template-words](code-organization-template-words.md);
- [code-organization-index-scans](code-organization-index-scans.md);
- [code-organization-entry-guards](code-organization-entry-guards.md);
- [code-organization-spellings](code-organization-spellings.md);
- the things in another's place, which is this plan;
- [code-organization-plugin-xml](code-organization-plugin-xml.md).
The review named a handful of declarations that sit in a package for a reason of the past. The
earlier plans had decided most of them, and each was taken up again: all stand, under
[Not planned](#not-planned) with what was looked at. One was left open twice, and one is a slip:

1. **Two entry points of `controller` are not about controllers.**

   | File | Lines | What it does |
   |---|---|---|
   | `controller/ConfiguredNameCompletionContributor.kt` | 291 | completes the names of the components, helpers, tables, models and associations that a string in a configuring call or property array loads |
   | `controller/ControllerComponentsGotoDeclarationHandler.kt` | 89 | goes from such a name to the class it loads |

   A name is configured in a controller, a component, a helper, a table or a view. Neither file
   uses anything else of `controller`, and nothing of `controller` uses them. Both import
   `cake`, `configuredmember` and `core` only, and half of what `controller` imports of
   `configuredmember` is theirs: 11 of 22 imports.

   The other side of it is `configuredmember/ConfiguredNamePosition.kt`, of 245 lines:
   `ConfiguredNameRole`, `ConfiguredNameSource`, `ConfiguredNamePosition` and
   `configuredNamePosition`.
   Only the two entry points name any of them, the contributor in 17 places and the handler
   in 6, and both from another package.

   The handler's name says less than the handler does. Its doc comment gives
   `$this->loadComponent('Flash')` and the `$components` and `$helpers` properties, and the 14
   test files that name it are `ConfiguredNameCompletionTest`, `ConfiguredHelperTest` and
   `ConfiguredComponentTest` of each version, with `ConfiguredControllerTest` of CakePHP 2.

   The view split plan left the contributor "for a later look". The inside files plan left
   `ConfiguredNamePosition.kt` where it is, since "where the two belong is one question". It
   counted the contributor as the only reader, and the handler reads it too. This is
   that question.
2. **A doc comment of `asset` points at a class of `model`.** The doc comment of
   `AssetMethodPatterns` ends "See CustomFinderCompletionContributor for another example of this
   pattern." No feature imports another but the three shared ones, and a comment is not an
   import, but it sends a reader of one feature to another for what it could say itself. The
   comment is also in the older form: a note with a list, and "not an artifact of our
   implementation".

## Scope

In scope: the package of two entry points, the name of one of them, and one doc comment.

Out of scope:

- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is.
- The layers. `configuredmember` gains two files that import `cake`, `core` and their own
  package. It imports no feature after the step, as before it.
- The tests, other than the 14 files that name the handler.
- The earlier feature logs, which keep the names of their day.
- The `TODO` comments.

## Plan

### Step 1: the configured names (`code-organization-configured-names`)

| Today | After |
|---|---|
| `controller/ConfiguredNameCompletionContributor.kt` | `configuredmember/ConfiguredNameCompletionContributor.kt` |
| `controller/ControllerComponentsGotoDeclarationHandler.kt` | `configuredmember/ConfiguredNameGotoDeclarationHandler.kt` |
| `ControllerComponentsGotoDeclarationHandler` | `ConfiguredNameGotoDeclarationHandler` |

- `plugin.xml` follows, on two lines.
- The imports of the two files from `configuredmember` go, 11 of them.
- The 14 test files name the handler by its new name and package. No test names the
  contributor.
- The line of `AGENTS.md` that names the three shared features stays as it is: `configuredmember`
  is still imported by the features that read the configured members. Like `view`, it now has
  entry points of its own.

The sizes after it:

| Package | Today | After |
|---|---|---|
| `controller` | 10 files, 1,372 lines | 8 files, 992 lines |
| `configuredmember` | 9 files, 1,567 lines | 11 files, 1,947 lines |

What is left in `controller` is about a field of a controller, `$this->Flash` or `$this->Movies`,
and the line marker of an action. The move is one commit and the rename another.

### Step 2: the asset patterns say it themselves (`code-organization-asset-patterns-doc`)

The doc comment of `AssetMethodPatterns` says what the object holds, in the form the pattern
objects got in the generations plan: the PHP each pattern matches, and why the pattern for
completion starts at a leaf and the one for goto declaration at a string literal. It names no
class of another feature.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **`ConfiguredMemberFieldTypeProvider` in the root.** The first plan put it there, and the
  core, loose ends, view split and view siblings plans each left it: PhpStorm allows one type
  provider for a key, so it answers for configured members, view helpers and entities at once.
  Looked at again: it calls `entity` and `viewhelper`, and both import `configuredmember`, so it
  cannot go below them. Decided again: it stays.
- **`viewfileindex` as a package of 7 files.** The consistency plan decided against folding it
  into `view`, which would undo the view siblings plan. `view`, `cell` and `viewvariable` read
  it, and it imports nothing of them. Decided again: it stays.
- **`cellCallResolution` and `createProjectFile` in `view`.** Only `cell` calls them. The inside
  files plan left them: they are built on private parts of their files.
- **`cake/ControllerFieldSignatures.kt`.** The generations plan put there the formats another
  package reads.
- **What only one package reads of `core` and `cake`.** About 25 declarations of `core` and 50
  of `cake` are named by one other package: six of the seven public functions of
  `cake/ClassKinds.kt` by `model` alone. A layer holds what it is about and not what is read
  most. `cake` is what CakePHP does, whoever asks.
- **Making what `ConfiguredNamePosition.kt` declares private.** After step 1 its two readers
  are in its package, in files of their own.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves `ControllerMethodLineMarker`
  and `RelatedLookupInfo` from `controller` to `view`. It and step 1 change different files of
  `controller` and different lines of `plugin.xml`. After both, `controller` is six files and
  imports no feature but `configuredmember`.
- `behavior-support` (#325) changes `configuredmember` and adds a `behavior` package. If it adds
  a name to complete, it changes the contributor, and follows the move.
- [code-organization-entry-guards](code-organization-entry-guards.md) changes the first lines of
  both entry points, and [code-organization-plugin-xml](code-organization-plugin-xml.md) orders
  the lines of `plugin.xml` that step 1 changes. Step 1 goes before the order, or the order
  follows it.

The two steps do not depend on each other.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: `ConfiguredNameCompletionTest`, `ConfiguredHelperTest` and `ConfiguredComponentTest`,
  and `ConfiguredControllerTest` of CakePHP 2. `scripts/check-package-layers.sh` passes. A search
  of the source for `ControllerComponentsGotoDeclarationHandler` finds nothing.
- Step 2: the main source compiles. The diff is one comment.
- Every step: `./gradlew ktlintCheck`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-homes`.
- The counts are from `main` at 29a18dca.
- The review named the provider in the root and `viewfileindex` first. Both had been decided,
  and were gone through with the author before the plan was written: both were kept. So this
  plan is smaller than the finding, and its one move is the question two earlier plans left
  open.
- Changed after a review of the six plans: the plan said only the contributor reads
  `ConfiguredNamePosition.kt`. The handler calls `configuredNamePosition` too. The move is the
  same, with one more reason for it.

### Session #2

- The two steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used.
- Step 1: done as planned, in a commit for the move and one for the rename. The 11 imports from
  `configuredmember` went, and `plugin.xml` changed on the two lines of the registrations only,
  which stay where they were in the order. The move changed the import in the 14 test files, and
  the rename the name.
- The sizes differ from the table of step 1, since the entry guards had shortened both packages:
  `controller` is 8 files and 962 lines, and `configuredmember` 11 files and 1,922 lines.
- Step 2: done as planned, and the diff is one comment. What the comment says was checked against
  the patterns with a test that was not kept: they match on any field of `$this` and not `Html`
  alone, any argument and not the first alone, and a value of an array only where it has no
  key. The old comment said that goto declaration works on expressions. The platform gives the
  handler a token too, and the pattern is tested on the string literal around it, so the new
  one says that.
- The doc comment of `ContainMethodPatterns`, in `model`, has the same note in the older form. It
  names no class of another feature, and the plan does not name it, so it was left.
- Verified: `ConfiguredNameCompletionTest`, `ConfiguredHelperTest` and `ConfiguredComponentTest`
  pass for CakePHP 5 after the move, and for 3, 4, 5 and 6 after the rename, with
  `ConfiguredControllerTest` and `ConfiguredNameCompletionTest` of CakePHP 2. For step 2
  `AssetCompletionTest` and `AssetGotoDeclarationTest` of CakePHP 5 pass. `ktlintCheck` and
  `check-package-layers.sh` pass for each commit of code. A search of the source for
  `ControllerComponentsGotoDeclarationHandler` finds nothing. The full suite was left to CI.
