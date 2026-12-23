# Consolidate the template names

## Status

Examined 2026-12-23, on `consolidate-template-names`. That branch holds the findings, the plan and
the test that compares the two walks. The four steps are implemented, each on its own branch and
PR, stacked in order, as with [code-organization](code-organization.md) and
[code-organization-view-split](code-organization-view-split.md), which this follows. See
[Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at 710d2ac6, where the main source is 22,959 lines of Kotlin in 171 files.

Four files are named for template names, in three packages, and the names do not say which one
holds what:

| File | Lines | Holds |
|---|---|---|
| `cake/TemplateNameLiterals.kt` | 261 | three functions that spell a file name from a template name, the PSI walk from an expression to the names it can have, the walk up from a clicked literal, and `precedingAssignments` |
| `cake/MethodTemplateNames.kt` | 152 | `GivenTemplateName`, `MethodTemplateNames`, and the names a method or one of its calls gives, with the template paths that apply |
| `view/template/ControllerTemplateNames.kt` | 78 | the names one call gives, each with the files it reaches and the places it can be created at, and `allTemplatePathsOfSourceFile` |
| `view/template/index/TemplateNames.kt` | 317 | the AST walk from an expression to the names it can have, and the assignments and uses of a variable in its scope |

Beside them in `cake` are `KnownTemplateValues.kt` (186), `TemplatePathSetters.kt` (278),
`TemplatePath.kt` (56) and `ExpandedNames.kt` (35). The four of these that read PHP code rather
than state a convention of the framework, the first two files above and the first two here, are
877 lines of `cake`'s 3,324.

A template name goes through four stages on the way to a file. The files above are spread over
the first two, and each of those is written more than once:

| Stage | What it does | Written in |
|---|---|---|
| Read | an expression to the names it can have | `templateNameLiterals` (PSI), `extractTemplateNames` (AST), `knownLiterals` (PSI, only when every value is known), `MissingViewFile.knownVariableLiterals` (PSI) |
| Gather | a call or a method to its names, with the template paths that apply | the four `actionNamesFrom...` functions, `ControllerTemplateNames.templateExpressionOf`, `TemplateGotoDeclarationHandler`, `ControllerMethodLineMarker`, and the scans of the index |
| Key | a name and its context to `TemplateKey` | `templateKeysOf` in `TemplateLookup.kt`, once |
| Resolve | a key to files and places to create | `ClassTemplateLookup` and `ViewCallResolution`, once each for a class and for a view file |

### 1. The walk from an expression to its names is written twice

`cake/TemplateNameLiterals.kt` walks PSI and `view/template/index/TemplateNames.kt` walks the AST.
Both handle a literal, a ternary, `match`, parentheses, a variable through its earlier
assignments, an interpolated string and a concatenation. Their doc comments are the same twenty
lines, and the PSI one ends: "This mirrors the AST-level rules in ViewFileDataIndexer so the
gutter markers and the view file index always agree."

They are kept in step by hand. `ExpandedTemplateNamesTest` compares them for `element()` calls,
and `StringNodesTest` for the value of a plain string. `core/TemplateNameWalksTest`, added here,
compares them directly on 56 expressions:

- 54 read the same names, in the same order: quoting and escapes, heredoc and nowdoc, every
  nesting of ternary, `match` and parentheses, variables assigned in branches, twice, after the
  use, in a cycle or by `.=`, interpolation in each syntax, concatenation, the limit on expanded
  names, and the scopes of methods, functions, closures and arrow functions.
- 2 differ, both a short ternary whose condition has a value. For `$v = 'a'; render($v ?: 'b')`
  the PSI walk reads `a` and `b`, and the AST walk reads `b`. PHP gives `$v` when it is truthy,
  so the PSI walk is right. Both doc comments say the condition is never read.

So the gutter marker and goto declaration reach `a`, and the index has no reference to `a` from
that call. That the navigation back from `a` then misses the call follows from this and was not
tested end to end.

The PSI walk returns more than names: `TemplateNameLiteral` has the literal, whether it was
reached through a variable, and the literals an interpolated name was built from. The AST walk
has all of these in hand as nodes and drops them. The PSI walk already reads the AST for
interpolation and concatenation (`node.joinedParts()`).

### 2. Which code gives a template name is restated in five places

A `$this->render()` call, a `setTemplate()` call on the view builder and a `$this->view`
assignment each give a name, with the template paths set before the call or anywhere in the
method. `ControllerTemplateNames.templateExpressionOf` says this in ten lines and is private.
The same three cases are also:

- `actionNamesFromRenderCall`, `actionNamesFromViewBuilderCall` and
  `actionNamesFromViewAssignment` in `MethodTemplateNames.kt`, one arm each.
- the three `handle...` functions of `TemplateGotoDeclarationHandler`, upward from a literal.
- the three `markerFor...` functions of `ControllerMethodLineMarker`, from `$this`.
- `templateNamesOf` in `ViewFile.kt`, from an index reference.

They differ in small ways. `RenderMethodPattern` takes `render` in any case and
`actionNamesFromRenderCall` only as written. `actionNamesFromViewBuilderCall` collects every
`setTemplate()` call of the method and finds its own by offset. Whether a field is `$this->view`
is `isFieldOfThis` in `TemplatePathSetters.kt`, `isViewFieldOfThis` in
`ControllerTemplateNames.kt`, and written out in the handler and the marker.

### 3. The walks around a known value repeat the same shapes

- `MissingViewFile.argumentAround` is `templateArgumentFromLiteral` without the step through a
  concatenation.
- `MissingViewFile.knownVariableLiterals` walks a ternary, `match` and parentheses to call
  `knownLiterals`, which walks them again.
- `MissingViewFile.usesAfter` (PSI) and `laterUsesOfAssignedVariable` (AST) both find the later
  uses of a variable in its scope.

### 4. The code that reads PHP is in `cake` for a reason that no longer holds

The template name functions were written in `cake/CakeController.kt`, and step 4 of the code
organization plan moved `KnownTemplateValues` down beside them, since `cake` may not import from
`view`. The view split then took them out of `CakeController.kt` into files of their own. Now
`TemplateNameLiterals`, `MethodTemplateNames`, `KnownTemplateValues` and `TemplatePathSetters`
are used by each other and by `view`, and by nothing else in `cake`. The one exception is
`addViewFilenameExtension`, which `CakeController.kt` uses and which reads no PHP.

Some of what the files hold is about neither templates nor CakePHP. `precedingAssignments`,
`assignedValueNodes`, `laterUsesOfAssignedVariable`, `isExpressionNode` and the scope cache
`TemplateNameContext` are about the assignments of a PHP variable in its scope.
`CellMethodPattern` and `CellCallTemplates` use them for cells.

## Scope

In scope: the declarations of the eight files above, where they live, and the private copies of
them in `MissingViewFile`, `TemplateGotoDeclarationHandler`, `ControllerMethodLineMarker` and
`ViewFile.kt`.

Out of scope:

- The key and resolve stages, which are written once.
- The scans of the index for calls and methods (`ViewReferenceScan`, `ViewBuilderScan`,
  `CellReferenceScan`). They gather from the AST what step 3 gathers from PSI. Whether they can
  share more than the walk is a question about the index.
- The layout of the tests. Their imports follow the moves.

## Plan

It is possible, in three steps that each stand alone, and a fourth that needs a closer look
first. Steps 1 and 3 change no behaviour. Step 2 changes the one case above.

### Step 1: a home for reading template names (`template-names-move`)

A pure move. The code that reads names and template paths from PHP leaves `cake` for
`view/template`, where its callers are:

| Goes to | Holds |
|---|---|
| `view/template` | `TemplateNameLiterals.kt` without its three file name functions and `precedingAssignments`, `KnownTemplateValues.kt`, `TemplatePathSetters.kt`, `MethodTemplateNames.kt` without `templateNamesUnderPaths`, and `ExpandedNames.kt` |
| `php/VariableAssignments.kt` | `precedingAssignments` |
| `cake/ViewPaths.kt` | `inflectedTemplateName`, `renderedTemplateName`, `addViewFilenameExtension` and `templateNamesUnderPaths`, which work on a name as a string, beside `joinViewPath` and `resolveViewPath` |
| `view/template/TemplateLookup.kt` | `allTemplatePathsOfSourceFile`, beside its one caller |

`TemplatePath.kt` stays in `cake`: `TemplatePath` and `TemplateContext` are what the framework
knows of a path, and read no code.

`view/template/index/TemplateNames.kt` stays where it is until step 2, which takes it apart. Its
functions about a variable's assignments share private helpers with the walk, so moving them to
`php` now would not be a move.

`cake` then depends on `files`, `php` and the settings, as before, and drops to about 2,450
lines. `view/template` has 18 files and about 3,100 lines.

A subpackage, `view/template/names`, was considered, since the index depends on this code and
not the other way. It was left out: the files go where their callers are, and `view/template`
and its index are already taken as one unit.

### Step 2: one walk (`template-names-one-walk`)

The AST walk becomes the only one, and keeps what the PSI walk needs:

- It gives, for each name, the node that spells it, whether a variable was passed through, and
  the nodes an interpolated name was built from.
- `extractTemplateNames` takes the names of that and drops repeats, as now.
- `templateNameLiterals` runs it on `expression.node` and wraps each node's `psi` in a
  `TemplateNameLiteral`. Its callers do not change.
- `index/TemplateNames.kt` is taken apart. The walk goes to `TemplateNameLiterals.kt`. The
  assignments and uses of a variable in its scope (`assignedValueNodes`,
  `laterUsesOfAssignedVariable`, `isExpressionNode`, and `TemplateNameContext` with the scope
  functions it caches for) go to `php/VariableAssignments.kt`, beside `precedingAssignments`.
- The private PSI walk in `TemplateNameLiterals.kt` goes: `templateNameLiterals`,
  `expandedLiterals` and `templateNameLiteralsOfVariable`, about 80 lines, and one of the two
  twenty-line comments.
- The walk reads the condition of a short ternary. The index then records the reference it
  misses today, so `ViewFileIndex` and `ViewVariableIndex` raise their versions, and the
  changelog gets a line under 1.2.0.

`TemplateNameWalksTest` is the check. Its first test must still pass, and its second turns into
a case of the first. After the step both sides are one function, so the test is reduced to the
names the walk reads.

### Step 3: one reader of the code that gives a name (`template-names-call-reader`)

`templateExpressionOf` moves to `MethodTemplateNames.kt` and becomes the one place that says which
code gives a name and with which paths.

- The three `actionNamesFrom...Call` functions become one, which reads the names of what
  `templateExpressionOf` returns. `ControllerMethodLineMarker` and `ViewFile.templateNamesOf`
  call it.
- `isViewFieldOfThis` goes for `isFieldOfThis`, in its file and where the handler and the marker
  write it out.
- `ControllerTemplateName` and `controllerTemplateNames` move to `TemplateLookup.kt`, beside
  `actionViewFiles`, which resolves a `MethodTemplateNames` the same way.
  `ControllerTemplateNames.kt` is then empty and goes.

To check before starting: that taking `render` in any case in the marker changes nothing a test
or a user would see, and that `actionNamesFromViewBuilderCall` gives the same names once it
stops going through every `setTemplate()` call of the method.

The handler and the marker each start from a different element, a literal and `$this`, so they
keep their own way to the call. What they share is what they do once they have it.

### Step 4: the known values, after a closer look

Branch `template-names-known-values`. The plan left this open until step 2 had settled what the
walk returns. Read against the tests of `MissingViewFile`, two of its four walks go and two stay.

**`argumentAround` goes.** It is `templateArgumentFromLiteral` without the step through a
concatenation, and it lacks the step for no reason of its own. `MissingViewFile.of` keeps only
the file whose literal is the element it was given, and the walk gives a literal as the whole of
a branch or not at all. So a call reached only through a concatenation never has that element as
a literal, and stepping through one finds no file that was not found before.
`templateArgumentFromLiteral` takes any element, where it took a string literal.

**`usesAfter` goes.** It is `laterUsesOfAssignedVariable` over PSI. The AST one starts after the
assignment and not at its target, so it leaves out a use in the assigned value itself, which
led back to the same assignment. `CellCallTemplates` already calls it from PSI.

**`knownLiterals` stays its own walk.** It is not the walk of step 2 with a stricter rule for a
variable. It answers another question: whether every value is known, and not which names can be
read. An unknown branch makes the whole value unknown, where the walk leaves the branch out.
Passing the rule in would mean a walk that can answer "unknown" from every case, with a switch
for the variable, the short ternary, an assignment cycle and the limit on names. The indexes
run that walk and use none of it. `knownAssignments` also reads `foreach`, `global`, `static`,
`unset()` and `list()` through their PSI classes, and reading them from AST element types is
the surface that has broken between PHP plugin versions.

**`knownVariableLiterals` stays.** It applies `knownLiterals` to each branch of the argument, so
that an unknown branch does not hide a known one. That is the inspection's own rule and nothing
else needs it.

### After the steps

| Now | After |
|---|---|
| `cake/TemplateNameLiterals.kt` | `view/template/TemplateNameLiterals.kt`, with one walk for PSI and AST |
| `view/template/index/TemplateNames.kt` | gone, into the file above and `php/VariableAssignments.kt` |
| `cake/MethodTemplateNames.kt` | `view/template/MethodTemplateNames.kt`, with the one reader of calls |
| `view/template/ControllerTemplateNames.kt` | gone, into `TemplateLookup.kt` and the file above |
| `argumentAround` and `usesAfter` in `MissingViewFile` | gone, for `templateArgumentFromLiteral` and `laterUsesOfAssignedVariable` |

Two files named for template names, in one package, one for each of the read and gather stages.

## Ordering against open work

Step 1 moves files, so it conflicts with any branch that changes them. Of the open branches,
neither `behavior-support` nor `route-attributes` changes a file of `cake` or `view/template`. A
branch that starts work on template names while the steps are open should start from step 1.
Steps 2 and 3 are independent of each other once step 1 is merged.

## Verification

- Step 1 is a pure move when its diff outside import lines and package lines is empty, and the
  sorted declarations are the same before and after. Twelve test files import from the moved
  files, with the one added here, and follow.
- Targeted tests, cake5 first: `TemplateNameWalksTest`, `ExpandedTemplateNamesTest`,
  `TemplateNamePathPartsTest`, `ViewBuilderTemplatePathTest`, `TemplateGotoDeclarationTest`,
  `ControllerMarkerPopupTest`, `MissingViewFileInspectionTest`, `RenderBackLinksTest` and
  `CellCallLineMarkerTest`. CI runs the full suite on each PR.

No assumption tests are needed. The one change in behaviour, the short ternary, is what PHP
does and not what CakePHP does.

## Implementation Progress

### Session #1

- Mapped every declaration of the eight files to the files that use it, in the main source and
  the tests. The findings above are from that map.
- Added `core/TemplateNameWalksTest`. It runs both walks on the argument of a `probe()` call. Its
  first test holds the 54 expressions they agree on, and its second the two short ternaries
  they do not, with what each reads today.
- A subpackage for step 1 was dropped for `view/template` itself, before the step started.

#### Step 1: `template-names-move`

- Moved as the table says. `cake` is 19 files and 2,460 lines, and imports nothing from `view`.
  `view/template` is 18 files and 3,115 lines.
- The sorted declarations of the main source are the same before and after. No member changed
  from private to internal.
- The moved files import what they had from `cake` by being in it: `TemplatePathSetters.kt`
  imports `TemplateDirStructure`, `TemplatePath`, `viewOwnerPathFromFile`, `actionOwnerKindOf`,
  `isActionMethod` and `isInConfiguredPlugin`. The others need nothing from it.
- Four files that import `cake.*` used moved declarations through it, and now import them by
  name from `view/template`: `ControllerMethodLineMarker`, `CellGotoDeclarationHandler`,
  `ElementGotoDeclarationHandler` and `ToggleBetweenControllerAndViewAction`.
- Twelve test files follow the moves in their imports and change nothing else.
- Ran the targeted tests of the plan, with `ElementGotoDeclarationTest` and
  `CellGotoDeclarationTest` of cake5 and `ExpandedTemplateNamesTest` of cake2: 356 tests pass.
  The full suite was not run.

#### Step 2: `template-names-one-walk`

- `templateNameNodes` in `TemplateNameLiterals.kt` is the one walk. It gives a `TemplateNameNode`
  for each name: the node that spells it, whether a variable was passed through, and the nodes
  an interpolated name was built from. `extractTemplateNames` takes its names, and
  `templateNameLiterals` wraps each node's `psi`. The callers of both are unchanged.
- The PSI walk is gone, with the second constructor of `TemplateNameLiteral` that only it used.
  `TemplateNameLiterals.kt` holds no PSI walk down an expression, only the walk up from a
  clicked literal.
- `index/TemplateNames.kt` is gone. `TemplateNameContext`, `assignedValueNodes`,
  `laterUsesOfAssignedVariable`, `isExpressionNode` and the scope functions are in
  `php/VariableAssignments.kt`. The walk reads a variable through `assignedValueNodes`, which
  now takes the name of a braced variable as the walk did, and has the walk's account of what
  is not found.
- `TemplateNameContext` keeps its name, as no step renames a declaration. In `php` the name no
  longer says what it is, the assignments of each scope of a file. A rename is proposed for a
  change of its own.
- A short ternary is told from a full one by having one expression after its `?`. The walk then
  reads its condition before its branch, as the PSI walk did.
- The arms of a `match` are read in the order they are written. The PSI walk read the default
  arm last wherever it was written.
- `ViewFileIndex` is at version 43 and `ViewVariableIndex` at 30.
- `TemplateNameWalksTest` is now `TemplateNameWalkTest`. It holds the names each of the 56
  expressions gives, the two short ternaries among them, and three tests of what
  `templateNameLiterals` gives beside the name.
- `ExpandedTemplateNamesTest.elementNames` keeps its comparison. It checks the keys the indexer
  writes for the names, which is more than the walk.
- No test indexes a file with a short ternary. The walk test covers it, since the indexer calls
  the same function.
- Ran the targeted tests of step 1 with `StringNodesTest` and the index tests of cake5
  (`ViewFileDataIndexerVariableTest`, `ElementReferenceIndexingTest`, `CellReferenceIndexTest`,
  `ViewVariableASTDataIndexerTest`), `CellRenderGotoDeclarationTest` and `ViewFileLineMarkerTest`:
  429 tests pass. The full suite was not run.

#### Step 3: `template-names-call-reader`

- `templateExpressionOf` is in `MethodTemplateNames.kt` and internal. `actionNamesFromCall`
  reads the names of what it returns, and replaces `actionNamesFromRenderCall`,
  `actionNamesFromViewBuilderCall` and `actionNamesFromViewAssignment`.
  `ControllerMethodLineMarker` and `ViewFile.templateNamesOf` call it.
- `ControllerTemplateName` and `controllerTemplateNames` are in `TemplateLookup.kt`, and
  `ControllerTemplateNames.kt` is gone, with `isViewFieldOfThis`.
- `setTemplateNames` gives the names alone. The call each came from was kept only to find one
  call among those of the method.
- Two things change, both toward what the other features do:
  - The marker of a `render()` call takes the name in any case, as `$this->Render('x')`. Goto
    declaration, the missing file inspection and the index already did.
  - A `setTemplate()` call outside any method gives its names with no template path, where it
    gave nothing.
- `TemplateGotoDeclarationHandler` asks `isFieldOfThis` whether an assignment is to
  `$this->view`. Its three handlers and the three marker functions are otherwise as they were:
  each finds its call from a different element, and what follows differs for each.
- Left as it is: `actionNamesFromControllerMethod` reads every call named `render` in the
  method, on any receiver and only as written. Reading only what `templateExpressionOf` takes
  would change what the marker of an action lists.
- `ViewBuilderTemplatePathTest` of each version calls `actionNamesFromCall`. No other test
  changes.
- Ran the targeted tests of step 2 without the index tests, with the lookup tests of cake5
  (`PluginPrefixedTemplateTest`, `AnchoredPluginPathTest`, `ClassTemplateLookupTest`,
  `DataViewSlashNameTest`), `ViewBuilderTemplatePathTest` of cake3, 4 and 6,
  `ControllerLineMarkerTest` of cake3 and the twelve cake2 tests that assign `$this->view`: 852
  tests pass. The full suite was not run.

#### Step 4: `template-names-known-values`

- The closer look is written into the plan above: `argumentAround` and `usesAfter` go, and
  `knownLiterals` and `knownVariableLiterals` stay.
- Five tests were added to `MissingViewFileInspectionTest` of each version before the change, and
  passed on the code as it was: the fix on a concatenated name, in the call and assigned to a
  variable, a literal a concatenated name is built from, a literal that is both a name and part
  of one, and the condition of a ternary.
- `MissingViewFile.callsOf` calls `templateArgumentFromLiteral` and
  `laterUsesOfAssignedVariable`. `MissingViewFile.kt` is 243 lines, from 267.
- `templateArgumentFromLiteral` keeps its name, though it now takes more than a literal.
- Ran `MissingViewFileInspectionTest` and `ClassTemplateLookupTest` of every version, with the
  goto declaration, cell and walk tests of cake5: 694 tests pass. The full suite was not run.

#### Review: `template-names-short-ternary-condition`

A review of the stack raised two cases of a short ternary. Each got a test before any change.

- **The fix and goto declaration did nothing on a literal in the condition**, as in
  `element('a' ?: 'b')`. Three tests failed. The walk reads the condition as a name, so the
  inspection offers the fix, but `templateArgumentFromLiteral` turned back at every ternary
  condition. It now passes through the condition of a short ternary. This is older than the
  stack: the PSI walk read the condition too, and `argumentAround` turned back the same way.
- The literal condition is of little use by itself, as `'a' ?: 'b'` is always `'a'`. The case
  that matters goes the same way: in `$name = 'a'; $this->element($name ?: 'b')` the fix on
  `'a'` follows `$name` to its use, which is the condition, and stopped there. A test of that
  case failed before the change too. Goto declaration starts only from a literal in the call, so
  for it the literal condition is the only case.
- **The inspection missing a known name in the condition**, as in
  `$v = 'a'; $this->element($v ?: 'b')`, did not happen. The test passed on the code as it was.
  PSI gives the condition of a short ternary as its `trueVariant`, so `knownVariableLiterals`
  reads it already. The test stays, and the code is unchanged.
- Tests: three in `MissingViewFileInspectionTest` of each version, and one for each of
  `ElementGotoDeclarationTest` and `TemplateGotoDeclarationTest` where the version has the
  ternary tests (cake5 and cake6, and the element one in cake2).
- Ran the inspection and goto declaration tests of every version, with the cell and lookup
  tests of cake5: 613 tests pass. The full suite was not run.

#### Proposed, not done

No step renames a declaration. Two names no longer say what they hold, and a rename of each is
a change of its own:

- `TemplateNameContext` in `php/VariableAssignments.kt` holds the assignments of each scope of a
  file, and nothing about template names.
- `templateArgumentFromLiteral` takes any element of a template argument.
