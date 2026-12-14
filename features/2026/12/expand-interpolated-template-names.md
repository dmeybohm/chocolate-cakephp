# Expand interpolated template names

## Goal

Read a template name written as an interpolated string as the names it can be, when the
values of its embedded variables are known in the same scope:

```php
$type = $wide ? 'wide' : 'narrow';
echo $this->element("cards/$type");   // element/cards/wide and element/cards/narrow
```

Each expanded name is then an ordinary name. It gets a gutter marker, goto declaration, an
entry in the view file index, and a warning when its file is missing.

It builds on `interpolated-template-names`
(`features/2026/12/interpolated-template-names.md`), which is merged to `main` and makes
every interpolated name unknown, so that it gives nothing anywhere. This branch keeps that
for a name it cannot expand, and builds on `ASTNode.isInterpolatedString()` and
`plainStringValue()` of that change and on the three places where it decides a string is
unknown:

- `collectTemplateNames` (`view/viewfileindex/TemplateNames.kt`), for the index.
- `templateNameLiterals` (`cake/CakeController.kt`), for the markers, the template paths and
  the inspection.
- `templateArgumentFromLiteral` (`cake/CakeController.kt`), for goto declaration. Every goto
  handler starts from it, the cell one included.

## What the plugin does before this

After the base branch, `element("cards/$type")` gives no marker, no goto target, no index
entry and no warning, whatever `$type` is.

A variable as the whole argument is already resolved. `element($name)` gives the names of
every plain `$name = <expr>` before the use in the same scope:

- **The index** in `resolveVariable` (`view/viewfileindex/TemplateNames.kt`), on the AST. It
  records one reference per name, each under its usual key.
- **The PSI side** in `templateNameLiteralsOfVariable` (`cake/CakeController.kt`), which
  gives a `TemplateNameLiteral` for each literal, marked `throughVariable`.
- **The inspection** is stricter. `knownLiterals` (`view/KnownTemplateValues.kt`) gives only
  the literals of the assignments that reach the use, by `knownAssignments`, and a literal
  reached through a variable is reported only when it is one of those.

`'cards/' . $type` gives nothing on either side, since a concatenation is not a string.

The index reads no heredoc as a name, interpolated or not. A heredoc is a `HEREDOC` node,
and `collectTemplateNames` matches `isString()`, which is `STRING` only. The PSI side reads
a plain heredoc, since it is a `StringLiteralExpression`. So the two sides already disagree
about a name written as a plain heredoc.

## What PHP and CakePHP do

PHP builds the string before `element()` is called, so CakePHP is given `cards/wide` and
cannot tell it from the name written out. An expanded name is looked up, converted and
resolved as the same name in a plain literal is.

The rules below were run on the PHP of each assumption test image (7.4.33, 8.3.36 and
8.5.13), and are the same on all three:

- With `$type = 'wide'`, each of `"cards/$type"`, `"cards/{$type}"`, `"cards/${type}"`, a
  heredoc holding `cards/$type`, and `'cards/' . $type` is identical to `'cards/wide'`. A
  heredoc's value has no newline at its end.
- `"cards/${type}"` is deprecated from PHP 8.2 and still gives the name on 8.5, so it is
  read as a hole.
- A hole without braces takes the longest variable name it can. `"$type_card"` reads the
  variable `$type_card`, not `$type`, and `"$type-card"` and `"$plugin.card"` read `$type`
  and `$plugin`. So which variable a hole names comes from its node, never from the text.
- A hole can give any part of a name. With `$plugin = 'Blog'`, `"$plugin.card"` is
  `Blog.card`, so a name is split into its plugin and directories after it is expanded.
- A hole without braces takes one property or one index: `"cards/$card->type->x"` is the
  value of `$card->type` followed by the text `->x`. Neither is a plain variable.
- `"cards/\{$type}"` and `"cards/{ $type}"` each still have a hole. They give `cards/\{wide}`
  and `cards/{ wide}`, with the braces as text.
- A value that is not a string is converted: `3` gives `grid_3`, `1.5` gives `grid_1.5`,
  `1.0` and `true` give `grid_1`, and `false` and `null` give `grid_`. A variable that was
  never assigned gives the same as `null`, with a warning. A concatenation converts the
  same way.
