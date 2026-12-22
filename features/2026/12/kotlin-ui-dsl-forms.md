# Convert the settings forms to Kotlin UI DSL

The plugin's settings UI is six GUI Designer forms, each a `.form` file bound to a Java class in
`src/main/java/com/daveme/chocolateCakePHP`:

| Form | `.form` lines | `.java` lines |
|---|---|---|
| `ConfigForm` | 455 | 263 |
| `PluginForm` | 130 | 241 |
| `EditPluginEntryDialog` | 125 | 147 |
| `DataViewsForm` | 73 | 133 |
| `EditThemeEntryDialog` | 58 | 71 |
| `EditEntryDialog` | 39 | 60 |

The forms can only be edited in the GUI Designer, their layout does not show in a diff, and they
are the last Java in the plugin. JetBrains recommends Kotlin UI DSL
(`com.intellij.ui.dsl.builder`) for plugin UI. IntelliJ has no converter from `.form` files, so
each form is rewritten by hand.

## Plan

Convert one form at a time, smallest first, each as its own commit:

1. `EditEntryDialog`, as the pilot.
2. `EditThemeEntryDialog` and `EditPluginEntryDialog`.
3. `DataViewsForm` and `PluginForm`. Their tables keep their `ToolbarDecorator` code, placed in
   the DSL panel.
4. `ConfigForm`.

For each form:

- The Kotlin class goes in the `ui` package, beside the table models.
- A dialog stays a `DialogWrapper`, building its panel in `createCenterPanel()`.
- The labels that use `<html>` to wrap become `text(...)` for a paragraph on its own, or
  `.comment(...)` for the description of a field. Both take HTML and wrap by themselves. The
  `<small>` notes in `PluginForm` need a visual check.
- A core test covers what the form shows and what it passes back. A dialog has no content pane
  in a headless test, so the `BaseTestCase` helpers `labelsOf(dialog)` and
  `labelled(dialog, label)` reach its panel through the component the dialog focuses.
  `disposing(dialog)` disposes of the dialog when the test ends.
- Layout is not covered by tests. Each form needs a look in a sandbox IDE (`./gradlew runIde`).

## Implementation Progress

### Session #1

- Converted `EditEntryDialog` to `ui/EditEntryDialog.kt`. It keeps its constructor and
  `setAction`, so `DataViewsForm` only gained an import.
- Added `EditEntryDialogTest`, which passes. The dialog has not been looked at in a sandbox IDE
  yet.

### Session #2

- Converted `EditThemeEntryDialog` and `EditPluginEntryDialog` to the `ui` package. Both keep
  their constructors and `setAction`, so `PluginForm` only gained two imports. The unused
  `getContentPane()` of each is gone.
- `EditPluginEntryDialog` hides the namespace and source path rows for CakePHP 2 with
  `Row.visible`, in place of hiding each label and field.
- Both panels keep the 600 pixel preferred width of the forms.
- Added `disposing`, `labelsOf` and `labelled` to `BaseTestCase`, and moved
  `EditEntryDialogTest` onto them.
- `EditThemeEntryDialogTest` and `EditPluginEntryDialogTest` pass, with `EditEntryDialogTest`:
  13 tests. The plugin dialog's tests cover the version switch, the name taken from the path of
  a CakePHP 2 plugin, and the duplicate name check.
- None of the three dialogs has been looked at in a sandbox IDE. `runIde` fails on this branch
  until the Gradle plugin rollback (`rollback-intellij-platform-plugin.md`, #401) is in it.
