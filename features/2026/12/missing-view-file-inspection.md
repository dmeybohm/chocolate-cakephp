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

Out of scope:

- An action's implicit template. Many actions redirect or return a response and never render,
  so a missing one is not an error.
- `cell()` calls. `MissingCellInspection` and `MissingCellActionInspection` cover the class
  and the action, and the marker offers the template.
- Layouts (`$this->layout`, `setLayout()`), which the markers don't cover either.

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

## Plan

### 1. Assumption tests

The ones listed above. Done in session #1.

### 2. Share the lookup between the marker and the inspection

Pull what `ViewFileLineMarker` does between the pattern match and `viewFileGutterMarker` into
a function that gives the call's method, names, resolutions and files, and have the marker
use it. The same for the controller forms, if `relatedItemLineMarkerInfo` does not already
separate the lookup from the marker. No behaviour change, and the existing marker tests cover
it.

### 3. The inspection

`MissingViewFileInspection`, short name `CakePHPMissingViewFile`, group "CakePHP", enabled by
default. It visits method references (and the `$this->view` assignment), and for each name
of the call whose resolution has create paths and no existing file, reports the argument
with "View file '...' not found".

- **Level.** Weak warning to start, as the earlier plan said, since a false positive here is
  more likely than for a missing cell class.
- **Which names.** A call can name several files (a ternary, for instance). Each name is
  judged on its own, and the problem is registered on the literal that spells it when there
  is one, on the argument otherwise.
- **`ignoreMissing`.** An `element()` call whose options array sets `ignoreMissing` to
  anything but a literal `false` is not reported.
- **Dumb mode and settings.** Nothing is reported while indexing, or when the plugin is
  disabled for the project.

### 4. The quick fix

`CreateViewFileQuickFix`, "Create view file '...'". With one create path it creates the file
and opens it. With several it shows the same popup of places the marker's plus icon shows.
Like the cell quick fixes it does not start in a write action and has no preview.

### 5. False positives

The cases the earlier plan worried about, each to be pinned by a test saying it is not
reported:

- A file only a theme provides. `viewCallResolution` already looks in the themes for an
  unprefixed name, so this may need nothing.
- A `Plugin.name` whose prefix names no plugin the project knows. Not reported: the plugin
  may live in `vendor/` unconfigured.
- A name that is not a constant string, which `templateNamesFromExpression` gives nothing
  for.
- A file with the extension of another format (`.json`, `.xml` and the data views).

### 6. Tests

`MissingViewFileInspectionTest` on cake5 first, modelled on `MissingCellInspectionTest`
(`myFixture.enableInspections`, highlighting, and applying the quick fix), then cake4, cake3
and cake2, and cake6.

### 7. Changelog and description

An entry in `CHANGELOG.md`, and `inspectionDescriptions/CakePHPMissingViewFile.html`.

## Open questions

- **Level.** Weak warning or warning? The missing cell inspections are warnings, and a
  missing element is as fatal as a missing cell on CakePHP 3 and later.
- **A missing element on CakePHP 2.** It never fails the page, and is silent with `debug`
  off. It is still a mistake more often than not, so the plan reports it like the others. A
  lower level for it alone is the alternative.
- **The quick fix with several places.** A popup from a quick fix works on the fly but not
  in batch mode. One fix per place is the alternative, and reads well in the Alt-Enter menu
  when there are two or three.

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
