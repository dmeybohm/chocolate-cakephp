# Code organization: the two generations

## Status

Planned 2026-12-25. All five steps are implemented. This follows
[code-organization-inside-files](code-organization-inside-files.md), whose steps are merged. It is
a plan for five changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at c8e7e240, where the main source is 22,153 lines of Kotlin in 178 files and
fifteen packages, rated the organization 8 of 10. The packages, their layers, the file names and
the sizes hold. What it found first is that the source reads as two hands: `cell`, `routing` and
most of `view` and `cake` as one, and `model`, `controller` and `viewhelper` as an earlier one.

The two can be told apart by date. 66 files were first written before September 2026, between
2018 and 2025, and are 7,708 lines. 112 were first written since, and are 14,445. A file split
out of an older one in December counts as new, so the older code is somewhat more than that.

| Package | Older files | Of |
|---|---|---|
| `model` | 12 | 14 |
| `controller` | 9 | 10 |
| `viewhelper` | 5 | 6 |
| `viewvariable` | 7 | 13 |
| `core` | 9 | 19 |
| `view` | 9 | 24 |
| `viewfileindex` | 4 | 7 |
| `cake` | 6 | 21 |
| `asset` | 3 | 10 |
| `ui` | 2 | 11 |
| `cell`, `routing`, `entity`, `configuredmember`, the root | 0 | 43 |

The earlier plans moved the older files, renamed them and reformatted them, and
[code-organization-inside-files](code-organization-inside-files.md) rewrote
`TableLocatorTypeProvider.getType`. Four things still follow the date:

1. **The classes `plugin.xml` names have no doc comment.** 75 of the 222 classes, objects and
   interfaces that are not private have none: 49 of the 71 in the older files, and 26 of the 151
   in the newer. 38 of the 75 are classes `plugin.xml` names, 29 of them in older files: eleven
   completion contributors, eleven goto declaration handlers, six type providers, three indexes,
   three settings pages, two inspection suppressors, a line marker and an action. The newer
   entry points say what they are for. `MissingCellInspection` is "A `cell()` call naming a
   cell class that does not exist". `ContainGotoDeclarationHandler` says nothing.
2. **The six older type providers each write their signatures their own way.** They were first
   written between 2018 and 2024. `ConfiguredMemberFieldTypeProvider`, of October 2026, is the
   seventh and the one in the house style.

   | | The six | `ConfiguredMemberFieldTypeProvider` |
   |---|---|---|
   | Doc comment | none | says what it completes |
   | `getKey()` | a block body that returns | an expression body |
   | The key | a constant of the companion in two, a literal in `getKey()` in three, a constant of `cake` in one | a named key of the platform |
   | The parameters of `getBySignature` | `p0, p1, p2, p3` in one, `s, set, i` in two, `expression, set, i` in two, `expression, set, depth` in one | `expression, set, i` |
   | A signature is written | with `"#" + getKey() + ...` in three, a template in three | not at all |
   | A signature is read | by offsets worked out in `complete` | by `fieldSignatureParts`, in `core` |

   Two of the three literals are the characters themselves, `'茕'` and `'茔'`, and
   `ViewHelperInViewHelperTypeProvider` names the first again by its code point, as
   `"#\u8315"`, to recognize the other provider's signatures.

   `AssociatedTableTypeProvider` is the furthest. It has three formats, `v1`, `v2` and `v3`, written
   in 5 places of `getType`. `complete` reads the version with `substringOrNull(3, 5)` and the
   rest from 6. `getBySignature` reads the version two characters earlier, with
   `substringOrNull(1, 3)`, and finds the rest with `tableEnd + 4` and `tableEnd + 5`. `getType` is
   78 lines and `getBySignature` 65, and the inside files plan named them as the next to look at.
   `AGENTS.md` says a companion holds what reads or writes a format only the class defines, "such
   as the signatures of a type provider". None of the six does.
