# Fix unresolved PhpElementTypes.CLASS on 2024.2 and 2024.3

## Problem

The Marketplace Plugin Verifier reported 1.2.0 as binary incompatible with 2024.2.6 and 2024.3.7:

```
Chocolate CakePHP 1.2.0 is binary incompatible with IntelliJ IDEA IU-242.26775.15
Field not found (1)
Access to unresolved field PhpElementTypes.CLASS (1)
```

## Investigation

`ConfiguredMemberDataIndexer.collectMethodCallLoads` compared against `PhpElementTypes.CLASS`,
which compiles to a `getstatic` of
`PhpElementTypes.CLASS:Lcom/jetbrains/php/lang/psi/stubs/PhpStubElementType;`.

`CLASS` is not declared on `PhpElementTypes` itself. It is inherited from a parent interface, and
that parent differs in the 242 and 243 PHP plugins (checked with `javap` against the plugin builds
downloaded from the Marketplace):

| PHP plugin | `PhpElementTypes` extends | Type of inherited `CLASS` |
| --- | --- | --- |
| 232.8660.205, 241.14494.240 | `PhpStubElementTypes` | `PhpStubElementType` |
| 242.26775.23, 243.28141.41 | `BasicPhpStubElementTypes` | `IElementType` |
| 251.23774.16, 2026.2 | `PhpStubElementTypes` | `PhpStubElementType` |

A field reference is resolved by name and type, so on 242 and 243 it does not resolve, and the
indexer would throw `NoSuchFieldError` at runtime.

This is the same problem `features/2025/11/fix-plugin-verifier-warnings.md` fixed for `VARIABLE`
and `CLASS_METHOD`. The `CLASS` reference was added afterwards without going through the
`ASTNodes.kt` helpers. `FUNCTION`, `VARIABLE`, `CLASS_METHOD` and `NAMESPACE` are affected the same
way; `CLASS` was the only one still referenced directly in `src/main`. The other
`PhpElementTypes` constants the plugin uses are declared on `PhpElementTypes` itself as
`IElementType` in every build checked.

`verifyPlugin` did not catch it because it only ran against 2023.2 and 2026.2, which both have the
`PhpStubElementTypes` hierarchy.

## Plan

1. Add `ASTNode.isClass()` to `ASTNodes.kt`, comparing the debug name like the other stub element
   helpers. The debug name is `CLASS` in every build checked.
2. Use it in `ConfiguredMemberDataIndexer`.
3. Add IU 2024.3.7 to the `pluginVerification` IDEs. `verifyPlugin` is run by
   `scripts/build-release.sh` and not by CI, so this only costs time on release.

## Implementation Progress

### Session #1

- Steps 1 to 3 done.
- `./gradlew test --tests "com.daveme.chocolateCakePHP.test.cake5.Configured*"` passes.
- `./gradlew verifyPlugin` reports the plugin compatible with IU-232.8660.185, IU-243.28141.18
  and PS-262.8665.265.

## Deprecated FileEditorManager.openFile

The Marketplace verifier also reported, against 2026.3.1 RC (263.8311.100), two usages of the
deprecated `FileEditorManager.openFile(VirtualFile, boolean)`: in `NavigateToViewPopupHandler` and
`ToggleBetweenControllerAndViewAction`, where a single target file is opened directly.

The method is deprecated as of 263 in favour of `requestOpenFile(file, FileEditorOpenRequest)`.
That replacement is new in 263 and marked experimental, so it cannot be used while the plugin
supports 232. The other `openFile`, `openTextEditor`, `openEditor` and `openFileEditor` overloads
are deprecated in 263 as well.

`OpenFileDescriptor(project, file).navigate(true)` exists in 232, is not deprecated in the 263
branch of intellij-community, and is already what `CreateViewFileAction` uses. With no offset it
opens and focuses the file without moving the caret, the same as `openFile(file, true)`.

`verifyPlugin` cannot confirm this locally, since its newest target is PhpStorm 2026.2, where
`openFile` is not yet deprecated.

### Session #2

- Both call sites changed to `OpenFileDescriptor(project, file).navigate(true)`.
- `./gradlew test --tests "com.daveme.chocolateCakePHP.test.cake5.*Toggle*" --tests
  "com.daveme.chocolateCakePHP.test.cake5.*LineMarkerTest"` passes.
