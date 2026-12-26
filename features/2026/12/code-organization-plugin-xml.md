# Code organization: plugin.xml

## Status

Planned and implemented 2026-12-25. This follows
[code-organization-remainders](code-organization-remainders.md), whose steps are merged. It is a
plan for two changes, and one thing to check. Each change was planned as its own branch and PR,
and they are commits of one branch and PR instead, `code-organization-plugin-xml`, in the order
of the steps. See [Implementation Progress](#implementation-progress).

## The problem

A review of `main` at 29a18dca, where the main source is 22,434 lines of Kotlin in 179 files and
fifteen packages, rated the organization 8 of 10: the packages, their layers and the file names
about 9, and how alike the code under them is about 7. It gave six reasons for the missing
points, and each has a plan of its own:

- [code-organization-template-words](code-organization-template-words.md);
- [code-organization-index-scans](code-organization-index-scans.md);
- [code-organization-entry-guards](code-organization-entry-guards.md);
- [code-organization-spellings](code-organization-spellings.md);
- [code-organization-homes](code-organization-homes.md);
- `plugin.xml`, which is this plan.
`src/main/resources/META-INF/plugin.xml` is 146 lines, and names 55 classes of the source. It is
the list of what the plugin does, and the earlier plans changed it only where a class moved:
"`plugin.xml` follows a moved class's package and nothing else". The source it names has been
put in order since, and the file has not.

1. **The registrations of an extension point are in the order they were added.**

   | Extension point | Registrations | Their packages, in the file's order |
   |---|---|---|
   | `completion.contributor` | 15 | `controller` 2, `viewhelper` 2, `viewvariable`, `asset`, `model`, `controller`, `model` 2, `cell` 2, `entity`, `routing` 2 |
   | `gotoDeclarationHandler` | 12 | `view`, `cell`, `view`, `asset`, `model` 3, `controller`, `viewhelper`, `controller`, `entity`, `routing` |
   | `typeProvider4` | 7 | `controller`, `viewhelper` 2, `viewvariable`, `model` 2, the root |
   | `fileBasedIndex` | 4 | `viewfileindex`, `asset`, `viewvariable`, `configuredmember` |
   | `codeInsight.lineMarkerProvider` | 3 | `controller`, `view`, `cell` |
   | `gotoRelatedProvider` | 3 | `view` 2, `asset` |
   | `localInspection` | 3 | `cell` 2, `view` |
   | `lang.inspectionSuppressor` | 2 | `viewvariable`, `entity` |

   A reader who asks what `model` registers reads every group to its end. No registration has
   an `order` attribute, and no contributor of the source calls `stopHere`.
2. **The file has the marks of its age.**
   - A comment above `idea-version` sends the reader to a page of
     `confluence.jetbrains.net` for build number ranges. The line under it is patched by the
     build.
   - Two places have two blank lines, and the first `extensions` ends with one.
   - The line marker providers and the goto related providers are one block with no line
     between them, and so are the indexes and the startup activity.
   - `libraryRoot` has two spaces before its `/>`.
   - The two `depends` are at the end, after the actions, away from the id and the name they
     belong with.
3. **Each settings page has two ids, and two of the three have two names.**

   | Page | `id` in `plugin.xml` | `getId()` | `displayName` | `getDisplayName()` |
   |---|---|---|---|---|
   | `ConfigForm` | `chocolatecakephp.ConfigForm` | `ChocolateCakePHP.ConfigForm` | Chocolate CakePHP | Chocolate CakePHP |
   | `PluginForm` | `chocolatecakephp.PluginForm` | `com.daveme.chocolateCakePHP.PluginForm` | Plugins | Plugins |
   | `DataViewsForm` | `chocolatecakephp.DataViewsForm` | `com.daveme.chocolateCakePHP.DataViewForm` | Data Views | CakePHP Data Views |

   Three spellings of the prefix, and `DataViewForm` for `DataViewsForm`. The two children name
   their parent by the id of `plugin.xml`. Nothing in the source or the tests names an id.

## Scope

In scope: the order and the layout of `plugin.xml`, and a line in `AGENTS.md`.

Out of scope:

- Any change in behaviour. Step 2 is held to that by the tests, as below.
- What is saved or bound: the ids of the indexes, of the actions and of the plugin, the short
  names of the inspections, and the shortcuts.
- The ids of the settings pages, which are [to check](#to-check-the-ids-of-the-settings-pages)
  and not to change here.
- The text the build patches in: the version, the description and the build number.
- The source. No Kotlin file changes.
- The `TODO` comments.

## Plan

### Step 1: the layout (`code-organization-plugin-xml-layout`)

What the platform does not read:

- The comment above `idea-version` goes.
- One blank line between two groups, none doubled, and none before a closing tag.
- The line marker providers, the goto related providers, the indexes and the startup activity
  are each a group.
- `libraryRoot` closes as the other lines do.
- The two `depends` move up, under the description.

The order of the registrations does not change in this step, and no registration changes but
for the space in `libraryRoot`.

### Step 2: the order (`code-organization-plugin-xml-order`)

Within an extension point, the registrations are in the order of their class's full name: by
package, and then by class. The root comes first.

```xml
<gotoDeclarationHandler implementation="com.daveme.chocolateCakePHP.asset.AssetGotoDeclarationHandler" />
<gotoDeclarationHandler implementation="com.daveme.chocolateCakePHP.cell.CellGotoDeclarationHandler" />
<gotoDeclarationHandler implementation="com.daveme.chocolateCakePHP.controller.ControllerFieldGotoDeclarationHandler" />
```

The groups keep their order in the file. The three settings pages stay as they are: the parent,
then its children in the order the settings show them. The two actions stay
as they are too: each is added first to its group, so their order is the order of the toolbar.

The order of a registration is not only layout. The platform asks the registrations of an
extension point in the order of the file, and where two of them answer for one element, the
order of what the user sees can follow. So the step starts by reading, for each of the eight
extension points, how the platform puts their answers together, and notes it here:

- If the answers are merged or sorted by the platform, the order of the file is free.
- If the first answer wins, or the answers are shown in the order given, the step looks for
  two registrations that can answer for one element. The type providers are the first place to
  look: `ControllerFieldTypeProvider`, `ConfiguredMemberFieldTypeProvider` and the two of
  `viewhelper` each answer for a field reference.
- A pair whose order matters keeps it, with a comment in the file that says why, and is the
  exception to the rule.

The full suite, which CI runs on the PR, does not settle this. A test can reach a registration
and still not see the order of two of them, and those are two questions:

| Extension point | Does a test reach the registration | Would a test see two of them change places |
|---|---|---|
| `completion.contributor` | yes: `completions()` runs the platform's completion | not as the tests are: `ViewVariableTest` asserts that a completion is there, which holds in either order |
| `typeProvider4` | yes: `typeTextOf` reads a type the platform inferred | not as the tests are: a type test asserts that the type contains a class |
| `fileBasedIndex` | yes: the readers ask the platform by key | no, and there is nothing to see: an index is read by its key, wherever its line is |
| `codeInsight.lineMarkerProvider` | yes: `calculateLineMarkers` takes the providers registered for the language and keeps those of one class | no: it asks one provider at a time |
| `lang.inspectionSuppressor` | yes: the tests turn on PhpStorm's own inspection and run the highlighting | no, and there is nothing to see: the two answer for different inspections, of an undefined variable and of an undefined field |
| `gotoDeclarationHandler` | no: `gotoPaths<H>()` makes the handler and calls it | no |
| `gotoRelatedProvider` | no: the test hands `relatedPaths` a provider | no |
| `localInspection` | no: the tests hand `enableInspections` an instance | no |

So the order counts as checked by a test only where a test is named here that runs two
registrations which answer for one element, through the platform, and asserts the result that
would change: the place of a completion in the list, the first class of a type, the first
target. None is named yet. Where the reading of the platform's source finds such a pair, the
step does one of two things for it:

- A test runs the pair through the part of the platform the user sees, and is seen to give the
  same result before the lines move and after. For two goto declaration handlers that is the
  platform's own goto declaration at the element. For two line markers it is the gutter of the
  file, and for two goto related providers the list of related symbols. For two contributors or
  two type providers it is an assertion on the order, which the tests of today do not make.
- Or the pair keeps the order it has, with the comment that says why.

Without one of the two, a pair is not moved.

The "Objects and functions" section of `AGENTS.md` says `plugin.xml` names an entry point. It
gains: within an extension point the registrations are in the order of their packages, and then
of their classes.

### To check: the ids of the settings pages

Before anything changes, find out in the platform's source which id it uses: the `id` of the
registration, or the `getId()` of the instance. The children find their parent by the first, so
it is likely the one that counts, and `getId()` may be read only where a page is opened by id,
which nothing here does.

- If `getId()` is never read for a registered page, the three can return the ids of
  `plugin.xml`, and it is a change of three strings with no effect.
- If it is read, which page the settings search opens, and what the IDE remembers as the last
  page, may depend on it. Then making them one is a fix, with its own test, and not a step of
  this plan.

The same goes for the name of the data views page.

### Not planned

The review also raised these. Each was decided before, or is decided here.

- **The ids of the indexes.** The id of the view file index is
  `com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndex.v2`, and names a package the
  source has not had since `view` was flattened. The template names plan left it: it is in
  1.1.0. The ids of the view variable and configured member indexes name no package of today
  either. An id is saved with the data of the index, so a new id is a rebuild for every user,
  for a name no one reads. Decided again: they stay.
- **The keys of the caches.** The view siblings plan changed them to their packages of today,
  since they are in memory only. They match.
- **One shortcut for the two actions.** On purpose, as
  [asset-usages-toolbar-icon](../11/asset-usages-toolbar-icon.md) says.
- **A check of the order.** No script reads `plugin.xml`. The line in `AGENTS.md` says the
  order, as it says most of the rules.
- **`order` attributes.** There are none, and step 2 adds none. A pair that needs its order
  keeps it by its place and a comment.
- **Splitting the file by feature.** The platform can include one descriptor in another. One
  file of 146 lines is read at once.

## Ordering against open work

Every branch that adds an entry point adds a line here, so the two steps conflict with all of
them, by a line each:

- `move-controller-method-line-marker`, local and not yet a PR, changes the line of a line
  marker.
- `behavior-support` (#325) and `route-attributes` (#362) each add registrations. After step 2
  they add them in their place and not at the end.
- [code-organization-homes](code-organization-homes.md) moves two registrations to
  `configuredmember` and renames one. It goes before step 2, or step 2 follows it.

Step 1 goes before step 2, so that step 2 moves registrations and changes nothing else.

## Verification

Both steps compare the descriptor before and after as it is parsed, and not as lines. A
registration is its element with its attributes and its children. A `localInspection` is seven
lines, and two of them could change places between two inspections with every line still in
the file, so a comparison of sorted lines would pass a registration that is bound to the wrong
short name. It would also fail on the comment that step 2 asks for beside a pair that keeps
its order.

- Step 1: parsed, the two files are the same, with their elements in the same order, but for
  the place of the two `depends`. Comments and white space are left out of the comparison. Then
  `./gradlew buildPlugin` and `./gradlew verifyPlugin`, and tests that use a registration, for
  CakePHP 5: `ViewVariableTest` for a completion contributor, a type provider and a suppressor,
  `EntityVirtualFieldTest` for the other suppressor, `AssetUsagesTest` and
  `CellReferenceIndexTest` for an index, and `ViewBuilderTemplatePathTest` for a line marker,
  which it reads with `markedTemplates`. They are a sample: they show those registrations at
  work, and not that every one is there. No test reaches a goto declaration handler, a goto
  related provider or a local inspection through its registration.
- Step 2: the whole descriptor is compared, parsed, and not only the extension points that are
  reordered. Each element is compared whole, with its attributes and its children, and
  counted, so that one written twice is seen. Comments are left out. The order of the elements
  is left out in one place only: among the registrations of an extension point that step 2
  puts in order. Everywhere else the order is compared too, so the two actions, which are both
  added first to one group, the three settings pages and the children of each action are held
  to the order they have. That checks every binding, and every order the step says it keeps
  but that of a pair inside a reordered extension point. The tests of step 1 then show a
  sample of the registrations at work.
  Neither shows that an order is kept: for that the check is what step 2 says, the platform's
  source for each extension point, and for each pair that overlaps, a test through what the
  user sees or the order it had. The full suite on the PR is run, and is not that check.

The comparison is a short script over the two versions of the file, run for the PR and not
kept: [Not planned](#not-planned) has no check of the order in CI, and this is not one.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-plugin-xml`.
- The counts are from `main` at 29a18dca. The 55 classes are the registrations of the two
  `extensions`, the settings pages among them, and the two actions.
- The ids of the indexes were gone through with the author before the plan was written, and
  were kept.
- The ids of the settings pages were found while the file was read, and are not part of the
  review. They are here so that they are not lost.
- Changed after a review of the six plans: step 2 took the full suite as the check of the
  order. The goto tests hand the helper a handler it makes itself, so they cannot see which
  handler the IDE asks first. The step says which extension points the suite can see, and what
  the check is for the rest.
- Changed after a second review. The table of step 2 said the suite would see a change of order
  for completions, types and indexes, and that the line marker helper makes its provider. The
  helper takes the registered providers, and no test asserts an order. The table now asks two
  questions of each extension point, and the inspections and suppressors are in it: the
  inspection tests pass an instance, and the two suppressors answer for different inspections.
- Changed after a third review: step 2 compared the file before and after by its sorted lines,
  and said the named tests show every registration is there. Lines can change places between
  two inspections of several lines each, and the tests are a sample. The comparison is of the
  parsed registrations of each extension point, and the tests are said to be a sample.
- Changed after a fourth review: the comparison of step 2 looked only inside the extension
  points it reorders, so the two actions could have changed places unseen. It is of the whole
  descriptor, with the order left out only where the step moves it.

### Session #2

- The two steps are commits of this one branch, for one PR. The branch names in the headings of
  the steps were not used.
- Step 1: done as planned.
- Step 2: the registrations are in order by package and class, but for the pairs below. The
  "Objects and functions" section of `AGENTS.md` says so.
- How the platform puts the answers together was read before a line moved, in the sources of
  IntelliJ 232.8660.185, and for the type providers in the classes of the PHP plugin
  232.8660.205, decompiled:

  | Extension point | How the answers are put together | Read in |
  |---|---|---|
  | `completion.contributor` | All run in order, and the finished list is sorted. The popup can open while they run, and what it showed on top stays there, so the order can show. | `CompletionService.getVariantsFromContributors`, `CompletionProgressIndicator.addItemToLookup`, `BaseCompletionLookupArranger.groupItemsBySorter` and `freezeTopItems` |
  | `gotoDeclarationHandler` | The first with a target wins. | `fromGTDProvidersInner` in `gtdProviders.kt`, `GotoDeclarationUtil.findTargetElementsFromProviders` |
  | `typeProvider4` | The types of all go into one hash set, and a signature is completed by the provider of its key. The order of the set is mostly that of the hashes, but two that collide are in the order they were added. | `PhpTypeInfo.getTypeFromAST`, `PhpIndexImpl.doCompleteType`, `PhpType`, `CollectionFactory.createCaseInsensitiveStringSet` |
  | `fileBasedIndex` | Each is registered and read by its id. The order is free. | `FileBasedIndexDataInitialization.initAssociatedDataForExtensions`, `IndexConfiguration.registerIndex` |
  | `codeInsight.lineMarkerProvider` | The markers of all are shown. Those on one line with one icon are merged in the order of the providers. | `LineMarkersPass.queryProviders` and `mergeLineMarkers`, `MergeableLineMarkerInfo.merge` |
  | `gotoRelatedProvider` | The items are listed in the order given, by group, and the first item for an element is the one kept. | `NavigationUtil.collectRelatedItems` and `getRelatedItemsPopup`, `GotoRelatedItem.equals` |
  | `localInspection` | Each has its own short name and runs on its own, and the problems of all are shown. The order is free. | `InspectionToolRegistrar.registerInspections`, `InspectionProfileImpl`, `LocalInspectionsPass` |
  | `lang.inspectionSuppressor` | One that says yes is enough. The order is free. | `InspectionProfileEntry.getSuppressors` and `isSuppressedFor` |

- These can answer for one element or one line, and sorting would have changed their order. Each
  keeps the order it had, with a comment in the file, so no test was added:
  - `ControllerModelOrTableCompletionContributor` before
    `ControllerComponentCompletionContributor`: both complete `$this->` in a controller.
  - `ViewHelperGotoDeclarationHandler` before `EntityVirtualFieldGotoDeclarationHandler`: both
    answer for `$this->Url` in an entity with `_getUrl()`.
  - `ViewFileLineMarker` before `CellCallLineMarker`: they mark different calls, which can be on
    one line.
  - `ViewToControllerGotoRelatedProvider` before `ElementToUsagesGotoRelatedProvider`: both list
    the usages of an element.
  - `ViewHelperInViewTypeProvider`, `ViewHelperInViewHelperTypeProvider` and
    `AssociatedTableTypeProvider`, in this order. The last two type `$this->Form->Html`. The
    second takes any type with `Helper` in it, so in an app whose namespace has the word, all
    three can answer for `$this->Html`.
- A test that was not kept ran three of the points in the order of step 1 and with every line
  sorted. Sorted, goto declaration on `$this->Url` in the entity went to `_getUrl()` and not to
  `UrlHelper`, an element's controller was listed as a view named `MovieController.php`, and two
  of the signatures of `$this->Form->Html` changed places. So those three orders matter. The
  finished list of completions was the same, and the popup that opens early was read in the
  source and not run, as was the merging of markers.
- Goto declaration goes to the helper for `$this->Url` in an entity, where the accessor is what
  the entity has. It did so before, and is left, since no behaviour changes here.
- The other registrations that change places do not overlap:
  - The goto declaration handlers and the completion contributors of strings each read the
    arguments of methods of their own names.
  - Completion of an entity's fields needs a receiver that is an entity, and completion of
    helpers needs `$this` of a template or of a helper class.
  - `AssetToUsagesGotoRelatedProvider` answers in asset files only.
  - `ConfiguredMemberFieldTypeProvider` gives no type of its own: its `getType` returns null, and it
    completes the signatures of its key alone. `ViewVariableTypeProvider` answers for variables
    and `TableLocatorTypeProvider` for method calls, and the other four for fields.
  - Of the inspections of cells, one reports a class that is missing, and the other a method of
    a class that is there.
- The ids of the settings pages: `getId()` of the instance is not read for these pages.
  `ConfigurableWrapper` stands for each registered page, and its `getId()` and
  `getDisplayName()` give the `id` and the `displayName` of the registration, and ask the
  instance only where there is none. The settings tree, the last page the IDE remembers
  (`SettingsEditor`) and the settings search ask the wrapper. The searchable options the build
  makes have the ids of `plugin.xml` and the name "Data Views". So the three ids and the name
  can become those of `plugin.xml` with no effect. This was read in the platform at 232 only.
  Nothing was changed.
- Verified, for both steps: the comparison of the parsed file finds the two versions the same, as
  [Verification](#verification) says. The script fails on two inspections whose short names
  change places, on two actions or two settings pages that do, and on a registration written
  twice or dropped. `buildPlugin`, `verifyPlugin`, `ktlintCheck` and `check-package-layers.sh`
  pass, as do the five test classes the plan names, for CakePHP 5. After step 2, 18 more classes
  of CakePHP 5 pass, for the completions, the types, the line markers, the goto related
  providers and the inspections. The full suite was left to CI.
