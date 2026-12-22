# Links back from a template another template renders

Status: planned for 1.2.0, in three steps, each on a branch of its own: the way there first
(`render-name-template-path`), then C, then a cache for the variable walk. Option A is done, in
`plugin-controller-slash-names`. Step 2 is on `render-back-links-by-name`, and step 3 on
`cache-variable-walk-sources`. All three are done. See "Implementation Progress".

## Goal

Link a template to the templates whose own `$this->render()` reaches it, so that it gets their
rendering controllers and view variables, and "Go to related" and the toggle action lead back.
[`plugin-controller-slash-names`](plugin-controller-slash-names.md) fixed the way there (goto
declaration, the marker and the inspection), and stopped the way back from linking a template the
call does not reach. It left the missing links as a known limitation. This branch is based on it.

## What happens now

The index sees only the calling file, so it records the name under the calling file's directory. The
right path depends on the controller rendering the caller, which the index can't know.

The readers of the index then drop a link the rendering controller does not make. So a template is no
longer linked to a call that does not reach it, but the one that is reached can still have no link:

| Caller and name | Template reached | Linked now |
|---|---|---|
| The plugin's `Articles/index`, `Sub/viewAll` | The plugin's `Sub/viewAll` | No |
| The app's `Pages/index`, `Blog.Sub/viewAll` | The plugin's `Sub/viewAll` | No |
| The app's `Joint/index`, rendered by the app's and the plugin's `Joint`, `Sub/viewAll` | The app's `Joint/Sub/viewAll`, and the plugin's `Sub/viewAll` | Only the app's, with the app's controller |
| The app's override `plugin/Blog/Articles/index`, `other` | The plugin's `Articles/other` | No, even with no slash: the key keeps `plugin/Blog/` |
| `Shared/outer`, rendered by `Nesting` with `/Shared/outer`, `other` | `Nesting/other` | No. `RelativeRenderLinkTest` pins this one as missing on purpose |

## What is already there

Every option finds candidate callers, then has to check each one against the controllers rendering
it. `plugin-controller-slash-names` added that check, which was option A here:

- `RelativeRender` is a view file's relative `render()` and the template the index links it to.
  `reachesIn` asks `relativePathOf`, which goto declaration uses, whether a controller puts the name
  there.
- `RenderingControllers.Search` and `ContributingSourceWalk` carry these until they reach a class,
  and `ViewFileResolution.directlyReaches` checks one hop. With no known controller, the calling
  file's directory and plugin stand in.

The check can't call `viewCallResolution` from inside the walk. That asks `RenderingControllers` for
the caller's controllers, so two templates rendering each other would recurse without end.

`reachesIn` also requires the controller's directory to be the calling file's. That holds for every
link the index can give today, and an option that finds callers outside the directory has to lift it.

## Options

### A. Check only

Done in `plugin-controller-slash-names`. It removed the wrong links and added no missing one.

### B. Record both paths

For a name with a slash in a template one directory deep, record the templates root as well as the
calling file's directory. The existing check chooses between them.

- Fixes the first three rows. The key is also a natural place to drop the override directory, which
  fixes the fourth.
- Leaves the last row, since neither path is under the rendering controller's directory.
- Lookups stay as they are: one key for each template. The version goes up, and entries grow only for
  slash names, which are rare.
- Every app template with such a name becomes a candidate for a template at the root, and is
  then rejected by the check. `ContributingSourceWalk` stops after 15 lookups, so candidates should be
  rejected before they count where the prefix alone decides it.

### C. Record the name as written

Record a view file's relative `render()` under its own name (`Sub/viewAll`, `other`), in a key space
apart from the paths. A template looks up each ending of its key: `Articles/Sub/viewAll` looks up
itself, `Sub/viewAll` and `viewAll`. What is left in front is the directory the controller must have,
and nothing in front means the root rule.

- Fixes every row, including the one `RelativeRenderLinkTest` leaves for "when the reverse direction
  is done", and a relative `render()` in an element, which has no directory of its own.
- The index stops guessing a directory, so it can't record a wrong one.
- Two or three lookups for each template instead of one. A common name such as `index` brings in every
  template that renders it, but only `render()` calls in view files are recorded this way.
- The largest change. `relativeRenderOf` and the consumers move to the new lookup together, and
  `reachesIn` stops requiring the calling file's directory.
- Goto declaration still starts from the calling file's directory, so for the last row the way back
  would be right while the way there is not. `viewCallResolution` would need the same directory rule.

### D. Decide while indexing, from the calling file

Apply the root rule when the caller is a plugin's template, or the name has a prefix, and the caller
is one directory deep.

- Fixes the first two rows.
- Guesses that a plugin's template is rendered by the plugin's controller of the same name. The third
  row shows where that fails: an app template a plugin's controller falls back to. A plugin template
  an app controller renders fails too.
- The check drops the links it guesses wrong, so the cost of a wrong guess is a link still missing.