3. **A function that only returns has a block body, and a wrapped line is indented by eight.**
   ktlint has a rule for each, and neither is on. Counts are of violations at c8e7e240:

   | Rule | Main source | In older files | In newer | Tests |
   |---|---|---|---|---|
   | `function-expression-body` | 50 in 30 files | 31 | 19 | 5 in 4 files |
   | `indent` | 87 in 26 files | 67 | 20 | 123 in 37 files |

   38 of the 87 are in three files, where a pattern or an argument list is indented by eight:
   `ControllerModelOrTableCompletionContributor` (21), `CustomFinderCompletionContributor` (10)
   and `CustomFinderGotoDeclarationHandler` (7). The source has about 385 lines that continue a
   condition or a sum, and 21 of them are indented by eight.
4. **`Settings.kt`, of 2019, declares a property three ways.**
   `val appDirectory get(): String { return if ... }`, `val enabled: Boolean` over
   `get() { return ... }`, and `val autoDetect get() = state.autoDetect`. 10 of its public
   properties state no type. Three of them repeat one condition,
   `state.autoDetect && !state.cakeThreeOrLaterForceEnabled`.

## Scope

In scope: the formatting two more ktlint rules check, the six older type providers, the doc
comments of the classes `plugin.xml` names, and the properties of `Settings`.

Out of scope:

- Any change in behaviour. A signature is written and read as it is today, character for
  character, and no key changes. PhpStorm keeps the types it has worked out, so a format that
  changed could be read from a cache that has the old one.
- The packages and the check of their layers. No file moves.
- The aesthetics of the tests. Step 1 runs the two rules over them, which ktlint corrects
  itself, as the consistency plan did with the whitespace rules.
- The `TODO` comments.

## Plan

### Step 1: two more rules of formatting (`code-organization-format-rules`)

`.editorconfig` turns on `function-expression-body` and `indent`, and `./gradlew ktlintFormat`
and a pass by hand bring the source to them.

[code-organization-consistency](code-organization-consistency.md) measured both and left them
off. `function-expression-body` was "the house style, and ktlint corrects it, but it is a change
to 40 files of its own". This is that change. `indent` was left because "most are the
continuation lines of a wrapped condition or chain, which the source indents by hand to read".
Read by date, three in four of them are in the older files, and the newer files continue a line
with four. It is the older style and not a choice made line by line.

A trial in this worktree, with ktlint 2.0.0 as the build pins it: `ktlintFormat` corrected all
265 violations, 210 of `indent` and 55 of `function-expression-body`, and `ktlintCheck` then
passed. It changed 49 files of the main source, by 185 lines added and 235 removed, and 40 files
of the tests, by 133 and 138.

What the format leaves to do by hand:

- **It puts every expression body on a line of its own.** `override fun hashCode(): Int =` with
  `state.hashCode()` under it. The house style has a short one on one line, as
  `override fun getFamilyName(): String = "Create cell"` is. Each of the 55 that fits in 120
  characters is joined. ktlint accepts both, since `function-signature` is off.
- **`CreateViewFileAction`.** The arguments of its superclass end up indented by eight, over a
  `) {` indented by four. The call goes on one line.
- **`CustomFinderGotoDeclarationHandler`.** A `.filter` after the closing brace of a
  `mapNotNull` ends up deeper than the brace. The result of the `mapNotNull` gets a name.
- Any other place the diff reads worse than before. The diff of the main source is small enough
  to read whole.

In the tests, 55 of the 123 are the closing quotes of a multiline string and 68 are indentation.
The strings are fixtures of PHP. A string that ends in `.trimIndent()` is the same wherever its
closing quotes are, since its blank last line is dropped. Whether each of the 55 is such a
string is checked from the diff, and the full suite on the PR is the check of the rest.

The step is three commits:

1. `.editorconfig`, and what `ktlintFormat` changes, with nothing by hand.
2. The pass by hand.
3. The "Formatting" section of `AGENTS.md`, which gains two lines: a function that only returns
   has an expression body, and a line that continues another is indented by four.

### Step 2: the signatures of `AssociatedTableTypeProvider` (`code-organization-association-signatures`)

The three formats get names, and one place each that writes and reads them. They stay what they
are:

