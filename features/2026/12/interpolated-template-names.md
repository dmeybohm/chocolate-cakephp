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
  path for the markers. The same holds for `setTemplate('a')` and then
  `setTemplate("x_$y")`. In straight-line code that is a false target: the later call always
  replaces `A`, so the marker offers, and offers to create, a file that is never looked for.
  It is accepted here. See "Known limits".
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

`CellGotoDeclarationHandler` also reads the template name of a cell's `render()`. For a
click on the literal in `cell('Lamp')->render("x_$y")` it passes `stringLiteral.contents` to
`cellTemplateTargets`, without going through `templateNameLiterals`, so step 3 does not reach
it. It gives no targets for an interpolated literal there, as the handlers of step 4 do.

`CellCallTemplates.of` reads a `render()` whose argument gives no names as rendering the
action's template, and does not tell a `render()` with no argument from one whose argument
it cannot read. After step 3, `cell('Lamp')->render("x_$y")` reads that way, as
`render($name)` with an unknown `$name` already does. The index agrees: `renderTemplates` in
`ViewFileDataIndexer` gives null for an argument it cannot read, the `render()` is then not
indexed, and the `cell()` call is indexed on its own, which is a reference to the action's
template. This branch keeps an interpolated name on that path, so that it is read as any
other unknown name is, and pins it with tests. See "Known limits".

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
- Cells: whatever step 7 finds for an interpolated cell name.
- Cell render: goto on the literal of `cell('Lamp')->render("x_$y")` gives no targets.
- Cell render: the marker of that call gives the action's template, and the index records a
  reference to it, the same as for `cell('Lamp')->render($name)` with an unknown `$name`.

### 9. Changelog

A "Fixed" entry: interpolated strings no longer give gutter icons, navigation, view variables
or configured members named by a fragment of their text.

## Known limits

Both come from reading an interpolated name as any other unknown name is read. Each is how
an unknown variable in the same place is read now, so closing it changes that too, on the
PSI side and in the index alike. Left for changes of their own.

- **An unknown view builder call does not hide the calls before it.** After
  `setTemplatePath('A')` and then `setTemplatePath("x_$y")` in straight-line code, the
  markers still give `A`, where CakePHP never looks. Treating the unknown call as replacing
  what came before would be right there and wrong when the call is in a branch, where `A`
  can still be the path. Telling the two apart is the flow analysis that
  `features/2026/12/last-template-path-default.md` leaves out, and this is the same limit as
  the one it records. The inspection reports nothing in such a method, so only navigation and
  the create action are affected.
- **A cell's `render()` with a name that cannot be read counts as rendering the action's
  template.** `cell('Lamp')->render("x_$y")` renders some other template, but the marker
  gives the action's, the index records a reference to it, and the fix that creates a missing
  cell creates it. Closing it means `CellCallTemplates.of` and the indexer telling an argument
  that is left out from one that cannot be read, and giving no template for the second.

## Follow-up: expanding interpolated names

Not part of this branch. An interpolated name whose embedded variables have known values can
be expanded to the names it can be, each of which is then an ordinary name. The plan is in
`features/2026/12/expand-interpolated-template-names.md`, on the branch of that name, which
is based on this one.

It changes two places in this branch's code. Those that skip an interpolated string,
`collectTemplateNames` for the index and `templateNameLiterals` for the PSI side, become
"expand, or skip when a hole is unknown". So this branch should decide that a string is
unknown in one place on each side, and not check for interpolation in their callers. The
tests here that expect nothing for `"cards/$type"` leave `$type` unassigned, and stay as the
tests of the unknown case.

## Out of scope

The markers and the index keep the generous reading of variables, with every assignment
before the use, while the inspection uses the stricter `knownAssignments`. That difference is
on purpose: navigation should offer every file a name might be, and a warning only one it
must be.

Routes, associations and `contain()` paths also read `contents` of a string that may be
interpolated. They have no index reading the same string another way, so they are left for a
change of their own.

