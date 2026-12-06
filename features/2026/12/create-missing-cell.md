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

To write before the plan settles:

- `testCellWithMissingActionFails`: what `cell('Lamp::nope')` does when `LampCell` has no
  `nope()`. This decides whether the generated class must contain the action the call names
  (expected: yes, rendering fails without it).
- `testNestedCellClassIsInNestedNamespace`: `cell('Admin/Shelf')` instantiates
  `App\View\Cell\Admin\ShelfCell`. `testNestedCellTemplateIsUnderItsPath` renders through it,
  but does not assert the class. Only needed if that test does not already pin it; check
  first.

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
  `pluginPath` and `srcPath`, or `plugins/Name/src` for a plugin found by convention.
- The template path is the first of `cellCallResolution(...).createPaths` for the template
  key. That is the app for an unprefixed cell and the plugin for a plugin cell, which is where
  the gutter marker's create action already puts it.
- The template key comes from `CellCallTemplates.of(call).templateKeys(...)` with no action
  templates, since there is no class to have a `setTemplate()` in. A chained or
  through-a-variable `render('name')` gives its name, and anything else the default template.
  When the call renders more than one template, the dialog has a row for each, all checked.
- An unknown plugin prefix (`isKnownPlugin` is false) gets no warning and no fix, since there
  is no directory to create the class in. `cellCallResolution` already returns null for it.

### A call in a plugin's templates

When the `cell()` call is in a plugin's template, the cell and its template should be created
in that plugin. Otherwise they are created in the app.

This needs care, because the framework does not look at the calling file. An unprefixed
`cell('Gadget')` in a plugin's template is the app's `GadgetCell`
(`testPluginTemplateDoesNotReachOwnPluginCellUnprefixed`), and its template is looked for in
the app only (`testAppCellDoesNotReachPluginTemplate`). A `GadgetCell` created in the plugin
would leave the call still failing.

So the dialog has a "Create in" choice when the call is in a plugin's template:

- The calling plugin (default). When the name has no prefix, the fix also rewrites the string
  to `Plugin.Gadget`, and the dialog says so.
- The app. Nothing is rewritten.

A name that already has a prefix is created in the plugin it names, with no choice, wherever
the call is. A call in the app's templates with no prefix is created in the app, with no
choice.

Changing the choice replaces the two default paths, unless the user has edited them.

Open question: whether rewriting the call is acceptable as the default, or the default should
be the app with the plugin as the alternative. The plan assumes the former.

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

CakePHP 3 gets no `declare` and no return type. The template is created from the existing
"CakePHP View File.php" template, as the view create actions do.

The namespace comes from the cell name, not from the path in the dialog. Editing the path
moves the file and nothing else, so a path that does not match the namespace gives a class the
autoloader will not find. The dialog does not check for this.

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
2. `CreateCellPlan` (`view/CreateCellPlan.kt`): what the fix would create for a call, with no
   UI. Given the call and its file, it gives the cell name, the class FQN, the action, the
   targets the call can be created in (app, plugin), and for each the class file path and the
   template paths. It is null when the class exists, the name is not a literal, or the plugin
   is unknown. The inspection, the marker and the dialog all read this, and the tests assert
   on it directly.
3. `MissingCellInspection`, a `PhpInspection` registered as a `localInspection` in
   `plugin.xml` (group "CakePHP", level warning, on by default). It visits method references,
   and where `CreateCellPlan` is not null it registers a problem on the string literal,
   "Cell class 'App\View\Cell\InventoryCell' not found", with the quick fix.
   - It runs wherever `CellMethodPattern` accepts: view files, `View` subclasses and helpers.
     Outside a view file `cellCallResolution` has no templates directory to go by, so the
     plan there needs the kind from the project's templates directory instead. If that turns
     out awkward, the first version warns in view files only.
   - Nothing in dumb mode, or when `settings.cake3Enabled` is off.
4. `CreateCellDialog`, a `DialogWrapper`: the class path, the template checkbox and path for
   each template, and the "Create in" choice when there is one. OK is disabled while the class
   path is empty or the class file already exists.
5. `CreateCellQuickFix`, a `LocalQuickFix` that does not start in a write action: shows the
   dialog, then in one write command creates the class file, the checked templates, rewrites
   the cell string when the choice calls for it, and opens the class. In unit test mode it
   skips the dialog and applies the plan's defaults, or the choices a test sets.
6. The gutter marker: when `CreateCellPlan` is not null for the call, the create popup lists
   "Create Cell..." first, opening the same dialog, ahead of the template create actions it
   lists now. `NavigateToViewPopupHandler` takes the extra action.
7. Kotlin tests, cake5 first, in `MissingCellInspectionTest` and `CreateCellPlanTest`:
   - A missing app cell is highlighted, and an existing one is not.
   - The plan's default paths for each row of the table above.
   - A chained `render('compact')`, and `render()` through a variable, give the custom
     template path.
   - Applying the fix creates the class with the right namespace and action, and the
     template. With the template unchecked, only the class.
   - A call in a plugin's template defaults to the plugin and rewrites the string. Choosing
     the app does not.
   - An unknown plugin prefix and a non-literal name get no warning.
   - The marker's create popup includes "Create Cell..." for a missing class, and not for an
     existing one.
8. Port the tests to cake4 and cake3.

## Implementation Progress

### Session #1

Plan only, from reading the existing cell code and the `cell-line-marker` feature log. No
code and no assumption tests yet.