| Format | Written for | Read by |
|---|---|---|
| `#K.v1.Field.<receiver signature>E` | `$this->Articles->Movies`, a field of a field | `complete` |
| `#K.v2.Field.<signature>E` | a field of a variable, a field or a call that gives a table | `getBySignature` |
| `#K.v3.Field.<table class>` | `$this->Authors` inside a table class | `complete` |

`K` is the key and `E` the end character.

- The class gets a sealed type with a case for each format, and its companion a function that
  writes a case as its signature and two that read one: from the expression `complete` is given,
  and from the one `getBySignature` is given. The offsets say the second is two characters
  shorter, which is confirmed from what the platform passes before it is relied on. The offsets
  are in those two functions and nowhere else.
- The type and the three functions are `internal`, with `@VisibleForTesting`. The tests make the
  cases and read them back, and a function that is `internal` cannot take or give a type that is
  private.
- `getType` becomes its guards and a `when` over the receiver, with a private function for each
  kind of receiver, as `TableLocatorTypeProvider.getType` is since the inside files plan. Each
  keeps the comment that shows the PHP it is for.
- `getBySignature` becomes the read of the signature and a private function that gives the
  classes of the association.
- `val endChar = TYPE_PROVIDER_END_CHAR`, which is declared 5 times, goes.
- The class gets a doc comment, and `getKey()` an expression body.

`TableLocatorTypeProvider` reads `AssociatedTableTypeProvider.TYPE_PROVIDER_CHAR` to recognize
an association signature, in a private `isAssociationSignature` of its own. That function moves
to the companion of `AssociatedTableTypeProvider`, with the rest of the format.

#### Tests

`AssociatedTableTest` and `ConfiguredAssociationTest`, in each CakePHP version's tests that have
them, cover the three formats through completion. They do not say which format a case goes
through, and an offset that is off by one fails as "no completions".

One new test class in `test/core`, `AssociationSignatureTest`, for the sealed type and the three
functions of the companion:

| Test | Checks |
|---|---|
| each format is read back as it was written | a case, written, then read as `complete` is given it |
| a `v2` signature is read as `getBySignature` is given it | the same, from the shorter expression |
| a receiver signature with dots in it | `v1` with `#C\App\Model\Table\MoviesTable.Articles`, which has the separator inside |
| what is not a signature of the provider | null for a string too short, an unknown version, and a `v2` with no end character |

Today's code has no function such a test could call. So before the rewrite, the signatures
today's `getType` gives for the fixtures of `AssociatedTableTest` are written down, from a
debugger or a log line, with the expressions `complete` and `getBySignature` are then given. The
first two tests use those strings as written.

### Step 3: the other five type providers (`code-organization-type-providers`)

`ControllerFieldTypeProvider`, `TableLocatorTypeProvider`, `ViewHelperInViewTypeProvider`,
`ViewHelperInViewHelperTypeProvider` and `ViewVariableTypeProvider` come to what
`ConfiguredMemberFieldTypeProvider` and step 2 have:

- **A doc comment** that says which PHP the provider types.
- **The key as a constant**, written by its code point and not as the character. The two view
  helper providers and `ViewVariableTypeProvider` have theirs in `getKey()` today.
  `ViewHelperInViewHelperTypeProvider` reads the constant of `ViewHelperInViewTypeProvider` in
  place of `"#\u8315"`.
- **`getKey()` with an expression body**, which step 1 has done, and `key` where the class reads
  its own key, in place of `getKey()`.
- **One set of names for the parameters of `getBySignature`**, in all seven providers: the
  platform's own, read from `PhpTypeProvider4` in the PHP plugin the build pins.
- **Each signature written in one place and read in one.** Which place depends on who reads the
  format:
  - A format only its own provider reads is written and read in the companion of the provider,
    as `AGENTS.md` has it. That is the chain of models of `ControllerFieldTypeProvider`, the one
    format of each view helper provider, the one of `ViewVariableTypeProvider`, which
    `ViewFile.encode` and `decode` already do most of, and `#K.method.wrapped` of
    `TableLocatorTypeProvider`, read with `split('.', limit = 3)`.
  - A format another package reads stays in `cake/ControllerFieldSignatures.kt`, which has the
    key of the controller fields, `configuredFieldSignature` and `isConfiguredFieldSignature`.
    `model` calls each of them, and by `AGENTS.md` it imports no feature but the shared ones, so
    they cannot go to the companion of a class of `controller`. The other two formats
    `model` reads join them there: the read of a configured field, which `complete` does by
    hand, and the nested table of `ControllerFieldTypeProvider`, which `TableLocatorTypeProvider`
    reads with `split(CONTROLLER_FIELD_SIGNATURE_KEY).last()`. Each gives what it gives today.