### E. Search the existing keys

Leave the index alone. For `Sub/viewAll`, look up `Name/Sub/viewAll` for each controller name, or
scan all keys for that ending.

- Fixes the first three rows with no rebuild.
- Costs a lookup for each controller, or a scan of every key, for each step of a walk. Both grow with
  the project, for a rare call.
- The last two rows stay, since the key still has the calling file's directory in it.

### Compared

| | Plugin slash names | Shared template | Override caller | Caller outside the directory | Index |
|---|---|---|---|---|---|
| A (done) | No | No | No | No | Unchanged |
| B | Yes | Yes | Yes | No | Version, one more key |
| C | Yes | Yes | Yes | Yes | Version, new keys |
| D | Yes | No | If normalized | No | Version |
| E | Yes | Yes | No | No | Unchanged |

## Recommendation

Three steps: the way there first, then C for the way back, then a cache for the variable walk.

CakePHP puts a view file's relative `render()` under the template path of the controller rendering
it, never under the calling file's directory. The index and `relativePathOf` both use the calling
file's directory in its place. That is right only when the caller is in its controller's own
directory, and every row of the first table is a case where it is not.

### 1. Look the name up under the controller's template path

On a branch of its own. The index changes only for CakePHP 3's older setter.

- `Renderer` carries the template path its action renders the calling file under, as a
  `TemplatePath`: see "The template path as a type" below. The path belongs to the action and not
  to the class, so a class that renders the file from two actions under two paths gives two
  renderers. `viewCallResolution` builds its contexts from that instead of `calling.directory`,
  and `relativePathOf` puts the name under the context's path.
- Every reader goes by that one path: the lookup of the name, `RenderingControllers`,
  `directlyReaches` behind "Go to related" and the toggle action, and the variable walk. They differ
  only for an unknown path. The first three reject it, as they reject every class that overrides its
  path now, and the variable walk keeps its lenient answer.
- Corrects goto declaration and the missing view file inspection for a caller outside its
  controller's directory. A relative `render()` in an element, which `viewCallResolution` gives
  nothing for now, can be looked up the same way.
- `reachesIn` stops requiring the calling file's directory, which C would otherwise have to lift.
  The links stay as they are until step 2, since the index key still has the calling file's
  directory in it.
- The data view directory still goes between the template path, or the root rule, and the name, before
  a `..` is resolved: `../../Gadgets/view_all` in `Movie/json/index` is `Gadgets/view_all`. The data
  view tests of `TemplateNamePathPartsTest` cover it, and stay in this step.
  `TemplateKey.dataViewKey` puts it there for both, as
  [`data-view-slash-names`](data-view-slash-names.md) left it: for a key under a path it joins the
  path, the directory, and what was written after the path, and resolves the `..` only then.
  `Movie/`, `json` and `../../Gadgets/view_all` make `Movie/json/../../Gadgets/view_all`, which
  is `Gadgets/view_all`. So `relativePathOf` calls it where it joins the calling file's directory
  now, and `directoryOf` goes. The calling file is then needed only for the data view directory it
  is in, which is all `RelativeRender` keeps of it. On CakePHP 2 the root rule takes no data view
  directory, as now.
- The `dataViewKey` this branch had before `main` was merged put the directory before the last
  part of a resolved key when the name has no plugin prefix, which would give
  `Gadgets/json/view_all` here, as a review of this plan pointed out.
- It comes first because C makes more of these callers. Once the plugin's `Sub/viewAll` knows
  `Articles` renders it, a `render('other')` in it is `Articles/other`, not `Sub/other`.

A throwaway test on CakePHP 5 showed the wrong results, with `Shared/outer` rendered by `Nesting`
and calling `render('other')`:

| Files | Inspection | Goto declaration |
|---|---|---|
| `Nesting/other` only | Reports `Shared/other.php` as not found | Nothing |
| `Nesting/other` and `Shared/other` | Nothing | `Shared/other`, which CakePHP does not render |
| `render('other')` in an element `Shared/index` includes, with `Shared/other` | Nothing | Nothing |

The first row is a wrong report from an inspection that is new in 1.2.0. The step starts by keeping
these as tests.

A literal template path loses links that are right, since `reachesByRelativeRender` rejects every
class that overrides its path. A throwaway test on CakePHP 5 showed it, with `Reports::summary()`
calling `setTemplatePath('Shared')` and `set('total', 42)`, and `Shared/summary` calling
`render('other')`. CakePHP renders `Shared/other`, which a review of this plan pointed out has no
controller:

| Asked of `Shared/other` | Now |
|---|---|
| Rendering controllers | None |
| "Go to related" | Nothing |
| The toggle action | Nothing |
| Completion of variables | Offers `$total` |

The variable walk links the template and the other readers do not. With the path on `Renderer`,
all four give `Reports`.

#### The template path as a type