- `.` binds tighter than `?:`, so `'cards/' . $wide ? 'a' : 'b'` is a ternary whose condition
  is the concatenation, and gives `a`. The readers already read it as `a` and `b`. The
  spelling that builds a name is `'cards/' . ($wide ? 'wide' : 'narrow')`.

## Assumption tests

None of its own. The plan adds no claim about the framework: it relies on the existing tests
of how a name is looked up and converted (`TemplateResolutionTest`, `ElementResolutionTest`
and the others in the catalogue of `src/test/php/README.md`), which apply to an expanded
name as to a written one.

What it does depend on is how PHP builds the string. The assumption suite records framework
behaviour, so those rules are recorded above, as the base change records its own, and the
tests of step 1 pin how the PHP plugin's parser reads each form.

## Plan

### 1. The AST shapes of a hole

Tests first, on the AST the indexers see, added to `StringNodesTest` (core). The rule needs
to tell a hole that is a plain variable from every other hole:

- `"cards/$type"`: what the composite child is, and how the text before and after it is
  split into leaf tokens.
- `"cards/{$type}"` and `"cards/${type}"`: whether the child is the same node as for
  `$type`, with the braces as leaves, or something else.
- `"cards/$card[0]"`, `"cards/$card->type"`, `"cards/{$card->type}"`,
  `"cards/{$this->type()}"`: each is a child that is not a plain variable.
- `"$a/$b"`: two holes with text between them.
- `"$type_card"`, `"$type-card"` and `"$plugin.card"`: the variable of the hole is
  `$type_card`, `$type` and `$plugin`, as PHP reads them.
- `"cards/\{$type}"` and `"cards/{ $type}"`: a plain variable hole, with the braces in the
  text around it.
- A heredoc with a hole, which is a `HEREDOC` node: how the line breaks after the start and
  before the end appear among its children, so that the parts leave them out as
  `plainStringValue()` does.
- `'cards/' . $type` and `'cards/' . $type . '/row'`: the node of a concatenation and how a
  chain of them nests.

### 2. The parts of a string

In `ASTNodes.kt`, next to `isInterpolatedString()`, a function giving the parts of a string
node in order: text, or a hole with its node. The text is as written between the quotes,
escapes included, which is what `plainStringValue()` gives for a plain string. The PSI side
reads the same parts from `literal.node`, so the two sides split a string the same way.

### 3. Expanding in the index

In `collectTemplateNames`, an interpolated string is expanded where it is skipped now. The
branch for a string takes a `HEREDOC` node too, or a heredoc with a hole is never reached.
That also makes the index read a plain heredoc name, as the PSI side does.

- A hole that is a plain variable is resolved by `collectTemplateNames` on the variable
  node, which goes through `resolveVariable` and its `visited` set. So a hole's value may
  itself be a ternary, a `match`, another variable or another interpolated string, and
  `$type = "x_$type"` ends.
- A hole of any other shape, or a variable with no names, makes the whole string unknown,
  and it adds nothing, as in the base branch.
- Otherwise each combination of the holes' values, joined with the text between them, is a
  name.
- More than `MAX_EXPANDED_NAMES` combinations makes the string unknown. The limit is 8.
- A name that comes out empty or ending in `/` is left out.

Everything that reads names through `extractTemplateNames` follows: `render()`, `element()`,
`setTemplate()`, `setTemplatePath()`, a `$this->view` assignment, the cell names and the
element names of the view variable index, so an element's data keys are attached to each
expanded name.

`ViewFileIndex` and `ViewVariableIndex` bump their versions.

### 4. Expanding on the PSI side

`TemplateNameLiteral.name` is `literal.contents` now. It becomes a value of its own, since an
expanded name is not the text of its literal:

- `name`: the expanded name, or the contents of a plain literal.
- `literal`: the interpolated literal, which is where a warning is reported and what the
  marker and goto belong to.
- `holeLiterals`: the literal each hole took its value from, empty for a plain literal.

`templateNameLiterals` gives one of these for each combination, by the same rules as step 3
with `templateNameLiteralsOfVariable` resolving a hole, and the same limit. An expanded name
is `throughVariable` when its own literal was reached through one, as now.

The users of `literal.name` then need no change: `viewCallNames`, `controllerTemplateNames`,
`templateNamesFromExpression` and through it `findViewBuilderCalls`, the template paths and
`CellCallTemplates`. `ViewFileLineMarker` already tells names apart by `literal.name`.

### 5. The inspection

