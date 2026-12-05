# Project-relative paths when creating a view file from a view

## Problem

The gutter marker on `$this->element()` and `$this->render()` in a view file offers "Create ..."
actions. In a CakePHP 4 or 5 project they carry the absolute filesystem path, so "Create Custom
View File" opens its dialog on `/home/me/project/templates/element/box.php`.

The same action from a controller offers `templates/Movie/custom.php`, relative to the project
root. The view-file marker should do the same:

| Call | Offered paths, in order |
| --- | --- |
| Unprefixed, in an app view only app controllers render | `templates/element/box.php` |
| Unprefixed, in a view a plugin's controller renders | `plugins/Blog/templates/element/box.php`, `templates/element/box.php` |
| Prefixed (`Blog.box`), and the plugin has a directory | `plugins/Blog/templates/element/box.php` |
| Prefixed (`Blog.box`), and the plugin is configured but has no directory | `templates/element/box.php` |

Which paths are offered, and their order, is what `viewCallResolution` already decides and is not
changed here: a plugin's view that only an app controller renders offers the app path alone, as
in the first row. Only the spelling of each path changes. "Create Custom View File" opens on the
first path.

Plugin paths stay relative to the project root, not to the plugin, so that the plugin the file
lands in is visible in the path.

## Investigation

The paths from a controller and the paths from a view file are built in different places:

- Controller: `allTemplatePathsFromTopSourceDirectory` (`cake/CakePaths.kt`) calls
  `pathRelativeToProjectRoot(projectDir, templatesDirectory)`.
- View file: `viewCallResolution` (`view/ViewCallResolution.kt`) builds each `ViewPath` from
  `TemplateRoot.path(projectDir)`, which calls
  `pathRelativeToProjectRoot(projectDir, base)` and appends `subPath`.

`pathRelativeToProjectRoot` (`Files.kt`) starts with the target's name and walks up from the
target's *parent* until it reaches the project root. It never compares the target itself with the
project root. When the target is the project root, the walk starts above it and runs to the
filesystem root, giving the absolute path.

For a CakePHP 4/5 app, `TemplateRoots.app` uses the app directory's parent as `base` and
`"templates"` as `subPath`. In a project opened at the application root that `base` is the
project root, which is the failing case. The controller side passes the `templates` directory
itself, which is always below the project root, so it is not affected.

Not affected, because `base` is below the project root:

- CakePHP 3 (`base` is `src`) and CakePHP 2 (`base` is `app`).
- Plugins (`base` is `plugins/Blog`), unless the project is opened at the plugin's own directory.

The existing tests in `ViewCallResolutionTest` do not catch it because the fixture apps are
nested (`cake5/templates/...`), so `base` is never the project directory.

### Creating the file

`CreateViewFileAction` treats `destinationPath` as relative to the project directory:
it creates `"${baseDir.path}/${parentDir}"` and then looks up
`baseDir.findFileByRelativePath(parentDir)`. With an absolute `destinationPath` this is wrong
too, so the non-editable "Create templates/element/box.php" actions are likely broken in the same
projects, not only the text in the custom dialog. To confirm with a test before fixing.

## Plan

1. Reproduce in a test: a CakePHP 5 app whose root is the project directory, asserting
   `createPaths` for an element call is `templates/element/box.php`. `Cake5BaseTestCase` nests
   the app under `cake5/` in two ways, and both have to change for the test to leave the nested
   layout:
   - `composerJsonPath` is `cake5/composer.json`, and `Settings.rootDirectory` is that file's
     directory. The test sets `composerJsonPath = "composer.json"`, so the root is the project
     directory (with the file copied there, or absent, which falls back to the project
     directory as `AnchoredPluginPathTest` relies on).
   - `controllerDirectory` and `templatesDirectory` are `cake5/src5/Controller` and
     `cake5/templates`. The test overrides them to `src5/Controller` and `templates`, and
     writes its plugin files under `plugins/Blog`.
2. Fix `pathRelativeToProjectRoot` so a target that is the project root gives an empty path, and
   have `TemplateRoot.path` join `basePath` and `subPath` without a leading slash when `basePath`
   is empty. Alternatively, compute the path in `TemplateRoot.path` without calling the helper
   for the root case. Prefer fixing the helper, since every caller wants a relative path.
