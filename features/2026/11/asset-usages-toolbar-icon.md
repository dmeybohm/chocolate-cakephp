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

Pinned by `AssetUrlTest` in `src/test/php` on 2.10, 3.10, 4.6 and 5.4 (see the catalogue in
`src/test/php/README.md`). The rules are the same on all four versions.

- `css('name')` is `webroot/css/name.css`, `script('name')` is `webroot/js/name.js`, and
  `image('name.png')` is `webroot/img/name.png` with no extension added.
- The extension is added only when the name does not already end in it, so `css('name.css')` and
  `css('name')` are the same file.
- A name starting with `/` is relative to the webroot and skips the `css`, `js` or `img`
  directory: `css('/vendor/x')` is `webroot/vendor/x.css`.
- `Plugin.name` names the file in the plugin's webroot, and on 3 to 5 `Vendor/Plugin.name` does
  the same for a vendor-namespaced plugin.
- A dotted prefix only counts when it is a loaded plugin. `script('jquery.min')` is
  `webroot/js/jquery.min.js`, and `css('Unloaded.name')` is `webroot/css/Unloaded.name.css`.
- The plugin a view belongs to plays no part. An unprefixed name in a plugin's own view is the
  app's asset; a plugin reaches its own webroot only by writing its own prefix.
- Under a theme, the theme's file shadows the app's file of the same name, and a name the theme
  does not have is the app's file.

Not pinned, and taken from the sources: a name containing `://` or starting with `//` is an
external URL; a name with a query string gets no extension; `App.cssBaseUrl`, `App.jsBaseUrl` and
`App.imageBaseUrl` rename the three directories; the first argument may be an array of names.

## Plugins and themes

The framework's rules do not differ between CakePHP 2 and 3 to 5. What differs is where the
webroots are on disk, and the settings already model that: every `PluginConfig` and `ThemeConfig`
carries a `pluginPath` and an `assetPath`, for both `CakeTwoPluginConfig` and
`CakeThreePluginConfig`.

| | CakePHP 2 | CakePHP 3, 4, 5 |
|---|---|---|
| App webroot | `app/webroot` | `webroot` |
| Plugin webroot | `app/Plugin/Name/webroot`, `plugins/Name/webroot` | `plugins/Name/webroot`, or wherever the plugin's path is |
| Plugin name in a call | `Name` | `Name` or `Vendor/Name` |
| Theme webroot | `app/View/Themed/Name/webroot` | the theme plugin's `webroot` |

The complication is not the version split. It is that the forward direction disagrees with the
framework in three places, and "the reverse direction is the forward direction filtered" would
copy each one into the new feature:

1. **A plugin view's unprefixed name.** `assetDirectoryFromViewFile` returns the webroot beside the
   view's templates directory, so `css('shared')` in a plugin's view navigates to the plugin's
   `shared.css`. The framework serves the app's. On 3 to 5 a plugin with no webroot directory gets
   no navigation at all. All versions.
2. **Vendor-namespaced prefixes.** `parseAndLookupPlugin` refuses a prefix containing `/`, so
   `css('Acme/Vendored.shared')` is looked up as a file in the app's webroot. CakePHP 3 to 5 only.
   That function is shared with element and template names, so the asset resolver should split
   the name itself rather than change it for every caller.
3. **Themes.** Navigation never looks in a configured theme's webroot, though completion lists
   its files.

Each is fixed in the shared resolver in step 2 of the scope, with a goto declaration test, before
the reverse direction is built.

### Themes cannot be resolved to one file

Which theme is active is decided at runtime, so a view file does not say whether its
`css('shared')` means the app's file or a theme's. The resolver therefore returns every file the
name can stand for:

- an unprefixed name gives the app's file and the same-named file in each configured theme's
  webroot;
- a prefixed name gives the plugin's file only. Theme overrides of plugin assets are left out.

Goto declaration then offers a chooser when a theme shadows an app asset, and a theme's asset
lists the app's views among its users, which is what the theme is for. On CakePHP 2 a
`View/Themed/Name/webroot` directory is found from the layout as well as from settings, as
`assetDirectoryFromViewFile` does today.

### What the reverse direction needs beyond that

- **Recognizing the webroot.** `assetKindOfFile` accepts the app's webroot, each configured
  plugin's `pluginPath/assetPath`, each configured theme's, and on CakePHP 2 a `Themed/*/webroot`.
  A plugin missing from the settings gets no icon: its prefix does not resolve in the forward
  direction either, which matches how the framework treats an unloaded plugin.
