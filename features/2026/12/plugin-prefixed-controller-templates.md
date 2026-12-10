# Plugin-prefixed template names in controllers

## Goal

Look up a template name with a plugin prefix, given in a controller or cell, where CakePHP
renders it from. The names are `render('Blog.other')`, `viewBuilder()->setTemplate('Blog.other')`
and `$this->view = 'Blog.other'`. Today the controller gutter marker and goto declaration get
this wrong, and the missing view file inspection
(`features/2026/12/missing-view-file-inspection.md`) leaves these names unreported for that
reason. This branch gives them one lookup, used by all three.

It follows on from the `missing-view-file-inspection` branch, which it is based on, since the
inspection's per-name controller lookup (`controllerTemplateNames`) is where the lookup plugs
in.

## What CakePHP does

From `View::_getTemplateFileName()` and `View::_paths()`. Most of this is already pinned in the
`TemplateResolutionTest` catalogue (`src/test/php/README.md`):

- **A name without a slash** is under the template path, in the plugin. `render('Blog.viewAll')`
  in `PagesController` renders the plugin's `Pages/view_all`
  (`testAppControllerRendersPrefixedPluginTemplate`). After `setTemplatePath('Gadgets')` it is
  the plugin's `Gadgets/view_all`
  (`testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin`).
- **The order of the places** is the app's override directory for the plugin, then the plugin,
  then the app (`testAppOverrideWinsForPrefixedRender`, `testPrefixedRenderFallsBackToAppTemplate`,
  and the rows for a plugin controller rendering another plugin's template).
- **A name with a slash** is relative to the plugin's templates root while the template path is
  the controller's own name: `render('Probe.Sub/viewAll')` in `Widgets` renders the plugin's
  `Sub/viewAll` (`testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot`). The source
  reads that it is under the template path otherwise
  (`!$plugin || $this->templatePath !== $this->name`). That covers two cases no test pins
  yet: a slash name after `setTemplatePath()`, and a controller under a routing prefix, whose
  template path is `Admin/Widgets` and not its name `Widgets`.
- **A dotted prefix naming no loaded plugin** is part of the name, and is already handled
  (`testPrefixOfUnloadedPluginIsPartOfTemplateName` and the rows after it).
- **A data view's subdirectory** applies as for an unprefixed name: the source puts `subDir`
  in both branches.

## What the plugin does

- **The view file index** (`ViewFileDataIndexer`) keys a prefixed name like an unprefixed
  one, under the controller's directory, with the plugin kept as `pluginPrefix`. That is right
  for a name without a slash (`PluginAwareViewKeysTest`). A name with a slash gets the
  controller's directory too, where the root rule says it should not.
- **The controller marker** (`ControllerMethodLineMarker`, through `actionNamesFromRenderCall`,
  `actionNamesFromViewBuilderCall`, `actionNamesFromViewAssignment` and
  `actionNamesFromControllerMethod`) keeps the prefix in the name. So it looks for
  `Pages/Blog.other.php`, and shows the plus for a template that exists.
- **Goto declaration** (`TemplateGotoDeclarationHandler.resolveTemplateViewPaths`) looks only
  at the plugin's templates root, with an empty controller path, and does not look in the
  override directory or the app. Its test (`AnchoredPluginPathTest`) uses a slash name, which
  happens to match the root rule. `ViewBuilderTemplatePathTest` asserts that
  `setTemplate('TestPlugin.TestController/index')` after `setTemplatePath('Gadgets')` reaches
  the plugin's root, where the source reads `Gadgets/TestController/index`.
- **The inspection** leaves the names out in `controllerTemplateNames`.

## Plan

### 1. Assumption tests

In `TemplateResolutionTest`, with a catalogue row each:

- A `Plugin.name` name with a slash after `setTemplatePath('Gadgets')` is under that path in
  the plugin (CakePHP 3 to 6).
- A `Plugin.name` name with a slash in a controller under a routing prefix is under the
  prefixed template path, `Admin/Widgets/Sub/viewAll` (CakePHP 3 to 6). On CakePHP 2 a
  prefix adds no directory, so the root rule holds there. Pin that too.
- A `Plugin.name` name under a data view is in the subdirectory, in the plugin: `Pages/json/x`.

If one fails, the rule below changes with it before any plugin code.

### 2. One lookup

`controllerTemplateResolution` in `view/ViewCallResolution.kt`, beside `viewCallResolution`,
so it can use `TemplateRoots`. Given the controller's templates directory, its template path,
whether that path is still its own name, and the name, it returns a `ViewCallResolution`:

- **Candidates:** the app's override directory for the plugin, the plugin's roots, then the
  app, each with the relative path the rule gives. The same path in each data view
  subdirectory counts as well.
- **Create paths:** the plugin's first root, then the app, as `viewCallResolution` gives them
  for a prefixed element. A plugin with no directory offers the app only.

A method can set several template paths. The lookup takes them from `templatePathsOf`, with
the last one set first, as CakePHP renders under it
(`features/2026/12/last-template-path-default.md`). Its places are those above under the
last path, then under each earlier one, so a prefixed name and an unprefixed one in the same
method agree on the default.

A controller is a plugin controller or an app controller, which does not change this. The
prefix names the plugin.

### 3. The inspection

`controllerTemplateNames` uses the lookup for a prefixed name, rather than leaving it out. A
missing one is reported with the plugin's path as the default place, and the app's as the
other.

### 4. The controller marker

`relatedItemLineMarkerInfo` works out one `AllViewPaths` for every name of a call. Prefixed
names are taken out of the action names and looked up with the new function. Their files
join the marker's targets, and their create paths join its popup. For the action's method
marker (`markerForAllViewFilesInAction`) the same goes for the prefixed names in its body.

### 5. Goto declaration

`resolveTemplateViewPaths` uses the lookup for `PluginLookupResult.PluginFound`, and so finds
the plugin's template under the controller's directory, and falls back to the override
directory and the app. `ViewBuilderTemplatePathTest`'s plugin case is updated to what step 1
finds.

### 6. The index

If step 1 confirms the slash rule, the indexer keys a prefixed slash name at the plugin's root
while the template path is the controller's name. That makes the reverse navigation and the
rendering controllers agree with the rest.

### 7. Tests

Cake5 first, then the other versions:

- Marker: cake icon for the plugin's `Pages/other`, for the app's when the plugin lacks it,
  and for the override directory's. Plus with the plugin's and the app's paths when none
  exists.
- Goto: the same three, and a slash name at the plugin's root.
- Inspection: a missing prefixed name is reported, with both places in its fix. An existing
  one is not.
- Index: a prefixed slash name links to the plugin's root template.

### 8. Changelog

A "Fixed" entry for the marker and goto declaration, under 1.2.0, which is not released yet. The inspection change rides on the
inspection's entry.
