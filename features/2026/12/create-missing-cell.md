# Create a missing cell from a `cell()` call

## Goal

A `$this->cell('Name')` call whose cell class does not exist fails at runtime with
`MissingCellException`. Today the plugin says nothing about it: go to declaration finds no
class, and the gutter marker only offers to create the template.

Add:

- An inspection that warns on the cell string when its class does not exist.
- A quick fix on it (Alt+Enter), "Create cell 'Name'...", which opens a dialog and creates the
  cell class, and optionally its template.
- The same action in the `cell()` gutter marker's create popup, for a call whose class is
  missing.

The dialog is pre-filled so that pressing Enter does the right thing:

- The path of the cell class file.
- A "Create template" checkbox, on by default, with the path of the template. This is the
  template the call renders: the action's default template, or the custom one when the call
  already names it, as in `$this->cell('Inventory')->render('compact')`.
  Unchecking it disables the template path field, and no template is created.

Both paths can be edited. They are project-relative, like the paths the view file create
actions show.

Cells do not exist in CakePHP 2, so this is for CakePHP 3, 4 and 5.

Out of scope:

- A cell class that exists but lacks the action the call names. That is a different fix (add
  a method to an existing class) and can follow on its own branch.
- A cell name that is not a string literal.

## What CakePHP does

Assumption tests in `CellTest` (CakePHP 3, 4 and 5).

Already in the catalogue:

- `testAppTemplateDoesNotReachPluginCellUnprefixed`,
  `testPluginTemplateDoesNotReachOwnPluginCellUnprefixed`: a name that reaches no class throws
  `MissingCellException`, and an unprefixed name is the app's cell whichever template calls
  it.
- `testPluginTemplateRendersAppCellUnprefixed`, `testPluginTemplateRendersOtherPluginCell`: a
  plugin's template reaches the app's cell unprefixed, and a plugin's cell only with the
  prefix.
- `testCellWithoutActionRendersDisplayTemplate`,
  `testCellActionTemplateIsTheUnderscoredActionName`, `testNestedCellTemplateIsUnderItsPath`:
  the default template is `cell/Name/` plus the underscored action, `display` when the call
  names none.
- `testCellRenderNameIsUnderscored`, `testCellRenderNameWinsOverSetTemplateInAction`: a chained
  `render('name')` chooses the template.
- `testPluginCellRendersTemplateFromPlugin`, `testPluginCellFallsBackToAppTemplate`,
  `testAppCellDoesNotReachPluginTemplate`: a plugin cell's template is looked for in the
  plugin and then the app, and an app cell's in the app only.

New in this branch:

- `testCellWithMissingActionFails`: `cell('Lamp::nope')`, where `LampCell` has no `nope()`,
  throws `BadMethodCallException` when rendered. So the generated class must contain the
  action the call names.

Added for the action's parameters, after review:

- `testCellPositionalDataNeedsNoParameter` (3, 4, 5): `cell('Lamp', [42])` renders a
  `display()` with no parameters.
- `testCellDataKeyWithoutParameterOfItsNameFails` (5): a string key in the data is a named
  argument, so `cell('Lamp', ['id' => 42])` fails with an unknown named parameter `$id`.
  `testCellDataKeyIsDroppedSoNeedsNoParameter` (3, 4): `CellTrait::cell()` calls
  `array_values()` on the data first, so it renders.
- `testCellDataKeyReachesParameterOfItsName` (5) and
  `testCellDataKeyReachesFirstParameterByPosition` (3, 4).
- `testCellDataKeyReachesVariadicParameterUnderItsKey` (5) and
  `testCellDataKeyReachesVariadicParameterWithoutItsKey` (3, 4): a variadic action takes any
  data.

A nested cell's class needs no test of its own. `testNestedCellTemplateIsUnderItsPath` renders
`cell('Admin/Shelf')` through a class that exists only as `App\View\Cell\Admin\ShelfCell`,
and would throw `MissingCellException` if the framework looked for it anywhere else.

## Where the files go

The class file follows the cell name, by `cellClassFqn`:

| Call | Class file | Template |
|---|---|---|
| `cell('Inventory')` | `src/View/Cell/InventoryCell.php` | `templates/cell/Inventory/display.php` |
| `cell('Inventory::showAll')` | same | `templates/cell/Inventory/show_all.php` |
| `cell('Inventory')->render('compact')` | same | `templates/cell/Inventory/compact.php` |
| `cell('Admin/Report')` | `src/View/Cell/Admin/ReportCell.php` | `templates/cell/Admin/Report/display.php` |
| `cell('TestPlugin.Widget')` | `<plugin>/src/View/Cell/WidgetCell.php` | `<plugin>/templates/cell/Widget/display.php` |

CakePHP 3 uses `src/Template/Cell/...` and `.ctp`.

- The app's source directory is `settings.appDirectory`. A plugin's is its configured
  `pluginPath` and `srcPath`.
- The template path is the first of `cellCallResolution(...).createPaths` for the template
  key. That is the app for an unprefixed cell and the plugin for a plugin cell, which is where
  the gutter marker's create action already puts it.
- The template key comes from `CellCallTemplates.of(call).templateKeys(...)` with no action
  templates, since there is no class to have a `setTemplate()` in. A chained or
  through-a-variable `render('name')` gives its name, and anything else the default template.
  When the call renders more than one template, the dialog has a row for each. A row is
  checked unless its template already exists.
- A plugin cell gets a warning and a fix only when its plugin has a `CakeThreePluginConfig`
  in the settings with a namespace that is not blank, and its configured directory exists.
  The configuration gives the namespace, and the directory gives the place to create the
  class. Any other plugin prefix gets neither, since without a known namespace the plugin
  cannot tell that the class is missing. That includes a `CakeTwoPluginConfig`, which has no
  namespace, and a `CakeThreePluginConfig` whose namespace is blank. `cellClassFqn` still
  names a class for both, so the check comes before it: for a `CakeTwoPluginConfig` it
  guesses the namespace from the plugin's name, and for a blank namespace it uses the blank
  value, giving `\View\Cell\NameCell`.

### A call in a plugin's templates

The calling file does not decide where the cell goes, because the framework does not look at
it. An unprefixed `cell('Gadget')` in a plugin's template is the app's `GadgetCell`
(`testPluginTemplateDoesNotReachOwnPluginCellUnprefixed`), and its template is looked for in
the app only (`testAppCellDoesNotReachPluginTemplate`). So the fix creates an unprefixed cell
in the app, wherever the call is, and a prefixed one in the plugin it names. A plugin that
wants its own cell writes `cell('Plugin.Gadget')`, and gets it created in the plugin.

The dialog therefore has no choice of target, and the fix never rewrites the call.

## The generated files

The class comes from a new internal file template, "CakePHP Cell.php", with the namespace from
`cellClassFqn` and one public method: the action the call names, or `display`.

```php
<?php
declare(strict_types=1);

namespace App\View\Cell;

use Cake\View\Cell;

class InventoryCell extends Cell
{
    public function display(): void
    {
    }
}
```

CakePHP 3 gets no `declare` and no return type. The action's parameters come from the call's second
argument, the data:

- No data: no parameters.
- An array literal: a parameter for each value, in order. A keyed value's parameter is named
  by its key, and a positional one by its variable, or `$argN` for any other value. CakePHP 5
  matches the keyed values by name and 3 and 4 by position, so the same parameters work on
  all three.
- Anything else, such as a variable, a key that is not a variable name, a repeated name, or a
  positional value after a keyed one: `...$args`, which takes any data.

The class is written only when each part of the cell name and the action are PHP
identifiers, and the action is not one of the framework's public cell methods, which
`isActionName` gets from the list `testFrameworkCellPublicMethodNames` pins. An action named
`render` would override `Cell::render()` with a signature that keeps the class from loading,
and `render()` calls the action, so no class can serve `cell('Gadget::render')`. For `cell('Gadget::show-all')` the warning stays, since the class is missing,
but there is no fix and no marker entry. The template is created from the existing
"CakePHP View File.php" template, as the view create actions do.

The namespace comes from the cell name, not from the path in the dialog. Editing the path
moves the file and nothing else, so a path that does not match the namespace gives a class the
autoloader may not find, and the call would still fail. The dialog warns when the class path
differs from the default, saying the class may not be loaded from there. It does not block
OK, since a project's autoload mapping can put the class elsewhere, and the plugin does not
read that mapping.