- **The slips of an earlier hand**: `if (result.types.size > 0) { return result } else { return
  null }`, `.size == 0`, `listOf()`, `private val SEPARATOR` as a property of the instance, and
  `var element = psiElement as? FieldReference ?: return null` over a parameter that is one.

The step is a commit for each provider.

#### Tests

No new tests. The tests of the features are the check: `FetchTableTest`, `GetTableLocatorTest`,
`StaticTableRegistryGetTableLocatorTest`, `TableLocatorPluginNotationTest`, `CustomFinderTest`,
`ConfiguredComponentTest`, `ConfiguredHelperTest`, `TemplateHelperTest`, `ViewVariableTest` and
`DisabledPluginTypeProvidersTest`. If a signature of `ControllerFieldTypeProvider` turns out as
hard to follow as those of step 2, it gets the test step 2 has.

### Step 4: what the entry points are for (`code-organization-entry-point-docs`)

Each class `plugin.xml` names says, in a doc comment, what it does and for which PHP. The rule
is the one of [code-organization-loose-ends](code-organization-loose-ends.md): a sentence or two,
in the multiline form, that says what the declaration is.

Steps 2 and 3 do the six type providers. That leaves 32:

| Kind | Classes |
|---|---|
| Completion contributors, 11 | `asset` 1, `cell` 1, `controller` 2, `entity` 1, `model` 3, `viewhelper` 2, `viewvariable` 1 |
| Goto declaration handlers, 11 | `asset` 1, `cell` 1, `controller` 2, `entity` 1, `model` 3, `view` 2, `viewhelper` 1 |
| Indexes, 3 | `ConfiguredMemberIndex`, `ViewFileIndex`, `ViewVariableIndex` |
| Settings pages, 3 | `ConfigForm`, `DataViewsForm`, `PluginForm` |
| Inspection suppressors, 2 | `EntityVirtualFieldInspectionSuppressor`, `UndefinedViewVariableInspectionSuppressor` |
| The rest, 2 | `ControllerMethodLineMarker`, `ToggleBetweenControllerAndViewAction` |

Many of them already show their PHP in a `//` comment inside, such as `// $this->cell('<caret>')`
over the pattern of `CellCompletionContributor`. The doc comment says it once for the class, and
a comment inside that only repeats it goes.

Of the 37 that `plugin.xml` does not name, 21 get one too, because the name does not say enough:

- The seven pattern objects. `CellMethodPattern` has its PHP in a `//` comment over `accepts`,
  which becomes the doc comment of the object.
- `ConfiguredMemberService`, `ViewFileIndexService` and `ViewVariableIndexService`, each of which
  is where an index is read.
- `Settings`, `SettingsState`, `CakePhpAutoDetector`, `CakeAutoDetectedValues`,
  `ThemeOrPluginConfig` and `ThemeConfig`, of `core`.
- `RelatedLookupInfo`, `ViewFileLocations`, `EntityAccessors`, `NavigateToViewPopupHandler` and
  `CreateViewFileAction`.

And 16 stay without, as the polish plan left such declarations: the four externalizers and the
two indexers, each the one implementation its index needs, the three dialogs and two entries of
`ui`, `CakeIcons`, and `AppDirectory`, `SrcDirectory`, `ControllerPath` and
`CakeTwoClassConventions`, which are cases of a sealed type whose doc comment says what they are.

The step is a commit for each package, so that a review reads one feature at a time.

### Step 5: the properties of `Settings` (`code-organization-settings-properties`)