- **The index key.** The indexer cannot tell `Probe.shared` (plugin `Probe`, file `shared.css`)
  from `jquery.min` (file `jquery.min.js`), since that depends on the settings. A dotted name is
  recorded under both readings, `css:Probe.shared` and `css:shared`, and the forward filter
  discards the wrong one.
- **Same-named files.** `shared.css` in the app and in two plugins share a key. The filter keeps
  them apart, since each call resolves to exactly the files its prefix allows.

## Scope

CakePHP 5 first, then 4, 3 and 2, following the versions the forward direction supports.

### 1. Assumption tests

Done in Session #1: `AssetUrlTest` on all four versions, asserting the URL each helper call
produces, since the URL is what maps onto a webroot path.

### 2. Shared asset model (`cake/CakeAssets.kt`)

`AssetGotoDeclarationHandler.extractAssetPathFromMethodCall` holds the name-to-file rules inline.
They move to one place both directions use:

- `AssetKind`, one of css, script and image, carrying the helper method name, the webroot
  directory and the extension.
- `resolveAssetFiles(project, settings, viewFile, kind, name): List<VirtualFile>`, the forward
  direction, taking over the body of `extractAssetPathFromMethodCall` and gaining the rules it
  lacks: the extension already present, the leading `/`, external URLs, and the three corrections
  under "Plugins and themes". It returns a list because of themes.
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
  only a candidate filter, and a dotted name is recorded under both of its readings.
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
3. run each candidate through `resolveAssetFiles` and keep those whose result includes
   `assetFile`.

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
  its extension, a subdirectory, a plugin asset from a `Plugin.name` call, an app asset used
  unprefixed from a plugin's view, a theme asset used from an app view, a dotted file name that
  is not a plugin (`jquery.min`), and a same-named file in another plugin that must not be
  listed.
- `GotoAssetUsagesActionTest`: the action is visible in `webroot/css`, `webroot/js` and
  `webroot/img` files and hidden in a view, a controller and a CSS file outside any webroot.
- `AssetToUsagesGotoRelatedTest`: the items and their groups.
- `AssetGotoDeclarationTest` gains the cases the shared resolver adds: the extension already
  present, a leading `/`, an external URL that resolves to nothing, an unprefixed name in a
  plugin's view, a vendor-namespaced prefix, and a name a theme shadows.

## Open questions

- **Images.** A PNG or JPEG opens in the image editor, which is not a text editor and may show no
  floating toolbar. If so, the options are the image editor's own toolbar group or leaving images
  to Related Symbol alone. SVG opens as text and should behave like CSS. To check in a running
  IDE before step 5.
- **The floating toolbar in CSS and JS editors.** The view icon relies on `EditorContextBarMenu`
  in PHP editors. It is expected to appear in other text editors the same way; to confirm.
- **Calls outside view files.** `resolveAssetFiles` needs a view file to find the webroot, so a
  `$this->Html->css()` inside a helper class or a cell class is not a user today, in either
  direction. Worth a follow-up if it turns out to be common.
- **CakePHP 2's second theme webroot.** CakePHP 2 also serves a theme from
  `app/webroot/theme/Name`. Not pinned and not handled; worth an assumption test if it matters.
- **Non-literal names.** `css($name)` and `css('theme-' . $variant)` are not indexed.

## Out of scope

- Other helpers that take an asset name: `$this->Url->css()`, `script()`, `image()` and
  `assetUrl()`, `Html->meta('icon')`, `Html->media()` and `Html->scriptBlock()`.
- Source files that compile to an asset (SCSS, LESS, TypeScript) and bundler output directories.
- References between assets, such as a CSS `url()` naming an image.
- Find Usages and rename refactoring for asset files. The usage index makes both possible later.

## Implementation Progress

### Session #1

Wrote the plan, then `AssetUrlTest` for all four versions to settle the plugin and theme
questions before going further. All ten assumptions hold (eight on CakePHP 2, which has no
vendor-namespaced plugins and no `Url` helper). The test apps gained webroot fixtures, a theme on
CakePHP 2, and an `AppHelper` on CakePHP 2, which the framework's own helpers extend and the app
did not have.

Where the first draft of the plan was wrong:

- It took the plugin's own webroot as the home of an unprefixed name in a plugin's view, as the
  existing code does. The framework uses the app's webroot.
- It keyed the index on the last path segment alone, which files `Probe.shared` under a key the
  file `shared.css` never asks for.
- It had the resolver return one file, which a theme shadowing an app asset does not fit.

No plugin code has changed yet.