An existing file is never overwritten. A missing class with its template already there is a
likely case, since the gutter marker can create the template first. A template that exists
has its row unchecked and disabled, marked as existing. A path edited to name an existing
file disables OK, for the class and for a checked template alike.

After creating, the class file is opened in the editor, with the caret in the action.

## Existing code to reuse

- `CellMethodPattern`, `parseCellName`, `cellClassFqn`: recognise the call and name the class.
  `CellGotoDeclarationHandler` already looks the class up through `PhpIndex`.
- `CellCallTemplates` and `cellCallResolution`: the template keys and the template create
  path.
- `CreateViewFileAction`: creates a view file from a path. Its body moves into a function the
  new action can call too.
- `ViewFileLineMarker.cellResolutions`, `viewFileGutterMarker`, `NavigateToViewPopupHandler`:
  the marker and its create popup.

New to the plugin: it has no inspections yet, only inspection suppressors, and its dialogs
are the settings forms.

## Plan

1. Assumption tests above, on CakePHP 3, 4 and 5, with their catalogue rows.
2. `MissingCell` (`view/MissingCell.kt`): what the fix would create for a call, with no
   UI. Given the call and its file, it gives the cell name, the class FQN, the action, the
   class file path and the template paths. It also says which of the template paths already exist.
   It is null when the class exists, the name is not a literal, or the plugin's
   configuration gives no namespace or its directory does not exist. The inspection, the marker and the dialog all read this, and the tests assert
   on it directly.
3. `MissingCellInspection`, a `PhpInspection` registered as a `localInspection` in
   `plugin.xml` (group "CakePHP", level warning, on by default). It visits method references,
   and where `MissingCell` is not null it registers a problem on the string literal,
   "Cell class 'App\View\Cell\InventoryCell' not found", with the quick fix.
   - It runs wherever `CellMethodPattern` accepts: view files, `View` subclasses and helpers.
     Outside a view file `cellCallResolution` has no templates directory to go by, so the
     plan there needs the kind from the project's templates directory instead. If that turns
     out awkward, the first version warns in view files only.
   - Nothing in dumb mode, or when `settings.cake3Enabled` is off.
4. `CreateCellDialog`, a `DialogWrapper`: the class path, and the template checkbox and path for
   each template. A template's path field is enabled only while its checkbox is checked, and
   keeps its text while disabled, so checking the box again brings the path back. A template
   that already exists has its row unchecked and disabled. A warning shows while the class
   path differs from the default. OK is disabled while the class path or a checked template's
   path is empty or names an existing file.
5. `CreateCellQuickFix`, a `LocalQuickFix` that does not start in a write action: shows the
   dialog, then in one write command creates the class file and the checked templates, and
   opens the class. In unit test mode it
   skips the dialog and applies the `MissingCell`'s defaults, or the choices a test sets.
6. The gutter marker: when `MissingCell` is not null for the call, the create popup lists
   "Create Cell..." first, opening the same dialog, ahead of the template create actions it
   lists now. `NavigateToViewPopupHandler` takes the extra action.
7. Kotlin tests, cake5 first, in `MissingCellInspectionTest` and `MissingCellTest`:
   - A missing app cell is highlighted, and an existing one is not.
   - The `MissingCell`'s default paths for each row of the table above.
   - A chained `render('compact')`, and `render()` through a variable, give the custom
     template path.
   - Applying the fix creates the class with the right namespace and action, and the
     template. With the template unchecked, only the class.
   - An unprefixed call in a plugin's template is created in the app, and a prefixed one in
     its plugin.
   - A missing class whose template exists: the template's row is unchecked, and applying
     the fix creates the class and leaves the template as it was.
   - The dialog's validation, tested on its model without the UI: an edited class path gives
     the warning, and a class or checked template path naming an existing file is an error.
   - An unknown plugin prefix and a non-literal name get no warning. Neither does a plugin
     that is not configured, even with a `plugins/Name` directory, a configured plugin
     whose path does not exist, a plugin configured with a blank namespace, or one
     configured as a CakePHP 2 plugin.
   - The marker's create popup includes "Create Cell..." for a missing class, and not for an
     existing one.
8. Port the tests to cake4 and cake3.