One shape: `val name: Type` with `get() = ...` beside it when it fits and under it when it does
not, and a block body only where the getter has statements, as `pluginConfigs` does.

- The 3 that are `val x get(): String { ... }` and the 4 whose `get() { ... }` only returns get
  expression bodies. ktlint's rule is for functions and does not reach them.
- The 10 public properties with no type get one.
- `state.autoDetect && !state.cakeThreeOrLaterForceEnabled`, in `cakeTemplateExtension`,
  `appDirectory` and `appNamespace`, gets a name as a private property.
- The properties are grouped by what they are about: the versions, the app's directories and
  namespace, the plugins and themes, the data views. `PluginConfigsMemo` and what makes it sit
  with `pluginConfigs`.
- The class gets its doc comment in step 4.

`SettingsTest` and `PluginConfigSerializationTest`, in `test/core`, cover what the properties
give.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **One guard for the entry points.** The inside files plan decided it: the guards are not one
  check, and each returns what its own platform method needs.
- **The long `addCompletions` and `getGotoDeclarationTargets`.** The inside files plan left the
  twenty functions of 50 lines or more, but for the two of step 2.
- **The provider classes nested in the completion contributors.** The objects plan left them.
- **The `this.` of an extension function.** About 70 lines of the main source write it where it
  is not needed, 40 of them in `core/ASTNodes.kt` and `cake/ClassKinds.kt`, and no other file has
  more than three. ktlint has no rule for it.
- **Where a companion sits.** Ten are at the top of their class and eight at the bottom, and the
  older ones are at the top. `AGENTS.md` says what a companion holds and not where it goes.
  Steps 2 and 3 leave each where it is.
- **The other rules the consistency plan measured.** `function-signature`,
  `argument-list-wrapping` and the rest would rewrite how the source wraps.
- **Moving a signature format to `configuredmember`**, which the core plan said could be planned
  on its own. Steps 2 and 3 keep each format where it is defined: with its provider, or in `cake`
  for the formats of the controller fields that `model` reads.
- **Changing a format or a key.** See the scope.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` into `view`. Steps 1 and 4 change the file where it is. Whichever
  merges second runs `ktlintFormat`.
- `behavior-support` (#325) changed ten files of the main source when the consistency plan
  counted them, and is far behind `main`. `route-attributes` (#362) changed none. After step 1,
  a branch that merges `main` runs `./gradlew ktlintFormat` on its own files.

Step 1 goes first, so that the files of the later steps are rewritten under the two rules. Steps
2 and 3 go before step 4, which counts on them for the type providers.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Step 1: `./gradlew ktlintCheck` passes. It fails for a function whose block body only returns
  and for a continuation line indented by eight. The main source and the tests compile. After
  commit 1, the diff with whitespace ignored has only block bodies turned into expression
  bodies.
- Step 2: `AssociationSignatureTest`, and `AssociatedTableTest` and `ConfiguredAssociationTest`
  for CakePHP 5 and then for the other versions that have them. The signatures written down
  before the rewrite are the ones the new functions write.
- Step 3: after each commit, the tests named in the step for the provider it changes, for
  CakePHP 5, and for CakePHP 2 after `ControllerFieldTypeProvider`, whose chain of models is
  CakePHP 2's.
- Step 4: the main source compiles, and `./gradlew ktlintCheck`. The diff has comments and
  nothing else.
- Step 5: `SettingsTest`, `PluginConfigSerializationTest` and `ConfigFormTest`.
- Every step: `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-generations` in the worktree
  `worktree/code-organization-generations`.
- The counts are from `main` at c8e7e240. The date of a file is that of the first commit
  `git log --follow` finds for it. The two ktlint rules were measured and trial formatted in this
  worktree, and the trial was reverted. `main` has since gained #494, which changes `AGENTS.md`
  alone, so the counts stand.
- Decided after review: `indent` goes on, as step 1 has it, though the consistency plan left it
  off.
- Decided after review: step 4 draws its line in the right place. Across steps 2 to 4, 59 of the
  75 get a doc comment and 16 stay without.
- The consistency plan did not plan to name `view` as a layer, and #494 names the shared
  features in `AGENTS.md`. The two agree: what was decided against is a check of those packages
  by name in `scripts/check-package-layers.sh`, and none is added.
- Merged `main` at 789076d3, which has #495. It splits `ConfigForm.createComponent` into a function
  for each section of the page and corrects the one `indent` violation of `ConfigForm.kt`, so
  the main source has 86 in 25 files where the plan says 87 in 26. The other counts of the two
  rules are as measured.
- Changed after review: step 3 said each signature goes to the companion of its provider. The
  formats of the controller fields that `model` reads are in `cake`, and stay there, since
  `model` cannot import `controller` for them. The companion is for a format only its provider
  reads.
- Changed after review: the sealed type of step 2 was private, and the tests could not have
  named it. It is `internal`, as the functions are.

### Session #2

- Step 1, on `code-organization-format-rules`, in the three commits planned. `ktlintFormat` corrected
  264 violations, one fewer than the trial, since #495 corrected one. The 55 multiline strings it
  changed in the tests all end in `.trimIndent()`, and give the same text as before. By hand, beyond
  the two files the plan names, the parameters of `cakeThreeAndLaterClasses` go one to a line.
- Step 2, on `code-organization-association-signatures`. The sealed type is `DeferredAssociation`, with
  `InChain` for `v1`, `OfTable` for `v2` and `OfThis` for `v3`. What the platform passes was logged
  before the rewrite, for the association tests of CakePHP 3 to 6 and `CustomFinderTest`: `getBySignature`
  is given the signature without `#K`, two characters shorter. The log of the same tests after the
  rewrite has the same signatures and expressions, 492 lines of 53 kinds.
