# CakePHP 2 test parity with the CakePHP 5 suite

## Problem

The `cake2` tests were compared with the `cake5` tests by file and by test name. Most of the
difference is CakePHP 2 not having the feature: cells, tables, entities, `contain`, the view
builder, routing prefix scopes and vendor-namespaced plugins. CakePHP 2 also has its own tests
for what it does differently: helpers, configured controllers, the `view` and `viewPath`
properties, and admin-prefix routing.

What is left is features that work the same on CakePHP 2 and have no CakePHP 2 test, or only a
few. The code behind them has no version branches, so the tests mostly guard the `app/View`
layout, the CakePHP 2 plugin and theme directories, and CakePHP 2 controller detection.

## Plan

Tests only. A test that fails on CakePHP 2 is recorded here and its fix proposed separately,
rather than fixed on this branch, unless the fix is a line or two.

Each step ports the named `cake5` tests to `cake2`, written with the `BaseTestCase` helpers
rather than copied with their `myFixture` calls. A test that turns out to be covered already
under another name is left out and noted in the progress section.

1. **Goto related from an element.** New `ElementToUsagesGotoRelatedTest`: a view using the
   element, another element using it, both, the grouping, a nested element, and the two cases
   that return nothing (7 tests).
2. **Goto related from a view.** New `ViewToControllerGotoRelatedTest`: the action's method,
   several controller references, the "Controllers" group, a file that is not a view, and a
   view named through a ternary, a `match` and a local variable. The view builder forms
   become the `view` property and `render()`. `ThemedViewToControllerTest` keeps the themed
   case.
3. **Asset usages UI.** New `AssetToUsagesGotoRelatedTest` (grouping into views, elements and
   layouts, a webroot file outside the kind directories, no users) and
   `GotoAssetUsagesActionTest` (visible under `app/webroot` and a configured plugin's
   `webroot`, hidden elsewhere).
4. **Undefined variable suppression.** In `ViewVariableTest`: the static, `VARIABLE_ARRAY`,
   `VARIABLE_COMPACT` and `MIXED_TUPLE` patterns, passed element data, and a variable holding
   element data. New `ViewVariablePerformanceTest` with its two smoke tests.
5. **Asset goto declaration.** In `AssetGotoDeclarationTest`: a name with its extension, a
   query string (two tests), a leading slash, an external URL, an unprefixed name in a plugin
   view, and a name a theme shadows. The call on a helper other than `Html` is ported only if
   CakePHP 2 has such a call; see the assumption tests.
6. **Asset usages.** In `AssetUsagesTest`: no users, several users in one file and across
   files, an array argument, a subdirectory, a dotted file name that is not a plugin, the same
   name in a plugin not listed for an unprefixed call and the reverse, interpolated and
   non-literal names, and a file outside any webroot.
7. **Element data in `ViewVariableTest`.** Compact data, a nested element seeing passed data
   and the outer `set()`, a ternary element name, an element call in a layout, the union with
   a controller variable of the same name, elements passing each other variables terminating,
   and `set()` with an array variable and a compact variable.
8. **`ViewVariableASTDataIndexerTest`.** An element call without data, a ternary element name,
   two calls to one element merging, the view set key matching the file's canonical key, and
   element and set calls in one element file.
9. **Variable template names.** New `ViewFileDataIndexerVariableTest`, with `render()`, the
   `view` property and `element()` as the uses, and `viewPath` in place of
   `setTemplatePath()`.
10. **`LayoutNavigationTest`.** Case-insensitive method names, receivers other than `$this`,
    and a layout property assigned in a template.
11. **`MissingViewFileInspectionTest`.** An existing render in a template, element options
    that are not an array literal, a render in an abstract controller, and a controller whose
    parent sets the theme.
12. **Small ones.** A `match` arm in an element name in `ElementGotoDeclarationTest`; "an
    element is not directory relative" and the ternary with a leading slash branch in
    `RelativeRenderLinkTest`.

Steps 1 to 4 come first, as those features have little or no CakePHP 2 coverage. Each step is
its own commit, with its targeted tests run before the next.

