# "Missing view file" inspection

## Goal

Report a call that names a view file no file exists for, with a quick fix that creates it, so
the file can be created from the keyboard with Alt-Enter. This is the alternative issue #95
describes, and step 6 of `features/2026/11/view-file-line-markers.md`, which was left for a
follow-up.

It covers:

- In view files: `$this->element()` and `$this->render()`.
- In controllers: the explicit forms the line marker already handles, `$this->render()`,
  `$this->viewBuilder()->setTemplate()` and `$this->view = ...`.
- In cell classes: `$this->viewBuilder()->setTemplate()`, which the same marker handles.

Out of scope:

- An action's implicit template. Many actions redirect or return a response and never render,
  so a missing one is not an error.
- `cell()` calls. `MissingCellInspection` and `MissingCellActionInspection` cover the class
  and the action, and the marker offers the template.
- Layouts (`$this->layout`, `setLayout()`), which the markers don't cover either.
- `$this->extend()`. The markers do not cover it, so there is no lookup to share. A
  follow-up can add the marker and the inspection together.

## Closing issue #95

The gutter icons the issue asks for shipped in PR #336, with #342 and #344 after it. This
inspection is the last part of the issue, so the PR description for this branch should say
`Closes #95`, which closes the issue when the PR merges. #336 only mentioned the number, which
is why the issue is still open.

## What exists

- `viewCallResolution` (`view/ViewCallResolution.kt`) gives, for an `element` or `render` name
  in a view file, the `candidates` the name is looked for at and the `createPaths` it can be
  created at, the default first. It returns null when the call names no file there, such as a
  relative `render()` in an element or layout. `ViewCallResolution.files()` gives the
  candidates that exist.
- `ViewFileLineMarker` (`view/ViewFileLineMarker.kt`) takes the names of a call with
  `templateNamesFromExpression`, resolves each, and hands the files and the create paths to
  `viewFileGutterMarker`. The inspection needs the same two answers, without the marker.
- `ControllerMethodLineMarker` (`controller/ControllerMethodLineMarker.kt`) does the same in
  controllers through `actionNamesFromRenderCall`, `actionNamesFromViewBuilderCall` and the
  field assignment form, ending in `relatedItemLineMarkerInfo`, which works out the files and
  the `AllViewPaths` together.
- `createViewActionPopupFromAllViewPaths` (`ViewNavigationPopup.kt`) builds the create popup
  from an `AllViewPaths`, and `createViewFile` (`controller/CreateViewFileAction.kt`) writes
  one file.
- `MissingCellInspection` with `CreateCellQuickFix`, and `MissingCellActionInspection` with
  `CreateCellActionQuickFix`, are the model: a `PhpInspection` registered in `plugin.xml`
  with a description under `inspectionDescriptions/`, reporting on the name literal, and a
  quick fix that does not start in a write action, has no preview, and works the missing
  thing out again from the call when applied.

## What CakePHP does

Already in the catalogue (`src/test/php/README.md`):

- A missing element throws `MissingElementException` on CakePHP 3, 4, 5 and 6. On CakePHP 2
  it is a notice, and the page still renders (`testAppTemplateDoesNotReachPluginElementUnprefixed`
  and the two rows like it).
- Where each name is looked for: the `ViewToViewResolutionTest` assumptions the line markers
  were built on, and the fallbacks from a plugin to the app.

Added for this feature, and passing:

- `testMissingElementWithIgnoreMissingRendersNothing` (`ElementResolutionTest`, every version):
  `element('nowhere', [], ['ignoreMissing' => true])` renders nothing and does not fail. Such
  a call is not reported.
- `testRenderOfMissingTemplateFromTemplateFails` (`ViewToViewResolutionTest`, every version):
  a `render()` in a template naming a missing template throws `MissingTemplateException`,
  `MissingViewException` on CakePHP 2.
- `testBuilderSetTemplateOfMissingTemplateFails` (`TemplateResolutionTest`, CakePHP 3 to 6)
  and `testViewPropertyOfMissingTemplateFails` (CakePHP 2): the same for a controller's
  `setTemplate()` and `$this->view`. A controller's `render()` was already covered by
  `testAppControllerDoesNotReachPluginTemplateUnprefixed`.
