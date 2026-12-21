# Unprefixed names with a slash in a plugin

## Goal

Look up a template name with a slash and no plugin prefix, given in a plugin's controller, where
CakePHP renders it from. Today the missing view file inspection can report such a template when it
exists. The inspection is new in 1.2.0, so this should ship with it.

It builds on [`unify-template-lookup`](unify-template-lookup.md) and
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md), and is to merge
after them.

## What CakePHP does

`View::pluginSplit()` gives a name without a prefix the plugin of the controller. The root rule then
applies to it as to a prefixed name: while the template path is the controller's own name, a name
with a slash is under the templates root. `render('Sub/viewAll')` in the plugin's `ThingsController`
is the plugin's `Sub/viewAll`, not its `Things/Sub/viewAll`
(`testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot`).

An app controller has no plugin, so the same name there is under the controller's directory
(`testRenderNameWithSlashIsNotUnderscored`).

The rest is as for a prefixed name, and each is pinned by an assumption test in step 1:

- The name is looked for at the plugin's templates root, then the app's, with the app's override
  directory for the plugin ahead of both.
- The builder's `setTemplate()` and, on CakePHP 2, `$this->view` follow the same rule.
- A template path other than the controller's name turns the rule off: after
  `setTemplatePath('Gadgets')` the name is under `Gadgets/`, and under a routing prefix it is under
  `Admin/Things/`.
- Under a data view the subdirectory comes before the whole name, `json/Sub/viewAll`. CakePHP 2
  leaves the subdirectory out.
- A cell has no name for its template path to equal, so the name stays under the cell's directory.
- A view file's own `render()` follows the rule too. In a plugin's template rendered by the plugin's
  controller, `render('Sub/viewAll')` is the plugin's `Sub/viewAll`, and in an app's template
  `render('Probe.Sub/viewAll')` is the plugin's `Sub/viewAll`, not a file under the calling
  template's directory.

## What the plugin does

The index, the marker, the toggle action, goto declaration and the inspection all put the name under
the controller's directory, whichever kind of controller it is in. `templateKeysOf` applies the root
rule only to a name with a plugin prefix.

For a view file's `render()`, `viewCallResolution` puts a name with a slash under the calling file's
directory, with or without a prefix.

## Plan

### 1. Assumption tests

Written, and passing on every version. "Same" is all five versions.

In `TemplateResolutionTest`:

| Test | Versions |
|---|---|
| `testPluginControllerRenderNameWithSlashFallsBackToTheAppTemplatesRoot` | Same |
| `testAppOverrideWinsForPluginControllerRenderNameWithSlash` | Same |
| `testPluginControllerRenderNameWithSlashUnderSubDir` | Same. 2 leaves the subdirectory out |
| `testPluginControllerRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin` | 3, 4, 5, 6 |
| `testPluginControllerRenderNameWithSlashUnderRoutingPrefix` | 3, 4, 5, 6 |
| `testBuilderSetTemplateNameWithSlashInPluginControllerIsUnderThePluginTemplatesRoot` | 3, 4, 5, 6 |
| `testViewPropertyWithSlashInPluginControllerIsUnderThePluginTemplatesRoot` | 2 |

In `CellTest`: `testSetTemplateNameWithSlashInPluginCellActionIsUnderTheCellDirectory` (3, 4, 5, 6).

In `ViewToViewResolutionTest`:

| Test | Versions |
|---|---|
| `testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot` | Same |
| `testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot` | Same |
| `testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot` | Same |
| `testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory` | Same |

### 2. The names

In the names function, the root rule takes the plugin of the prefix or, without one, the plugin of
the context. That is what `View::pluginSplit()` does, and is the whole change for controllers and
cells. The index, the marker, the toggle action, goto declaration and the inspection follow.

`ClassTemplateLookup.context()` already gives the class's plugin. `ViewFileDataIndexer` builds its
own context with no plugin, in `templateContextOf`, so it takes the plugin from
`TemplateDirStructure.pluginOfClassFile`, which `ViewVariableASTDataIndexer` already calls while
indexing. The name keeps no `pluginPrefix` in the index, since its readers already take the plugin of
the class. `ViewFileIndex` bumps its version.

