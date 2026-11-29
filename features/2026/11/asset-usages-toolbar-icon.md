# Cake icon in asset files for navigating to their users

## Context

`$this->Html->css('my-css')` in a view already navigates to `webroot/css/my-css.css`
(`AssetGotoDeclarationHandler`), and the same for `->script()` and `->image()`. There is no way
back: from `my-css.css` the only route to the views, elements and layouts that include it is a text
search for the name.

View files already have the way back for their own kind of reference. The cake icon in the
editor's floating toolbar (`ToggleBetweenControllerAndViewAction`, registered in
`EditorContextBarMenu`) goes from a view to the controllers and views that render it, and
`ElementToUsagesGotoRelatedProvider` lists an element's users in the Related Symbol popup. This
feature gives asset files the same icon, going to the `css()`, `script()` and `image()` calls that
name the file.

## Behaviour

- Opening a file under a webroot's `css`, `js` or `img` directory shows the cake icon in the
  floating toolbar.
- Clicking it navigates to the call that uses the file. One user navigates straight there; several
  open a popup of the call sites, as the view toolbar icon does; none shows the same
  "No related file found" message.
- The target is the string literal inside the call, not just the file, so an asset included from
  three places in one layout lists three entries.
- Navigate → Related Symbol lists the same users, grouped into "Views", "Elements" and "Layouts".
- The icon only appears in a file that could be named by one of the three helpers, whether or not
  anything uses it yet. Working out the users is left to the click, so `update()` stays cheap.

## How CakePHP resolves an asset name

The forward direction encodes these today, read from the CakePHP sources and not yet pinned. The
assumption tests in step 1 confirm or correct each one before the reverse direction is built on
them.

- `css('name')` is `webroot/css/name.css`, `script('name')` is `webroot/js/name.js`, and
  `image('name.png')` is `webroot/img/name.png` with no extension added.
- The extension is added only when the name does not already end in it, so `css('name.css')` and
  `css('name')` are the same file. A name with a query string is left alone.
- A name starting with `/` is relative to the webroot and skips the `css`, `js` or `img`
  directory: `css('/vendor/x.css')` is `webroot/vendor/x.css`.
- A name containing `://`, or starting with `//`, is an external URL and names no file.
- `Plugin.name` names the file in the plugin's webroot, and `Vendor/Plugin.name` for a
  vendor-namespaced plugin.
- A themed view looks in the theme's webroot before the app's.
- The first argument may be an array of names. `AssetMethodPatterns` already covers this.
- `App.cssBaseUrl`, `App.jsBaseUrl` and `App.imageBaseUrl` rename the three directories.

The plugin currently handles the first, the plugin prefix and the array form. It does not handle
the already-present extension, the leading `/` or external URLs. Those are fixed in the shared
resolver in step 2, so that both directions agree.

## Scope

CakePHP 5 first, then 4, 3 and 2, following the versions the forward direction supports.

### 1. Assumption tests

A new `AssetUrlTest` in `src/test/php`, one method per bullet above, with a row each in the
catalogue in `src/test/php/README.md`. Each renders the helper call and asserts the URL the
framework produces, since the URL is what maps onto a webroot path. The fixtures need a plugin
webroot and a theme webroot holding an asset the app's webroot does not.

Two questions the tests should answer that the sources leave unclear:

- whether a theme's asset shadows the app's asset of the same name or only fills in when the app
  has none, which decides whether a themed view's call is a user of the app's file;
- whether Cake 2's theme and plugin webroots follow the same rules as 3 to 5.

### 2. Shared asset model (`cake/CakeAssets.kt`)

`AssetGotoDeclarationHandler.extractAssetPathFromMethodCall` holds the name-to-file rules inline.
They move to one place both directions use:

- `AssetKind`, one of css, script and image, carrying the helper method name, the webroot
  directory and the extension.
- `resolveAssetFile(project, settings, viewFile, kind, name): VirtualFile?`, the forward
  direction, taking over the body of `extractAssetPathFromMethodCall` and gaining the rules from
  the list above that it lacks.
- `assetKindOfFile(project, settings, file): AssetKind?`, which says whether a file sits in a
  webroot directory one of the helpers reads. A webroot is the app's, a configured plugin's or a
  configured theme's, found the way `assetDirectoryFromViewFile` and `parseAndLookupPlugin` find
  them.

`AssetGotoDeclarationHandler` and `AssetCompletionContributor` call the shared functions. Their
existing tests cover the move.

### 3. Asset usage index (`view/assetusageindex/`)

A `FileBasedIndex` over PHP files recording every `css`, `script` and `image` call with a string
first argument, or an array of strings.