- `testMissingElementIsSilentWithDebugOff` (`ElementResolutionTest`, CakePHP 2): with `debug`
  off a missing element renders nothing and gives no notice. So on CakePHP 2 a missing
  element never stops the page, and in production nothing says it is missing.

Added in session #3, for what the review of session #2 found, and passing. One did not hold
as the plan read it, the `plugin` option on CakePHP 3 to 6:

- **An element in the framework's own templates is found.**
  `testElementInFrameworkTemplatesIsFound` (`ElementResolutionTest`, every version):
  `element('plugin_class_error')` renders from `vendor/cakephp/cakephp/templates/element` on
  CakePHP 4 to 6 and from `src/Template/Element` on 3, and `element('sql_dump')`, which the
  stock CakePHP 2 layout calls, from `lib/Cake/View/Elements`.
- **An element under a routing prefix is found** (`ElementResolutionTest`, CakePHP 3 to 6).
  Under the prefix `Admin` an element is looked for in `Admin/element/` ahead of `element/`
  (`testElementUnderRoutingPrefixIsFound`, `testElementUnderRoutingPrefixShadowsAppElement`).
  Under `Admin/Reports` it is looked for in `Admin/Reports/element/`, then `Admin/element/`,
  then `element/` (`testElementUnderNestedRoutingPrefixShadowsOuterPrefix`,
  `testElementUnderOuterRoutingPrefixIsFoundFromNestedPrefix`). On CakePHP 2 a prefix adds
  no directory (`testRoutingPrefixAddsNoElementDirectory`).
- **An inherited action renders from the subclass's directory.**
  `testRenderInInheritedActionUsesSubclassDirectory` (`TemplateResolutionTest`, every
  version): a `render('from_base')` in `RoutedBaseController` renders `Routed/from_base`
  when `RoutedController` runs it, with a `RoutedBase/from_base` there to be passed over.
- **The `plugin` option of `element()`.** On CakePHP 2 `['plugin' => 'Probe']` prefixes the
  name with the plugin, as the plan had it (`testElementPluginOptionNamesThePlugin`). On
  CakePHP 3 to 6 the plan was wrong. `['plugin' => false]` does not stop a `Plugin.name`
  prefix being read: `element('Probe.plugin_only', [], ['plugin' => false])` still renders
  the plugin's element (`testElementPluginOptionFalseStillReadsThePluginPrefix`). What it
  stops is the fallback to the controller's plugin for an unprefixed name: in a plugin
  controller's template, `element('shared', [], ['plugin' => false])` renders the app's
  element, not the plugin's (`testElementPluginOptionFalseSkipsTheControllerPlugin`).
- **A data view's template is in a subdirectory, not under another extension.** With
  `JsonView`, whose `subDir` is `json`, a controller's `render('sub_dir_target')` renders
  `Widgets/json/sub_dir_target` with the usual extension, and not the `Widgets/sub_dir_target`
  beside it (`testTemplateUnderSubDirIsFoundInTheSubdirectory`, every version). The same for
  `setTemplate()` (`testBuilderSetTemplateUnderSubDirIsFoundInTheSubdirectory`, CakePHP 3 to
  6) and `$this->view` (`testViewPropertyUnderSubDirIsFoundInTheSubdirectory`, CakePHP 2).
  A `render()` in a template finds its template beside the calling template, in the
  subdirectory once: `Widgets/json/sub_dir_other`
  (`testRenderFromTemplateUnderSubDirIsFoundInTheSubdirectory`, `ViewToViewResolutionTest`,
  every version). `element()` does not read `subDir` (`testElementIgnoresSubDir`), and an
  element only in `element/json` is not found
  (`testElementInSubDirOfElementDirectoryIsNotFound`).
- **A cell's missing template fails.** `testCellBuilderSetTemplateOfMissingTemplateFails`
  (`CellTest`, CakePHP 3 to 6): a `setTemplate('nowhere')` in a cell action throws
  `MissingCellTemplateException`, `MissingCellViewException` on CakePHP 3.

## Plan

### 1. Assumption tests

The five listed first were done in session #1, and the ones found in session #2 in
session #3. Done.

### 2. Bring the branch up to date

