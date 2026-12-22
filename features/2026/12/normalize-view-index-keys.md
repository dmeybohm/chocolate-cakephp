# Normalize the paths of the view file index

## Goal

Link a template back to the code that names it when the name has `..`, `.` or a double slash, as in
`setTemplate('../Gadgets/view_all')`.

It builds on [`unify-template-lookup`](unify-template-lookup.md), which has merged, as have the two
plans after it in the list below.

## What CakePHP does

Pinned by the assumption tests of step 1.

- **3 to 6** join the name to the template path and let the file system resolve it.
  `render('../Gadgets/view_all')` in `Widgets` is `Widgets/../Gadgets/view_all`, and
  `render('../view_all')` under the path `Gadgets/Sub` is `Gadgets/view_all`. `'./view_all'` is
  `Widgets/view_all`. A name with `..` or `.` has a slash, so it is not underscored.
- **2** does not join a name that starts with a dot and has a slash. It drops the first three
  characters and looks from the templates root, whatever the template path is. So
  `'../Gadgets/view_all'` is `Gadgets/view_all` under any path, `'../view_all'` under `Gadgets/Sub`
  is `view_all` at the root, and `'./view_all'` is `iew_all` at the root.
- **A double slash** is one slash on every version: `'Sub//viewAll'` is `Widgets/Sub/viewAll`.
- **Leaving the templates directory** fails on 3 to 6 with `InvalidArgumentException`
  (`_checkFilePath()`). 2 has no check and renders the file.
- **Elements and layouts** are joined to their own directory, so `element('../Gadgets/view_all')`
  renders the template `Gadgets/view_all` on every version. The check differs by version: an element
  is not checked on 2 and 3, and a layout on 3 has to stay within the layout directory, so the
  layout `'../Gadgets/view_all'` fails there.
- **A `..` through a directory that does not exist** fails on Linux, though the path it comes to is
  a template: `'../Gadgets/view_all'` under the path `Nowhere`. The file system decides this, not
  CakePHP, so it does not fail on Windows.

## What the plugin does

- **The index** keys a name as written. `setTemplate('../Gadgets/view_all')` in `Widgets` is
  `Widgets/../Gadgets/view_all`, and the template's own key is `Gadgets/view_all`, so the template
  has no link back and gets no view variables from there.
- **Double slashes** are dropped by `joinViewPath` when a template path is joined to a name.
  `setTemplate('Sub//viewAll')` with no path set keeps them.
- **The lookup of files**, for the marker, goto declaration and the inspection, follows `..` from
  directory to directory (`findRelativeFile`). A throwaway test on CakePHP 5 found
  `Gadgets/view_all` from `render()` and `setTemplate()` of `'../Gadgets/view_all'` in `Movie`. When
  the file is missing, the path offered for it is `Movie/../Gadgets/view_all.php`.
- **The inspection** never reports a name that starts with `..`. `isReported` takes the first dot as
  a plugin prefix that names no plugin.

## Plan

### 1. Assumption tests

Written, and passing on every version. Each has a row in the catalogue of `src/test/php/README.md`.

In `TemplateResolutionTest`:

- `testRenderNameWithParentDirectoryRendersTheSiblingDirectoryTemplate`
- `testBuilderSetTemplateNameWithParentDirectoryRendersTheSiblingDirectoryTemplate` (3 to 6)
- `testViewPropertyWithParentDirectoryRendersTheSiblingDirectoryTemplate` (2)
- `testRenderNameWithParentDirectoryAfterNestedTemplatePath`
- `testRenderNameStartingWithADotIsUnderTheTemplatesRoot` (2)
- `testRenderNameWithParentDirectoryThroughAMissingDirectoryFails` (3 to 6)
- `testRenderNameLeavingTheTemplatesDirectory`
- `testRenderNameWithCurrentDirectory`
- `testRenderNameWithDoubleSlash`

In `ElementResolutionTest`, `testElementNameWithParentDirectory` and
`testElementNameLeavingTheTemplatesDirectory`. In `LayoutResolutionTest`,
`testLayoutNameWithParentDirectory`. In `CellTest`,
`testCellRenderNameWithParentDirectoryRendersTheSiblingCellTemplate` (3 to 6).

### 2. The names

Resolve `.`, `..` and empty parts as the last step of `templateKeysOf` (`TemplateLookup.kt`). The
index, the marker, goto declaration, the inspection and the paths offered for a missing file then all
have the same path. A name whose `..` goes above the templates directory gives nothing, on 2 as well,
since a file out there is not a template the plugin knows.

On 2, a name that starts with a dot and has a slash loses its first three characters and is at the
templates root, before that step. `templateKeysOf` is not told the version today, so the context
has to say that the CakePHP 2 rule applies.

A `TemplateKey` keeps its anchor, and `dataViewKey` and `labelOf` take the anchor's path off the
front of the key. A key that `..` has moved out of that path no longer starts with it, so those two
must not assume it does.

The parts are resolved as text. A `..` through a directory that does not exist then finds a
template that CakePHP on Linux does not, which is accepted: it is what CakePHP does on Windows, and
the lookup of files stops depending on which directories exist.

It has to be the last step. CakePHP compares the template path with the controller's name as written
(`plugin-prefixed-controller-templates`, step 2), so a path must not be cleaned up before that.