The markers read a variable generously, with every assignment before the use, and the
inspection strictly, with those that reach it. An expanded name follows the same split, or
a value that a later assignment replaced would give a warning for a file that is never
looked for:

```php
$type = 'old';
$type = 'wide';
echo $this->element("cards/$type");   // marker: cards/old and cards/wide. Warning: cards/wide only
```

- `knownLiterals` gives an interpolated literal as known when every hole is a plain variable
  whose own `knownLiterals` are, and gives null as now when not. It returns the
  interpolated literal itself and the literals of its holes.
- `knownVariableLiterals` (`view/MissingViewFile.kt`) builds the set `isReported` checks
  against, and gives the empty set for an argument that is a string. It gives the
  `knownLiterals` of an interpolated literal, so that the set holds the hole literals that
  reach a direct `element("cards/$type")`.
- `MissingViewFile.isReported` reports an expanded name only when each of its
  `holeLiterals` is in that set, next to the test it makes for `throughVariable`.
- Through a variable, `$name = "cards/$type"; element($name)`, the name is `throughVariable`
  and its `literal` is the interpolated one. Both tests then hold: the interpolated literal
  is in the set because `knownLiterals` returns it, and the hole literals are beside it.
- `hasUnreadTemplatePath` asks `isKnownValue` of each path, so a `setTemplatePath("x_$y")`
  whose `$y` is known stops silencing the method, with no change there.
- Several missing files of one interpolated literal each get a warning on it, with their own
  quick fix, as the literal of a shared variable does.

### 6. Goto declaration

`templateArgumentFromLiteral` returns null for an interpolated literal, so no handler gives
anything for one. It stops doing that, and `ElementGotoDeclarationHandler` and
`TemplateGotoDeclarationHandler`, which read `contents` of the clicked literal, give the
files of each of its expanded names instead, through the names of step 4 for that literal.
An interpolated literal with no names gives no targets, as now.

`CellGotoDeclarationHandler` starts from the same function and relies on it to leave an
interpolated literal out. It then needs a check of its own. See step 9.

A click on the variable inside the string keeps going to the variable, which is PhpStorm's
own navigation. Check with a test that the handlers do not take it over.

### 7. Concatenation

`'cards/' . $type` is read as the same kind of name: its operands in order are the parts,
and a nested concatenation gives its own parts. Each other operand is read by the reader
of its side, `collectTemplateNames` or `templateNameLiterals`, so it may be a string, a
variable, or a ternary or `match` in parentheses, as in
`'cards/' . ($wide ? 'wide' : 'narrow')`. An operand with no names makes it unknown. It
shares the combination step and the limit with steps 3 and 4, on both sides, and
`knownLiterals` reads it as it reads an interpolated literal.

Without the parentheses that is a ternary with the concatenation as its condition (see
"What PHP and CakePHP do"), which the readers already read rightly. Pin it with a test.

There is no single literal to report a warning on or to click. The warning goes on the
whole concatenation, and goto works from each string operand. Done last, and it can be
left for a change of its own if that turns out awkward.

### 8. Tests

Cake5 first, then the other versions.

- Index: with `$type` assigned `'wide'` and `'narrow'`, `element("cards/$type")` records a
  reference to each, and `element/cards/wide.php` is found as referenced from the call.
- Index: an element's data keys are attached to each expanded name.
- Marker: the call has a marker with both files, and offers to create the one that is
  missing.
- Marker: `render("report_$type")` in a controller and `setTemplate("report_$type")`.
- Forms: `"cards/{$type}"`, `"cards/${type}"`, a heredoc, a hole at the start (`"$dir/card"`)
  and two holes (`"$dir/$type"`), which gives every combination.
- Nesting: a hole whose variable is assigned a ternary, a `match`, another variable, and
  another interpolated string.
- Unknown: a parameter, a variable with no assignment, `"cards/$card->type"`,
  `"cards/{$this->type()}"` and `"cards/$card[0]"` each give nothing. The tests of the base
  branch cover the first two already.
- Mixed: a hole with one known and one unknown assignment gives the known name for the
  marker and no warning.
- Limit: holes with more combinations than the limit give nothing.
- Empty value: with `$type` assigned `''` and `'wide'`, `"cards/$type"` gives `cards/wide`
  only, with no marker, index entry or warning for `cards/`, and `"cards/{$type}row"` gives
  `cards/row` and `cards/widerow`.