The path is a `TemplatePath` and not a string. It is spelled two ways now, as written (`Shared`)
in `TemplateContext.templatePaths` and with a trailing slash (`Shared/`) in `defaultPath`. The
type holds the one and gives the other:

- **`Known`** has the path as written. It gives the directory a relative name goes under, and says
  whether it is the controller's name, which is the comparison of the root rule.
- **`Unreadable`** is a path that is set and can't be read. It is a case of its own and not a
  null, so each reader says what it does with it: the first three reject it, and the variable
  walk keeps its lenient answer.

The directory of the class is a `Known` path like a literal one. No reader tells the two apart,
so the type has no third case for it.

A `TemplateContext` is made from a `Renderer` in one place. `viewCallResolution` and
`reachesFromOwnPath` each build one by hand now. `unresolvedTemplateKeysOf` already compares the
path with the controller's name, so with the controller's path in the context the root rule table
below should come out right with no rule of its own. Its tests still come first.

`ViewPathPrefix` in the indexer wraps the same path, and `TemplateContext` and
`TemplateAnchor.UnderPath` keep it as a string. Moving those to `TemplatePath` is not part of
this plan.

#### The path stays with the action

Two actions of one class can render the same file under different paths, and a view file's
`render()` then reaches a different template for each. A review of this plan pointed out that a
check by class would mix them, and a throwaway test on CakePHP 5 showed that the variable walk does
so now. `Reports::one()` sets the path to `Shared` and `$fromOne`, `Reports::two()` sets the path to
`Nesting` and `$fromTwo`, both render `/Shared/summary`, and it calls `render('other')`:

| Template | Variables offered now | CakePHP |
|---|---|---|
| `Shared/other` | `$fromOne` and `$fromTwo` | `$fromOne` |
| `Nesting/other` | None | `$fromTwo` |

So the check is made for the reference that ends a walk, and not for its class:

- **The path is read for the reference**, from the action it is in, by the rule the indexer has for
  a `render()` in a class: the setters before it in the same action, from the
  `TemplatePathSetter` records of [`cake2-view-path`](cake2-view-path.md). The paths set outside
  the action are settled by the assumption tests written for this plan: `initialize()` and
  `beforeFilter()` apply to every action, as does the `$viewPath` property on CakePHP 2.
- **On CakePHP 2 the path set in an action is a `$this->viewPath` assignment.**
  [`cake2-view-path`](cake2-view-path.md) has landed, and collects it with the
  `setTemplatePath()` calls as one kind of record, in `CakeController.kt` and in the indexer. The
  reading here takes the records and does not pick the assignment out itself. The index then has
  an action's templates under its `viewPath`, so a view file under that path leads back to the
  action. The collectors take the assignment on CakePHP 2 only.
- **On CakePHP 3 a `viewPath` is a path that can't be read**, assigned or declared. It is a
  deprecated leftover there, and a class's path does not tell CakePHP 3 from a later version, so
  reading it would need the major version from the settings. `overridesTemplatePath` already
  takes it that way on every version: the first three readers reject the class, and the variable
  walk keeps its lenient answer. Its `TemplatePath` is `Unreadable`.
- **CakePHP 3's older setter is a path too.** `viewBuilder()->templatePath('Shared')` moves a view
  file's relative `render()` as `setTemplatePath()` does
  (`testRelativeRenderFromTemplateFollowsOlderTemplatePathSetter`). The two collectors take the
  call when it has an argument, as one more record, on every version and with no check of the
  version. Only CakePHP 3's `ViewBuilder` has the method, so the call is in no code that runs on
  another. See "The older setter" below.
- **`ContributingSourceWalk`** already adds the action of the reference it stops at. `rendersReach`
  asks the class, and asks the reference instead. So `Shared/other` gets `one()` and not `two()`.
- **`RenderingControllers.Search`** checks each reference with its own path. A class is given when
  any of its references reaches the template, and `relativeOwners` has the path in its key.
- **The lookup of the name** gets a context for each renderer, so `other` in `Shared/summary` goes
  to `Shared/other` and to `Nesting/other`. Each is reached by one of the actions.

The second row gets its link in step 2, since the index has the call under `Shared/other` until
then. Step 1 takes `$fromTwo` away from the first.

The root rule goes wrong the same way, in both directions, since it compares the calling file's
directory with the controller's name where CakePHP compares the template path. A review of
[`normalize-view-index-keys`](normalize-view-index-keys.md) found the first of these, and a throwaway
test on CakePHP 5 showed all three. The paths are under the templates directory of the plugin `Blog`:

| Controller and caller | Name | Looked up now | CakePHP |
|---|---|---|---|
| `Nesting`, `Deep/Shared/outer` | `Blog.../Gadgets/view_all` | `Deep/Gadgets/view_all` | Above the templates directory, so it fails |
| `Nesting`, `Deep/Shared/outer` | `Blog.Sub/viewAll` | `Deep/Shared/Sub/viewAll` | `Sub/viewAll` |
| `Admin/Nesting`, `Nesting/index` | `Blog.Sub/viewAll` | `Sub/viewAll` | `Admin/Nesting/Sub/viewAll` |

