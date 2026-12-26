# chocolate-cakephp

This project is a PhpStorm plugin called Chocolate CakePHP. It is a
framework integration plugin for PhpStorm adding support for
CakePHP APIs. It supports CakePHP versions 6, 5, 4, 3, and 2.

## Git

Unless otherwise asked, we should do the work on a feature branch.
Often the branch will already be checked out, but we should check
out a new feature branch before starting to work. If the main
branch is currently checked out, ask which feature branch to switch
to prior to beginning work.

We should commit after each significant step. You should add a
`Co-Authored-By` annotation to each commit.

Be wary of rebasing to undo a mistake. You can amend the previous
commit, but if you have to go back further in the history, prefer
to make a new commit instead.

## Formatting

`.editorconfig` turns on the ktlint rules the source keeps to. CI checks
them with `./gradlew ktlintCheck`, and `./gradlew ktlintFormat` corrects
all but wildcard imports and long lines, which are done by hand.

- Every import names one declaration, with no wildcards, and none is
  unused. The imports are in one block in the order `.editorconfig`
  gives.
- A branch of an `if` or `else` that runs over several lines has braces.
- A line is at most 120 characters, except in the tests. A chain breaks
  before its `.`, an argument list goes one argument to a line, and a
  long condition breaks after its `&&` or `||`, or gets a name.
- An argument list that closes on a line of its own ends with a comma,
  except in the tests.
- A function that only returns has an expression body, on the line of
  its signature when it fits.
- A line that continues another is indented by four.

## Package layout

Every package of the main source is one level below the root package,
and packages import each other only downwards, never in a cycle.

- `core` holds what the other packages share: the settings, and what
  reads PHP and project files. It imports no other package of the
  project.
- `cake` holds what CakePHP does: its conventions, names and classes.
  It imports only `core`.
- Each other package is a feature, or the settings pages in `ui`.
- The root holds the plugin's wiring, which names several features.
  Only `ui` imports it.

CI checks this with `scripts/check-package-layers.sh`.

Three features are shared, and other features import them:
`viewfileindex`, `configuredmember` and `view`. The rest import no
feature but these. The script does not check this beyond the cycles.

## Objects and functions

A function is top-level unless something has to hold it. Its name
says what it is about without a prefix, as `viewCallResolution` and
`assetUsages` do.

A companion holds what belongs to its class: its constants, the
functions that make or find an instance of it, such as
`ClassTemplateLookup.of`, and what reads or writes a format only the
class defines, such as the signatures of a type provider.

A private function of a companion is held to the same. One that
neither makes or finds an instance nor reads or writes a format only
the class defines is a private function of the file, whether the class
calls it or the companion does.

An `object` needs one of these reasons:

- It is a value something needs: it implements a type, it is a case
  of a sealed class, or `plugin.xml` names it.
- It keeps what it builds: a cache, a set of patterns or a table of
  rules.
- It is where an index is read. Each index is read in one file. The
  object is named for the index, as `ViewFileIndex` is, and the
  platform's class is `ViewFileIndexExtension`. The object holds what
  reads the index, itself or through a call, or reads a cache the object
  keeps. What reads none is a function, in the file of its subject.

A constant that only the object's own functions read is not a reason.
If taking away the `object` line and its closing brace would lose
nothing but the prefix at the call sites, write functions.

A declaration that only its own file uses is `private`.

An extension function names its receiver's members without `this.`.

Within an extension point, the registrations of `plugin.xml` are in the
order of their packages, and then of their classes, with the root first.
Two whose order matters keep it, with a comment that says why.

A function that takes the settings takes no `project` beside them, and
reads `settings.project`. It takes them first.

## Names

- A name says which CakePHP versions it covers. A version alone, as
  `CakeTwo`, means that version only.
- A name that covers a version and those after it says `OrLater`:
  `cakeThreeOrLaterEnabled`, `CakeThreeOrLaterRouteRules`,
  `CAKE_THREE_OR_LATER_VERSION`. No other word is used for this.