- Number: `$columns = 3; element("grid_$columns")` gives nothing.
- Cycle: `$type = "x_$type"` ends.
- Inspection: a missing expanded file is reported on the interpolated literal, one warning
  for each missing file, and the quick fix creates that file.
- Inspection: a replaced value is not reported (the example of step 5).
- Inspection: the same two tests through a variable, `$name = "cards/$type"; element($name)`.
  A missing file is reported on the interpolated literal, and a replaced value of `$type`
  is not.
- Inspection: a known `setTemplatePath("x_$y")` no longer silences the method.
- Template path: `setTemplatePath("x_$y")` with `$y` known adds its paths, last call first
  (`features/2026/12/last-template-path-default.md`).
- Goto: on the literal gives the files of every expanded name. On the variable inside it,
  goes to the variable.
- Cells: `cell("Gadget$x")` with `$x` known, for what step 9 decides.
- Concatenation: the index, marker, inspection and goto tests above for `'cards/' . $type`,
  `'cards/' . $type . '/row'` and `'cards/' . ($wide ? 'wide' : 'narrow')`.
- Concatenation: `'cards/' . $wide ? 'a' : 'b'` gives `a` and `b`, as now.
- Greedy hole: with `$type` known and `$type_card` not, `"cards/$type_card"` gives nothing.
- Plugin hole: `"$plugin.card"` with `$plugin = 'Blog'` is the plugin's element.
- Heredoc: a plain heredoc name is read by the index as by the marker.

### 9. Cells

The cell names reach the index and `ViewFileLineMarker` through the shared readers, so they
are expanded there by steps 3 and 4. `MissingCell`, `MissingCellAction` and
`CellGotoDeclarationHandler` read `parseCellName(literal.contents)` of the literal itself,
and leave an interpolated one out. Leave them so: a cell name is rarely built this way, and
the marker and the index agree without them. Pin with a test that the cell inspections
report nothing for an expanded name.

`CellGotoDeclarationHandler` leaves it out only through `templateArgumentFromLiteral`, which
step 6 opens. So it reads the clicked literal with `plainContents()`, for the cell name and
for the name in a cell's `render()`, and still gives nothing for either.

A cell's `render("compact_$x")` with `$x` known is expanded in the marker and the index by
steps 3 and 4, through `CellCallTemplates.of` and `renderTemplates`, and no longer counts as
rendering the action's template. That closes the second known limit of the base change for
such a name. Pin it with a test on each side.

### 10. Changelog

An "Added" entry under 1.2.0: template and element names built from a variable whose values
are known, as in `element("cards/$type")`, get navigation, gutter icons and missing file
warnings.

## Decisions

- **Expansion, not patterns.** The other reading of such a name is a pattern, `cards/*`,
  recorded in the index under its last fixed directory and matched when a file's references
  are looked up. It would cover the names expansion cannot, but it marks every file in the
  directory as possibly used, and needs a new kind of index entry and a lookup for each
  ancestor directory. Expansion gives exact names under the keys the index already has.
  Patterns are left out unless the unknown names turn out to matter.
- **Not expanding against the files on disk.** An index entry may depend only on the file
  being indexed, so the indexer cannot list `element/cards/` to find what `$type` could be,
  and such an entry would go stale when a template was added.
- **Unknown when any hole is.** A name with one hole known and one not is not expanded to
  part of a name.
- **Only strings are values.** `$columns = 3; element("grid_$columns")` is not expanded,
  although PHP gives `grid_3`. The readers take only string literals for a variable, and
  stay that way.
- **At most 8 names from one string.** The limit is for what the user sees, not for the
  work: expanding is a few string joins, and each name then costs one file lookup, as each
  value of a ternary does. But a marker with many targets is little use, and the
  combinations of two holes include ones the code may never build, each with a warning when
  its file is missing. 8 covers one hole with up to 8 values and two holes of 2 and 2, 2 and
  3 or 2 and 4, and leaves out 3 and 3.
- **An empty string is a value, and the result is checked.** `$type = ''` is a hole value
  like any other, so `"cards/{$type}row"` gives `cards/row`. A name that comes out empty or
  ending in `/`, as `"cards/$type"` does, names no file and is left out, while the other
  names of the same string are kept. It is one filter after the combination step, shared by
  both sides.

## Out of scope