In the last row the calling file's directory happens to be the controller's name, and the template
path is not. None of the three gives a wrong link back, as `reachesIn` requires the calling file's
directory to be the controller's. Lifting that in this step must not bring one in.

#### Paths set for the whole class

A path set in `initialize()` or `beforeFilter()`, or declared as `$viewPath` on CakePHP 2, applies to
every action. No reader of a class takes them: the index and the lookup from a class read
the path set in the action only, and [`cake2-view-path`](cake2-view-path.md) leaves
`beforeFilter()` and the declared property out of scope. A review of this plan pointed out that
`Renderer` would then have them as unknown on CakePHP 2, though the assumption tests show both move
a calling template's `render()`. So step 1 reads them itself, for the path of a `Renderer` only:

- **The path is the last one set, in the order the code runs.** That order is the declared
  `$viewPath` on CakePHP 2, then `initialize()`, then `beforeFilter()`, then the action, up to the
  reference when it is a `render()`. The records of each are put end to end, and the last one is
  the path. With none, it is the directory of the class. So a path in the action wins over one in
  `beforeFilter()`, which wins over one in `initialize()`, which wins over the declared property,
  and no order of precedence is kept apart from that. The assumption tests pin it:
  `testRelativeRenderFromTemplateFollowsActionOverBeforeFilter`,
  `testRelativeRenderFromTemplateFollowsBeforeFilterOverInitialize` and
  `testRelativeRenderFromTemplateFollowsBeforeFilterOverDeclaredViewPathProperty`.
- **Each method is read as an action is**, by the collector of `CakeController.kt`:
  `setTemplatePath()` and CakePHP 3's older setter, and `$this->viewPath` on CakePHP 2. The
  declared property is read from its default value. As in an action, branches are not followed.
- **A hook is the one PHP runs**: the `beforeFilter()` or `initialize()` of the nearest class that
  has one, going up through the parents inside the project. A parent's hook runs only where that
  one calls it, so the parent's records go in the place of the `parent::` call, by the same rule.
  A review of this plan pointed out that taking the nearest class that sets a path would get these
  wrong, and the assumption tests pin them for `beforeFilter()`:

  | The child's hook | Path | Test |
  |---|---|---|
  | Does not call the parent's, and sets none | None from the hook, whatever the parent's sets | `testRelativeRenderFromTemplateIgnoresParentBeforeFilterTheChildDoesNotCall` |
  | Calls the parent's, and sets none | The parent's | `testRelativeRenderFromTemplateFollowsParentBeforeFilterTheChildCalls` |
  | Sets one, then calls the parent's, which sets one | The parent's | `testRelativeRenderFromTemplateFollowsParentBeforeFilterCalledAfterTheChildSetsThePath` |

  A path set after the parent call, or with no parent call, is the child's, which is the single
  class the earlier tests have. `initialize()` is overridden the same way and is read the same way,
  with no test of its own. A `parent::` call in a branch is taken as made, as branches are not
  followed.
- **The declared property is the nearest class's**, as PHP has it. The order above holds across
  classes: a parent's `beforeFilter()` wins over a property the child declares
  (`testRelativeRenderFromTemplateFollowsParentBeforeFilterOverDeclaredViewPathProperty`).
- **Anything else is unknown**: a value that can't be read in any of them, and a path set in a
  method that is none of them, such as `beforeRender()`. `overridesTemplatePath` rejects those
  now, and they stay rejected.

One function gives the `TemplatePath` of an action from these, next to the collector it uses, and
`Renderer` is its only caller in this plan.

The index does not change for them. An action's own template, and a `render()` of a name with no
leading slash, stay under the directory of the class when the path is set for the whole class. So
a view file under such a path leads back to its action only when the class names it with a leading
slash, as the assumption tests do. Reading these paths for the index and the lookup from a class is
the change `cake2-view-path` names in its "Out of scope", for every version, and the function
above is what it would call.

#### The older setter

`overridesTemplatePath` knows `templatePath()` with an argument, and nothing else reads it as a
path. After `templatePath('Gadgets')` the indexer keys a class's own `render()` and its action's
default template under the directory of the class, and the lookup from the class looks there too.
A review of this plan pointed out that adding the name to `viewBuilderMethods` would not be
enough, since the readers picked `setTemplatePath` out by name.

With the records of `cake2-view-path` they do not. The call is added to the collector in
`CakeController.kt` and to the one in the indexer, and every reader of a path follows: the paths
of a `render()` and a `setTemplate()`, the `TEMPLATE_PATH` entry of an action's default template,
`actionTemplateKeys`, the markers, goto declaration and the inspection. Both directions change in
the one step, so they agree.

Three places are left that go by the name, from reading the code:

- `TemplateGotoDeclarationHandler` and `KnownTemplateValues` read the path argument itself, and
  take the older name beside `setTemplatePath`.