- Key: the asset kind and the name's last path segment without its extension, such as
  `css:my-css`. An indexer sees one file's content and no settings, so it cannot tell a plugin
  prefix from a dotted file name or know which webroot the call means. The key is deliberately
  only a candidate filter.
- Value: the offset of each string literal with that key.
- The indexer walks the AST the way `ViewFileDataIndexer` does and matches the same receiver
  shape as `AssetMethodPatterns`, so the index and the goto handler agree on what a call is.

A separate index rather than a new `ElementType` in `ViewFileIndex`: that index is keyed by view
path and its value carries view-specific fields, and adding assets would mean bumping its version
and re-indexing every project for an unrelated feature.

### 4. Finding users (`view/AssetUsages.kt`)

`assetUsages(project, settings, assetFile): List<PsiElement>`:

1. take the kind from `assetKindOfFile` and build the key from the file name;
2. read the candidates for that key from the index;
3. run each candidate through `resolveAssetFile` and keep those that resolve to `assetFile`.

The reverse direction is the forward direction filtered, so the two cannot disagree: a call is a
user of a file exactly when goto declaration on that call opens the file. Plugin prefixes, themes
and subdirectories (`css('admin/forms')`) need no reverse logic of their own.

It runs in a smart-mode non-blocking read action, as `tryToNavigateFromView` does.

### 5. Toolbar action (`view/GotoAssetUsagesAction.kt`)

A new action in `EditorContextBarMenu` with `CakeIcons.LOGO_PNG`, text "Go to Asset Users".

- `update()` runs on a background thread, shows the action when the plugin is enabled and
  `assetKindOfFile` is non-null, and hides it otherwise.
- `actionPerformed()` calls `assetUsages` and reuses the navigate-or-popup handling in
  `ToggleBetweenControllerAndViewAction.openTargets`, which moves to a shared function.

A separate action rather than a third branch in the toggle action: that action's name and
description are about controllers and views, and the two are visible in disjoint sets of files, so
the toolbar still shows one cake icon at a time.

The toggle action's shortcut (`ctrl alt shift HOME`) is bound to the new action as well, so the
same key works in both kinds of file. This relies on the IDE dispatching a shared shortcut to
whichever action is enabled, which needs checking in a running IDE.

### 6. Related Symbol (`view/AssetToUsagesGotoRelatedProvider.kt`)

A `GotoRelatedProvider` returning `CakeGotoRelatedItem`s for `assetUsages`, grouped by whether the
calling file is a view, an element or a layout. This mirrors `ElementToUsagesGotoRelatedProvider`
and is the route for editors that have no floating toolbar.

### 7. Tests

Under `src/test/kotlin`, cake5 first, then the other versions:

- `AssetUsagesTest`: one user, several users, no users, an array argument, a name written with
  its extension, a subdirectory, a plugin asset from a `Plugin.name` call, and a call in another
  plugin that names a same-named file and must not be listed.
- `GotoAssetUsagesActionTest`: the action is visible in `webroot/css`, `webroot/js` and
  `webroot/img` files and hidden in a view, a controller and a CSS file outside any webroot.
- `AssetToUsagesGotoRelatedTest`: the items and their groups.
- `AssetGotoDeclarationTest` gains the cases the shared resolver adds: the extension already
  present, a leading `/`, and an external URL that resolves to nothing.

## Open questions

- **Images.** A PNG or JPEG opens in the image editor, which is not a text editor and may show no
  floating toolbar. If so, the options are the image editor's own toolbar group or leaving images
  to Related Symbol alone. SVG opens as text and should behave like CSS. To check in a running
  IDE before step 5.
- **The floating toolbar in CSS and JS editors.** The view icon relies on `EditorContextBarMenu`
  in PHP editors. It is expected to appear in other text editors the same way; to confirm.
- **Calls outside view files.** `resolveAssetFile` needs a view file to find the webroot, so a
  `$this->Html->css()` inside a helper class or a cell class is not a user today, in either
  direction. Worth a follow-up if it turns out to be common.
- **Non-literal names.** `css($name)` and `css('theme-' . $variant)` are not indexed.

## Out of scope

- Other helpers that take an asset name: `$this->Url->css()`, `script()`, `image()` and
  `assetUrl()`, `Html->meta('icon')`, `Html->media()` and `Html->scriptBlock()`.
- Source files that compile to an asset (SCSS, LESS, TypeScript) and bundler output directories.
- References between assets, such as a CSS `url()` naming an image.
- Find Usages and rename refactoring for asset files. The usage index makes both possible later.