3. Check a target outside the project root (a plugin configured outside the project, or a
   project opened below the app root). The helper returns the absolute path there today.
   Decide whether to leave that as is; `CreateViewFileAction` cannot create such a file either
   way.
4. Add root-level tests for the remaining rows of the table, and for `render()`:
   - an unprefixed name in a view a plugin's controller renders,
   - a prefixed name whose plugin has a directory,
   - a prefixed name whose plugin is configured but has no directory.

   Then port to cake4. Cake 3 and 2 get a test only if the root-level layout can reach the same
   branch.
5. Test that `CreateViewFileAction` creates the file at the offered path in the root-level
   layout.

## Assumption tests

The fix itself, the spelling of a path, depends on nothing CakePHP does at runtime. The table of
offered paths does: a file created at an offered path has to be the one CakePHP then renders for
the call. Each row relies on:

| Row | Assumption tests |
| --- | --- |
| Unprefixed, only app controllers render | `ElementResolutionTest::testAppTemplateDoesNotReachPluginElementUnprefixed`, `ViewToViewResolutionTest::testRenderFromTemplateResolvesInControllerDirectory` |
| Unprefixed, a plugin's controller renders | `ElementResolutionTest::testPluginTemplatePrefersPluginElement`, `testPluginTemplateFallsBackToAppElement`, `testElementInFallbackTemplateResolvesInControllerPlugin`; `ViewToViewResolutionTest::testRenderFromPluginTemplateFindsPluginTemplate`, `testRenderFromPluginTemplateFallsBackToAppTemplate` |
| Prefixed, the plugin has a directory | `ElementResolutionTest::testAppTemplateRendersPrefixedPluginElement`, `ViewToViewResolutionTest::testPrefixedRenderFromAppTemplateFindsPluginTemplate` |
| Prefixed, the plugin has no directory | `ElementResolutionTest::testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement`, `ViewToViewResolutionTest::testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate` |

The last row's two tests were added in session #2. Before them, the fallback to the app was only
tested for a plugin that has a templates directory but lacks the file
(`testPrefixedElementFallsBackToAppElement`), which is not the case the row offers the app's path
for.

## Open questions

None are open. Answered in session #2:

- Whether the labels of the non-custom actions showed the same absolute path. They did, in one
  case. A name with a single create path is labelled with its path under the templates
  directory (`element/box.php`), which was never absolute. A name with several
  (`ViewFileLineMarker.allViewPathsOf`) is labelled with `fullPath`, so the app's entry in the
  second row of the table read as an absolute path. It comes from the same `ViewPath`, so the fix
  covers it, and `RootLevelViewCallResolutionTest` asserts the `fullPath` of both entries.

## Decisions

- A target outside the project root keeps its absolute path. Only a plugin configured outside
  the project, or a project opened below the app root, reaches it, and that is an edge case to
  leave as it is.

## Plan for session #3

Implemented; see session #3 under "Implementation Progress".