- `VIEW_BUILDER_SETTERS` in `MissingViewFile.kt` has `templatePath`, so the inspection skips a
  class that calls it. The name moves from there to `TEMPLATE_PATH_SETTERS`, so the class is
  skipped only for a setter that is not read, as for `setTemplatePath()`.

The version of the index goes up for this. A test comes first of what the inspection reports for
`render('view_all')` after `templatePath('Gadgets')` when only `Gadgets/view_all` exists.

Tests on CakePHP 3, after `templatePath('Gadgets')` in the action: goto declaration on `view_all`
gives `Gadgets/view_all`, and the inspection reports nothing. In the index, `render('view_all')`
links back from `Gadgets/view_all` and not from the template in the directory of the class, and an
action with no `render()` links back from its default template under `Gadgets`, with the marker
and the toggle action going there.

### 2. C, for the links back

After [`normalize-view-index-keys`](normalize-view-index-keys.md) and
[`data-view-slash-names`](data-view-slash-names.md). A name key needs the same handling of `..`,
double slashes and data view directories as a path key, so it is easier once they have settled it.

C closes every row, and with step 1 done it no longer has to change the lookup of the name. It
needs these guards:

- **A template path that can't be read is lenient only beside the template.** The variable walk
  accepts a class whose path is unknown, and the directory in the key keeps that narrow today. With
  a name key it would give that class's variables to every template ending in the name. So the
  lenient answer is kept only for a caller in the directory the template needs. A literal path is
  compared, by step 1: `setTemplatePath('Shared')` gives its variables to `Shared/other`, and not
  to `Nesting/other` or `Articles/other`.
- **A candidate is decided before it enters the variable walk.** `ContributingSourceWalk` spends
  one of its 15 lookups on each step, and learns whether a caller's controller reaches the template
  only when it comes to the class. So a caller that is rejected has been paid for by then, and
  fifteen of them leave the real caller past the budget, without its `set()` source or its
  controller's actions. A review of this plan pointed this out. A caller found by a name key is
  queued only when a controller rendering it puts the name at the template, by the path of step 1,
  or when nothing renders it and its own directory stands in. `RenderingControllers.renderers`
  answers that from its cache for each view file, within its own limit of 200 files. The walk can
  call it, where `RenderingControllers` calling itself would recurse. The check at the class stays,
  since it chooses among a caller's controllers.
- **The relative calls followed have a limit of their own**, so a common name such as `index` can't
  use up the one for including files. Callers in the directory the template needs are checked
  first. The calling file's path is known before its PSI is opened, and an entry whose plugin prefix
  does not fit is dropped without opening the file.

#### Names with `..`

A template's key never ends with a name such as `../Gadgets/view_all`, so the rules above need a
change for a name with `..`:

- **The key is the part after the last `..`**, here `Gadgets/view_all`, with `.` and empty parts
  dropped. `endOf` in `ViewFile.kt` gives it.
- **What is left in front does not give the controller's directory.** With `../Gadgets/view_all` in
  `Movie/index`, nothing is left in front of `Gadgets/view_all`, but the name goes through `Movie/`
  and not by the root rule. The check goes forward instead: the full name is put under the
  controller's template path by `relativePathOf`, resolved, and compared with the template's key. So
  the entry keeps the name as written, for every relative `render()` in a view file and not only
  for these. `ViewReferenceData` gets a field for it.
- **There is no directory the template needs**, which two of the guards go by. These callers are
  checked after the others, and a template path that can't be read never gets the lenient answer.

On CakePHP 2 a name that starts with a dot and has a slash is at the templates root whatever renders
the caller. It keeps its path key, and gets no name key.

This closes a link that [`normalize-view-index-keys`](normalize-view-index-keys.md) leaves missing.
`render('Blog.../Gadgets/view_all')` in `Movie/json/index` renders the plugin's `Gadgets/view_all`,
and the index has it under `Movie/Gadgets/view_all`.

#### What it simplifies

C also lets `relativeRenderOf` stop reading the name back out of the call's PSI at every hop. The
entry says that it is a relative `render()` and has the name as written, so a `RelativeRender` is
made from the entry alone, a name with `..` included.

B, D and E are dropped. B is left only if callers outside the controller's directory are not worth
supporting, and step 1 supports them on the way there already.

### 3. Cache the sources of the variable walk

Nothing caches the result of a walk, and every lookup builds a new `ContributingSourceWalk`.
Checked by reading the callers:

- `ViewVariableTypeProvider.complete` runs one for each variable whose type is asked for.
- `UndefinedViewVariableInspectionSuppressor` runs one, through `variableExistsInViewPath`, for each
  variable PhpStorm would report as undefined.
- Completion runs one for each popup, through `lookupVariablesFromViewPathInSmartReadAction`.

So the extra name lookups of C are repeated for each variable of a template. This step keeps the
sources of a walk for each view file:

- `forEachContributingSource` reads them from a cache keyed by the view file, with the trackers
  `RenderingControllers` uses for its cache. Every caller goes through it, so none of them changes.
- Only the list of sources is kept. The variables and their types are still read from each source
  on every lookup, so the guard against recursion in `lookupVariableTypeFromViewPathInSmartReadAction`
  stays as it is.
- A source holds a file and an offset in it. An edit to a PHP file drops the cache, which is what
  keeps the offsets right, and a test should cover an edit above the `render()` call.

It does not depend on C, and the walk is repeated for each variable today. It is third because C is
what makes the walk dearer, but it can go ahead of step 2 if the walk turns out to cost enough
already. Neither has been measured.

## Tests to plan for

These assumption tests already exist in `ViewToViewResolutionTest`:

- `testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot`
- `testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot`
- `testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot`
- `testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory`
- `testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory`
- `testRenderFromElementResolvesInControllerDirectory`

Written for this plan, and passing on every version they apply to. Each has a row in the catalogue
of `src/test/php/README.md`. None gave an unexpected result:

| Behavior | Test method | Versions |
|---|---|---|
| A relative `render()` in the app's override of a plugin's template is in the plugin | `testRelativeRenderFromAppOverrideOfPluginTemplateResolvesInThePlugin` | Same |
| A name with a slash in a plugin's template, after its controller sets the template path, is under that path | `testRenderNameWithSlashFromPluginTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin` | Same |
| The same under a routing prefix is under the prefixed path | `testRenderNameWithSlashFromPluginTemplateUnderRoutingPrefixIsUnderThePrefixedPath` | 3, 4, 5, 6 |
| `render('Probe.Sub/viewAll')` in `Nesting/prefixedrendersub`, rendered by `Admin/Nesting`, is the plugin's `Admin/Nesting/Sub/viewAll` | `testPrefixedRenderNameWithSlashFromTemplateOutsideThePrefixedControllerDirectoryIsUnderThePrefixedPath` | 3, 4, 5, 6 |
| A variable set in the calling template reaches a template at the plugin's templates root | `testVariableSetInTemplateBeforeRenderReachesTemplateAtThePluginTemplatesRoot` | Same |
| A relative `render()` follows a path set in `initialize()` | `testRelativeRenderFromTemplateFollowsTemplatePathSetInInitialize` | 3, 4, 5, 6 |
| And in `beforeFilter()` | `testRelativeRenderFromTemplateFollowsTemplatePathSetInBeforeFilter` | Same |
| And a `$viewPath` property the controller declares | `testRelativeRenderFromTemplateFollowsDeclaredViewPathProperty` | 2, 3 |
| And `$this->viewPath` assigned in the action | `testRelativeRenderFromTemplateFollowsViewPathPropertyAssignedInAction` | 3 |
| Two actions that render one template under different paths each reach their own | `testRelativeRenderFromOneTemplateFollowsTheTemplatePathOfEachAction` | Same |
| A path set in `beforeFilter()` wins over one set in `initialize()` | `testRelativeRenderFromTemplateFollowsBeforeFilterOverInitialize` | 3, 4, 5, 6 |
| A `viewPath` set in `beforeFilter()` wins over a declared `$viewPath`, the parent's `beforeFilter()` too | `testRelativeRenderFromTemplateFollowsBeforeFilterOverDeclaredViewPathProperty`, `testRelativeRenderFromTemplateFollowsParentBeforeFilterOverDeclaredViewPathProperty` | 2 |
| A path set in the action wins over all of them | `testRelativeRenderFromTemplateFollowsActionOverBeforeFilter` | Same |
| A parent's `beforeFilter()` sets the path only when the child's calls it, and wins when it is called after the child sets one | `testRelativeRenderFromTemplateIgnoresParentBeforeFilterTheChildDoesNotCall`, `testRelativeRenderFromTemplateFollowsParentBeforeFilterTheChildCalls`, `testRelativeRenderFromTemplateFollowsParentBeforeFilterCalledAfterTheChildSetsThePath` | Same |

What they settle for the plan:

- **The last row of the root rule table in step 1 holds.** It had been read from `View.php` only.
- **A path set in `initialize()` or `beforeFilter()` applies to every action** of the class, so
  `Renderer` reads those as well as the action. On CakePHP 2 there is no `initialize()`, and the path
  is `$this->viewPath`.
- **CakePHP 3 still reads `$viewPath`**, declared or assigned, though it raises a deprecation. The
  plan does not follow it there: the property counts as a literal path on 2 only, and as a path
  that can't be read on 3. The two tests stay as the record of what 3 does.
- **A routing prefix adds no directory on CakePHP 2**, so the two prefix rows are not tested there.

For step 1, in the plugin: goto declaration and the inspection for `other` in `Shared/outer` when
`Nesting` renders it, and for a relative `render()` in an element. Also for each row of the root rule
table, with no link back from the template that is looked up now.