- A name of several words says `Dir` for a directory: `TemplatesDir`,
  `projectDir`, `appDir`. The word alone is `directory`.
- What a function gives of its argument says `Of`: `viewFileOf`,
  `templatesDirOfViewFile`.
- A name does not say when to call the function or whose type it gives.
  The doc comment does.

## Feature log

When planning how to implement a feature, we should store the plans
in markdown format in the feature logs.

This is to keep track of development and design rationales. The
feature log is located in the `features/` directory, and it is
organized by year and then month. All plan documents for each
feature should go in the `features/$year/$month/{$git_branch_name}.md`.
Each document there should have the plan for implementing the
feature.

If you need to document the implementation status, prefer to add an
"Implementation Progress" section in the feature's corresponding
markdown file, as opposed to adding markdown files in other
locations, to keep the feature development documentation organized.
You can include a "Session #1" subsection for the first
implementation progress part, and then subsequently increment the
number for additional sections. Indexes of the feature documents
will be generated automatically for keeping them browsable, so you
only need to update the individual feature documents.

You can also consult the `features/` directory if you're confused
about how something was implemented in order to try to clarify, if
the code is not clear.

## Testing

Run the tests with `./gradlew test`.

### Test layout

The Kotlin tests live under
`src/test/kotlin/com/daveme/chocolateCakePHP/test`. The
framework-independent tests are in `core`, and the rest are split by
CakePHP version into `cake2`, `cake3`, `cake4`, `cake5` and `cake6`. Each
CakePHP version keeps its own copy of a test file, while the helpers
they share live in `BaseTestCase`.

Tests for a version extend that version's base class, such as
`Cake5BaseTestCase`. The base class loads the settings for that
version and gives the app's controller and template directories that
the helpers write into. Each test class adds the fixture files it
needs in `setUpTestFiles()`.

The fixture files are in `src/test/fixtures`, with an app for each
version (`cake5`, ...) and one for each version whose app directory is
nested in a subdirectory (`cake5_nested`, ...).

The tests run against the real source of a pinned CakePHP release for
each version, which is attached to the test project as a library. The
releases are pinned in `build.gradle.kts`. Gradle downloads them
into `build/cakephp-vendor/` through the `fetchCake{N}Vendor` tasks
before the tests run. CakePHP 6 has no release yet, so it is pinned
to a commit on the `6.x` branch rather than to a tag.

### Targeted Tests

When testing features, try to avoid running the whole test suite
until the end, since it is time consuming. Try to run targeted
tests as soon as possible after development to find any problems
sooner. For moving faster, try to focus on making tests for cake5
first, and getting those to work, before writing tests for other
cake versions.

Once a branch has an open PR, don't run the full test suite locally.
Run the targeted tests for the change and let CI run the full suite
on the PR.

### Test files

`BaseTestCase` also writes the files a test needs, under the
directories and namespace the version base class gives. Prefer these
to `myFixture.addFileToProject` and `myFixture.configureByText`;
`configureByText` writes the file at the project root, not where the
app keeps it.

- `template(path, code)`, `controller(...)`, `cell(name, members)`,
  `helper(name, members)` and `sourceClass(path, members)` write a
  template, a controller, a cell, a helper or any other class.
  `routes(body)` writes the routes file.
- `fixtureWith(path, members)` writes a fixture with `members` added
  to the end of its class.
- `writeFile(path, text)` writes a file whose whole text the test
  spells out, for when the shape of the file matters to the test.
- `textOf(path)` reads a project file back, including unsaved edits.

None of them open the file. `configure(file)` opens it, placing the
caret at its `<caret>` marker:

```kotlin
        configure(controller(body = "\$this-><caret>"))
```

Name the fixture at the call, as `cell("Lamp", members)` does, rather
than in a private wrapper such as `lampCell(members)`, so it sits next
to the names the test asserts on.

### Completion tests