## Implementation Progress

### Session #1

Plan only, from reading the existing cell code and the `cell-line-marker` feature log. No
code and no assumption tests yet.

Decided that the target follows the cell name as the framework does: an unprefixed cell is
created in the app even when the call is in a plugin's template, and the call is never
rewritten.

### Session #2

Wrote `testCellWithMissingActionFails` in `CellTest` on CakePHP 3, 4 and 5, with its catalogue
row. It passed as first written on the three versions.

Dropped the planned `testNestedCellClassIsInNestedNamespace`, which
`testNestedCellTemplateIsUnderItsPath` already pins.

### Session #3

Plan review. The plan changed in these ways:

- The dialog warns when the class path is edited away from the default, without blocking.
- An existing template is left alone: its row is unchecked and disabled, and a path edited to
  an existing file disables OK.
- A plugin cell is warned about only when its plugin is configured as a CakePHP 3+ plugin
  with a namespace and its directory exists,
  which is a narrower check than `isKnownPlugin`. A plugin found only by a `plugins/Name`
  directory is left out, since its namespace would be a guess.
- The template path field is disabled while its checkbox is unchecked.

### Session #4

Implemented steps 2 to 8, with the tests on cake5, cake4 and cake3.

- `MissingCell` (`view/MissingCell.kt`). In a view file the template paths are of the calling
  file's kind. Elsewhere, in a helper or a `View` subclass, they are of the kind of the app's
  templates directory: `templates` beside the app directory, or `Template` inside it. For
  this, `cellCallResolution` gained an overload taking a `TemplatesDir` in place of the
  calling file. Since that was not awkward, the inspection runs everywhere
  `CellMethodPattern` accepts, not in view files only.
- A template the call already reaches is given at the path of the file it reaches, which may
  not be the create path: a plugin cell's template found in the app, for example.
- `strictTypes` is off when the templates are a CakePHP 3 `Template` directory.
- `MissingCellInspection` (short name `CakePHPMissingCell`) visits the file's method
  references directly. The view file index records cell calls by the template they render,
  for going from a template to its callers. It says nothing about whether the class exists,
  and an inspection should follow the editor, not wait for a reindex, so it is not used.
- The dialog's validation is in `CreateCellChoices.problems`, which the tests call without
  the UI. `CreateCellDialog` maps its problems to `ValidationInfo`, warnings with OK enabled.
- `createMissingCell` (`view/CreateMissingCell.kt`) is shared by `CreateCellQuickFix` and the
  marker's `CreateCellAction`. In unit test mode it takes `createCellChoicesInTests`, or the
  defaults, in place of the dialog. The class comes from the new "CakePHP Cell.php" file
  template, and the templates from `createViewFile`, which `CreateViewFileAction`'s body moved
  into, along with `createProjectFile`.
- `NavigateToViewPopupHandler` and `viewFileGutterMarker` take `createActions`, listed ahead
  of the view files to create.

Rendering a file template failed in the tests with Velocity unable to load: Kover 0.6.1
instrumented every class the tests loaded, Velocity's own included, and Velocity reads its
own fields by name. No test had rendered a file template before. Kover is now 0.9.11,
instrumenting only `com.daveme.*`, and CI's coverage upload reads the report from its new
path, `build/reports/kover/report.xml`.

### Session #5

Review of PR #351 raised two problems, both fixed:

- The generated action had no parameters, so data with string keys failed on it. The
  assumption tests show this happens on CakePHP 5 only: 3 and 4 drop the keys before calling
  the action, so data never fails a parameterless action there. The action now gets
  parameters from the data, as "The generated files" describes. `showcell` in the assumption
  test apps passes an optional `data` query array to `cell()` for these tests.
- A name or action that is not a PHP identifier, such as `Gadget::show-all`, was offered a
  fix that wrote invalid PHP. `MissingCell.canCreate` now says whether the class can be
  written, and the fix, the marker's action and `createMissingCell` all check it.
- A second review found that `cell('Gadget::render')` was offered a fix whose class overrides
  `Cell::render()` incompatibly. `canCreate` now also needs the action to be an action name
  by `isActionName`, as for an existing cell. Actions named like the cell's protected methods
  are left alone, which would need another list of framework methods pinned.
