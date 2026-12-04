# Project-relative paths when creating a view file from a view

## Problem

The gutter marker on `$this->element()` and `$this->render()` in a view file offers "Create ..."
actions. In a CakePHP 4 or 5 project they carry the absolute filesystem path, so "Create Custom
View File" opens its dialog on `/home/me/project/templates/element/box.php`.

The same action from a controller offers `templates/Movie/custom.php`, relative to the project
root. The view-file marker should do the same:

| Call is in | Offered path |
| --- | --- |
| An app view | `templates/element/box.php` |
| A plugin view, or names a plugin | `plugins/Blog/templates/element/box.php` |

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
   `createPaths` for an element call is `templates/element/box.php`. This needs a fixture layout
   where the app is not nested under `cake5/`; work out the least invasive way to get one
   (copying the fixture to the project root in `setUpTestFiles()`, or pointing the project
   directory at `cake5`).
2. Fix `pathRelativeToProjectRoot` so a target that is the project root gives an empty path, and
   have `TemplateRoot.path` join `basePath` and `subPath` without a leading slash when `basePath`
   is empty. Alternatively, compute the path in `TemplateRoot.path` without calling the helper
   for the root case. Prefer fixing the helper, since every caller wants a relative path.
3. Check a target outside the project root (a plugin configured outside the project, or a
   project opened below the app root). The helper returns the absolute path there today.
   Decide whether to leave that as is; `CreateViewFileAction` cannot create such a file either
   way.
4. Add the same test for a plugin view (`plugins/Blog/templates/element/box.php`) and for
   `render()`, then port to cake4. Cake 3 and 2 get a test only if the root-level layout can
   reach the same branch.
5. Test that `CreateViewFileAction` creates the file at the offered path in the root-level
   layout.

No assumption tests are needed: this is about how the plugin renders a path, not about what
CakePHP does at runtime.

## Open questions

- Whether the labels of the non-custom actions (`ViewFileLineMarker.allViewPathsOf` uses
  `fullPath` as the label when a name has several create paths) show the same absolute path.
  They come from the same `ViewPath`, so the fix should cover them.