- A hole whose value comes from outside the scope: a parameter, a property, a view variable
  the controller set, or a `foreach` over a literal array. In templates these are the common
  case, so most interpolated names stay unknown.
- The names outside templates that the base branch stops reading from an interpolated
  string: configured members, view variable names, array keys and assets.
- Choosing one value for a variable that is in a name twice, as in `"cards/$type/$type"`.
  Such a name is unknown (see Sessions #6 and #7), and so is not expanded to the names it can
  be.

## Implementation Progress

### Session #1

No code yet. `origin/main` was merged in, with the base change (#368) and its asset goto fix
(#369), and the plan was read against it:

- The base is merged, so nothing waits on it. Its log names three places that decide a
  string is unknown, not two. The third is `templateArgumentFromLiteral`, which every goto
  handler shares, so steps 6 and 9 now say what opening it means for cells.
- The index reads no heredoc, since a heredoc is a `HEREDOC` node. Step 3 takes it in.
- The PHP rules the plan depends on were run on the three assumption test images and are
  under "What PHP and CakePHP do". They add the greedy hole, the plugin hole and the
  escaped brace to steps 1 and 8, and say what a number or an empty value gives. Both were
  then decided: see "Decisions".
- Step 7 lets an operand of a concatenation be a ternary or `match` in parentheses, which
  is the usual way to build such a name.

No assumption test was added. The framework is given the finished string, and the catalogue
already covers how each kind of name is looked up.

### Session #2

All of the plan is in place, concatenation included, with tests on CakePHP 2 to 6.

**Step 1.** Every hole is a `VARIABLE` node, whatever its form. A plain variable hole, `$type`,
`{$type}` or `${type}`, has only leaves under it: its `variable` token, and the braces as
leaves of their own. Its name is the text of the `variable` token, which is `type` with no `$`
for `${type}`, so the name is not read from the hole's text. Any other hole, such as
`$card[0]`, `$card->type` or `{$this->type()}`, has a composite child: an array access, a
field reference or a method reference. A heredoc's start token ends with its first line break
and its end token starts with the last, so the children between them are the parts.
A concatenation is a `CONCATENATION_EXPRESSION` that nests to the left. `StringNodesTest` pins
each of these.

**Step 2.** `stringParts()`, `StringPart` and `concatenationOperands()` are in `ASTNodes.kt`.
The combination step is `expandNames` in `ExpandedNames.kt`, shared by both sides with
`MAX_EXPANDED_NAMES`. The limit counts the different values of each part, so two literals with
the same text count once on the PSI side, as they do in the index. The filter for a name that
is empty or ends in `/` runs there too.

**Step 3.** `collectTemplateNames` takes `HEREDOC` as well as `STRING`. `resolveVariable` takes
the variable's name as a parameter, since the text of a braced hole is not `$name`.
`ViewFileIndex` (36) and `ViewVariableIndex` (28) bump their versions.

**Step 4.** `TemplateNameLiteral` has `name` and `holeLiterals` of its own. Its `literal` is a
`PsiElement`, so that it can be a concatenation (step 7), and a secondary constructor takes a
plain literal as before. The literals of a nested value, such as a hole whose variable is
assigned another interpolated string, are in `holeLiterals` too.

**Step 5.** `knownLiterals` gives `PsiElement`s, for the same reason. It gives an interpolated
literal or a concatenation as known only when it also gives a name through
`templateNameLiterals`. Without that, one over the limit would count as known, and a
`setTemplatePath()` with it would stop silencing the method while giving no path.

**Step 6.** `templateNamesOfClickedLiteral` gives the names a click goes to: those whose
`literal` is the clicked one, or whose `holeLiterals` hold it. The element and template
handlers loop over those names. A click on the variable inside the string has the `Variable`
as its context and not the literal, so the handlers already leave it alone.

**Step 7.** Done here, as it was not awkward. `templateArgumentFromLiteral` walks up through a
concatenation, so goto works from each string operand, and from a ternary branch inside one.
`MissingViewFile.literal` is a `PsiElement`, and the warning and its quick fix go on the whole
concatenation. Each operand that is a plain literal is in `holeLiterals`, and
`knownVariableLiterals` gives the literals of the argument's concatenation, so the
inspection's test reads the same as for an interpolated literal.

**Step 9.** `CellGotoDeclarationHandler` reads the clicked literal with `plainContents()`, and
gives nothing for a literal that is an operand of a concatenation (`isInConcatenation`).
`MissingCell` and `MissingCellAction` take only an argument that is a plain literal, so they
leave out both forms with no change.

**Tests.** `ExpandedTemplateNamesTest` in each version holds the tests of step 8. Its
`elementNames` helper checks that the index and `templateNamesFromExpression` read the same
names from each form. CakePHP 2 leaves out the view builder and cell tests, and adds tests for
an expanded `$this->view`. Disabling the `holeLiterals` check in `MissingViewFile.isReported`
makes the four tests of a replaced or unknown value fail.

### Session #3

A review of the PR found each reader expanding an interpolated string and a concatenation in
two functions that differed only in where the parts came from. They are now read as one kind
of name.

`ASTNode.joinedParts()` in `ASTNodes.kt` gives the parts of either: those of an interpolated
string, or the operands of a concatenation, each as a `StringPart.Hole`. It gives null for a
string with a hole that is not a plain variable, so that check is made in one place. Each
reader then has one function for both forms, and reads a hole with its own reader:

- `expandedLiterals` in `CakeController.kt`, in place of it and `expandedConcatenation`.
- `knownJoinedLiterals` in `KnownTemplateValues.kt`, in place of `knownInterpolatedLiterals`
  and `knownConcatenationLiterals`.
- One branch of `collectTemplateNames` with `partValues`, in place of two branches,
  `holeValues` and `expandParts`. A hole that is a plain variable still goes to
  `resolveVariable` with its name, since the text of a braced hole is not `$name`.

No behaviour is meant to change. `StringNodesTest` has tests of `joinedParts()`. The change
compiles, and the tests were not run in this session.

### Session #4

`expandNames` counted the different texts of each part against the limit, but then combined
every value. On the PSI side two literals with the same text are two values, so the limit did
not bound the combinations, and each one became a `TemplateNameLiteral` of the same name.

It now combines the different texts of each part, and a name carries every value that gives
one of its texts. So there are never more combinations than the limit, and the PSI side gives
as many as the index does.

This changes one case of the inspection. The `holeLiterals` of a name hold every literal with
the text, so when the same text is assigned twice and only one assignment reaches the call,
the name is no longer reported. Before, the combination built from the reaching literal alone
was reported. Reading it as not known for certain is the safer side.

`ExpandedNamesTest` (core) tests `expandNames` directly. The change compiles, and the tests
were not run in this session.

### Session #5

The index no longer reads a hole in two ways. `resolveVariable` reads the name of its variable
node with `ASTNode.plainVariableName()`, which is what `StringPart.Hole.variableName` read, so
it handles a braced hole itself and takes no name from its caller. `partValues` then reads
every hole with `collectTemplateNames`. A variable node that is not a plain variable still
gets its name from its text, as before. The change compiles, and the tests were not run in
this session.

### Session #6

A review comment on the PR: each part is expanded on its own, so with `$type` either `wide`
or `narrow`, `"cards/$type/$type"` gave four names, two of which the string can never be, and
each could get a missing file warning.

`joinedParts()` now gives null when two of its holes are the same plain variable, so such a
string or concatenation is unknown to the index, the names and `knownLiterals` alike. It gets
no marker, goto or warning, as every interpolated name did before this branch. The same
variable reached another way, such as `$a = $type; "$a/$type"`, is still expanded part by
part.

`StringNodesTest` tests it on both forms, and `ExpandedTemplateNamesTest` in each version has
a test that neither gives a name. The change compiles, and the tests were not run in this
session.

### Session #7

A second review comment: the check of Session #6 compared only the direct holes, so
`"cards/$type" . "/$type"`, whose parts are two strings, still gave the mixed names.

`joinedParts()` now counts every plain variable at or below its node, so a variable that is
in the string or concatenation twice at any depth makes it unknown. That takes in a variable
that is in a ternary's condition or in both of its branches as well, as in
`"cards/$type" . ($type ? 'a' : 'b')`, which only loses the names of such an expression. The
same variable reached through another one, such as `$a = $type; "$a/$type"`, is still
expanded part by part.

The other comment was left as it is: a text assigned twice, with one assignment not reaching
the call, gets no warning (Session #4).

`StringNodesTest` and `ExpandedTemplateNamesTest` in each version test the nested form. The
change compiles, and the tests were not run in this session.