Also for step 1, the literal template path: `Shared/other` gets `Reports` as its controller, leads
back by "Go to related" and the toggle action, and still gets `$total`. A path that can't be read
gives no controller, as now. `test setTemplatePath in the action carries no relative hop` and its
`initialize()` form in `RelativeRenderLinkTest` keep passing, since the template they ask about is
not the one the path leads to.

For the older setter in step 1, on CakePHP 3: with `templatePath('Shared')` in the action,
`Shared/other` gets the controller, leads back by "Go to related" and the toggle action, and goto
declaration on `other` in the calling template gives `Shared/other`.

For the paths of the whole class in step 1, on CakePHP 2: a controller sets `$this->viewPath =
'Shared'` in `beforeFilter()`, its action renders `/Nesting/pathed`, and that template calls
`render('other')`. Step 1 does not change the index for it, which has that call under
`Nesting/other`, as a review of this plan pointed out. So the test is in two parts:

- In step 1, the way there: goto declaration on `other` gives `Shared/other` and not
  `Nesting/other`, and the inspection reports `other` when only `Nesting/other` exists.
  `Nesting/other` gets no controller and no variable of the action, since the path it is indexed
  under is not the one the controller renders it by.
- In step 2, the way back: `Shared/other` gets the controller, leads back by "Go to related" and
  the toggle action, and gets the action's variable.

The way back can be tested in step 1 where the calling file is already under the path, as for the
literal path above: the action renders `/Shared/summary`, which calls `render('other')`, and
`Shared/other` gets the controller and the variable.

The same with `public $viewPath = 'Shared'` in place of `beforeFilter()`. Then one test each of the
way there, in step 1, for:

- a parent class that sets the path in `beforeFilter()`, and one that declares it;
- a parent's `beforeFilter()` winning over a property the child declares;
- each row of the table of hooks in step 1: a child's `beforeFilter()` that does not call the
  parent's, one that calls it, and one that sets a path and then calls it;
- a `viewPath` in the action winning over both;
- `beforeFilter()` winning over the declared property;
- a `viewPath` in `beforeFilter()` whose value can't be read, and one set in `beforeRender()`,
  each giving no target.

On CakePHP 5, the first test with `setTemplatePath('Shared')` in `initialize()` and in
`beforeFilter()`, `beforeFilter()` winning over `initialize()`, and a child's `initialize()` that
does not call the parent's.

For the two actions in step 1: `Shared/other` gets `$fromOne` and not `$fromTwo`, has `Reports` as
its controller, and goto declaration on `other` in `Shared/summary` gives both templates. In step 2,
`Nesting/other` gets `$fromTwo` and not `$fromOne`.

For step 2, in the plugin, one test for each row of the first table, checking the linked files, the
controllers and the view variables of the template reached. `PluginControllerSlashNameTest` already
covers the templates that are not reached, and has to keep passing, as do the decoy tests of
`RelativeRenderLinkTest`. Two templates that render each other should also be covered, and so should
the literal template path above: `Shared/other` gets the variables and the controller, and
`Nesting/other` gets neither.

For the budget in step 2: more than fifteen callers of `render('other')` in the directory the
template needs, each rendered only by another controller, and the real caller written last. The
template gets the real caller's `set()` variable and its action's variable. The test has to fail
before the change, so the order the index gives the callers in is checked when it is written.
`test the template actually reached does not learn the calling file` turns around with C.

For names with `..` in step 2: `Blog.../Gadgets/view_all` in `Movie/json/index` links back from the
plugin's `Gadgets/view_all`, and the same call in `Movie/index` does not, since CakePHP looks above the
plugin's templates directory. `../Gadgets/view_all` in `Movie/index` still links back from the app's
`Gadgets/view_all`. `testPrefixedRenderNameWithParentDirectoryFromTemplate` and
`testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir` pin the first two. They come with
`normalize-view-index-keys`.

For step 3, in the plugin: a variable set in an action is still found after the action is edited,
and a `set()` in a calling template is still read from the right place after an edit above its
`render()` call.

## Decisions

- **All three steps are in 1.2.0**, which waits for them. Their changelog entries go under 1.2.0.
- **Step 1 goes first.** A throwaway test showed the wrong report it fixes, in an inspection that
  is new in 1.2.0.
- **Step 2 follows** [`normalize-view-index-keys`](normalize-view-index-keys.md) and
  [`data-view-slash-names`](data-view-slash-names.md), which settle how a key is normalized.
- **Every reader is checked against a literal template path**, in step 1, and not the variable walk
  alone. CakePHP follows the path: `testRelativeRenderFromTemplateFollowsOverriddenTemplatePath` pins
  that a view file's `render('other')` is under the path the controller set.
- **CakePHP 3's older `templatePath()` setter is read as a path**, in step 1, by adding it to the
  two collectors of [`cake2-view-path`](cake2-view-path.md). No version is checked for it.