Elements and layouts do not go through that function, so their keys are resolved by the same helper
where the index adds them (`setViewPath`, with the element or layout directory in front). An element
name can then come to a template outside the element directory, as it does in CakePHP. The checks
that differ by version, for an element on 2 and 3 and a layout on 3, are not modelled. Calls in a view file do not go through it either. `viewCallResolution` builds the path of an
`element()` from the element directory and the name, and the path of a `render()` from the calling
file's directory and the name (`relativePathOf`), using `templateKeysOf` only for the root rule. The
file is found today, because the lookup follows `..`, but the path offered for a missing
`element('../Gadgets/nowhere')` has `element/../` in it. Those paths are resolved by the same
helper, and a `render()` there follows the CakePHP 2 rule as well.

A name given to a cell's `render()` from where the cell is called has its own route. CakePHP
passes it to the view builder, so it is joined to the cell's template directory like any other
name: `cell('Lamp::own')->render('../Sconce/own')` renders `cell/Sconce/own`. The index
(`indexCellReferences`) and `cellRenderTemplateKey`, which goto declaration and the marker use,
put the name after the cell's directory as written, so the key is `cell/Lamp/../Sconce/own`. Both
are resolved by the same helper.

`ViewVariableIndex` keys the data of an element call by the name as written
(`ViewVariableASTDataIndexer`), and `ContributingSourceWalk` reads it by the key of the file. Once
`element('../Gadgets/view_all', ['x' => 1])` links back, the template would still not have `$x`.
The key is resolved by the same helper there.

`ViewFileIndex` and `ViewVariableIndex` bump their versions.

`isReported` stops reading a leading `..` or `.` part as a prefix.

### 3. Tests

Cake5 first, then the other versions: the index, and the link back from the template, for each form
in step 1. On 2, the forms where it differs: a name under a nested path, and `'./view_all'`. The marker and goto for a name with `..`, which pass already. The inspection reports a
missing `'../Gadgets/nowhere'`, and offers the resolved path, from a controller and from an
`element()` and a `render()` in a view file. A template reached by
`element('../Gadgets/view_all', ['x' => 1])` has `$x`. The cell template `cell/Sconce/own` links
back to `cell('Lamp::own')->render('../Sconce/own')`.

### 4. Changelog

A "Fixed" entry under 1.2.0: templates named with `..` or a double slash are linked back to the code
that names them.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
5. `normalize-view-index-keys` (this plan): `..`, `.` and double slashes in the index.
6. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.

## Implementation Progress

### Session #1

Merged `main`, which has the first three plans of the list above. Reviewed the plan against the code
there and against the CakePHP sources, and wrote the assumption tests of step 1. No plugin code yet.

What the tests changed in the plan:

- 2 has no check on where a file is, and its rule for a leading dot applies to `'./name'` too.
- 3 checks a file against the one directory it was found in, so a layout cannot leave the layout
  directory there, and it does not check an element at all.
- A `..` through a missing directory fails on Linux.

A review of the plan added two places that step 2 had missed: the paths `viewCallResolution` builds
for calls in a view file, and the element data keys of `ViewVariableIndex`, which was an open
question before. A second review added the name given to a cell's `render()` where the cell is
called, with its assumption test.

### Session #2

Merged `main`, which now has `cell-template-goto`, and did steps 2 to 4.

- `resolveViewPath` (`Strings.kt`) is the one helper. It gives nothing for a path that goes above the
  templates directory, or whose last part names no file.
- `TemplateContext` has the `TemplateDirStructure` of the code giving the name, and
  `dotRootedPath` there is the CakePHP 2 rule. Its keys have an anchor of their own, `ByLeadingDot`,
  and no data view.
- `TemplateKey.written` keeps the key as it was before its parts were resolved. The data view of a
  name in a plugin needs it, since CakePHP puts the subdirectory in front of the `..`:
  `Shelf/json/../Gadgets/view_all`. A name with no plugin prefix still goes through `dataViewKeyOf`,
  which [`data-view-slash-names`](data-view-slash-names.md) replaces, and should use `written` too.

Three things the plan did not have:

- `relativeRenderOf` matched the name against the end of the template's key, which a name with `..`
  never is. The call then counted as reaching the template whatever renders the calling file. It
  compares the part after the last `..` now.
- A path given to `setTemplatePath()` is resolved too, for the action's own template under it.
- `outsideViewResolution`, for calls outside a view file such as in a helper, resolves its paths.

A name with a plugin prefix and a slash is at the plugin's templates root for the controller's own
template path, so `render('Blog.../Gadgets/view_all')` is above it, and gives nothing.

The tests are in `TemplateNamePathPartsTest`, for each version.

### Session #3

A review of the PR found that `render('Blog.../Gadgets/view_all')` in `Movie/index`, rendered by
`MovieController`, went to the plugin's `Gadgets/view_all`, which linked back. CakePHP looks above the
plugin's templates directory, and fails. `templateKeysOf` had dropped the key, so `relativePathOf` did
not know that the root rule applied, and put the name under the calling file's directory.

`relativePathOf` now reads the anchor from `unresolvedTemplateKeysOf`, and resolves the path last. The
data view directory goes in front of the name before that, for the root rule too, since a `..` can
leave it: the same call in `Movie/json/index` is the plugin's `Gadgets/view_all`.

The index still has the call under `Gadgets/view_all`, as it does not know what renders a view file.
`RelativeRender.reachesIn` leaves it out when the link is read. For the call in `Movie/json/index` the
index has `Movie/Gadgets/view_all`, so the template it renders has no link back.

`ViewToViewResolutionTest` pins the three calls:
`testPrefixedRenderNameWithParentDirectoryFromTemplate`,
`testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir` and
`testRenderNameWithTwoParentDirectoriesFromTemplateUnderSubDir` (3 to 6).
