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

### Session #3

- Converted `DataViewsForm` and `PluginForm` to the `ui` package, and pointed their
  `projectConfigurable` entries in `plugin.xml` at it. Their settings ids are unchanged.
- Each bold heading with a separator under it became a `group(title)`. The intro of each table
  is a `text(...)`. The `<small>` note under each intro on the plugins page became a
  `comment(...)`, which is the DSL's smaller grey text.
- The tables keep their `ToolbarDecorator` code, built through `toolbarFor(table)` in
  `ui/EditableTables.kt`. A table takes the width of the page and its own preferred height, as
  it did in the forms.
- They are still `SearchableConfigurable`s with their own `isModified` and `apply`, since
  their state is the table models and not bound fields.
- Editing a theme opens the dialog titled "Edit Theme Config". The form titled it "Edit Plugin
  Config".
- Added `tablesIn(component)` to `BaseTestCase`, and `SettingsPagesTest`, which checks the rows
  each page lists. It passes with `SettingsFormsRebuildTest`, which reaches the two pages in
  their new package, and the three dialog tests: 22 tests.
- Neither page has been looked at in a sandbox IDE.

### Session #4

- Converted `ConfigForm`, the last form, to `ui/ConfigForm.kt`, and pointed its
  `projectConfigurable` entry at it. `src/main/java` is gone: the plugin is all Kotlin.
- Each description beside a field became that field's `comment(...)`, without its `<html>`
  wrapper. The `<code>` and `<b>` tags in them carried over.
- The "CakePHP 3+" and "CakePHP 2" headings are each a row whose label is the bold title and
  whose cell is the "Detected: ..." label, over a `separator()`. A `group` could not do this,
  since its title is only text. As the title is the row's label, both detected labels sit in
  the fields' column and line up with each other and with the fields. The settings under a
  heading are not indented, which the form didn't do either.
- Padding a label with a border does not move it: the DSL lays a component out by its
  contents, so a border's insets are taken back off its position.
- The settings of each version are a `rowsRange`, shown when the version is auto-detected or
  forced. The CakePHP 3 rows that can only be edited when forced are disabled as whole rows,
  which greys their labels and comments as well as the field and its Default button.
- The text fields are `COLUMNS_LARGE` wide, where the form capped them at 525 pixels. The
  routing prefixes field is an `ExpandableTextField`, whose monospaced font made the same
  number of columns narrower, so it is set to the proportional font of the other fields.
  Neither `AlignX.FILL` nor a preferred size widened it: the cells after a row's label are
  laid out apart from the other rows, and its preferred size was not taken up.
- It is still a `SearchableConfigurable` with its own `isModified` and `apply`, to keep the
  namespace fix-up and the rebuild decisions in `apply` as they were.
- Gave `labelsOf` and `labelled` forms that take a panel, and added `componentsIn`, to
  `BaseTestCase`.
- Added `ConfigFormTest`: the values shown, which rows show and can be edited for each
  combination of auto-detect and the two force checkboxes, and a Default button.
  `SettingsFormsRebuildTest` finds all three pages in `ui`. With the other form tests, 29
  tests pass.
- Removed the Swing UI Designer prerequisite from the README, as no `.form` is left.
- The page has not been looked at in a sandbox IDE.

### Session #5

- Regrouped the settings pages' tests into one class per form: `ConfigFormTest`,
  `PluginFormTest` and `DataViewsFormTest`. They replace `SettingsPagesTest` and
  `SettingsFormsRebuildTest`, whose tests of the index rebuilds each page requests moved in
  with the form they are about.
- Those tests reach a page's fields by label and its table models through its tables, in place
  of the reflection `SettingsFormsRebuildTest` used. `rebuildRequestsOf(action)` in
  `BaseTestCase` counts the rebuilds requested.
- The test that loading the state of a copy of the settings requests no rebuild is not about a
  form, and moved to `AllIndexesRebuildTest`.
- The seven classes pass: 45 tests.

### Session #6

- CI's CakePHP 2 job failed on `ConfigFormRoutingPrefixesTest`, which loaded `ConfigForm` by
  its old class name through reflection. It was missed because only the core tests were run
  locally. It now uses `ConfigForm` directly and reads the page through `labelled` and
  `labelsOf`, and passes. No other test loads a form by name.

## Follow-ups

- The build still runs `instrumentCode`, which only existed for the forms. Turning it off is a
  separate change.
