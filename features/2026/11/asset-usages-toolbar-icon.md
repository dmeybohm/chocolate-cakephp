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

- Opening a stylesheet, script or image anywhere under a webroot shows the cake icon in the
  floating toolbar.
- Clicking it navigates to the call that uses the file. One user navigates straight there; several
  open a popup of the call sites, as the view toolbar icon does; none shows the same
  "No related file found" message.
- The target is the string literal inside the call, not just the file, so an asset included from
  three places in one layout lists three entries.
- Navigate → Related Symbol lists the same users, grouped into "Views", "Elements" and "Layouts".
- The icon appears in a stylesheet, script or image under a webroot whether or not anything uses
  it yet. Working out the users is left to the click, so `update()` stays cheap. Other webroot
  files get no icon and are reached through Related Symbol.

## How CakePHP resolves an asset name

Pinned by `AssetUrlTest` in `src/test/php` on 2.10, 3.10, 4.6 and 5.4 (see the catalogue in
`src/test/php/README.md`). The rules are the same on all four versions.

- `css('name')` is `webroot/css/name.css`, `script('name')` is `webroot/js/name.js`, and
  `image('name.png')` is `webroot/img/name.png` with no extension added.
- The extension is added only when the name does not already end in it, so `css('name.css')` and
  `css('name')` are the same file.
- A query string is not part of the file name, and a name with one gets no extension added:
  `image('logo.png?v=1')` is `webroot/img/logo.png`, `css('name.css?v=1')` is
  `webroot/css/name.css`, and `css('name?v=1')` is `webroot/css/name`, a file with no extension.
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
external URL; `App.cssBaseUrl`, `App.jsBaseUrl` and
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

- **Recognizing the webroot.** `webrootOfFile` accepts the app's webroot, each configured
  plugin's `pluginPath/assetPath`, each configured theme's, and on CakePHP 2 a `Themed/*/webroot`.
  A plugin missing from the settings gets no icon: its prefix does not resolve in the forward
  direction either, which matches how the framework treats an unloaded plugin.
- **The index key.** The indexer cannot tell `Probe.shared` (plugin `Probe`, file `shared.css`)
  from `jquery.min` (file `jquery.min.js`), since that depends on the settings. A dotted name is
  recorded under both readings, `Probe.shared.css` and `shared.css`, and the forward filter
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
- `assetFileName(kind, name): String?`, the file name a call ends up at, from the literal
  alone: the query string removed, the last path segment taken, and the kind's extension added
  when there was no query and the name does not already end in it. Null for an external URL. The
  resolver and the indexer both use it, so the two cannot drift apart on these rules.
- `resolveAssetFiles(project, settings, viewFile, kind, name): List<VirtualFile>`, the forward
  direction, taking over the body of `extractAssetPathFromMethodCall` and gaining the rules it
  lacks: the extension already present, the query string, the leading `/`, external URLs, and
  the three corrections under "Plugins and themes". It returns a list because of themes.
- `webrootOfFile(project, settings, file)`, non-null when a file is under a webroot: the app's,
  a configured plugin's or a configured theme's, found the way `assetDirectoryFromViewFile` and
  `parseAndLookupPlugin` find them. Any such file can be named by a call. A leading-slash name
  reaches anywhere in the webroot, `image()` adds no extension, and a query string stops `css()`
  and `script()` adding theirs, so neither the directory nor the extension rules a file out.
- `isRecognizedAsset(file): Boolean`, which decides only whether the toolbar icon shows: a
  `.css` or `.js` file, an image file type, or any file under `img`. It is narrower than
  `webrootOfFile` on purpose, since an icon on `index.php` and `.htaccess` would be noise.

`AssetGotoDeclarationHandler` and `AssetCompletionContributor` call the shared functions. Their
existing tests cover the move.

### 3. Asset usage index (`view/assetusageindex/`)

A `FileBasedIndex` over PHP files recording every `css`, `script` and `image` call with a string
first argument, or an array of strings.

- Key: `assetFileName` of the call, so `my-css.css` for `css('my-css')`, `css('my-css.css')` and
  `css('my-css.css?v=1')`, and `logo.png` for `image('logo.png?v=1')`. The kind is not in the
  key: `image('/css/shared.css')` and `css('shared')` name the same file and belong under the
  same key. An indexer sees one file's content and no settings, so it cannot tell a plugin
  prefix from a dotted file name or know which webroot the call means. The key is deliberately
  only a candidate filter, and a dotted name is recorded under both of its readings.
