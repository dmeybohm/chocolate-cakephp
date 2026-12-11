# Interpolated template names

## Goal

Treat a template name written as an interpolated string, such as `element("cards/$type")`,
the same way everywhere: as a name the plugin does not know, which gives no file. The missing
view file inspection already leaves such names alone (`features/2026/12/missing-view-file-inspection.md`,
session #5), but the gutter icons, goto declaration and the view file index each still read
one, and not in the same way.

It builds on the `isInterpolated` (`view/KnownTemplateValues.kt`) and `templateNameLiterals`
(`cake/CakeController.kt`) of the missing view file inspection, which is merged to `main`.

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
- **The inspection** skips the literal in `MissingViewFile.isReported`, and reads an
  interpolated option key of `element()` as an option it cannot read, in
  `elementOptionsAreUnread`.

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
the same test, and is the model for the shared helper. It also gives null for an empty string
and for a string that is not in quotes, which is a heredoc or a nowdoc.

The names the indexes read through `stringLiteralValue` have PSI readers of their own, which
take `contents` like the template ones:

- `ConfiguredNamePosition` reads the name in `loadComponent()` and the other configuring calls
  for navigation and completion.
- `ViewVariableIndexService` reads array keys, `compact()` arguments and the value of a
  variable that holds a name (`expandDynamicEntry`, `handleForPsiValue` and the functions
  after them).
- `AssetGotoDeclarationHandler` and `AssetUsages` read an asset name, so goto on
  `css("theme_$x")` looks for `theme_$x` although the index records nothing for it.

The cell code has a third spelling of the test, a `PhpPsiElement` child of the literal, in
`MissingCell` (the data keys) and `CellDataKeyCompletionContributor` (the cell name).

## What PHP does

A double-quoted string or heredoc with a variable or `{...}` in it is built at runtime, so its
value is not its text. A string with only escape sequences is not interpolated, and a nowdoc
or single-quoted string never is.

An interpolated string is not a constant expression, so it cannot be the default of a
property, a parameter or a constant. `public $layout = "x_$y";`, the same with a heredoc,
`function f($a = "x_$y")` and `const C = "x_$y";` each fail to compile with "Constant
expression contains invalid operations". That was run on the PHP of each assumption test
image (7.4, 8.3 and 8.5). So the property defaults the indexes read, `$layout`, `$helpers`,
`$components` and the like, are never interpolated in code that runs, and only calls and
assignments in a method can be.

## Assumption tests

None. The plan depends on how PHP reads a string and on nothing a CakePHP release does: a
name built at runtime is one the plugin does not know, whatever the framework then does with
it. The assumption suite records framework behaviour, so the PHP rules above are recorded
here, and the tests below pin the plugin's reading of each form.

## Plan

### 1. The AST shapes

Tests first, on the AST the indexers see, for the shapes the rule depends on:

- `"cards/$type"` and `"{$a->b}"` are `STRING` nodes with a composite child.
- A heredoc with a variable is a `STRING` node too, with a composite child. If heredocs have
  an element type of their own, `isString()` does not match them, and the helper has to
  name that type as well.
- `"a\tb"`, a string with escape sequences only, and a nowdoc have no composite child.
- `'sidebar'` and `"sidebar"` have none.

They also settle what `plainStringValue()` gives for a heredoc or nowdoc with no
interpolation, where `contents` on the PSI side gives its text and
`AssetUsageDataIndexer.plainStringValue` gives null. The two sides should give the same.

### 2. One helper

In `ASTNodes.kt`, `ASTNode.isInterpolatedString()` and `ASTNode.plainStringValue()`. The second
gives the unquoted text of a string with no interpolation, stripping the quotes of the whole
string rather than reading its first token, or null. They replace:

- `isInterpolated` in `view/KnownTemplateValues.kt`, which becomes
  `literal.node.isInterpolatedString()` at its callers
- the `PhpPsiElement` child tests in `MissingCell` and `CellDataKeyCompletionContributor`
- `extractStringLiteral` in `view/viewfileindex/TemplateNames.kt`
- `AssetUsageDataIndexer.plainStringValue`
- the reading in `stringLiteralValue`, which gives null for an interpolated string

### 3. The PSI side

`templateNameLiterals` skips an interpolated literal, using the helper. Everything built on it
then follows: both markers, `findViewBuilderCalls` and the template paths, the per-name lookups
and the inspection. The inspection's own interpolation check in `MissingViewFile.isReported`
goes, since it can no longer see such a literal. The one on an option key in
`elementOptionsAreUnread` stays.

A ternary with one interpolated branch keeps its other branch:
`element($wide ? "cards/$type" : 'card')` gives `card`.

`findViewBuilderCalls` leaves out a call whose argument gives no names, and the last call it
gives is now the default (`features/2026/12/last-template-path-default.md`). So an
interpolated call is passed over as one with an unknown variable already is:

- After `setTemplatePath('A')` and then `setTemplatePath("x_$y")`, `A` is still the default
  path for the markers, though CakePHP has replaced it. The same holds for `setTemplate('a')`
  and then `setTemplate("x_$y")`. Navigation offers what a name might be, so this stays.
- The inspection is not misled by it: `hasUnreadTemplatePath` asks `isKnownValue` of each
  path, which is false for an interpolated one, and reports nothing in that method.
- In a chain, `setTemplate('a')->setTemplate("x_$y")`, the controller marker takes the chain's
  last `setTemplate()` from `findSetTemplateInChain` and finds no call for it, so the chain
  has no marker. That is right, as the chain renders the unknown name.

### 4. Goto declaration

`ElementGotoDeclarationHandler` and `TemplateGotoDeclarationHandler` give no targets for a click
on an interpolated literal.

### 5. The indexes

`extractTemplateNames` skips an interpolated string node through the helper. With the change
to `stringLiteralValue`, an interpolated string also stops giving a configured member name, a
view variable name, an array key or a field default. Each of those is a name built at runtime
that the indexes recorded by a fragment of its text, so leaving it out is a fix.

Two callers read a property default: `ConfiguredMemberDataIndexer.declaredValue`, which gives
`DeclaredValue.STRING` when `stringLiteralValue` gives a value and `OTHER` when not, and the
`$layout` default in `ViewFileDataIndexer`. A default cannot be interpolated (see "What PHP
does"), so neither changes for code that runs, and for code that does not compile `OTHER` and
no layout are right.

A string with an escape sequence also reads differently. `stringLiteralValue` takes its first
`STRING_LITERAL` token, the text before the escape, and `plainStringValue()` gives the whole
text between the quotes with the escape as written, which is what `contents` gives on the PSI
side.

`ViewFileIndex`, `ViewVariableIndex` and `ConfiguredMemberIndex` bump their versions, since
what they record changes. The asset usage index bumps its version only if moving it to the
shared helper changes what it records, which the heredoc question in step 1 decides.

### 6. The PSI readers of the other names

`ConfiguredNamePosition`, `ViewVariableIndexService`, `AssetGotoDeclarationHandler` and
`AssetUsages` skip an interpolated literal as the indexes do, so that navigation, completion
and view variables do not read a name the index left out. Check each with a test before
changing it, as for cells below.

### 7. Cells

`cell("Gadget$x")` reads the same way, through `parseCellName(literal.contents)` in
`MissingCell`, `MissingCellAction` and `CellGotoDeclarationHandler`, and through
`templateNamesFromExpression` in `ViewFileLineMarker` and through `extractTemplateNames` in
the view file index, which steps 3 and 5 cover. Check each with a test. Where an
interpolated name gives a warning, a target or an index entry, leave it out as for templates.
The cell inspections would then not report it.

`CellCallTemplates.of` reads a `render()` whose argument gives no names as rendering the
action's template, so after step 3 `cell('Lamp')->render("x_$y")` reads that way, as
`render($name)` with an unknown `$name` already does. Decide with a test whether that is
wanted for either, since the call renders some other template.

### 8. Tests

Cake5 first, then the other versions:

- Marker: no marker for `element("cards/$type")`, `render("report_$type")` in a template and in a
  controller, and `setTemplate("x_$y")`. One marker, for the other branch only, when a
  ternary has one interpolated branch.
- Marker: a double-quoted name with no interpolation (`element("sidebar")`) still gets one.
- Goto: no targets on an interpolated literal.
- Index: `element("cards/$type")` records no reference, so a template `element/cards/` is not
  found as referenced. An element's data keys are not attached to such a name.
- Template path: `setTemplatePath("x_$y")` adds no path.
- Last call: after `setTemplatePath('A')` then `setTemplatePath("x_$y")` the marker still
  defaults to `A`, and the inspection reports nothing in the method.
- Chain: `setTemplate('a')->setTemplate("x_$y")` has no controller marker.
- View variables: `$this->set("x_$y", 1)` records no variable named `x_`.
- Configured members: `loadComponent("Pay$x")` records no component, and goto on it gives no
  target.
- Assets: goto on `css("theme_$x")` gives no target.
- Escapes: `element("cards\x2Fcard")` reads the same in the marker and the index.
- Cells: whatever step 7 finds.

### 9. Changelog

A "Fixed" entry: interpolated strings no longer give gutter icons, navigation, view variables
or configured members named by a fragment of their text.

## Follow-up: expanding interpolated names

Not part of this branch. A change of its own, on top of this one, with its own feature log
when it is taken up.

An interpolated name whose embedded variables have known values can be expanded to the names
it can be, each of which is then an ordinary name:

```php
$type = $wide ? 'wide' : 'narrow';
echo $this->element("cards/$type");   // element/cards/wide and element/cards/narrow
```

### How

- The reader walks the string node's children. A leaf token is text, and a composite child
  is a hole. A hole that is a plain variable is resolved as `element($name)` is now, through
  the assignments before the use in the same scope (`resolveVariable` in
  `view/viewfileindex/TemplateNames.kt`, `templateNameLiteralsOfVariable` on the PSI side).
- When every hole gives only names, each combination of their values is one name. The index
  records each under its usual key, so there is no new kind of entry and lookups do not
  change. It stays a function of the one file, as an indexer must be.
- A name with a hole that cannot be resolved is left out, which is what this branch does for
  every interpolated name. That covers a parameter, a property, a view variable the
  controller set, a loop variable, and a hole that is not a plain variable (`{$card->type}`).
- `'cards/' . $type`, which gives nothing on either side now, is the same kind of name and
  can be read the same way.

### What it changes in this branch's code

The two places that skip an interpolated string, `collectTemplateNames` for the index and
`templateNameLiterals` for the PSI side, become "expand, or skip when a hole is unknown". So
this branch should decide that a string is unknown in one place on each side, and not check
for interpolation in their callers. The tests here that expect nothing for `"cards/$type"`
leave `$type` unassigned, and stay as the tests of the unknown case.

### To decide then

- `TemplateNameLiteral.name` is the text of its literal. An expanded name is not, so the
  name has to be held apart from the literal that is navigated from and reported on.
- A limit on the number of combinations, past which the name is unknown.
- The inspection would report an expanded name only when every value of each variable is
  known, by `knownAssignments`, as it does for a variable now.
- Goto on the literal goes to the files of the expanded names.
- Whether cell names and the names outside templates are expanded. Probably not.

### Assumption tests

None expected. PHP builds the string before CakePHP sees it, so an expanded name is treated
by the framework as the same name written out, and the existing tests of name conversion and
lookup apply to it.

### Not this: patterns

The other way to read such a name is as a pattern, `cards/*`, recorded in the index under
its last fixed directory and matched when a file's references are looked up. It would cover
the names expansion cannot, but it marks every file in the directory as possibly used, and
needs a new kind of index entry and a lookup for each ancestor directory. An indexer cannot
expand a name against the files on disk, since an entry may depend only on the file being
indexed. Left out unless the unknown names turn out to matter.

## Out of scope

The markers and the index keep the generous reading of variables, with every assignment
before the use, while the inspection uses the stricter `knownAssignments`. That difference is
on purpose: navigation should offer every file a name might be, and a warning only one it
must be.

Routes, associations and `contain()` paths also read `contents` of a string that may be
interpolated. They have no index reading the same string another way, so they are left for a
change of their own.