`BaseTestCase` has shared helpers for completion tests. Use them
rather than calling `myFixture.completeBasic()` and reading
`myFixture.lookupElementStrings` directly:

- `completions()` runs completion at the caret and returns the
  lookup strings.
- `completionsOrNull()` does the same, returning null rather than
  failing when no popup appears.
- `completionsInView(path, code)` and `completionsInController(body)`
  write a template or a controller action containing `<caret>`, open
  it, and return its completions. The version base classes
  (`Cake5BaseTestCase`, ...) supply the directories and namespace.
- `assertNoCompletions()` and `insertedCompletion()`, and their
  `...InController` forms, check that nothing was offered, or that
  the IDE inserted the only candidate.
- `typeTextOf(lookupString)` returns the type text a completion shows.

```kotlin
    fun `test property access in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$message"))
        assertEquals("string", typeTextOf("\$message"))
    }
```

When there is only one candidate, PhpStorm inserts it without
showing a popup, and `lookupElementStrings` is `null`. `completions()`
fails with a message saying so. To test a case that offers several
candidates, make sure the fixture has more than one (for example,
more than one view variable). To test the single-candidate case, use
`insertedCompletion()`.

### Markers, goto declaration and the index

`BaseTestCase` also has helpers that read what a feature produces,
with paths given from the version's fixture directory, such as
`templates/Movie/index.php`:

- `controllerMarkers(element)`, `methodMarker(file)` and
  `callMarker(file)` find controller markers. `markerTargets(marker)`,
  `markerCreates(marker)`, `labelledCreates(marker)` and
  `markedTemplates(element)` read where they go and what they offer
  to create.
- `gotoPaths<H>()` and `gotoPathsAt(handler, file, literal)` read goto
  declaration's targets.
- `highlights(file, severity, prefix)` reads an inspection's warnings,
  and `applyFix(file, name)` applies a quick fix.
- `undefinedVariables(file)` reads the variables reported as undefined.
- `relatedPaths(provider, element)` reads the group and path of each goto
  related item.
- `viewVariablesOf(file)` and `referringPaths(file)` read the indexes.

Tests still use `myFixture` for what the helpers don't cover, such as
copying fixtures in `setUpTestFiles`. See
`features/2026/11/test-helpers.md`,
`features/2026/12/test-helpers-2.md` and
`features/2026/12/test-helpers-3.md` for the rest of the helpers and
the reasoning behind them.

### Adding a helper

Prefer a shared helper to a private one. Before writing a helper in
a test class, look for one in `BaseTestCase` that does the job, or
that would with a parameter. If none does, and the helper isn't about
that class's own fixture, add it to `BaseTestCase`, and use the
version base classes for what differs between versions. A private
helper gets copied into the same test for every CakePHP version, and
then into other tests, and the copies drift apart. A shared helper is
written once, and a fix to it reaches every test that uses it.

### Assumption tests

The plugin's behaviour is built on what CakePHP does at runtime, so
verify that rather than inferring it. When designing a feature or a
fix, write assumption tests for the framework behaviour it depends on
first, before the plan settles and before the plugin code. A failing
assumption test is cheap to learn from and says what the framework
does instead. The feature's plan should name the assumption tests it
relies on.

They live in `src/test/php`, run against real, pinned CakePHP
releases in containers, and need Podman or Docker. Gradle does not
run them.

```bash
scripts/run-cakephp-assumption-tests.sh test                # every version
scripts/run-cakephp-assumption-tests.sh test 5              # one version
scripts/run-cakephp-assumption-tests.sh test 4 5 -- --filter Element
```

They should test the same CakePHP releases as the Kotlin tests, which
are pinned in `build.gradle.kts`. Their own pins are in
`src/test/php/cakeN/composer.json`, so a version bump goes in both
places. `scripts/run-cakephp-assumption-tests.sh check-pins` compares
the two. The README says how to move a pin, including CakePHP 6's
commit pin.

See `src/test/php/README.md` for how to add one, and for the
catalogue each new test needs a row in.