`TemplateKey.dataViewKey` chooses by whether the name has a prefix, so a key at the root by the rule
with no prefix would get the subdirectory before its last part. It has to choose by the anchor: a
key by the root rule is `json/Sub/viewAll`, and has no data view on CakePHP 2
(`testPluginControllerRenderNameWithSlashUnderSubDir`). The data view of a name with a slash under a
controller's directory stays with [`data-view-slash-names`](data-view-slash-names.md).

### 3. View files

Step 1 found the root rule in view files, so `viewCallResolution` is wrong for a name with a slash
when the rendering controller's template path is its own name and either the name has a plugin
prefix or the controller is in a plugin.

Fix the lookup only. `viewCallResolution` builds one path for the calling file today, but one
template can be rendered by more than one controller, and the rule is each controller's own. An
app's template shared by the app's `JointController` and the plugin's reaches the app's
`Joint/Sub/viewAll` in one request and the plugin's `Sub/viewAll` in the other
(`testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot`,
`testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory`).

So the lookup resolves the name once for each controller `RenderingControllers` gives, with that
controller's plugin and name, and combines the resolutions with `ViewCallResolution.plus`. The rule
applies for a controller whose name is the calling file's directory. When no rendering controller
is known, it resolves once with the calling file's own plugin and directory, as now.

Goto declaration, the marker on the call and the missing view file inspection all read the lookup,
so they follow. The inspection reports a name only when no controller's target exists.

The index is left as it is. It sees only the calling file, and both conditions depend on the
controller rendering it. A `render()` in a view file is rare, and one with a slash and a plugin
rarer, so the index keeps recording the name under the calling file's directory.

The readers of the index check each such reference against the path the name has for the controller
rendering the calling file, so the template under the calling file's directory is not linked to a
call that does not reach it.

Known limitation: a template reached only by such a call has no marker back to the calling
template, and takes no rendering controllers or view variables from it.
`testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot` and
`testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot` pin what the index would
have to record.

### 4. Tests

Cake5 first, then the other versions: the index, marker, goto and inspection for a plugin's
controller, with the same name in an app controller unchanged. Also the builder's `setTemplate()`,
the name after `setTemplatePath()` and under a routing prefix, the name in a plugin's cell, the data
view of the name, and goto declaration from a view file's `render()`. For a template shared by an
app's controller and a plugin's, one goto declaration test that both targets are reached, on every
version, CakePHP 2 included.

### 5. Changelog

A "Fixed" entry under 1.2.0: a template name with a slash in a plugin's controller is found from the
plugin's templates directory.

## Implementation Progress

### Session #1

All five steps are done.

- `templateKeysOf` takes the plugin of the context when the name has no prefix, and `dataViewKey`
  chooses by the anchor. `ViewFileDataIndexer` gives its context the plugin of the class, and
  `ViewFileIndex` is at version 38.
- `RenderingControllers.renderers` gives each controller's plugin and name, in place of `pluginsOf`.
  `viewCallResolution` groups the controllers by the path the name has for each, does one lookup for
  each path, and combines them. It asks `templateKeysOf` whether the root rule applies, so the rule is
  in one place.
- A name with a slash in a data view file of the plugin is under `json/`, before the whole name, and
  at the templates root itself on CakePHP 2.
- The tests are `PluginControllerSlashNameTest`, on every version.

### Session #2

Review of the PR found that the index still linked the plugin's `Articles/Sub/viewAll` to
`render('Sub/viewAll')` in its `Articles/index`, which reaches `Sub/viewAll`. The link gave the
unrelated template the caller, its controller and its view variables.

- `RelativeRender` is a view file's relative `render()` and the template the index links it to. It
  asks `relativePathOf`, which goto declaration uses, whether a controller puts the name there.
- `RenderingControllers` and `ViewFileResolution.directlyReaches` check it in place of the calling
  file's directory alone.
- `ContributingSourceWalk` had no such check, so a template also took the view variables of a
  controller with another directory. It has one now, and still accepts a controller that overrides
  its template path, since the path can be any.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. `plugin-controller-slash-names` (this plan): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
6. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
7. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.
