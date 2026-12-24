# Code organization: the template names below `view`, and a package for the view file index

## Status

Planned 2026-12-23. This follows
[code-organization-view-siblings](code-organization-view-siblings.md), whose steps are merged.
It is a plan for two changes, each its own branch and PR, the second stacked on the first. See [Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at 2b5135cf, where the main source is 22,354 lines of Kotlin in 177
files and thirteen packages: the root and twelve below it.

1. **`view` is 53 files and 6,759 lines, 30% of the main source.** The next feature is
   `viewvariable`, with 13 files and 2,021 lines.
2. **`view` is a feature and a layer at once.** `asset`, `controller`, `routing`, `viewhelper`
   and `viewvariable` import it. Of the 20 lines on which another feature imports one of the
   eight files that name templates, 16 import `ViewFile` or `viewFileOf`.
3. **The view file index and the rest of `view` use each other.** Five files of `view` read
   the index. The index uses the files that say what a template name is, and those are not what
   reads it, but for two declarations:

   | Declaration | Declared in | Used by | What it reads |
   |---|---|---|---|
   | `ViewFileIndexService.templateKeyOfPath` | the index service | `viewFileOf` | a `TemplatesDir`, the settings and a path, and not the index |
   | `endOfRelativeName` | `ViewFileReferences.kt`, which reads the index | `ViewFileDataIndexer` | a path |

   With those two moved, the eight files use nothing else of `view`, and the index uses nothing
   of `view` but them and one constant, `templatePathSetterMethods`.

The earlier plan left this unplanned, as "a package of what the features share" of 25 files in
which eleven reach each other. They reach each other through the two declarations above.

## The layout

Every package stays one level below the root. What says how CakePHP names a template goes to
`cake`, what reads the values of a PHP expression goes to `core`, and the view file index is a
package beside `view`, below it.

| Package | Files | Lines, about | Imports |
|---|---|---|---|
| `core` | 21 | 2,520 | nothing of the project |
| `cake` | 17 | 2,240 | `core` |
| `viewfileindex` | 7 | 1,380 | `core`, `cake` |
| `view` | 40 | 4,650 | `core`, `cake`, `viewfileindex` |

The other packages keep their files. `viewvariable` imports `viewfileindex` for what it reads of
the index, and `asset`, `routing` and `viewhelper` import `ViewFile` and `viewFileOf` from `cake`.

## Scope

In scope: which package six files of `view`, eight of its declarations and the seven files of
the view file index are in.

Out of scope:

- Any change in behaviour. Every step is a move, and the existing tests are the check that
  nothing changed.
- The layout of the tests and the fixtures. Their imports follow the moves.
- The id of the view file index, `com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndex.v2`.
  It is in 1.1.0, and has named a package the source no longer has since `view` was flattened.
- Renaming declarations and files. `TemplateNameLiterals.kt` and `ExpandedTemplateNames.kt` keep
  names that say template in `core`. A rename can be planned on its own.
- Visibility. The names that cross are public or internal already.
- `AGENTS.md` and the layer check. `viewfileindex` imports `core` and `cake` as a feature does,
  and the script holds it to the layers as it is.

One name that spells out a package follows its class: the `Key` of the cached `ViewFile`,
`com.daveme.chocolateCakePHP.view.ViewFile`, becomes `...cake.ViewFile`. It names a cached value,
which is in memory only.

## Decisions this changes

| Earlier | Now |
|---|---|
| The view siblings plan left a package of what the features share unplanned, as the largest package | What the features share goes to `core` and `cake`, which they import already, and the index is a package of seven files |
| It left `ViewFile` in `view`, as a move of declarations the three packages did not need | `ViewFile.kt` moves to `cake`, with `templateKeyOfPath` |
| The view split plan accepted that a feature and its index import each other | The index is below `view`, and imports nothing of it |

## Plan

A moved file changes its package line, loses the imports of the package it is now in, and the
files that use its names gain imports of them. `./gradlew ktlintFormat` puts the changed imports
in order. A file gains an import only for a name the compiler would report as unresolved, and a
file a declaration left loses the imports only that declaration used, since neither ktlint task
reports an unused import.

### Step 1: the template names (`code-organization-template-names`)

Two files go to `core`. They import nothing of `cake`, and read the strings an expression can
evaluate to from what `core/ASTNodes.kt` and `core/VariableAssignments.kt` give:

- `TemplateNameLiterals.kt`
- `ExpandedTemplateNames.kt`

Four files go to `cake`:

- `TemplateNames.kt`, `TemplatePath.kt` and `TemplateKey.kt`
- `ViewFile.kt`, which is built from `templatesDirectoryOfViewFile` of `cake/TemplatesDir.kt`

Eight declarations go to `cake`, to the file of their subject:

| Declaration | From | To |
|---|---|---|
| `templateKeyOfPath`, a member of `ViewFileIndexService` | `ViewFileIndexService.kt` | `TemplateNames.kt`, at the top level |
| `templateKeyOfName`, `templateKeyOfAction`, `String.removeImmediateParentDir` | `ViewFileIndexService.kt` | `TemplateNames.kt` |
| `endOfRelativeName` | `ViewFileReferences.kt` | `TemplateNames.kt` |
| `defaultPathOfSourceFile`, `directoryInTemplatesDir`, with the private `isTemplateDir` | `ViewFileIndexService.kt` | `TemplatesDir.kt` |
| `templatePathSetterMethods` | `TemplatePathSetters.kt` | `TemplatePath.kt` |

The three of the fourth row say where a file is under a templates directory, which is the subject
of `TemplatesDir.kt`: it has `templatesDirectoryOfViewFile` and what finds the root of a plugin
from a view file. They are 65 lines, and `TemplatePath.kt` is 59, so with them there git would no
longer follow that file as renamed from `view`.

`templateKeyOfPath` is the one whose callers change: `ViewFileIndexService.templateKeyOfPath(...)`
becomes `templateKeyOfPath(...)`, in `ViewFile.kt`, two files of `viewvariable` and three tests.
The first two rows and `endOfRelativeName` are what breaks the cycle. The rest of the index
service's path arithmetic goes with them, since none of it reads the index.

- Expect 22 of the 47 files left in `view` to gain imports, about 76 lines.
- `templateKeysOf` is declared twice: taking a name in `TemplateKey.kt`, which moves, and as an
  extension of `ClassTemplateLookup` in `TemplateLookup.kt`, which stays. Read each import of it
  at the line that uses it.
- `TemplatePathSetters.kt` and `KnownTemplateValues.kt` stay in `view`. They read what a
  controller's code sets, and the index uses only the constant.
- 26 test files import a name of the six files, on 32 lines, and `StringsTest` imports
  `removeImmediateParentDir`.

### Step 2: `viewfileindex` (`code-organization-viewfileindex-package`)

Seven files: `ViewFileIndex`, `ViewFileIndexService`, `ViewFileDataIndexer`,
`ViewFileDataExternalizer`, `ViewReferenceScan`, `CellReferenceScan` and `ViewBuilderScan`.

- No moved file gains an import of `view`. The layer check is the check: `view` imports the
  package, so such an import is a cycle.
- Expect four files of `view` to gain imports: `ViewFileReferences`, `ViewFileLineMarker`,
  `ToggleBetweenControllerAndViewAction` and `ViewToControllerGotoRelatedProvider`. The fifth
  that read the index, `ViewFile.kt`, is in `cake` by then.
- `AllIndexes.kt` imports `VIEW_FILE_INDEX_KEY` and follows. `ViewVariableASTDataIndexer` and
  `ViewVariableSourceWalk` import `ViewFileIndexService`, `ViewReference` and
  `ReferencePluginContext` and follow.
- `plugin.xml` names `ViewFileIndex` on one line.
- The id of the index stays.

## Not planned

- **A package for the cells.** They and the rest of `view` still use each other, as the view
  siblings plan found.
- **Renaming what moved to `core`.** See the scope.
- **`expandTemplateNames` leaving out a name that ends in `/`.** It is the one rule of a template
  name in the two files of `core`, and it stays where it is.
- **Moving `RenderingControllers` and `isElementFile`.** `routing` and `viewhelper` import the
  first from `view` and `asset` the second. They are what the rest of `view` is about.

## Verification

Each step runs the targeted tests for what it touches, and CI runs the full suite on its PR.

- Every step: the main source and the tests compile, `./gradlew ktlintCheck` passes, and
  `scripts/check-package-layers.sh` passes.
- Every step: no changed file has an import it does not use, and no file imports a name of its
  own package.
- Step 1 is a move when, outside package lines, import lines, the eight declarations, the calls
  of `templateKeyOfPath` and the name of the `Key`, the diff of the main source is empty, and
  under `src/test` every other changed line starts with `import`.
- Step 2 is a move when, outside package lines, import lines and `plugin.xml`, the diff of the
  main source is empty, and under `src/test` every changed line starts with `import`.
- After step 2, list the packages each package imports and compare with the table of the layout.

No assumption tests are needed, since no step depends on what CakePHP does at runtime.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `code-organization-template-names`.
- Decided before it was written: the two files that read expressions go to `core` and not to
  `cake`, and `TemplatePathSetters.kt` and `KnownTemplateValues.kt` stay in `view`.

### Session #2

- Step 1, `code-organization-template-names`: done. The main source and the tests compile, and
  `ktlintCheck` and the layer check pass. The targeted tests have not been run.
  - 21 files of `view` gained imports, 77 lines. `ViewFileIndexService.kt` is not one of them:
    it named `templateKeyOfPath` only to declare it, and lost the seven imports that what left it
    used. `TemplateLookup.kt` gained `templateKeysOf` of `cake`, which its extension calls.
  - `BaseTestCase` still imports `templateKeysOf` from `view`, for the extension.
  - Changed while implementing: `defaultPathOfSourceFile`, `directoryInTemplatesDir` and
    `isTemplateDir` went to `TemplatesDir.kt` and not to `TemplatePath.kt`, for the reason the
    plan now gives.
  - 29 test files changed, on import lines and the three calls of `templateKeyOfPath`.
- Step 2, `code-organization-viewfileindex-package`: done, as planned. The main source and the
  tests compile, and `ktlintCheck` and the layer check pass. The targeted tests have not been run.
  - No moved file imports `view`. Four files of `view` gained imports of the package, seven lines.
  - 30 test files changed, on import lines alone.
  - The imports between the packages are those of the layout's table. `view` is 40 files and
    4,713 lines, 21% of the main source, and the other packages import 14 names from it, on 16
    lines.