- Value: the kind and offset of each string literal with that key.
- The indexer walks the AST the way `ViewFileDataIndexer` does and matches the same receiver
  shape as `AssetMethodPatterns`, so the index and the goto handler agree on what a call is.

#### Which calls count

`AssetMethodPatterns` accepts `$this->Anything->css(...)`: it checks `$this` and the method name
and not that the field is `Html`. That stays, in both directions, as a decision rather than an
accident:

- A helper under another name is supported: an app's own `$this->MyHtml->css()` extending or
  wrapping `HtmlHelper`, and `$this->Url->css()`, `script()` and `image()`, which resolve names
  identically (`testHtmlHelperUsesTheSameUrl`).
- Requiring the field to be `Html` is a guess by name too. An indexer cannot resolve types, so it
  could not tell an aliased or replaced `Html` from the framework's.
- The cost is small. An unrelated `$this->Other->css('shared')` is listed only when `shared`
  resolves to the very file that is open, since every candidate goes through the forward
  resolver. A helper whose `css()` means something else would have to be passed the name of a
  real stylesheet.

If false positives do turn up, the place to tighten is the filter in step 4, by resolving the
receiver's type there and accepting `HtmlHelper`, `UrlHelper` and their subclasses. That keeps
custom helpers that extend the framework's, and loses ones that only delegate to it.

A separate index rather than a new `ElementType` in `ViewFileIndex`: that index is keyed by view
path and its value carries view-specific fields, and adding assets would mean bumping its version
and re-indexing every project for an unrelated feature.

### 4. Finding users (`view/AssetUsages.kt`)

`assetUsages(project, settings, assetFile): List<PsiElement>`:

1. return nothing unless `webrootOfFile` finds a webroot;
2. read the candidates under the file's name from the index;
3. run each candidate through `resolveAssetFiles` and keep those whose result includes
   `assetFile`.

The reverse direction is the forward direction filtered, so the two cannot disagree: a call is a
user of a file exactly when goto declaration on that call opens the file. Plugin prefixes, themes
and subdirectories (`css('admin/forms')`) need no reverse logic of their own.

`assetUsages` is a plain synchronous function that needs a read action and smart mode, and each
caller supplies them. `GotoRelatedProvider.getItems()` has to return its items directly, so the
provider checks for dumb mode and calls it inline, as `ElementToUsagesGotoRelatedProvider` does
with `directReferencesTo`. The toolbar action wraps the call in a smart-mode non-blocking read
action, as `tryToNavigateFromView` does.

### 5. Toolbar action (`view/GotoAssetUsagesAction.kt`)

A new action in `EditorContextBarMenu` with `CakeIcons.LOGO_PNG`, text "Go to Asset Users".

- `update()` runs on a background thread, shows the action when the plugin is enabled and
  `isRecognizedAsset` holds, and hides it otherwise.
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
and is the route for editors that have no floating toolbar. It answers for any file
under a webroot, so a file the icon skips
can still list its users here.

### 7. Tests

Under `src/test/kotlin`, cake5 first, then the other versions:

- `AssetUsagesTest`: one user, several users, no users, an array argument, a name written with
  its extension, a subdirectory, a plugin asset from a `Plugin.name` call, an app asset used
  unprefixed from a plugin's view, a theme asset used from an app view, a dotted file name that
  is not a plugin (`jquery.min`), a same-named file in another plugin that must not be
  listed, a file outside `css` reached by a leading-slash name, a call on a helper other than
  `Html` that names the file, which is listed, one that names a different file, which is
  not, a stylesheet named by both `css('shared')` and `image('/css/shared.css')`, which
  lists both, and `image('logo.png?v=1')` and `css('shared.css?v=1')`, which are listed for
  `logo.png` and `shared.css`.
- `GotoAssetUsagesActionTest`: the action is visible in `webroot/css`, `webroot/js` and
  `webroot/img` files and in `webroot/vendor/x.css`, and hidden in a view, a controller, a CSS
  file outside any webroot and a non-asset file inside one, such as `webroot/index.php`.