1. `RootLevelViewFileLineMarkerTest` (cake5): build the create popup from the marker of a missing
   element in a root-level app, and assert each action's title and destination path.
   - One create path: `Create element/box.php`, then `Create Custom View File`, both for
     `templates/element/box.php`.
   - Two create paths (a plugin's controller renders the view):
     `Create plugins/Blog/templates/element/box.php`, `Create templates/element/box.php`, then
     `Create Custom View File` on the plugin's path.
2. Make `CreateViewFileAction` create the parent directory under the project directory, which is
   step 5 of the first plan. `createDirectoriesIfMissing` in `Files.kt` takes the project
   directory and the relative path, calls `VfsUtil.createDirectoryIfMissing(baseDir, parentDir)`
   and returns the directory, or null when it cannot be created. The action is its only caller.
   That replaces both the local-filesystem path string and the `findFileByRelativePath` lookup
   that returned without an error, so a directory that cannot be created always shows
   "Failed to create directories".
3. Test in the same class that performing the non-editable actions of the two-path case creates
   `plugins/Blog/templates/element/box.php` and `templates/element/box.php`.

   Risk: loading the view file template in tests logged a "Duplicate bundled template" error in
   session #1. If that fails the test, steps 2 and 3 leave this branch, and step 5 of the first
   plan stays open, listed under "Open questions" with what blocked it. It is then verified in a
   later session by one of:
   - a test, once the PHP plugin is on the test classpath only once, or with the template text
     passed to the action so the test does not load the bundled template;
   - by hand, in a CakePHP 5 project opened at the app root: choose each create action on a
     missing `$this->element()` in a view a plugin's controller renders, and check that the
     file appears at the path the action names.

No assumption tests: these steps are about the plugin's own labels and file creation.

## Implementation Progress

The path fix is complete and merged (#342). Step 5, testing that `CreateViewFileAction` creates
the file, was done in session #3.

### Session #1

- `RootLevelViewCallResolutionTest` (cake5) reproduced the bug: the app path came out as the
  fixture's absolute path (`//src/templates/element/box.php`) while plugin paths were already
  relative.
- `pathRelativeToProjectRoot` returns an empty path when the target is the project root, and
  `TemplateRoot.path` joins only the non-empty parts. The cake5 tests cover all four rows of the
  table and `render()`, and pass; the existing `ViewCallResolutionTest` and
  `AnchoredPluginPathTest` still pass.
- Ported to cake4. Cake 3 and 2 get no test: their `base` is `src` or `app`, which is below the
  project root unless the app directory is configured as blank, so they cannot reach this branch.
- Targets outside the project root are left as they were (an absolute path). The action cannot
  create a file there either way, and no caller offers one in a supported layout.
- Step 5 is not done. `CreateViewFileAction` builds `"${baseDir.path}/${parentDir}"` and creates
  it with `VfsUtil.createDirectoryIfMissing(String)`, which goes through the local filesystem.
  The light test fixture's project is in the `temp://` filesystem, so the action finds no
  directory and returns without creating anything or showing an error. Asserting that the file
  is created needs the action to create the directory relative to `baseDir`
  (`VfsUtil.createDirectoryIfMissing(baseDir, parentDir)`), which is a change to propose
  separately. Loading the view file template in tests also logs a "Duplicate bundled template"
  error, because the PHP plugin is on the test classpath twice. Now that the offered paths are
  relative, the action's `baseDir`-relative handling matches them.

### Session #2

After the branch merged (#342), reviewed this log against `main`.

- The plan said no assumption tests were needed. The offered paths do rest on CakePHP's
  fallback order, so the "Assumption tests" section now names the tests each row relies on.
- The fourth row had no test of its own, so added
  `testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement` and
  `testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate` on all
  four versions. They pass: a loaded plugin with no templates directory falls back to the app's
  file, as the row assumes. Cake 3, 4 and 5 use the existing `Acme/Vendored` plugin, and Cake 2
  gets a new `Bare` plugin with no `View` directory.
- Answered the open question on action labels, and recorded the two remaining items as
  follow-ups with recommendations.

### Session #3

- Step 1 is done: `RootLevelViewFileLineMarkerTest` (cake5) asserts the title and path of each
  create action for the one-path and two-path cases, and passes.
- Step 2 is done: `createDirectoriesIfMissing(baseDir, relativePath)` returns the directory
  created with `VfsUtil.createDirectoryIfMissing(baseDir, parentDir)`, or null, and the action
  shows "Failed to create directories" on null instead of returning silently.
- Step 3 is done: performing the two non-editable actions of the two-path case creates
  `plugins/Blog/templates/element/box.php` and `templates/element/box.php`. The test fails
  against the old action, which created nothing in the `temp://` project.
- The "Duplicate bundled template" error did fail the test, as the plan's risk said. Rather than
  take steps 2 and 3 off the branch, the test runs the actions under a `LoggedErrorProcessor`
  that ignores only that message. It is test-only, so it needed neither of the plan's fallbacks
  (fixing the classpath, or passing the template text to the action).
- The error happens because the test IDE loads `php.jar` twice: once from the test classpath and
  once from the sandbox's `plugins-test`. Fixing the build so it loads once, and then removing the
  workaround, is planned as a follow-up in `dedupe-php-plugin-test-classpath.md`.
