# Interpolated template names

## Goal

Treat a template name written as an interpolated string, such as `element("cards/$type")`,
the same way everywhere: as a name the plugin does not know, which gives no file. The missing
view file inspection already leaves such names alone (`features/2026/12/missing-view-file-inspection.md`,
session #5), but the gutter icons, goto declaration and the view file index each still read
one, and not in the same way.

It is based on the `missing-view-file-inspection` branch, whose `isInterpolated`
(`view/KnownTemplateValues.kt`) and `templateNameLiterals` (`cake/CakeController.kt`) it
builds on.

The indexes may not use the PSI, but they do not need it here. Whether a string is
interpolated is a question about the shape of its syntax tree, which an indexer reads from
`inputData.psiFile.node` as `ViewFileDataIndexer` already does. A plain string node has only
leaf tokens under it (the quotes, a `STRING_LITERAL`, escape sequences), and an interpolated
one also has a composite child for each embedded variable or `{...}` expression. So one
AST-level rule can serve the indexes and the PSI side alike, and they agree by construction.

## What the plugin does now

For `element("cards/$type")`:

- **The PSI side** (`templateNameLiterals` and `templateNamesFromExpression`, and so the view
  file marker, the controller marker, `findViewBuilderCalls` and the template paths it gives)
  takes `StringLiteralExpression.contents`, which is the raw text `cards/$type`. The marker
  shows a plus offering to create `element/cards/$type.php`.
- **Goto declaration** (`ElementGotoDeclarationHandler`, `TemplateGotoDeclarationHandler`) also
  reads `contents`, so it looks for `cards/$type`.
- **The view file index** (`extractTemplateNames` in `view/viewfileindex/TemplateNames.kt`)
  takes the first `STRING_LITERAL` token in `extractStringLiteral`, which is `cards/`. It
  records a reference to `element/cards/`, a name no one wrote. The view variable index reads
  element names through the same function, so the element's data keys are attached to that
  name.
- **The inspection** skips the literal.

So the index and the markers disagree with each other, and both name a file that is not
meant.

`ASTNodes.stringLiteralValue` reads a string the same way as `extractStringLiteral`, by its
first `STRING_LITERAL` token, so it too reads `"cards/$type"` as `cards/`. It is used well beyond
templates:

- `ConfiguredMemberDataIndexer`: the names in `loadComponent()`, `$helpers` and the other
  configuring calls and properties, and whether a property's default is a string.
- `ViewVariableArgumentParser` and `ViewVariableASTDataIndexer`: view variable names in
  `set()` and the keys of the arrays passed to it and to `element()`.
- `ViewFileDataIndexer`: the string defaults of controller fields such as `$layout`.

`AssetUsageDataIndexer.plainStringValue` already gives null for an interpolated string, using
the same test, and is the model for the shared helper.

## What PHP does

A double-quoted string or heredoc with a variable or `{...}` in it is built at runtime, so its
value is not its text. A string with only escape sequences is not interpolated, and a nowdoc
or single-quoted string never is. This is PHP and not CakePHP, so no assumption test is
needed. The tests below pin the plugin's reading of each form.

## Plan

### 1. The AST shapes

Tests first, on the AST the indexers see, for the shapes the rule depends on:

- `"cards/$type"` and `"{$a->b}"` are `STRING` nodes with a composite child.
- A heredoc with a variable is a `STRING` node too, with a composite child. If heredocs have
  an element type of their own, `isString()` does not match them, and the helper has to
  name that type as well.
- `"a\tb"`, a string with escape sequences only, and a nowdoc have no composite child.
- `'sidebar'` and `"sidebar"` have none.

### 2. One helper

In `ASTNodes.kt`, `ASTNode.isInterpolatedString()` and `ASTNode.plainStringValue()`. The second
gives the unquoted text of a string with no interpolation, stripping the quotes of the whole
string rather than reading its first token, or null. They replace:

- `isInterpolated` in `view/KnownTemplateValues.kt`, which becomes
  `literal.node.isInterpolatedString()` at its callers
- `extractStringLiteral` in `view/viewfileindex/TemplateNames.kt`
- `AssetUsageDataIndexer.plainStringValue`
- the reading in `stringLiteralValue`, which gives null for an interpolated string

### 3. The PSI side

`templateNameLiterals` skips an interpolated literal, using the helper. Everything built on it
then follows: both markers, `findViewBuilderCalls` and the template paths, the per-name lookups
and the inspection. The inspection's own interpolation check in `MissingViewFile.isReported`
goes, since it can no longer see such a literal.

A ternary with one interpolated branch keeps its other branch:
`element($wide ? "cards/$type" : 'card')` gives `card`.

### 4. Goto declaration

`ElementGotoDeclarationHandler` and `TemplateGotoDeclarationHandler` give no targets for a click
on an interpolated literal.

### 5. The indexes

`extractTemplateNames` skips an interpolated string node through the helper. With the change
to `stringLiteralValue`, an interpolated string also stops giving a configured member name, a
view variable name, an array key or a field default. Each of those is a name built at runtime
that the indexes recorded by a fragment of its text, so leaving it out is a fix. One caller
reads differently: `ConfiguredMemberDataIndexer` classifies a property default as
`DeclaredValue.STRING` when `stringLiteralValue` gives a value, and an interpolated default
becomes `OTHER`. Check that this is the right reading for what that classification decides.

`ViewFileIndex`, `ViewVariableIndex`, `ConfiguredMemberIndex` and the asset usage index bump
their versions, since what they record changes.

### 6. Cells

`cell("Gadget$x")` reads the same way, through `parseCellName(literal.contents)` in
`MissingCell`, `MissingCellAction`, `CellGotoDeclarationHandler` and `CellCallTemplates`. Check
each with a test. Where an interpolated name gives a warning, a target or an index entry,
leave it out as for templates. The cell inspections would then not report it.

### 7. Tests

Cake5 first, then the other versions:

- Marker: no marker for `element("cards/$type")`, `render("report_$type")` in a template and in a
  controller, and `setTemplate("x_$y")`. One marker, for the other branch only, when a
  ternary has one interpolated branch.
- Marker: a double-quoted name with no interpolation (`element("sidebar")`) still gets one.
- Goto: no targets on an interpolated literal.
- Index: `element("cards/$type")` records no reference, so a template `element/cards/` is not
  found as referenced. An element's data keys are not attached to such a name.
- Template path: `setTemplatePath("x_$y")` adds no path.
- View variables: `$this->set("x_$y", 1)` records no variable named `x_`.
- Configured members: `loadComponent("Pay$x")` records no component.
- Cells: whatever step 6 finds.

### 8. Changelog

A "Fixed" entry: interpolated strings no longer give gutter icons, navigation, view variables
or configured members named by a fragment of their text.

## Out of scope

The markers and the index keep the generous reading of variables, with every assignment
before the use, while the inspection uses the stricter `knownAssignments`. That difference is
on purpose: navigation should offer every file a name might be, and a warning only one it
must be.