- `AssetToUsagesGotoRelatedTest`: the items and their groups, and a webroot file with no icon
  that an `image()` call names.
- `AssetGotoDeclarationTest` gains the cases the shared resolver adds: the extension already
  present, a query string, a leading `/`, an external URL that resolves to nothing, an unprefixed name in a
  plugin's view, a vendor-namespaced prefix, a name a theme shadows, and a call on a helper
  other than `Html`, pinning the receiver decision.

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
- **Fragments.** A `#fragment` on a name is presumably handled like a query string. Not pinned.
- **Non-literal names.** `css($name)` and `css('theme-' . $variant)` are not indexed.

## Out of scope

- Methods with other names that take an asset name: `Url->assetUrl()`, `Html->meta('icon')`,
  `Html->media()` and `Html->scriptBlock()`.
- Calls that are not on a field of `$this`, such as `$html->css()` or `$this->css()` inside a
  helper.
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

### Session #2

Review comments on the plan, all three accepted as problems:

- `assetUsages` was specified as running in a non-blocking read action, which a
  `GotoRelatedProvider` cannot wait on. It is now synchronous, with the toolbar action doing the
  wrapping.
- The receiver match was inherited from `AssetMethodPatterns` without saying that it accepts any
  helper. The match stays as it is, on purpose, and is now stated and tested; see "Which calls
  count". This also brings `$this->Url->css()` and its siblings into scope.
- Leading-slash names made forward navigation reach files the icon did not cover. Asset
  recognition now goes by the file under any webroot, not by the `css`, `js` and `img`
  directories.

A follow-up comment on that last change: a file has more than one kind, since `image()` adds no
extension and so can name any file, a stylesheet included. Recognition now returns a set of kinds
and the lookup asks the index for each. That made every webroot file nameable, so showing the
icon became a separate, narrower question from finding the users.

### Session #3

Two more review comments, both accepted.

- A file can be named by more than one kind of call, and the lookup asked the index about one.
- Query strings were listed as known and then left out of the resolver and the index key.
  `testQueryStringIsKeptAndSuppressesTheExtension` now pins them on all four versions.

The query string rule undid the fix for the first: with a query, `css()` and `script()` add no
extension, so they too can name any file, and a set of kinds per file says nothing. The kind left
the index key, which is now just the file name, and `assetFileName` became the one place that
turns a literal into that name for both the resolver and the indexer.

### Session #4

Implemented steps 2 to 7.

- `cake/CakeAssets.kt` holds `AssetKind`, `assetFileName`, `resolveAssetFiles`, `webrootOfFile`
  and `isRecognizedAsset`. The goto handler and completion call it, and
  `assetDirectoryFromViewFile` is gone. Completion in a plugin's view now lists the app's assets
  unprefixed, as the framework resolves them, rather than the plugin's.
- The app's webroot is the `webroot` beside the configured composer.json on CakePHP 3 to 5, and
  the CakePHP 2 app directory's `webroot`. The view file only decides that a call is in a view.
- A vendor-namespaced prefix matches a plugin by its plugin name or by its namespace written with
  slashes (`\Acme\Vendored` is `Acme/Vendored`).
- `assetFileNameCandidates` gives the index both readings of a dotted name.
- The index is `view/assetusageindex/`. `assetUsages` checks each candidate against
  `AssetMethodPatterns` as well as the resolver, so the literal is one goto declaration acts on.
- The navigate-or-popup handling moved to `openNavigationTargets` in `ViewNavigationPopup.kt`. It
  takes a null editor and centres the popup, for editors that are not text editors.

Where the code differs from the plan:

- `webrootOfFile(settings, file)` takes no project, since every webroot it knows comes from the
  settings.
- `isRecognizedAsset(file, webroot)` takes the webroot so it can tell a file is under `img`.
  `update()` calls both functions.

Tests: `AssetUsagesTest` on all four versions, and `GotoAssetUsagesActionTest`,
`AssetToUsagesGotoRelatedTest` and the new `AssetGotoDeclarationTest` cases on CakePHP 5. The
resolver's rules on 2 to 4 are covered through `AssetUsagesTest`, not separate goto declaration
cases.

Still to check in a running IDE: the toolbar icon in CSS, JS and image editors, and whether the
shared `ctrl alt shift HOME` shortcut goes to whichever of the two actions is enabled.