The branch is seven commits behind `main` (PR #364). Merge `main` first: it adds the
`helper()` test helper and changes `AGENTS.md`, `CHANGELOG.md` and `BaseTestCase`, none of
which the two commits here touch.

### 3. Teach `viewCallResolution` the two places it misses

Both are missing candidates today, so the marker shows a plus for a file that exists. That
is a small wrong in a gutter and a false warning in an inspection.

- **The framework's templates.** A candidate after the app and the themes, never a create
  path. `TemplateRoots` gets a root for it: `vendor/cakephp/cakephp/templates` on CakePHP 4
  to 6, `vendor/cakephp/cakephp/src/Template` on 3, and `lib/Cake/View` (or the Composer
  copy of it) on 2.
- **Routing prefix directories for elements.** The prefix is the calling file's directory
  above the controller's, which the rendering controllers already say. For each prefix part,
  outermost last, `Prefix/element/name` is a candidate ahead of `element/name`. The create
  paths stay as they are, with `element/name` the default.

Each has a marker test (the cake icon, not the plus), in its own commit ahead of the
inspection.

### 4. Share the lookup between the markers and the inspection

What the inspection needs is not quite what the markers compute, so this is more than moving
code:

- **Names with the literal that spells them.** `templateNamesFromExpression` gives strings,
  and follows variables. Add a sibling that gives each name with its `StringLiteralExpression`
  and says whether it was reached through a variable. The existing function is built on it.
- **In view files.** Pull what `ViewFileLineMarker` does between the pattern match and
  `viewFileGutterMarker` into a function giving, for each name, its resolution and files.
  The marker flattens them as it does now.
- **In controllers.** `relatedItemLineMarkerInfo` is private and works out one
  `AllViewPaths` for every name of the call together, so a call naming one file that exists
  and one that does not cannot be told apart. Pull the lookup out, and have it run for one
  name at a time: the name under each template path the builder can have, as
  `renderedTemplateNamesUnderPaths` gives them. The result keeps, for each name, its own
  files and its own create paths, so the quick fix on a literal offers that name's places
  only. A name is missing when none of its files exist.
- **Data views.** A template in a data view subdirectory (`Widgets/json/name`, for each of
  `settings.dataViewExtensions`) counts as an existing file for the name, and is never a
  create path of the quick fix. The controller lookup has these as `dataViewPaths` already,
  for the default name only, so running it one name at a time covers every name. A
  `render()` in a view file needs nothing new: under a data view the calling template is
  itself in the subdirectory, and `viewCallResolution` already looks beside the calling
  file, which is where CakePHP looks. For `element()` there are none.

No behaviour change for the markers, and the existing marker tests cover it.

### 5. The inspection

`MissingViewFileInspection`, short name `CakePHPMissingViewFile`, group "CakePHP", enabled by
default. It visits method references (and the `$this->view` assignment), and for each name
of the call whose lookup has create paths and no existing file, reports the literal with
"View file '...' not found". It returns the empty visitor when the plugin is disabled for
the project, as the cell inspections do for `cake3Enabled`.

- **Level.** Weak warning, on every version and for every call, a CakePHP 2 element
  included. A false positive here is more likely than for a missing cell class.
- **Names the plugin cannot read are not reported at all.** A concatenation such as
  `element($dir . 'path')`, a method call or an interpolated string gives no names, and so
  no problem at any level. If `templateNamesFromExpression` later learns to read one of
  these, the inspection follows it.
- **Which names.** A call can name several files (a ternary, for instance). Each name is
  judged on its own, and the problem is registered on the literal that spells it.
- **Names reached through a variable are reported only when the variable's value is known**
  (changed in session #5). `precedingAssignments` gives every assignment textually before the
  use, so `$name = 'a'; $name = 'b'; element($name)` names `a`, which is never rendered. That
  suits a marker and not a warning, so the inspection uses a stricter rule,
  `knownAssignments`, described in session #5.
- **`ignoreMissing`.** An `element()` call whose options array sets `ignoreMissing` to
  anything but a literal `false` is not reported.
- **`plugin`.** An `element()` call whose options array has a `plugin` key is not reported.
  On CakePHP 2 the option names the plugin, which the lookup does not read. On CakePHP 3 to
  6 `'plugin' => false` narrows an unprefixed name to the app, where the lookup also counts
  a file in the controller's plugin. Reading the option in the lookup would let these calls
  be reported, and is left for later.

### 6. The quick fix

`CreateViewFileQuickFix`, "Create view file '...'", one fix on each problem. With one create
path it creates the file with `createViewFile` inside a `WriteCommandAction`, as
`CreateViewFileAction` does, and opens it. With several it shows a popup of that name's
places, built from the same `CreateViewFileAction`s as the marker's plus icon, in the
selected editor at the caret. The popup has the name's create paths only: the data views and
the custom path stay with the marker.

A popup needs an editor, so the fix with several places is offered only when the inspection
runs on the fly (`isOnTheFly`). In batch mode such a problem is reported with no fix, and a
problem with one place keeps its fix.

Like the cell quick fixes it does not start in a write action and has no preview. The tests
apply the one-place fix, and for several places check the actions the popup is built from,
not the popup.

### 7. False positives

Each to be pinned by a test saying it is not reported. The first four need code in the
inspection, since the lookup alone would report them:

- **A dotted prefix that names no configured plugin.** `viewCallResolution` treats it as
  part of the name, as CakePHP does for a plugin that is not loaded, and so gives create
  paths for `element/DebugKit.toolbar`. But `pluginPrefixOf` only knows the plugins in the
  settings, and a plugin in `vendor/` is usually not there. A name with a dot before its
  first slash and no recognised prefix is not reported.
- **A base controller or cell.** A `render()` or `setTemplate()` in an abstract controller
  or cell, or one the project has subclasses of, is not reported: the directory is the
  subclass's (`testCellActionInheritedFromParentCellIsReachable` says so for cells).
- **A template path the plugin cannot read.** `findViewBuilderCalls` gives no values for a
  `setTemplatePath()` whose argument is not a constant, and the name is then looked for in
  the controller's own directory. A method with such a call is not reported.
- **View builder settings outside the method.** A `setTemplatePath()`, `setPlugin()`,
  `setTheme()` or `setClassName()` in `initialize()`, `beforeFilter()` or `beforeRender()`,
  or `$this->viewPath` and `$this->plugin` on CakePHP 2, moves every template of the
  controller. A controller with one of these, in the class or in a superclass in the
  project, is not reported.

The rest should need nothing once step 3 is in, and are pinned all the same:

- A file only a theme provides. `viewCallResolution` looks in the configured themes for an
  unprefixed name, and the controller lookup looks in every template path. A theme that is
  not in the settings is not found, which the inspection's description should say.
- An element in the framework's templates, and one under a routing prefix.
- A name that is not built from string literals, such as a method call or a concatenation,
  which gives no names. A variable assigned string literals does give names, and step 5
  leaves those unreported.
- A template only a data view subdirectory has: `render('export')` in a controller, and in
  a template in `Widgets/json`, with only `Widgets/json/export` there. And the other way
  for an element: `element('box')` with only `element/json/box` there is reported.
- A relative `render()` in an element or a layout, which has no resolution.

### 8. Tests

`MissingViewFileInspectionTest` on cake5 first, modelled on `MissingCellInspectionTest`
(`myFixture.enableInspections`, highlighting, and applying the quick fix), then cake4, cake3
and cake2, and cake6. Besides the cases of step 7: a ternary with one name missing reports
that literal only, the fix with one create path writes the file where the marker's plus
would, the fix with several offers each of that name's create paths in its popup, and in
batch mode a problem with several has no fix.

### 9. Changelog and description

An entry in `CHANGELOG.md`, and `inspectionDescriptions/CakePHPMissingViewFile.html`.

## Decisions

The open questions of the earlier plan, settled on 2026-12-07:

- **Level.** Weak warning. Names the plugin cannot read, such as a concatenation, are not
  reported at all.
- **A missing element on CakePHP 2.** Reported like the others, at the same level, though it
  never fails the page.
- **The quick fix with several places.** One fix that shows a popup, not one fix per place.
- **Cell classes.** Covered in the first version, for `setTemplate()`.
- **`$this->extend()`.** Out of scope, for a follow-up.

## Implementation Progress

### Session #1

Step 1. Five assumption tests, with a row each in the catalogue. All pass, and each held as
the plan read it from the sources:

- `ignoreMissing` suppresses the failure of a missing element on every version, and the
  notice on CakePHP 2.
- A missing template fails from a `render()` in a template, from the builder's
  `setTemplate()` and from CakePHP 2's `$this->view`.
- On CakePHP 2 with `debug` off, a missing element is silent.

On CakePHP 2 the exception from a `render()` in a template leaves that template's output
buffer open, which PHPUnit marks as risky, so that test closes the buffers it finds left
open.

### Session #2

A review of the plan against the code and the CakePHP sources, before any plugin code. No
code changed. What it found, each now in the plan above:

- Two places `viewCallResolution` does not look, which the inspection would turn into false
  warnings: the framework's own templates, which the stock CakePHP 2 layout uses for
  `sql_dump`, and the `element` directory of a routing prefix. They are a new step 3, with
  assumption tests first.
- The lookup to share is not the markers' as it stands. The inspection needs each name with
  its literal, and the controller lookup one name at a time.
- Four cases the inspection has to leave alone by its own rules: a dotted prefix of a plugin
  that is not configured, a base controller, a template path that is not a constant, and
  view builder settings outside the method. Names reached through a variable and the
  `plugin` option of `element()` are left alone too.
- The controller forms also reach cell classes, and `extend()` is uncovered.
- The branch is seven commits behind `main`, with nothing in conflict.

Review comments written against the session #1 plan were then checked against this one.
The per-name controller lookup and the guard for an unknown plugin prefix were already in
it. Two things changed:

- The data view case had no defined expectation, and called the format an extension when
  CakePHP makes it a subdirectory. It now says which calls reach one, with assumption tests
  and a test in each direction.
- The per-name lookup now says it keeps each name's create paths, and the line about names
  that are not constant strings no longer covers variables.

The open questions were then settled, and are now the Decisions section: weak warning, a
CakePHP 2 element reported like the rest, one quick fix with a popup when there are several
places, cell classes in, and `extend()` out.

### Session #3

The assumption tests for what session #2 found, on every version they apply to, with a row
each in the catalogue. All pass. Two changed the plan:

- **`'plugin' => false` on CakePHP 3 to 6** does not keep the dot in the name, as the plan
  read it. A `Plugin.name` prefix is still read, and the option only stops an unprefixed
  name falling back to the controller's plugin. The test written for the plan's reading
  failed, and was replaced by two saying what the framework does. The rule is unchanged, a
  call with a `plugin` key is not reported, but its reason is now the right one.
- **A `render()` in a template under a data view** resolves beside the calling template,
  which is already in the subdirectory. So `viewCallResolution` needs no new candidates for
  it, and that part of step 4 is gone.

The rest held: the framework's templates, the routing prefix directories (with the order of
a nested prefix), the subclass's directory for an inherited `render()`, CakePHP 2's `plugin`
option, the data view subdirectory for the controller forms, and a cell's missing template.

The fixtures gained an `Admin/Reports` fallback route and a `WidgetsController` under it, for
the nested prefix. The framework's `plugin_class_error` element is rendered with no
variables, which prints nothing, since the fixture apps do not load the `h()` function it
calls when given a plugin.

### Session #4

Steps 2 to 9, the plugin code. `main` merged with no conflicts. The inspection,
`MissingViewFileInspection`, reports at weak warning level with `CreateViewFileQuickFix`, and
`MissingViewFile` holds the rules. Tests are `MissingViewFileInspectionTest` on every
version, plus new marker tests in each `ViewFileLineMarkerTest`. The cake5 suite passes, and
so do the marker, goto and template tests of the other versions. The full suite was not run
locally, since the draft PR #363 is open.

How the code came out, where the plan left it open:

- **The framework's templates** are found two ways: at `vendor/cakephp/cakephp` under the
  settings' root, and through the file of the framework's `View` class, wherever Composer
  put it. A CakePHP 2 app with the framework bundled beside it in `lib/` is covered as well.
  The tests attach only the framework's `src/` for CakePHP 4 to 6, so those versions' tests
  write the element under the conventional path. CakePHP 2 and 3 use the real library.
- **Routing prefixes** come from the controllers rendering the calling file. When no
  controller is known to render it, they come from the directories the file's own directory
  is nested in. A template in `Admin/Widgets` gives `Admin`. The prefixed candidates go
  ahead of the plain ones, and the create paths are unchanged.
- **The shared lookup.** `templateNameLiterals` gives each name with its literal and whether
  it came through a variable, and `templateNamesFromExpression` is built on it.
  `viewCallNames` gives a view call's names with their resolutions, and the view file marker
  uses it. `controllerTemplateNames` looks each name of a controller or cell call up on its
  own. The controller marker still looks up a call's names together, and shares only
  `allTemplatePathsOfSourceFile` with it, so its behaviour is unchanged.

Where it departs from the plan:

- **A `render()` in a data view template** needed a change after all. The template key
  leaves the data view subdirectory out (`Movie/json/index` has the key `Movie/index`), so
  `viewCallResolution` was looking beside `Movie/index`. It now looks in the directory the
  file is in. This fixes the marker too, and a marker test on each version pins it.
- **A name with a plugin prefix in a controller** is not reported. The controller lookup
  does not resolve such a name in its plugin, so it would be a false warning. Resolving it,
  in the inspection, the controller marker and goto declaration, is the follow-up branch
  `plugin-prefixed-controller-templates`
  (`features/2026/12/plugin-prefixed-controller-templates.md`).
- **View builder settings.** `setPlugin()`, `setTheme()` and `setClassName()`, and CakePHP 3's
  `templatePath()`, `plugin()`, `theme()` and `className()`, rule a controller out wherever
  they are in the class, in the method that renders too. Only `setTemplatePath()` is read
  from that method. On CakePHP 2, a declared `$viewPath` or `$plugin` field rules it out too,
  as an assignment to one does.
- **An `element()` call whose options are not an array literal**, such as a variable, is not
  reported, since `ignoreMissing` or `plugin` may be set in it.

The message names the default create path under its templates directory, as in "View file
'element/sidebar.php' not found". The fix is "Create view file '...'" with the same path. A
controller's templates are looked for only in a templates directory that exists, so the
tests create one before writing a controller.

### Session #5

A review of PR #363 found two false warnings, and a third of the same kind turned up while
fixing them. Each now has a test on every version:

- **A template path that is only partly a constant.** `setTemplatePath($wide ? 'Shared' : $path)`
  was read as `Shared` alone. A method's `setTemplatePath()` now counts as read only when
  every value of its argument is known.
- **An `element()` option key that is not a literal.** In `[$key => true]`, `$key` can be
  `ignoreMissing`. A key that is not a plain string or a number, or a `...` spread, makes the
  options unread.
- **An interpolated name.** `element("cards/$type")` is a string literal to the PSI, and was
  looked up by its text. An interpolated literal is not reported. The marker and the index
  still read such a name as written, which is left as it is here.

Names reached through local variables are now reported (`view/KnownTemplateValues.kt`).
`knownAssignments` gives the assignments whose value can reach a use of a variable, or null
when its value is not known:

- Not known: `$this`, a parameter, a variable written other than by a plain assignment in its
  scope (`.=`, a reference, `foreach`, `list()` or `[...] =`, `global`, `static`, `unset()`, or
  being passed to a call before the use, which may take it by reference), or one assigned
  again later in a loop around the use.
- An assignment is dropped when a later one replaces it on the way to the use: the later one
  is a statement of a block that holds the use. So both arms of an if/else are reported, and
  so is an earlier value an `if` may or may not replace. A stale value overwritten in
  sequence is not.
- Each value must itself be known: plain literals, through ternaries (not `?:`), `match`
  arms, parentheses and other such variables.

The warning sits on the literal in the assignment, and is reported once when the variable
feeds several calls. The quick fix finds the call from that literal by following the
variable's later uses. The same rule decides whether a `setTemplatePath($path)` is read, so
`$path = 'Shared'` before it is read, which reverses the first fix above for that case.

### Session #6

A second review of PR #363 found that a literal assigned to a variable can name two missing
files through calls of different kinds. With `$name = 'missing'`, `element($name)` and
`render($name)` name `element/missing.php` and `Movie/missing.php`. The inspection dropped
the second warning, since it took one warning per literal, and the quick fix always found the
first call's file again. Warnings are now one per literal and file, and the quick fix carries
the path of the file it creates.

In that example the second warning was also missing for another reason. The variable rule
took any earlier use of the variable as a call argument as a possible write by reference, so
`$name` was no longer known after being passed to `element()`. Calls to `element()`,
`render()`, `setTemplate()` and `setTemplatePath()` take the name by value, and no longer
count.
