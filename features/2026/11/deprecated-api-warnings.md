# Deprecated API warnings

## Goal

Remove the plugin's calls to deprecated and internal IntelliJ Platform / PHP plugin APIs, and make
new ones visible as they appear, so a platform release that removes one does not break the plugin
without warning.

## Investigation

### How the warnings were collected

1. `./gradlew compileKotlin compileTestKotlin compileJava compileTestJava --rerun-tasks`: 27 Kotlin
   compiler warnings.
2. `./gradlew verifyPlugin` against the locally installed PhpStorm 2026.2 (`PS-262.10968.76`), with
   a temporary, uncommitted edit to `build.gradle.kts` adding `pluginVerifier()` and
   `local(<PhpStorm path>)`. Result: compatible, 6 deprecated API usages, 4 internal API usages.

The compiler only sees what was deprecated as of the build baseline (IU 2023.2, PHP plugin
232.8660.205). Anything deprecated since then is invisible to it, which is the long-term
maintainability gap: the verifier found one such usage (`ReadAction.compute`).

`verifyPlugin` is not usable as checked in: the `pluginVerifier()` dependency is missing from
`build.gradle.kts`, the only configured IDE is IU 2023.2, and CI does not run it (the header comment
in `.github/workflows/build.yml` mentions it, but no step does).

### Deprecated API usages

| API | Call sites | Deprecated since | Status in 2026.2 | Replacement (exists in 232 and 262) |
| --- | --- | --- | --- | --- |
| `PhpIndex.getAllSubclasses(String)` | `ContainCompletionContributor.kt:68`, `CakeTwoRouteRules.kt:48`, `RenderingControllers.kt:130,132`, `ViewHelperReceivers.kt:41` | 232 or earlier | still present, plain `@Deprecated` | `PhpIndex.processAllSubclasses`, or the existing `getAllSubclassesRecursively` in `Classes.kt` |
| `Function.getReturnType()` | `EntityVirtualFieldTypes.kt:94` | 232 or earlier | still present, plain `@Deprecated` | `getTypeDeclaration()` (from `PhpTypeDeclarationOwner<PhpReturnType>`) |
| `ReadAction.compute(ThrowableComputable)` | `ConfigForm.java:74` | after 232 | still present, plain `@Deprecated` | `ApplicationManager.getApplication().runReadAction(Computable)` |

None of the three is marked `@ApiStatus.ScheduledForRemoval` in 2026.2, so nothing is about to
break. They are all cheap to replace, and each replacement exists in both the 232 baseline and
262, so `pluginSinceBuild` does not need to move.

Notes on the replacements:

- `Classes.kt` already has a private `PhpIndex.getAllSubclassesRecursively(fqn)` (breadth-first over
  `getDirectSubclasses`, with `checkCanceled`) that the helper/model/component/cell/controller
  lookups use. The five remaining `getAllSubclasses` calls are the ones that never went through it.
- The platform's own replacement for `ReadAction.compute` is `ReadAction.computeBlocking`, which
  does not exist in 232. Kotlin's `runReadAction {}` is itself deprecated in 262 (in favour of
  `runReadActionBlocking`, also absent in 232). `Application.runReadAction(Computable)` is the
  only spelling that is undeprecated at both ends.

### Internal API usages

`PhpTypeSignatureKey.getKey()` is `@ApiStatus.Internal` (already in 232). Used at:

- `ConfiguredMemberFieldTypeProvider.kt:27,147,148,154,184`
- `EntityVirtualFieldTypes.kt:18,19,27`

The uses are (a) a type provider's own `getKey()` returning the `FIELD` key char, (b) building the
`"#F"` prefix string, and (c) a set of key chars to recognise class signatures. The public members
of `PhpTypeSignatureKey` are `is(char)`, `sign(CharSequence)`, `signIfUnsigned`, `unsign`, and
`isSigned(String)`. Internal APIs can change without a deprecation cycle, so this is the riskier
finding even though the compiler says nothing about it.

### Other compiler warnings (not API related)

- Unused parameters: `EntityAssociations.kt:30`, `ToggleBetweenControllerAndViewAction.kt:143`,
  `ViewFileDataIndexer.kt:892,895`, `ViewVariableIndexService.kt:105-125,242` (13 warnings in that
  one file).
- Name shadowed: `ConfiguredMemberService.kt:126`.
- Tests: unused variables in `ASTParsingTest.kt:208,247,258` and `cake3/ViewVariableTest.kt:122`;
  always-false condition at `cake3/ViewVariableTest.kt:96`.

### Build tooling warnings

- IntelliJ Platform Gradle Plugin 2.10.4 is outdated (2.20.1 available).
- One Gradle deprecation (`StartParameter.isConfigurationCacheRequested`, removal in Gradle 10),
  which is not from our build script, so presumably from one of the applied plugins; not traced to
  which.
- `kotlinOptions.jvmTarget` in `build.gradle.kts` is deprecated in newer Kotlin Gradle plugins
  (not reported by the pinned 1.9.21).

## Recommendation

Fix the API usages: yes. They are few, the replacements work on the whole supported range, and
clearing them makes the next genuinely new deprecation stand out instead of being lost in a list
that is always there.

## Plan

1. **`getAllSubclasses`**: make `getAllSubclassesRecursively` in `Classes.kt` non-private and use
   it at the five call sites. Check first that it returns the same set as `getAllSubclasses` for
   the cases the call sites rely on (aliased/duplicate FQNs, classes in vendor), using the existing
   targeted tests for contain completion, cake2 routes, rendering controllers and view helpers.
2. **`getReturnType`**: `getter.typeDeclaration?.let { stated.add(it.type) }` in
   `EntityVirtualFieldTypes.getterType`.
3. **`ReadAction.compute`**: switch `ConfigForm.loadSettingsToUI` to
   `ApplicationManager.getApplication().runReadAction((Computable<Set<String>>) ...)`.
4. **`PhpTypeSignatureKey.getKey()`**: put the key chars behind one small internal object in the
   plugin, derived from the public API (`sign("")`) if a test confirms it yields `"#F"`-style
   prefixes, otherwise as literal constants. Either way the internal call disappears from the eight
   sites. Confirm `sign`'s output before choosing.
5. **Make new deprecations visible**: add `pluginVerifier()` to the dependencies, verify against a
   recent IDE as well as the 232 baseline (`recommended()` or an explicit current PhpStorm), and
   add a `verifyPlugin` step to CI. Decide whether CI should fail on deprecated usages
   (`failureLevel`) or only on compatibility problems and scheduled-for-removal usages; the latter
   is the safer start since JetBrains can deprecate something in any release.

Separate, optional follow-ups, each its own change so they do not get mixed into the API fixes:

- Clean up the unused-parameter / unused-variable warnings.
- Upgrade the IntelliJ Platform Gradle Plugin, then re-check the Gradle deprecation.

## Open questions

- Should CI fail on any deprecated usage, or only on scheduled-for-removal and incompatibilities?
- Which IDEs should the verifier cover: baseline + latest release, or also the current EAP?
- Are the non-API warnings and the Gradle plugin upgrade wanted on this branch or separately?