- The log showed one thing the plan did not say. `complete` is also given a `v1` cut off after the
  name, `#K.v1.Movies`, and types it by the name alone. It is read as an `InChain` with no receiver,
  and `AssociationSignatureTest` has a test for it.
- Step 3, on `code-organization-type-providers`, with a commit for each provider and one that renames
  the parameters of `getBySignature` in the other two. The platform's names are `expression`,
  `visited`, `depth` and `project`, read from the classes of the PHP plugin that implement
  `PhpTypeProvider4`, since the interface itself carries none.
- The nested table and the parts of a configured field are written and read in
  `cake/ControllerFieldSignatures.kt`, as planned.
- What the five providers give from `getType` and `complete` was logged before and after, over the
  tests the step names for CakePHP 5 and the tests of configured members, helpers and view variables
  for CakePHP 2. A second run before the change and the run after it have the same 275 distinct
  entries.
- Step 4, on `code-organization-entry-point-docs`, with a commit for each package. 53 classes get a doc
  comment, the 32 that `plugin.xml` names and the 21 beside them, and the 16 the plan leaves are
  the ones without. A comment inside went where the doc comment now says the same, in four files.
- Step 5, on `code-organization-settings-properties`, as planned. The shared condition is
  `usesDetectedApp`. More than the ten properties the plan counted had no type once the CakePHP 2
  and 3+ flags are included, and all of them have one now.
- Changed after review: `PluginConfigsMemo` is gone, and `pluginConfigs` is worked out on each read.
  The memo had to name every setting the classification of a legacy entry reads, and compared the
  whole stored list on each read to save one pass over it.
- Changed after review: without the memo, each legacy namespace was looked for in the whole list of
  configs on every read. They are looked up in a set now, and a project with no legacy namespaces
  skips it. A read of `pluginConfigs` was measured at 0.4 µs with 50 configs, and at 8 µs with 200
  configs and 200 legacy namespaces, where it was 83 µs. `possibleTableClasses` took 61 µs and
  146 µs in the same cases, so the memo is not needed for it.
- After step 5, on `code-organization-named-pairs`: a `Pair` or `Triple` that a function returns or
  takes, or that is read by `first` and `second`, is a small class with named properties. The list of
  the app's and the plugins' namespaces, which `cell` and `routing` each built, is `unitNamespaces`
  in `cake`. Left as pairs are the entries of maps and of the `Inflector` tables, the two keys made
  of two values, and pairs unpacked in the function that makes them.
