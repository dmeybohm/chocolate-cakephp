# Code organization: the template words

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for three changes. Each was planned as its own branch and PR, and they are commits of one
branch and PR instead, `code-organization-template-words`, in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- the words for a template, which is this plan;
- [code-organization-index-scans](code-organization-index-scans.md);
- [code-organization-entry-guards](code-organization-entry-guards.md);
- [code-organization-spellings](code-organization-spellings.md);
- [code-organization-homes](code-organization-homes.md);
- [code-organization-plugin-xml](code-organization-plugin-xml.md).

The review read the words for a template as too many and too close to each other. 55 of the 179
files have `Template` or `View` in their name, and 33 types of `cake`, `view` and `viewfileindex`
have a name that starts with one of the two. `view` is the hardest package to find a thing in.

[view-vocabulary](view-vocabulary.md) gave each of those words one meaning. Read again against
it, most of what the review took for one thing under several names is several things, and each
type's doc comment says which. The earlier plans had also decided the size of `view` and four
of the names, and each was taken up again: one changes, under
[Decisions this changes](#decisions-this-changes), and the rest are under
[Not planned](#not-planned) with what was looked at. What is left is three places where a word
does mean two things, or a file holds two subjects:

1. **`TemplateKey` is not a template key.** A template key is a view file's path under its
   templates directory, without the extension, and it is a `String`: `ViewFile.templateKey`,
   `RelativeRender.templateKey`, the keys of the view file index, and what `templateKeyOfPath`,
   `templateKeyOfName` and `templateKeyOfAction` give. The class `TemplateKey` is such a key
   with the plugin its prefix names, the anchor that placed it and the text it was written as,
   so its uses read `key.key`. The view vocabulary plan listed it as an open question, with
   `AnchoredTemplateKey` as the name that says what the class adds. The type is named in 17
   places in 3 files, and in no test. Its values are held in 6 files, in locals and lambda
   parameters called `key`, whose type is inferred: `key.key` is in 9 places.
2. **`cake/TemplateNames.kt` is mostly about keys.** It is 148 lines and ten public functions.
   Six make or read a template key: `joinTemplateKey`, `resolveTemplateKey`,
   `templateKeyOfPath`, `templateKeyOfName`, `templateKeyOfAction` and
   `String.removeImmediateParentDir`, which only `templateKeyOfPath` calls. Three are about a
   template name: `renderedTemplateName`, `inflectedTemplateName` and `endOfRelativeName`. One,
   `addViewFilenameExtension`, makes the name of a file. Beside it `cake/TemplateKey.kt` holds
   the class of the first finding. A reader who looks for what makes a key finds it in the file
   named for names.

   Three slips are in the same file. The doc comment of `joinTemplateKey` lists what its body
   does, and a comment inside it narrates. `addViewFilenameExtension` has no doc comment. Its
   `convertCase` parameter is `false` in each of its four calls, in `view/TemplateLookup.kt` and
   `view/ViewCallResolution.kt`, and no test calls it, so the parameter and the private
   `conditionalCamelCaseToUnderscore` it feeds, which nothing else calls, do nothing.
3. **`templatePathsOf` is two functions of `view` that give two things.**

   | Declared in | Visibility | Takes | Gives |
   |---|---|---|---|
   | `TemplatePathSetters.kt` | internal | the setters of a method | `List<String>`: the paths they can set |
   | `ViewFileReferences.kt` | public | a reference and a view file | `List<TemplatePath>`: the template paths a view can have when the reference renders the file |

   `MethodTemplateNames.kt` and two functions of `TemplatePathSetters.kt` call the first.
   `RenderingControllers` and `viewvariable/ViewVariableSourceWalk` call the second.

## Scope

In scope: the name of one class and its file, which file six functions of `cake` are in, a
parameter no caller uses, and the name of one function of `view`.

Out of scope:

- Any change in behaviour. Each step leaves what the plugin offers, and what its indexes store,
  as it is. No index version changes.
- The packages and the check of their layers. Step 1 renames a file of `cake` and step 2 adds
  one. No file changes its package.
- The words of [view-vocabulary](view-vocabulary.md). No step gives a word another meaning.
- The earlier feature logs, which keep the names of their day.
- The tests, other than the lines that name what a step renames.
- The `TODO` comments.

## Decisions this changes

| Earlier | Now |
|---|---|
| The view vocabulary plan left `TemplateKey` out of its steps, as the weakest case of its open questions: 14 places in 2 files and a clear doc comment | It is renamed `AnchoredTemplateKey`. It is the one type whose name is a word of the vocabulary and whose value is something else, and the rename is 17 places of the type and the locals that hold one |

## Plan

### Step 1: the anchored key (`code-organization-anchored-key`)

| Today | After | Named in |
|---|---|---|
| `TemplateKey` | `AnchoredTemplateKey` | `cake/TemplateKey.kt` (10 places), `view/TemplateLookup.kt` (5), `view/TemplateGotoDeclarationHandler.kt` (2) |
| `cake/TemplateKey.kt` | `cake/AnchoredTemplateKey.kt` | |

The file keeps what it holds: `TemplateAnchor`, the class, `templateKeysOf`,
`unresolvedTemplateKeysOf` and the private `keysUnderPaths`.

The property `key` keeps its name. It is the template key, and `anchoredKey.key` says so.

That reading needs the locals to follow, and most of them name no type, so the rename of the
class does not reach them. A local, a parameter or a lambda parameter that holds one is named
`anchoredKey`, and a list of them `anchoredKeys`:

| File | `key.key` today |
|---|---|
| `view/TemplateLookup.kt` | 4 |
| `viewfileindex/ViewFileDataIndexer.kt` | 2, and an `it.key` on the same value |
| `cake/TemplateKey.kt`, `view/ViewCallResolution.kt`, `view/ViewFileReferences.kt` | 1 each |

The step finds them by a search for `key.key` and by the calls of `templateKeysOf` and
`unresolvedTemplateKeysOf`, which are in these files and `view/TemplateGotoDeclarationHandler.kt`.
A `key` that is a template key, a string, keeps its name.

The functions keep their names too. `templateKeysOf` gives the template keys a name can have,
and each comes with its anchor. A name that spelled out the type,
`anchoredTemplateKeysOf`, would say less about what is asked for.

The doc comments of the file are read for "template key" where the class is meant.

### Step 2: a file for the keys (`code-organization-template-key-files`)

| File | Holds | Lines, about |
|---|---|---|
| `cake/TemplateKeys.kt`, new | `joinTemplateKey`, `resolveTemplateKey`, `templateKeyOfPath`, `templateKeyOfName`, `templateKeyOfAction`, `String.removeImmediateParentDir` | 90 |
| `cake/TemplateNames.kt` | `renderedTemplateName`, `inflectedTemplateName`, `endOfRelativeName`, `addViewFilenameExtension` | 40 |

The functions stay in the package, so no import changes, in the main source or the tests.
`removeImmediateParentDir` stays public, since `StringsTest` calls it.

With the move, in a commit of its own:

- `joinTemplateKey` gets a doc comment that says what it gives, with its examples, and loses the
  comment inside it.
- `addViewFilenameExtension` loses `convertCase`, and `conditionalCamelCaseToUnderscore` goes
  with it. Its four calls lose the argument. It gets a doc comment.

[code-organization-spellings](code-organization-spellings.md) moves `settings` to the front of
`templateKeyOfPath` and `addViewFilenameExtension`, and renames the parameter
`templatesDirectory`. This step changes none of that.

### Step 3: the paths a reference renders under (`code-organization-rendering-paths`)

| Today | After | Called from |
|---|---|---|
| `templatePathsOf(settings, reference, plugin, viewFile)`, in `view/ViewFileReferences.kt` | `renderingTemplatePaths` | `view/RenderingControllers.kt`, `viewvariable/ViewVariableSourceWalk.kt` |

The internal `templatePathsOf(setters)` keeps its name, beside `templatePathSettersOf`,
`templatePathsOfContainingMethod` and `templatePathsBefore` in its file. The import in
`ViewVariableSourceWalk.kt` follows the rename. No test names either function.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **A package for the template lookup, beside `view`.** `view` is 23 files and 3,399 lines, down
  from 53 files and 6,759 lines when the template names plan measured it: 11 files of entry
  points and what they show, a third of its lines, and 12 files of the lookup. The core plan
  decided against packages inside it, the view siblings plan made packages beside it of what it
  never reads, and the remainders plan left its size. Looked at again: `cell` and `controller`
  import from both halves, `viewFileGutterMarker`, `createViewFile` and `createProjectFile`
  from the first and the lookup from the second, so each would import two packages where it
  imports one. Decided again: `view` stays one package.
- **`Template...` beside `ViewFile...`.** The polish plan answered it: the view vocabulary plan
  gave the two words different meanings on purpose. A template is what a name asks for, and a
  view file is what is on disk.
- **`ViewCallResolution` as `TemplateCandidates`.** An open question of the view vocabulary
  plan. It is named in 19 places in 4 files, five test classes are named for it, and
  `viewCallResolution`, `cellCallResolution`, `outsideViewResolution` and `DataViewResolution`
  are named after it. Decided: it stays.
- **`RenderingControllers.Renderer` and `ViewConventions`.** The other two open questions of the
  view vocabulary plan, which gives the reason for each. Nothing has changed since.
- **The types that carry a template name.** `TemplateNameLiteral`, `GivenTemplateName`,
  `MethodTemplateNames`, `ControllerTemplateName`, `ViewCallName`, `ViewName` and
  `ExpandedTemplateName` read as seven names for one thing. Each is a name with something else:
  its literal, its template paths, the action it belongs to, the files it reaches, where it is
  looked for, its plugin, the values that built it.
- **`templateKeysOf`, declared in `cake` and as an extension of `ClassTemplateLookup`.** One
  name for one thing from two arguments, as the two `viewFileOf` are.
- **`templatePathSettersOf`, declared in `view` and privately in `ViewFileDataIndexer.kt`.** The
  second gives a `TemplatePathSetterInfo`, which
  [code-organization-index-scans](code-organization-index-scans.md) renames, and the function
  with it.
- **Template paths as `List<String>` beside `TemplatePath`.** `GivenTemplateName.templatePaths`,
  `TemplateExpression.templatePaths` and the internal `templatePathsOf` hold the paths as
  written, and `TemplatePath` is a path that is known or cannot be read. Making them one is a
  change to what the types hold and not to what they are called.

## Ordering against open work

- `move-controller-method-line-marker`, local and not yet a PR, moves
  `ControllerMethodLineMarker` into `view`. No step changes that file.
- `behavior-support` (#325) and `route-attributes` (#362) are far behind `main`, and name none
  of what the steps rename.
- [code-organization-spellings](code-organization-spellings.md) changes the same two files of
  `cake`. Step 2 goes before its steps, or after them, and not between.
- [code-organization-index-scans](code-organization-index-scans.md) changes
  `ViewFileDataIndexer.kt` in four of its steps, and step 1 renames three locals there. They
  meet on a few lines, and either goes first.

The three steps do not depend on each other. Stacked, they go in the order above.

## Verification

Each step runs the targeted tests for what it touches, for CakePHP 5 first, and CI runs the full
suite on its PR.

- Step 1: the main source and the tests compile, and `ClassTemplateLookupTest`,
  `TemplateGotoDeclarationTest`, `TemplateNamePathPartsTest`, `ViewCallResolutionTest`,
  `RenderBackLinksTest` and `ViewBuilderTemplatePathTest`. A search of the main source for
  `TemplateKey` as a whole word finds nothing, and neither does one for `key.key`.
- Step 2: `StringsTest`, `ViewCallResolutionTest`, `ClassTemplateLookupTest`,
  `ViewVariableDataIndexerTest` and `DataViewSlashNameTest`. The diff of the first commit has
  moved lines only.
- Step 3: `RenderBackLinksTest`, `RelativeRenderLinkTest` and `ViewVariableSourcesCacheTest`.
- Every step: `./gradlew ktlintCheck` and `scripts/check-package-layers.sh`.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-template-words`.
- The counts are from `main` at 29a18dca. The 33 types are those of `cake`, `view` and
  `viewfileindex` whose name starts with `Template` or `View`, entry points among them.
- The review asked for fewer words. Read against the view vocabulary plan, the words are one to
  a thing but for `TemplateKey`, so this plan is smaller than the finding. The settled parts
  were gone through with the author before the plan was written: the rename of `TemplateKey`
  was confirmed, and the size of `view`, `ViewCallResolution` and the two words were kept.
- Changed after a review of the six plans: step 1 renamed the class in the three files that
  name it, and left `key.key` in the six files that hold a value of it. The locals follow now.

### Session #2

- The three steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used.
- Step 1: done as planned. In `view/TemplateLookup.kt` three locals have a word more than
  `anchoredKey`: `defaultAnchoredKey` and `actionAnchoredKeys` were `defaultKey` and
  `actionKeys`, and `actionDefault` keeps its name, as it does not say key. An `it` whose `key` is
  not read stays `it`. No doc comment of `cake/AnchoredTemplateKey.kt` said "template key" where
  the class is meant, so none changed there. The lines that the longer names took over 120
  characters are wrapped.
- Step 2: done as planned, in two commits. The first moves lines only, but for the package line and
  the import of `Settings` that the new file needs. `TemplateKeys.kt` is 106 lines and
  `TemplateNames.kt` 34, after the second.
- Step 3: done as planned.
- Verified: after each step the main source and the tests compile, and `ktlintCheck` and
  `check-package-layers.sh` pass. The tests that [Verification](#verification) names for the step
  pass for CakePHP 5, then for 2, 3, 4 and 6. CakePHP 2 has no `ViewBuilderTemplatePathTest`, and
  `StringsTest` is of no version. The searches for `TemplateKey` as a whole word, for `key.key`, and
  for `convertCase` and `conditionalCamelCaseToUnderscore` find nothing in the source. The full
  suite was left to CI.
