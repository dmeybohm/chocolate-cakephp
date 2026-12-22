# Data views of names with a slash

## Goal

Find the data view templates, such as `json/`, of a template name with a slash, and link them back
to the code that renders them.

It builds on [`unify-template-lookup`](unify-template-lookup.md),
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md) and
[`plugin-controller-slash-names`](plugin-controller-slash-names.md), which have all merged. The
last two place the subdirectory for a name in a plugin, and this plan does the same for the rest.

## What CakePHP does

From `View::_getTemplateFileName()`. The subdirectory goes after the template path and before the
whole name, so `render('Sub/viewAll')` in `Widgets` under `JsonView` reads as
`Widgets/json/Sub/viewAll` (`testRenderNameWithSlashUnderSubDir`). Each of these is pinned by an
assumption test in step 1:

- After `setTemplatePath('Gadgets')` the name is `Gadgets/json/Sub/viewAll`, with or without a
  plugin prefix, and in a plugin's controller.
- A name with a leading slash has no subdirectory: `render('/Shared/other')` is `Shared/other`.
- A view file's own `render('Sub/viewAll')` follows the same rule, and is
  `Widgets/json/Sub/viewAll`.
- A `render()` in a view file deeper in the subdirectory is under the template path's subdirectory,
  not the calling file's directory: `render('sub_dir_other')` in `Widgets/json/Sub/nestedrender` is
  `Widgets/json/sub_dir_other`.

A name at the plugin's templates root by the root rule is `json/Sub/viewAll` on 3 to 6, and has no
subdirectory on 2 (`testPluginRenderNameWithSlashUnderSubDir`,
`testPluginControllerRenderNameWithSlashUnderSubDir`).

## What the plugin does

- `TemplateKey.dataViewKey` places the subdirectory. A key by the root rule, and a key under a
  template path of a name with a plugin prefix, already have it where CakePHP does. A key of a name
  with no prefix has it before the last part, through `dataViewKeyOf`: `Widgets/Sub/json/viewAll`.
  That covers a plugin's controller after `setTemplatePath()` too.
- A name with a leading slash and no prefix gets a data view, `Shared/json/other`, where CakePHP
  has none.
- `actionViewFiles`, behind the marker and the toggle action, gives data view paths for the default
  name only. `controllerTemplateNames`, behind goto declaration and the inspection, gives them for
  every name.
- `canonicalizeFilenameToKey` drops a data view's directory only when it is the file's own. So
  `Widgets/json/Sub/viewAll` and `json/Sub/viewAll` keep it in their keys, and have no link back.
- For a view file's `render()`, `relativePathOf` reads the data view directory from the calling
  file's own directory. A call in `Widgets/json/index` is right, `Widgets/json/Sub/viewAll`. A
  calling file deeper in the subdirectory is not seen as a data view, and the name is put under the
  calling file's directory, as it is for any view file outside its controller's directory.

## Plan

### 1. Assumption tests

Written, and passing on every version. "Same" is all five versions.

In `TemplateResolutionTest`:

| Test | Versions |
|---|---|
| `testRenderNameWithSlashUnderSubDir` | Same |
| `testRenderNameWithLeadingSlashUnderSubDir` | Same |
| `testRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |
| `testPluginRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |
| `testPluginControllerRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |

In `ViewToViewResolutionTest`, both Same: `testRenderNameWithSlashFromTemplateUnderSubDir` and
`testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath`.

### 2. The lookup

`TemplateKey.dataViewKey` chooses by the anchor alone, whether or not the name has a prefix:

- Under a template path, the subdirectory goes after the path and before the rest of the key.
- By the root rule, before the whole key, and none on CakePHP 2, as now.
- By a leading slash, none.

`dataViewKeyOf` goes with the branch that used it. A name with no slash is unchanged, since the
rest of its key is its last part.

`actionViewFiles` gives the data view paths of every name of a call, and not only the default.

### 3. The keys

A template key has to lose the subdirectory wherever it is. A directory named `json` or `xml` may
also be an ordinary one, and the file's path does not say which. Looking a file up under both keys
is safer than changing its key: the key it has now, and the key without each directory of its path
that is named for a data view extension, one at a time.

Three readers ask the index for a view file's key, and all of them have to ask for every key, or a
data view such as `Widgets/json/Sub/viewAll` gets a link back and no controller or view variables:

- `directReferencesTo`, behind the link back and goto related.
- `RenderingControllers`, which finds the controllers rendering the file.
- `ContributingSourceWalk`, which finds its view variables.

So one function gives the index keys of a view file, and the three read through it.

A reference found under a key with a directory left out counts only when the name it gives has the
file as its data view, for each of the three readers. `Admin/json/Widgets/index` has the key `Admin/Widgets/index` that way, but
the `Admin/Widgets` controller's data view is `Admin/Widgets/json/index`. For a controller's
reference `TemplateKey.dataViewKey` says where the data view is, and for a view file's `render()`
`RelativeRender.reachesIn` already compares the path with the file's own key.

`ViewFileResolution.reachesRelatively` skips that comparison when no controller is known to render
the calling file, and accepts the reference. Under a key with a directory left out that would link
`Widgets/json/Sub/viewAll` back to a `render('Sub/viewAll')` in an unrendered `Widgets/index`, which
reaches `Widgets/Sub/viewAll`. So for such a key it compares the path in the calling file's own
context, the one `viewCallResolution` falls back to. A call in `Widgets/json/` still reaches the
data view that way.

Known limitations:

- A `render()` in a view file deeper in the subdirectory, such as `Widgets/json/Sub/nestedrender`,
  is still indexed and looked up under the calling file's directory. CakePHP puts it under the
  template path's subdirectory, `Widgets/json/`
  (`testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath`), which the
  calling file's path does not give. `RelativeRender.reachesIn` rejects the call, since the
  controller's path is not the calling file's directory, and that is right: the template the index
  links it to is not the one it reaches. It is the same gap a view file outside its controller's
  directory has without a data view, and is left for a plan of its own.
- A data view directory that is the file's own is still dropped from its key without the check, so
  `Widgets/Sub/json/viewAll` keeps its link back from `render('Sub/viewAll')`, though the lookup no
  longer reaches it from there.

### 4. Tests

Cake5 first, then the other versions, for a name with a slash with and without a template path:

- The marker, the toggle action, goto declaration and the inspection in the controller.
- From the data view `Widgets/json/Sub/viewAll`: the link back, the controllers
  `RenderingControllers` finds, and completion of the view variables the action sets.
- A name with a leading slash has no data view.
- A directory named for a data view that is not the name's data view, such as
  `Admin/json/Widgets/index` beside the `Admin/Widgets` controller's `index` action, gets no link
  back, no controller from `RenderingControllers`, and none of the action's view variables in
  completion.
- A view file's `render('Sub/viewAll')` in `Widgets/json/`: goto declaration, and the link back
  from `Widgets/json/Sub/viewAll` through the call.
- A `render('Sub/viewAll')` in a `Widgets/index` that no controller renders gives
  `Widgets/json/Sub/viewAll` no link back, and the same call in a `Widgets/json/` file that no
  controller renders does.
- A `render()` in a view file deeper in the subdirectory links nothing to the template under the
  calling file's directory.

### 5. Changelog

A "Fixed" entry under 1.2.0: data view templates are found for a name with a slash.

## Implementation Progress

### Session #1

All five steps are done. What differs from the plan:

- The three readers go through `indexedReferencesTo`, which also makes the data view check, so
  neither `ViewFileResolution.reachesRelatively` nor `RelativeRender.reachesIn` changed. A view
  file's `render()` is indexed under the directory the file is in, data view directory included, so
  the data view it reaches has its key as it is. A key with a directory left out never gives a
  `render()` in a view file that reaches the file, and only a controller's references count there.
- `ClassTemplateLookup.hasDataView` makes the check, from the names `TemplateKey.dataViewKey` places.
  The index points a `setTemplate()` reference at the start of its call chain, so its names are read
  from the whole method.
- Goto declaration had its own lookup, with no data views for any name. It now goes to the data
  views after the templates, for a name without a slash too.
- An action's popup lists the data views of all its names, so each is spelled out by its path when
  there is more than one for an extension.

- [`normalize-view-index-keys`](normalize-view-index-keys.md) merged first, so `dataViewKey` puts the
  subdirectory in front of the key as written, before its `..` parts are resolved. The data view of
  `render('../Gadgets/view_all')` in `Widgets` is `Widgets/Gadgets/view_all`, with no data view
  directory left in its path, so the lookup finds it and it has no link back.

The tests are in `DataViewSlashNameTest`, for each version.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The first three have merged, and
the last three can merge in any order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
5. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
6. `data-view-slash-names` (this plan): data views of names with a slash.