- **The template path is kept with the action**, through the walk back, and not with the class.
- **The template path is a `TemplatePath`**, with a case for a path that can't be read, and none
  for the directory of the class.
- **The path of an action is the last one set in the order the code runs**, across the declared
  property, the hooks and the action.
- **The entry of a name key keeps the name as written**, so the check of step 2 does not open the
  call.
- **Step 1 reads the paths set for the whole class itself**, in `beforeFilter()`, `initialize()` and
  the declared `$viewPath`, for `Renderer` only. The index and the lookup from a class do not take
  them in this plan.
- **`viewPath` is read on CakePHP 2 only**, through the records of
  [`cake2-view-path`](cake2-view-path.md), which landed first and leaves CakePHP 3 out too.
- **A caller found by a name key is decided before the variable walk queues it**, so the 15 lookups
  go to callers that reach the template.
- **The variable walk runs for each variable**, so step 3 caches its sources.

## Implementation Progress

### Session #1

Step 1, on `render-name-template-path`, as planned. `RenderNameTemplatePathTest` has its tests on
every version. What the plan did not settle:

- **A path set in a branch does not hide the others.** With `if ($ajax) { setTemplatePath('A'); }` in
  an action, taking the last path set would look for a `render('other')` in the action's default
  template under `A`, and report it as missing there. So `templatePathCandidatesAt` puts the
  property, the hooks and the action in the order they run, and gives the paths back to the last one
  outside a branch, with the directory of the class when all are in one. `templatePathsOf` takes
  those that put the name the class gives at the template. A name with a leading slash fits any path,
  and takes them all. A review of the first version, which kept only the last path of the hooks,
  pointed out that they need this as much as the action does.
- **A path set in a method that is neither a hook nor an action is unknown**, and so is one an action
  sets for a `render()` in a private method, since nothing says which action calls it.
- **A setter of another object is not the view's.** Any other call of a setter's name is taken as a path
  that can't be read, unless its receiver is another object's view builder, such as a mailer's, or
  an object of another class. A receiver of no known class may be the view builder. A review
  pointed out that a mailer's `setTemplatePath()` made every path of the class unreadable.
- **A layout does not say which path it renders under**, so the renderers of what it includes have an
  unreadable path. That keeps every controller of the project from being opened to read it, and
  a relative `render()` in such an element gave nothing before either.
- **A cell's template is under the cell's path**, also for the controllers of the view that calls the
  cell, which are among its renderers for their helpers.
- **The inspection reports nothing when one renderer's path can't be read**, as the file may be
  there. Goto declaration still goes to what the others reach.
- **A `$viewPath` declared as `null` on CakePHP 2** sets no path.
- A hook in a trait is not read.

### Session #2

Step 2, on `render-back-links-by-name`, as planned. `RenderBackLinksTest` has its tests on every
version, and `RelativeRenderLinkTest`'s test of the missing link is turned around. In detail:

- The key is `render:` and the end of the name, from `relativeRenderKey`. The entry has the name as
  written, so `relativeRenderOf` no longer reads the call.
- Each name of a call is an entry of its own, so a `RelativeRender` has one name.
- A call is taken in the plugin of the controller rendering the caller, and not of the calling file,
  in the check of one hop too. The app's `Joint/index` needs this to reach the plugin's
  `Sub/viewAll`.
- An element or a layout nothing is known to render has no directory to stand in, so its relative
  `render()` is linked nowhere, as goto declaration goes nowhere from it.
- Every candidate is checked, those beside the template first and those with a `..` last. The first
  version stopped at 100 candidates, and a review pointed out that a common name could fill those
  with callers that don't reach the template. `RenderingControllers` can't check a caller before
  following it, so there the relative calls have a limit of 2,000, apart from the 200 for the files
  that include the template. A test with 250 such callers fails without either change.
- A call is checked, or counted against the limit, before its file is opened. A review pointed out
  that the limit came after every file had been opened. Past it, the search also stopped before
  following any caller, even one beside the template. Now it follows those within the limit.
- With the check before the walk's queue taken out, the test of the 15 lookups fails: twenty callers
  that do not reach the template leave it with no variable.
- On CakePHP 2 a name that starts with a dot keeps its path key, so the `..` tests differ there.

### Session #3

Step 3, on `cache-variable-walk-sources`. `ViewVariableSourcesCacheTest` has its tests on every version.

- `ViewFileCache` is the cache `RenderingControllers` had, now shared with the variable walk.
- The trackers of `RenderingControllers` were not enough. They follow saved files, and the variable
  index follows unsaved edits too, so the offsets of the sources were wrong while a file was being
  edited. The walk's cache also has the PSI modification tracker for PHP. Without it, three of the
  four tests fail.
- The controllers rendering a caller still come from saved files, as before.
- Measured with a throwaway test on CakePHP 5, for a template ten others render: a lookup of a variable
  that is not there took about 3.7 ms without the cache, and 0.09 ms with it.