Fixture files a step needs go in `src/test/fixtures/cake2` only when the shape of an existing
file matters; otherwise the test writes them with `template()`, `controller()` and
`writeFile()`. A helper more than one new test class needs goes in `BaseTestCase`.

## Assumption tests

The ported tests rely on framework behaviour the catalogue already covers on CakePHP 2:

- `AssetUrlTest`: `testQueryStringIsKeptAndSuppressesTheExtension`,
  `testLeadingSlashSkipsAssetDirectory`, `testUnprefixedNameInPluginViewIsAppAsset`,
  `testPrefixedNameIsPluginAsset`, `testThemeAssetShadowsAppAsset`,
  `testThemeFallsBackToAppAsset`
- `ElementResolutionTest`, for the element usages
- `LayoutResolutionTest`: `testLayoutNamedFromTemplateWraps`,
  `testControllerLayoutPropertyNamesLayout`, `testControllerLayoutAssignmentNamesLayout`

Three need checking against the catalogue before their step, and a new assumption test where
it has none for CakePHP 2:

- `testHtmlHelperUsesTheSameUrl` runs on 3 to 6 only. CakePHP 2 has no `UrlHelper`, so step 5
  needs to know which other helper calls name a webroot file there, if any.
- PHP method names being case insensitive is the language's, but step 10 should confirm the
  CakePHP 2 layout forms it is tested with.
- A parent controller's theme applying to a subclass's render, for step 11.

Added for this pass, both on CakePHP 2:

- `AssetUrlTest::testHtmlHelperUnderAnAliasUsesTheSameUrl`, for step 5
- `TemplateResolutionTest::testThemeOfAParentControllerAppliesToItsSubclass`, for step 11

## Out of scope

- `PluginAwareViewKeysTest` (4 against 24) and `PluginPrefixedTemplateTest` (14 against 58).
  Much of the CakePHP 5 side is cells, template paths and vendor plugins; what would port
  needs its own pass.
- `PluginSupportTest`, partly covered by `ConfiguredPluginTest` and
  `ConfiguredPluginViewsTest`.
- `ControllerMarkerPopupTest`, which only CakePHP 5 has.
- `RouteTargetModelTest` and `RouteTargetPatternsTest`, which are unit tests of the model;
  CakePHP 2 covers the behaviour through completion and navigation.
- The same gaps on CakePHP 3 and 4, which lack several of these files too.

## Implementation Progress

### Session #1

All twelve steps are done, tests only. One ported test failed on CakePHP 2 and is left out; see
"Found on the way".

- Two helpers went into `BaseTestCase`: `relatedPaths(provider, element)` for steps 1 and 3, and
  `undefinedVariables(file)` for step 4. The suppression tests echo one variable nothing sets and
  expect only that one to be reported, so they fail if the inspection does not run.
- Step 1: "both" and "the grouping" are one test, since each item is compared with its group.
- Step 2: the "Controllers" group has no test of its own, as every expected item names it.
- Step 5: the call on a helper other than `Html` is ported. The Html helper can be loaded under
  another alias on CakePHP 2, and gives the same URL.
- Step 6: the same name in a plugin, not listed for an unprefixed call and the reverse, was
  already covered by `test unprefixed call names the app asset` and
  `test plugin prefixed call names the plugin asset`.
- Step 10: a layout property assigned in a template was already covered by
  `test views and elements naming the layout have their own groups`. The case insensitive method is
  `render()`, the only method that names a layout on CakePHP 2.
- Step 11: the parent controller's theme is tested with a template only that theme has. On CakePHP 5
  the render is never highlighted, because the theme may be a plugin the settings do not list. A
  CakePHP 2 theme is in `View/Themed`, which the lookup reads, so a template no theme has is still
  highlighted.

### Found on the way

- The view file index does not read `$this->viewPath`, whether it is given a literal or a variable.
  With `$this->viewPath = 'Shared'; $this->view = 'custom';` in `MovieController`, the index has
  `Movie/custom` and not `Shared/custom`, so `Shared/custom.ctp` has no link to the action. The
  step 9 test for `viewPath` is left out for this reason. Proposed
  fix, on its own branch: read a `viewPath` assignment in the action as `setTemplatePath()` is read.
