# Templates of the other version when both versions are enabled

## Problem

With both CakePHP 2 and CakePHP 3+ enabled, the templates of a controller or cell are also looked
for by the other version's conventions. In a project with a CakePHP 2 app in `app/` beside a
CakePHP 5 app in `src/` and `templates/`:

| Class | Marker targets and create locations today | Expected |
| --- | --- | --- |
| `app/Controller/PostsController.php` | `templates/Posts/index.php`, `app/View/Posts/index.ctp` | `app/View/Posts/index.ctp` |
| `src/Controller/PostsController.php` | `templates/Posts/index.php`, `app/View/Posts/index.ctp` | `templates/Posts/index.php` |

## Investigation

`mainTemplatesDirs` (`cake/TemplatesDir.kt`) gives the templates directories of a top source
directory. It is handed a `TopSourceDirectory`, which is already an `AppDirectory` (CakePHP 2) or a
`SrcDirectory` (CakePHP 3+), but it does not look at which. It reads `cakeTwoEnabled` and
`cakeThreeOrLaterEnabled` instead, and with both on it probes every version's directory names
around whichever directory it was given:

- beside a CakePHP 2 `app/`, it finds the project's `templates/`, the parent directory's;
- in a CakePHP 3+ `src/`, it finds `src/View`, which every such app has for its view classes.

Its two callers, `ClassTemplateLookup.of` and `outsideViewResolution` in
`view/template/TemplateLookup.kt`, keep only the conventions of each directory found, and look the
template up once for each. So the stray directory makes the lookup run again by the other
version's conventions, against that version's app.

Nothing matches on the subtypes of `TopSourceDirectory` anywhere in the main source.

## Plan

1. `BothVersionsTemplateLookupTest` in the `cake2` tests, beside the other `BothVersions` tests,
   with a CakePHP 2 controller and a CakePHP 5 controller in one project. For each, the marker's
   targets and its create locations stay in the controller's own app. Written first, and failing.
2. `mainTemplatesDirs` chooses by the kind of `TopSourceDirectory`: `View` for an `AppDirectory`,
   and `templates` and `Template` for a `SrcDirectory`. It no longer takes the settings. The two
   places that make a `TopSourceDirectory`, `appOrSrcDirectoryFromSourceFile` and
   `appTemplatesDirs`, already check that its version is enabled.

With one version enabled nothing changes: the only `TopSourceDirectory` made is that version's.

Not changed: `appOrSrcDirectoryFromSourceFile` still tries CakePHP 3+ before CakePHP 2 at each
level, and `templatesDirectoryOfViewFile` still reads the two settings.

### After review

Two cases the first change left, both from review of the PR:

1. **A configured CakePHP 2 plugin outside the app directory.** From
   `plugins/Blog/Controller/PostsController.php` the walk in `appOrSrcDirectoryFromSourceFile`
   passes the plugin and reaches the project's `src`, so the controller gets a `SrcDirectory`.
   Before step 2 the `src/View` probe gave it CakePHP 2 conventions by accident. After it, it has
   only CakePHP 3+ ones, and its marker goes to `templates/` and not to `plugins/Blog/View`.
   The walk now stops at the directory of a configured CakePHP 2 plugin, as an `AppDirectory`,
   which is what `isCakeTwoController` already takes such a controller for.
2. **No templates directory of its own.** When the class's top source directory has no templates
   directory, the lookup falls back to the app's, for a plugin that has none. The fallback took
   the first app that has one, CakePHP 3+ first, whichever version the class is. It now takes
   only the app of the version the top source directory is of. A class under no top source
   directory keeps the first app that has one.

A CakePHP 2 controller whose app has no `View` directory, and a CakePHP 5 one whose app has no
`templates`, get no marker, rather than one into the other app. That is what a project with one
version enabled does, as `unify-template-lookup.md` settled: "A controller gets no marker now
when the app has no templates directory. Keep that."

### Assumption tests

None are added. The fix relies only on where each version keeps its templates, and an assumption
test runs one version of the framework, so it cannot show two apps side by side. The nearest in
the catalogue is `testTemplatesDirectoryOfTheOtherKindIsNotLookedIn`, for `src/Template` beside
`templates` in one CakePHP 3+ app.

## Implementation Progress

### Session #1

- `BothVersionsTemplateLookupTest` failed in all four tests before the change, each listing both
  `templates/Posts/index.php` and `app/View/Posts/index.ctp`.
- `mainTemplatesDirs` changed as planned. The four tests pass, with the other `BothVersions` tests
  and `ClassTemplateLookupTest` for every version.
- The whole suite passes: 6,078 tests in 359 classes.

### Session #2

- Merged `main`, for the code organization moves.
- `BothVersionsTemplateLookupTest` no longer makes both templates directories in `setUp`, so a
  test can leave one out. Five tests were added for the two cases in "After review", and failed
  before the change: the configured plugin's targets and create locations were under
  `templates/`, and a controller with no templates directory of its own had a marker into the
  other app.
- `appOrSrcDirectoryFromSourceFile` and the fallback in `TemplateLookup.kt` changed as described
  there. The nine tests pass, with the lookup, plugin, goto declaration, line marker, nested and
  theme tests of every version: 1,545 tests in 65 classes. The whole suite is left to CI, since
  the PR is open.