## Implementation Progress

### Session #1

All of the plan is in place, with tests on CakePHP 2 to 6.

**Step 1.** `StringNodesTest` (core) pins the shapes. A heredoc has its own element type,
`HEREDOC`, so `isString()` does not match it. `isString()` stays as it is, since widening
it would change every caller, and `isInterpolatedString()` and `plainStringValue()` accept
`STRING` and `HEREDOC` both. For a heredoc or nowdoc with no interpolation,
`plainStringValue()` gives the text between its start and end, the same as `contents`. The
test checks `contents` against `plainStringValue()` for every plain form. `"a\tb"` and
`"cards\x2Fcard"` are each one token in the PHP plugin, so the old first-token reading
already read them whole. `plainStringValue()` gives the same, with the escape as written.

**Step 2.** The helpers are in `ASTNodes.kt`, and the old spellings have moved to them.
`MissingCellAction` also had the `PhpPsiElement` child test, so it moved too.
`stringLiteralValue()` still reads only `STRING` nodes, so the heredocs it skipped before
are still skipped. `AssetUsageDataIndexer` passes only `STRING` nodes to the helper. It
records the same as before, so the asset usage index keeps its version.

**Steps 3, 4 and 7 (goto).** `templateNameLiterals` skips an interpolated literal. Every
goto handler, including the cell name and the cell's `render()` in
`CellGotoDeclarationHandler`, starts from `templateArgumentFromLiteral`. So that function
returns null for an interpolated literal, and no handler needs a check of its own. The
check in `MissingViewFile.isReported` is gone. The one on an option key stays.

**Step 5.** `collectTemplateNames` skips an interpolated string through
`plainStringValue()`. `ViewFileIndex` (35), `ViewVariableIndex` (27) and
`ConfiguredMemberIndex` (6) bump their versions.

**Step 6.** Each reader got a test first:

- `ViewVariableIndexService` read `["x_$y" => 1]` and `compact("x_$y")` in an array held
  in a variable as a variable named `x_$y`. Its name readers now use
  `StringLiteralExpression.plainContents()`, the PSI form of `plainStringValue()`, also in
  `ASTNodes.kt`. `handleForPsiValue` reads a value, not a name, and stays, as its parser
  counterpart `valueHandle` does.
- `ConfiguredNamePosition` and `AssetGotoDeclarationHandler` already give no target for
  `loadComponent("MovieMetadata$x")` and `css("movie$x")`. `contents` keeps the `$x`, and
  no class or file has that name. They are left as they are, with the tests to pin it, and
  so is `AssetUsages`, which starts from the index.

**Step 7 (cells).** `cell("Inventory$x")` gets no marker, no target and no index entry. A
`render("compact_$x")` on a cell gives the action's template in the marker and the index,
as `render($template)` does.

**Tests.** Cake5 has all of them. The other versions have the ones whose test classes they
have: CakePHP 2 has no view builder tests and no cell tests, and CakePHP 4 has no
`ElementReferenceIndexingTest` and none of the cell index or goto tests.

**For the expansion follow-up.** On the PSI side, unknown names are decided in two places,
not one: `templateNameLiterals`, and `templateArgumentFromLiteral` for goto. Expanding a
name changes both. The index side has the one place, `collectTemplateNames`.

### Session #2

A review of the merged PR (#368) found that session #1 was wrong about
`AssetGotoDeclarationHandler`. Its test passed only because no file in the fixture has a
`$` in its name. `$` is legal in a file name, so with a `webroot/css/movie$x.css`, goto on
`css("movie$x")` went to it, although the index skips that string and `$x` builds another
name at runtime. The handler now reads the name with `plainContents()`, and the test on
each version writes that file, so it fails without the fix.

`ConfiguredNamePosition` stays as it is: a PHP class name cannot contain `$`, so the raw
text never names a class.
