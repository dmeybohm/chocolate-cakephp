# CakePHP assumption tests

Integration tests that record what real, pinned CakePHP releases do at runtime, so the plugin's
behavior is built on verified framework behavior. They test the framework, not the plugin, and
Gradle does not run them.

## Running

The only requirement is Podman or Docker. Images and dependencies are set up on first use.

```bash
scripts/run-cakephp-assumption-tests.sh test                      # every version
scripts/run-cakephp-assumption-tests.sh test 5                    # one version
scripts/run-cakephp-assumption-tests.sh test 4 5 -- --filter Element
scripts/run-cakephp-assumption-tests.sh check-pins                # compare pins with build.gradle.kts
```

## Adding an assumption

1. Add one test method named for the behavior, using the same class and method name on every
   version where the behavior applies. Write it as the assumption the plugin would like to make.
   If it fails, the failure says what the framework does instead.
2. Add any templates or plugin files the test needs. Templates print a marker naming their own
   file, so an assertion identifies exactly what rendered.
3. Add a row to the catalogue below.

## Composer-installed plugins

`cakeN/packages/Installed` is a `cakephp-plugin` package the app requires through a `path`
repository, so `composer install` copies it into `vendor/acme/installed` and
`cakephp/plugin-installer` records it in `vendor/cakephp-plugins.php`, as it would for a plugin
from Packagist. The package carries an explicit `version`, since a path repository otherwise
offers only a dev version.

## Moving a pin

Change the version in `build.gradle.kts` and in `cakeN/composer.json`, then run `composer update`
in the image. A failing test after that is a behavior change to review.

CakePHP 6 has no release yet, so it is pinned by commit on the `6.x` branch. To move it, change
`commit` and `sha256` in its `CakeRelease` in `build.gradle.kts` (a wrong checksum fails the fetch
with the actual one in the message), the `#<commit>` of `cake6/composer.json`, and the commit
`FrameworkVersionTest` asserts, then run `composer update` in the `php85` image. `check-pins`
compares the commit for a release pinned by one.

## Advisory exceptions

The Cake 2 and 3 manifests allow specific security advisories, by ID, on their locked packages,
because Composer otherwise refuses to install these end-of-life releases. The releases only run in
a test container and are never shipped. A new advisory stops the next resolve until it is reviewed.

## Catalogue

"Same" means the behavior holds on all five versions.

### `TemplateResolutionTest`

Relied on by view navigation, the controller action line marker and view file creation.

| Behavior | Test method | Versions |
|---|---|---|
| A plugin controller's implicit template comes from the plugin | `testPluginControllerRendersImplicitTemplateFromPlugin` | Same |
| A plugin controller's unprefixed `render()` finds the plugin's template | `testPluginControllerRendersUnprefixedTemplateFromPlugin` | Same |
| A plugin controller's template missing from the plugin falls back to the app's template of the same name | `testPluginControllerFallsBackToAppTemplate` | Same |
| The app's override directory wins over the plugin's own template | `testAppOverrideWinsOverPluginTemplate` | Same |
| A `Plugin.name` `render()` missing from the plugin falls back to the app's template | `testPrefixedRenderFallsBackToAppTemplate` | Same |
| The app's override directory wins for a `Plugin.name` `render()` | `testAppOverrideWinsForPrefixedRender` | Same |
| A plugin controller's `render()` of another plugin finds that plugin's template | `testPluginControllerRendersOtherPluginTemplate` | Same |
| A `render()` of another plugin falls back to the app's template | `testRenderOfOtherPluginFallsBackToAppTemplate` | Same |
| A `render()` of another plugin does not fall back to the calling plugin | `testRenderOfOtherPluginDoesNotFallBackToCallingPlugin` | Same |
| The app's override directory wins for a `render()` of another plugin | `testAppOverrideWinsForRenderOfOtherPlugin` | Same |
| An app controller's unprefixed `render()` does not reach a plugin's template | `testAppControllerDoesNotReachPluginTemplateUnprefixed` | Same |
| Under a theme, an app controller's template is the theme's, ahead of the app's | `testThemeTemplateWinsOverAppTemplate` | Same. 3, 4, 5, 6: the theme is a plugin. 2: the theme's `View/Themed/Name` |
| A template the theme does not have is the app's | `testThemeFallsBackToAppTemplate` | Same |
| Under a theme, a plugin controller's unprefixed template is the theme's, ahead of the app's override directory and the plugin's own | `testThemeTemplateWinsOverPluginControllerTemplate` | Same |
| The theme's own override directory for the plugin wins over that | `testThemeOverrideOfPluginWinsOverThemeTemplate` | Same. 4, 5, 6: `plugin/Probe/Things` in the theme's templates. 2, 3: `Plugin/Probe/Things` |
| A theme naming a plugin that is not loaded fails with `MissingPluginException`, though the plugin's directory is in `plugins/` | `testThemeThatIsNotALoadedPluginFails` | 3, 6 |
| A theme naming a plugin that is not loaded is found by its directory in `plugins/`, and the plugin is loaded from then on | `testThemeThatIsNotALoadedPluginIsFoundInThePluginsDirectory` | 4, 5. 5 raises a deprecation |
| A theme with no plugin directory fails with `MissingPluginException` | `testThemeWithNoPluginDirectoryFails` | 3, 4, 5, 6 |
| A theme with no directory in `View/Themed` is ignored, and the app's template renders | `testThemeWithoutADirectoryFallsBackToAppTemplate` | 2 |
| The theme a parent controller sets applies to its subclass | `testThemeOfAParentControllerAppliesToItsSubclass` | 2 |
| A second directory in `App.paths.templates` is looked in for a template the first does not have | `testSecondAppTemplatesPathIsLookedIn` | 3, 4, 5, 6 |
| The first directory in `App.paths.templates` wins over the second | `testFirstAppTemplatesPathWinsOverTheSecond` | 3, 4, 5, 6 |
| A templates directory of the other kind that exists but is not in `App.paths.templates` is not looked in | `testTemplatesDirectoryOfTheOtherKindIsNotLookedIn` | 4, 5, 6: `src/Template` beside `templates`. 3: `templates` beside `src/Template` |
| An app controller's `Plugin.name` `render()` finds the plugin's template | `testAppControllerRendersPrefixedPluginTemplate` | Same |
| A dotted prefix that is not a loaded plugin is part of the template name, which is underscored whole: `render('Unloaded.viewAll')` in `Widgets` renders the app's `Widgets/unloaded.view_all`, not `Widgets/Unloaded.viewAll` or the `Widgets/view_all` in the `Unloaded` plugin's directory | `testPrefixOfUnloadedPluginIsPartOfTemplateName` | Same |
| After `setTemplatePath('Gadgets')`, such a name is under that path: `render('Unloaded.viewAll')` renders the app's `Gadgets/unloaded.view_all` | `testPrefixOfUnloadedPluginAfterSetTemplatePathIsUnderThatPath` | 3, 4, 5, 6 |
| A loaded plugin's name in another case is not a plugin prefix: `render('probe.only_in_plugin')` renders the app's `Widgets/probe.only_in_plugin` | `testPluginPrefixInAnotherCaseIsPartOfTemplateName` | Same |
| A plugin loaded under a lower-case name is a plugin prefix: `render('lower.only_in_lower')` renders the plugin's `Widgets/only_in_lower` | `testLowerCasePluginNameIsAPrefix` | Same |
| A `Plugin.name` `render()` name with a slash, in a controller whose template path is its own name, is relative to the plugin's templates root: `render('Probe.Sub/viewAll')` in `Widgets` renders the plugin's `Sub/viewAll`, not its `Widgets/Sub/viewAll` | `testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot` | Same |
| Such a name missing from the plugin falls back to the app's templates root: `render('Probe.Sub/inApp')` in `Widgets` renders the app's `Sub/inApp`, not its `Widgets/Sub/inApp` | `testPluginRenderNameWithSlashFallsBackToTheAppTemplatesRoot` | Same |
| The builder's `setTemplate()` of such a name is relative to the plugin's templates root too | `testBuilderPluginSetTemplateNameWithSlashIsUnderThePluginTemplatesRoot` | 3, 4, 5, 6 |
| After `setTemplatePath('Gadgets')`, such a name is under that path in the plugin: `render('Probe.Sub/viewAll')` renders the plugin's `Gadgets/Sub/viewAll`, not its `Sub/viewAll` | `testPluginRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin` | 3, 4, 5, 6 |
| After a `setTemplatePath()` of the controller's own name, it is still relative to the plugin's templates root: the rule compares the path with the name, not whether a path was set | `testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameIsUnderThePluginTemplatesRoot` | 3, 4, 5, 6 |
| The two are compared as written: after `setTemplatePath('Widgets/')` in `Widgets`, `render('Probe.Sub/viewAll')` renders the plugin's `Widgets/Sub/viewAll`, not its `Sub/viewAll` | `testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameWithATrailingSlashIsUnderThatPathInThePlugin` | 3, 4, 5, 6 |
| A `Plugin.name` `render()` name with a slash, in a controller under a routing prefix | `testPluginRenderNameWithSlashUnderRoutingPrefix` | 3, 4, 5, 6: under the prefixed template path, the plugin's `Admin/Widgets/Sub/viewAll`. 2: the plugin's `Sub/viewAll`, since a prefix adds no directory |
| A `Plugin.name` `render()` in a controller under a routing prefix is under the prefixed template path in the plugin: `render('Probe.viewAll')` renders the plugin's `Admin/Widgets/view_all` | `testPluginRenderUnderRoutingPrefixIsUnderThePrefixedPathInThePlugin` | 3, 4, 5, 6 |
| A slash after the plugin prefix makes the name relative to the plugin's templates root whatever the template path is: `render('Probe./Sub/viewAll')` with the path `Gadgets` renders the plugin's `Sub/viewAll` | `testPluginRenderNameWithLeadingSlashIsUnderThePluginTemplatesRoot` | Same |
| A plugin controller's unprefixed `render()` name with a slash is relative to the plugin's templates root, as if it had the prefix: `render('Sub/viewAll')` in `Probe`'s `Things` renders the plugin's `Sub/viewAll`, not its `Things/Sub/viewAll` | `testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot` | Same |
| Such a name missing from the plugin falls back to the app's templates root: `render('Sub/inApp')` in `Probe`'s `Things` renders the app's `Sub/inApp`, not its `Things/Sub/inApp` | `testPluginControllerRenderNameWithSlashFallsBackToTheAppTemplatesRoot` | Same |
| The app's override directory for the plugin wins for such a name: `render('Sub/overridden')` renders the app's `plugin/Probe/Sub/overridden` | `testAppOverrideWinsForPluginControllerRenderNameWithSlash` | Same. 2, 3: `Plugin/Probe/Sub` |
| The builder's `setTemplate()` of such a name is relative to the plugin's templates root too | `testBuilderSetTemplateNameWithSlashInPluginControllerIsUnderThePluginTemplatesRoot` | 3, 4, 5, 6 |
| `$this->view = 'Sub/viewAll'` in a plugin controller renders the plugin's `Sub/viewAll`, as for `render()` | `testViewPropertyWithSlashInPluginControllerIsUnderThePluginTemplatesRoot` | 2 |
| After `setTemplatePath('Gadgets')`, such a name is under that path in the plugin: `render('Sub/viewAll')` renders the plugin's `Gadgets/Sub/viewAll`, not its `Sub/viewAll` | `testPluginControllerRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin` | 3, 4, 5, 6 |
| In a plugin controller under a routing prefix, such a name is under the prefixed template path: `render('Sub/viewAll')` in `Probe`'s `Admin/Things` renders the plugin's `Admin/Things/Sub/viewAll` | `testPluginControllerRenderNameWithSlashUnderRoutingPrefix` | 3, 4, 5, 6 |
| Under a `subDir`, a plugin controller's unprefixed name with a slash | `testPluginControllerRenderNameWithSlashUnderSubDir` | 3, 4, 5, 6: in the subdirectory of the root, the plugin's `json/Sub/viewAll`. 2: the subdirectory is left out, the plugin's `Sub/viewAll` |
| Under a theme, the theme's template wins over the plugin's for a `Plugin.name` `render()`: `render('Probe.themed_target')` renders the theme's `Widgets/themed_target` | `testThemeTemplateWinsForPrefixedRender` | Same. 3, 4, 5, 6: the theme is a plugin. 2: the theme's `View/Themed/Name` |
| The theme's own override directory for the plugin wins over that | `testThemeOverrideOfPluginWinsOverThemeTemplateForPrefixedRender` | Same. 4, 5, 6: `plugin/Probe/Widgets` in the theme's templates. 2, 3: `Plugin/Probe/Widgets` |
| A layout named from a template wraps that template | `testLayoutNamedFromTemplateWraps` | Same |
| A camelCase action's implicit template is the underscored action name: `viewAll` renders `view_all` | `testCamelCaseActionRendersImplicitTemplate` | Same |
| A camelCase name passed to `render()` is underscored: `render('viewAll')` renders `view_all` | `testCamelCaseRenderNameRendersUnderscoredTemplate` | Same |
| A name with a slash is not underscored, and is relative to the controller's template directory: `render('Sub/viewAll')` in `Widgets` renders `Widgets/Sub/viewAll` | `testRenderNameWithSlashIsNotUnderscored` | Same |
| The builder's `setTemplate('viewAll')` renders `view_all` | `testBuilderSetTemplateNameIsUnderscored` | 3, 4, 5, 6 |
| The builder's `setTemplate()` naming a template no file exists for fails with `MissingTemplateException` | `testBuilderSetTemplateOfMissingTemplateFails` | 3, 4, 5, 6 |
| The builder's `setTemplate()` name with a slash is relative to the controller's template directory, as for `render()`: `setTemplate('Sub/viewAll')` in `Widgets` renders `Widgets/Sub/viewAll` | `testBuilderSetTemplateNameWithSlashIsUnderControllerDirectory` | 3, 4, 5, 6 |
| `setTemplate('viewAll')` after `setTemplatePath('Gadgets')` renders `Gadgets/view_all` | `testBuilderSetTemplateAfterSetTemplatePathIsUnderscored` | 3, 4, 5, 6 |
| `setTemplatePath('Gadgets')` alone in an action renders the underscored action name under it: `builderPathOnly` renders `Gadgets/builder_path_only` | `testBuilderSetTemplatePathAloneRendersActionTemplateUnderIt` | 3, 4, 5, 6 |
| `setTemplatePath('Gadgets')` with a `setTemplate()` in a branch that is not taken renders the underscored action name under it | `testBuilderSetTemplatePathWithUntakenSetTemplateRendersActionTemplateUnderIt` | 3, 4, 5, 6 |
| `setTemplatePath('Gadgets')` after `setTemplate('viewAll')` still applies: it renders `Gadgets/view_all` | `testBuilderSetTemplatePathAfterSetTemplateStillApplies` | 3, 4, 5, 6 |
| `render('viewAll')` after `setTemplatePath('Gadgets')` renders `Gadgets/view_all`, not the controller's own template | `testRenderNameAfterSetTemplatePathIsUnderThatPath` | 3, 4, 5, 6 |
| A `setTemplatePath('Gadgets')` after `render('viewAll')` does not apply to it: it renders `Widgets/view_all` | `testSetTemplatePathAfterRenderDoesNotApplyToIt` | 3, 4, 5, 6 |
| A later `setTemplatePath()` replaces an earlier one: `setTemplate('viewAll')` after `setTemplatePath('Gadgets')` and `setTemplatePath('Trinkets')` renders `Trinkets/view_all` | `testSetTemplateAfterTwoSetTemplatePathsRendersUnderTheLast` | 3, 4, 5, 6 |
| A `render('viewAll')` between the two renders under the first, `Gadgets/view_all`, so one name reaches a different file through each call | `testRenderBetweenTwoSetTemplatePathsRendersUnderTheFirst` | 3, 4, 5, 6 |
| A replaced path is not looked in, and nor is the controller's directory: after `setTemplatePath('Gadgets')` and `setTemplatePath('Nowhere')`, `setTemplate('viewAll')` fails with `MissingTemplateException`, though `Gadgets/view_all` and `Widgets/view_all` exist | `testReplacedSetTemplatePathIsNotLookedIn` | 3, 4, 5, 6 |
| A later `setTemplate()` replaces an earlier one: `setTemplate('appOnly')` then `setTemplate('viewAll')` renders `Widgets/view_all` | `testLaterSetTemplateReplacesAnEarlierOne` | 3, 4, 5, 6 |
| The same when the two calls are chained: `setTemplate('appOnly')->setTemplate('viewAll')` renders `Widgets/view_all` | `testLaterChainedSetTemplateReplacesAnEarlierOne` | 3, 4, 5, 6 |
| A `Plugin.name` `setTemplate()` after `setTemplatePath('Gadgets')` is under that path in the plugin: `setTemplate('Probe.viewAll')` renders the plugin's `Gadgets/view_all`, not its `Widgets/view_all` or the app's `Gadgets/view_all` | `testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin` | 3, 4, 5, 6 |
| `setTemplate('viewAll')` after a `setTemplatePath('Gadgets')` in a branch that is not taken renders `Widgets/view_all`, under the controller's directory | `testBuilderSetTemplateWithUntakenSetTemplatePathRendersUnderControllerDirectory` | 3, 4, 5, 6 |
| A `render()` name with a slash after `setTemplatePath('Gadgets')` is under that path too: `render('Sub/viewAll')` renders `Gadgets/Sub/viewAll`, not `Widgets/Sub/viewAll` | `testRenderNameWithSlashAfterSetTemplatePathIsUnderThatPath` | 3, 4, 5, 6 |
| `$this->view = 'viewAll'` renders `view_all` | `testViewPropertyNameIsUnderscored` | 2 |
| `$this->view = 'Probe.only_in_plugin'` renders the plugin's `Widgets/only_in_plugin` | `testViewPropertyWithPluginPrefixIsUnderTheControllerDirectoryInThePlugin` | 2 |
| `$this->view = 'Probe.Sub/viewAll'` renders the plugin's `Sub/viewAll`, as for `render()` | `testViewPropertyWithPluginPrefixAndSlashIsUnderThePluginTemplatesRoot` | 2 |
| `$this->view` naming a template no file exists for fails with `MissingViewException` | `testViewPropertyOfMissingTemplateFails` | 2 |
| `$this->viewPath = 'Gadgets'` alone in an action renders the underscored action name under it: `pathonly` renders `Gadgets/pathonly` | `testViewPathAloneRendersActionTemplateUnderIt` | 2, 3. 3: `viewpathonly` renders `Gadgets/viewpathonly`, with a deprecation |
| `$this->view = 'viewAll'` renders `Gadgets/view_all` with `$this->viewPath = 'Gadgets'` before it or after it | `testViewPropertyAfterViewPathIsUnderThatPath`, `testViewPathAfterViewPropertyStillApplies` | 2 |
| `render('viewAll')` after `$this->viewPath = 'Gadgets'` renders `Gadgets/view_all`, and before it the controller's own `ViewPaths/view_all` | `testRenderNameAfterViewPathIsUnderThatPath`, `testViewPathAfterRenderDoesNotApplyToIt` | 2 |
| A later `viewPath` replaces an earlier one, which is not looked in, and nor is the controller's directory | `testLaterViewPathReplacesAnEarlierOne`, `testReplacedViewPathIsNotLookedIn` | 2 |
| `$this->view = 'Sub/viewAll'` after `$this->viewPath = 'Gadgets'` renders `Gadgets/Sub/viewAll` | `testViewPropertyWithSlashAfterViewPathIsUnderThatPath` | 2 |
| The same in a plugin's controller renders the plugin's `Gadgets/Sub/viewAll`, not its `Sub/viewAll` | `testViewPropertyWithSlashInPluginControllerAfterViewPathIsUnderThatPathInThePlugin` | 2 |
| With `viewPath` set to the plugin controller's own name, `Things`, it is the plugin's `Sub/viewAll` again | `testViewPropertyWithSlashInPluginControllerAfterViewPathOfItsOwnNameIsUnderThePluginTemplatesRoot` | 2 |
| `render('Probe.viewAll')` after `$this->viewPath = 'Gadgets'` in an app controller renders the plugin's `Gadgets/view_all` | `testPluginPrefixedRenderNameAfterViewPathIsUnderThatPathInThePlugin` | 2 |
| `render('Probe.Sub/viewAll')` after it renders the plugin's `Gadgets/Sub/viewAll`, not its `Sub/viewAll` | `testPluginPrefixedRenderNameWithSlashAfterViewPathIsUnderThatPathInThePlugin` | 2 |
| A `viewPath` set in `beforeFilter()`, or declared as a property, moves the action's template | `testViewPathInBeforeFilterMovesActionTemplate`, `testDeclaredViewPathMovesActionTemplate` | 2 |
| `$this->viewPath = 'Gadgets'` sets the view builder's template path | `testViewPathAssignmentSetsTheTemplatePath` | 3, deprecated |
| `$this->view = 'viewAll'` after `setTemplatePath('Gadgets')` renders `Gadgets/view_all` | `testViewPropertyAfterSetTemplatePathIsUnderThatPath` | 3, deprecated |
| `$this->viewPath = 'Gadgets'` has no effect | `testViewPathAssignmentHasNoEffect` | 4, 5, 6 |
| A `render()` written in a base controller renders from the directory of the controller that runs it: `render('from_base')` in `RoutedBaseController` renders `Routed/from_base`, not `RoutedBase/from_base` | `testRenderInInheritedActionUsesSubclassDirectory` | Same |
| Under a view with a `subDir`, such as `JsonView`'s `json`, a `render()` in a controller finds the template in that subdirectory, with the usual extension: `Widgets/json/sub_dir_target`, not `Widgets/sub_dir_target` | `testTemplateUnderSubDirIsFoundInTheSubdirectory` | Same |
| The same for the builder's `setTemplate()` | `testBuilderSetTemplateUnderSubDirIsFoundInTheSubdirectory` | 3, 4, 5, 6 |
| The same for `$this->view` | `testViewPropertyUnderSubDirIsFoundInTheSubdirectory` | 2 |
| The same for a `Plugin.name` `render()`, in the plugin: `Widgets/json/sub_dir_target` | `testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin` | Same |
| Under a `subDir`, a `Plugin.name` name with a slash that is relative to the plugin's templates root | `testPluginRenderNameWithSlashUnderSubDir` | 3, 4, 5, 6: in the subdirectory of the root, the plugin's `json/Sub/viewAll`. 2: the subdirectory is left out, the plugin's `Sub/viewAll` |
| Under a `subDir`, a name with a slash after the plugin prefix has no subdirectory: `render('Probe./Sub/viewAll')` renders the plugin's `Sub/viewAll`, not its `json/Sub/viewAll` | `testPluginRenderNameWithLeadingSlashUnderSubDir` | Same |
| Under a `subDir`, a name with a slash has the subdirectory after the template path and before the whole name: `render('Sub/viewAll')` in `Widgets` renders `Widgets/json/Sub/viewAll`, not `Widgets/Sub/json/viewAll` | `testRenderNameWithSlashUnderSubDir` | Same |
| The same after `setTemplatePath('Gadgets')`: `Gadgets/json/Sub/viewAll` | `testRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |
| The same for a `Plugin.name` name after `setTemplatePath('Gadgets')`, in the plugin: `render('Probe.Sub/viewAll')` renders the plugin's `Gadgets/json/Sub/viewAll` | `testPluginRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |
| The same for a plugin controller's unprefixed name after `setTemplatePath('Gadgets')`: `render('Sub/viewAll')` in `Probe`'s `Things` renders the plugin's `Gadgets/json/Sub/viewAll` | `testPluginControllerRenderNameWithSlashAfterSetTemplatePathUnderSubDir` | 3, 4, 5, 6 |
| The same after `$this->viewPath = 'Gadgets'`, for each of the three: the app's `Gadgets/json/Sub/viewAll`, and the plugin's | `testRenderNameWithSlashAfterViewPathUnderSubDir`, `testPluginRenderNameWithSlashAfterViewPathUnderSubDir`, `testPluginControllerRenderNameWithSlashAfterViewPathUnderSubDir` | 2 |
| `$this->viewPath = 'Gadgets'` alone under a `subDir` renders the action's template in the subdirectory under it: `Gadgets/json/pathonlyundersubdir` | `testViewPathAloneUnderSubDirRendersActionTemplateInTheSubdirectoryUnderIt` | 2 |
| Under a `subDir`, a name with a leading slash has no subdirectory: `render('/Shared/other')` renders `Shared/other` | `testRenderNameWithLeadingSlashUnderSubDir` | Same |
| A routing prefix selects its own template | `testRoutingPrefixResolvesToPrefixTemplate` | 3, 4, 5, 6: `Admin/Widgets/index`. 2: `Widgets/admin_index`, with no subdirectory |
| A plugin in the `plugins` directory beside the app directory is found, and renders its own template | `testRootPluginsDirectoryPluginRendersItsTemplate` | 2 only |
| A plugin loaded with an explicit `path` outside the app directory renders its own template | `testPluginLoadedWithExplicitPathRendersItsTemplate` | Same. 3: from `{path}/src/Template`. 4, 5, 6: from `{path}/templates` |
| A plugin whose only copy is in another plugin's `vendor` directory is not found by name, even when that directory has its own `cakephp-plugins.php` | `testPluginInsideAnotherPluginsVendorDirectoryIsNotFound` | 3, 4, 5, 6 |
| A plugin installed by Composer is found at `ROOT/vendor/{vendor}/{package}/` through `vendor/cakephp-plugins.php`, whose paths are built from the directory holding `composer.json` | `testComposerInstalledPluginIsFoundUnderTheComposerJsonDirectory` | 3, 4, 5, 6 |
| A plugin directory under `ROOT/plugins/` is found by name when the Composer manifest has no entry for it, through `App.paths.plugins` | `testPluginsDirectoryPluginIsFoundByNameWithoutAManifestEntry` | 3, 4, 5, 6 |
| A name with `..` is joined to the template directory and resolved by the file system: `render('../Gadgets/view_all')` in `Widgets` renders `Gadgets/view_all` | `testRenderNameWithParentDirectoryRendersTheSiblingDirectoryTemplate` | Same. 2: by another rule, see `testRenderNameStartingWithADotIsUnderTheTemplatesRoot` |
| The builder's `setTemplate('../Gadgets/view_all')` renders `Gadgets/view_all` too | `testBuilderSetTemplateNameWithParentDirectoryRendersTheSiblingDirectoryTemplate` | 3, 4, 5, 6 |
| `$this->view = '../Gadgets/view_all'` renders `Gadgets/view_all` | `testViewPropertyWithParentDirectoryRendersTheSiblingDirectoryTemplate` | 2 |
| `render('../view_all')` under the nested template path `Gadgets/Sub` | `testRenderNameWithParentDirectoryAfterNestedTemplatePath` | 3, 4, 5, 6: one directory up from the path, `Gadgets/view_all`. 2: `MissingViewException`, as it looks for `view_all` at the templates root |
| A name that starts with a dot and has a slash loses its first three characters and is at the templates root, whatever the template path: with the path `Gadgets/Sub`, `render('../Gadgets/view_all')` renders `Gadgets/view_all` | `testRenderNameStartingWithADotIsUnderTheTemplatesRoot` | 2 |
| A `..` through a directory that does not exist fails with `MissingTemplateException`, though the path it comes to is a template: after `setTemplatePath('Nowhere')`, `render('../Gadgets/view_all')`. The file system decides this, so it holds where the tests run, on Linux | `testRenderNameWithParentDirectoryThroughAMissingDirectoryFails` | 3, 4, 5, 6 |
| A name whose `..` leaves the templates directory, to a file that exists: `render('../../outside/escaped')` | `testRenderNameLeavingTheTemplatesDirectory` | 3, 4, 5, 6: `InvalidArgumentException`. 2: renders the file, as nothing checks where it is |
| `render('./view_all')` | `testRenderNameWithCurrentDirectory` | 3, 4, 5, 6: renders `Widgets/view_all`. 2: `MissingViewException`, as it looks for `iew_all` at the templates root |
| A double slash in a name is one slash: `render('Sub//viewAll')` in `Widgets` renders `Widgets/Sub/viewAll` | `testRenderNameWithDoubleSlash` | Same |

### `LayoutResolutionTest`

Relied on by layout navigation.

| Behavior | Test method | Versions |
|---|---|---|
| `render()`'s second argument names the layout | `testRenderSecondArgumentNamesLayout` | Same |
| A `render()` with a layout, called from a template, wraps its own output, and the outer layout wraps it again | `testRenderFromTemplateWrapsItsOutputAgainInTheOuterLayout` | Same |
| The builder's `setLayout()` names the layout | `testBuilderSetLayoutNamesLayout` | 3, 4, 5, 6 |
| Builder setters chained after `setLayout()` all apply | `testChainedBuilderSettersAllApply` | 3, 4, 5, 6 |
| The builder's `layout()` names the layout | `testBuilderLayoutNamesLayout` | 3, deprecated |
| The builder has no `layout()` method | `testBuilderHasNoLayoutMethod` | 4, 5, 6 |
| A controller's `layout` property, declared or assigned, names the layout | `testControllerLayoutPropertyNamesLayout`, `testControllerLayoutAssignmentNamesLayout` | 2, 3 (deprecated) |
| A controller's `layout` property, declared or assigned, has no effect | `testControllerLayoutPropertyHasNoEffect`, `testControllerLayoutAssignmentHasNoEffect` | 4, 5, 6 |
| `$this->layout = 'x'` in a template wraps it | `testLayoutAssignedInTemplateWraps` | 3, 4, 5, 6. 2: `testLayoutNamedFromTemplateWraps` |
| A view's `layout()` names the layout | `testViewLayoutMethodNamesLayout` | 3, deprecated |
| A view has no `layout()` method | `testViewHasNoLayoutMethod` | 4, 5, 6 |
| A data view renders without a layout, even when one is named | `testDataViewRendersWithoutLayout` | Same |
| A camelCase layout name is not underscored: `camelLayout` is `camelLayout` | `testCamelCaseLayoutNameIsNotUnderscored` | Same |
| A layout path selects a subdirectory of the layout directory | `testLayoutPathSelectsSubdirectory` | Same |
| A plugin controller's unprefixed layout is found in the plugin first | `testPluginControllerPrefersPluginLayout` | Same |
| A plugin controller's layout missing from the plugin falls back to the app's | `testPluginControllerFallsBackToAppLayout` | Same |
| The app's override directory wins over the plugin's own layout | `testAppOverrideWinsOverPluginLayout` | Same |
| An app controller's unprefixed layout does not reach a plugin's | `testAppControllerDoesNotReachPluginLayoutUnprefixed` | Same |
| An app controller's `Plugin.name` layout finds the plugin's | `testAppControllerReachesPluginLayoutWithPrefix` | Same |
| A dotted prefix that is not a loaded plugin is part of the layout name: `Unloaded.frame` is the app's layout `Unloaded.frame`, not `frame` | `testPrefixOfUnloadedPluginIsPartOfLayoutName` | Same |
| A layout named in a cell class has no effect | `testLayoutNamedInCellClassHasNoEffect` | 3, 4, 5, 6 |
| A layout named in a cell template has no effect | `testLayoutNamedInCellTemplateHasNoEffect` | 4, 5, 6 |
| A layout named in a cell template wraps the cell | `testLayoutNamedInCellTemplateWraps` | 3 |
| A layout name with `..`: the layout `'../Gadgets/view_all'` | `testLayoutNameWithParentDirectory` | 2, 4, 5, 6: the template `Gadgets/view_all` is the layout. 3: `InvalidArgumentException`, as a layout has to be within the layout directory it was found in |

### `ElementResolutionTest`

Relied on by element navigation and element related usages.

| Behavior | Test method | Versions |
|---|---|---|
| A plugin template prefers the plugin's element | `testPluginTemplatePrefersPluginElement` | Same |
| A plugin template falls back to the app's element | `testPluginTemplateFallsBackToAppElement` | Same |
| An app template's unprefixed element does not reach a plugin | `testAppTemplateDoesNotReachPluginElementUnprefixed` | 3, 4, 5, 6: `MissingElementException`. 2: a notice, with the page still rendered |
| An element in a wrongly-cased directory is not found, on a case-sensitive filesystem | `testWronglyCasedElementDirectoryIsNotFound` | 3, 4, 5, 6: `MissingElementException`. 2: a notice, with the page still rendered |
| An app template's `Plugin.name` element finds the plugin's element | `testAppTemplateRendersPrefixedPluginElement` | Same |
| A `Vendor/Plugin.name` element finds the vendor-namespaced plugin's element | `testVendorPrefixedElementFindsThePluginElement` | 3, 4, 5, 6 |
| A dotted prefix that is not a loaded plugin is part of the element name: `element('Unloaded.box')` renders the app's element `Unloaded.box`, not `box` | `testPrefixOfUnloadedPluginIsPartOfElementName` | Same |
| A `Plugin.name` element missing from the plugin falls back to the app's element | `testPrefixedElementFallsBackToAppElement` | Same |
| A `Plugin.name` element of a loaded plugin that has no templates directory falls back to the app's element | `testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement` | Same |
| A plugin template's element of another plugin finds that plugin's element | `testPluginTemplateRendersOtherPluginElement` | Same |
| An element of another plugin falls back to the app's element | `testOtherPluginElementFallsBackToAppElement` | Same |
| An element of another plugin does not fall back to the calling plugin | `testOtherPluginElementDoesNotFallBackToCallingPlugin` | 3, 4, 5, 6: `MissingElementException`. 2: a notice, with the page still rendered |
| An unprefixed element in an app template rendered by a plugin controller is the plugin's | `testElementInFallbackTemplateResolvesInControllerPlugin` | Same |
| An unprefixed element in a plugin template rendered by an app controller is the app's | `testElementInPrefixedTemplateResolvesInControllerPlugin` | Same |
| An unprefixed element in another plugin's template is the controller plugin's | `testElementInOtherPluginTemplateResolvesInControllerPlugin` | Same |
| A camelCase element name is not underscored: `camelElement` is `camelElement` | `testCamelCaseElementNameIsNotUnderscored` | Same |
| The app's override directory wins over the plugin's own element | `testAppOverrideWinsOverPluginElement` | Same |
| The app's override directory wins for a `Plugin.name` element | `testAppOverrideWinsForPrefixedElement` | Same |
| A theme's element shadows the app's element of the same name | `testThemeElementShadowsAppElement` | Same. 3, 4, 5, 6: the theme is a plugin. 2: the theme's `View/Themed/Name/Elements` |
| An element the theme does not have is the app's | `testThemeFallsBackToAppElement` | Same |
| A theme's element wins over the plugin's for a `Plugin.name` `element()`: `element('Probe.themed_box')` is the theme's | `testThemeElementWinsForPrefixedElement` | Same |
| The theme's own override directory for the plugin wins over that | `testThemeOverrideOfPluginWinsOverThemeElementForPrefixedElement` | Same |
| A missing element named with `ignoreMissing` renders nothing and does not fail: `element('nowhere', [], ['ignoreMissing' => true])` | `testMissingElementWithIgnoreMissingRendersNothing` | Same. 2: no notice either |
| With `debug` off, a missing element renders nothing, with no notice | `testMissingElementIsSilentWithDebugOff` | 2 |
| An element the app does not have is found in the framework's own templates: `element('plugin_class_error')`, and `element('sql_dump')` on 2 | `testElementInFrameworkTemplatesIsFound` | Same. 4, 5, 6: `vendor/cakephp/cakephp/templates/element`. 3: `src/Template/Element`. 2: `lib/Cake/View/Elements` |
| Under a routing prefix, an element is found in the prefix's element directory: `Admin/element/admin_only` | `testElementUnderRoutingPrefixIsFound` | 3, 4, 5, 6 |
| The prefix's element shadows the app's element of the same name | `testElementUnderRoutingPrefixShadowsAppElement` | 3, 4, 5, 6 |
| Under a nested prefix, an element is found in the outer prefix's element directory: `Admin/element/admin_only` under `Admin/Reports` | `testElementUnderOuterRoutingPrefixIsFoundFromNestedPrefix` | 3, 4, 5, 6 |
| The nested prefix's element shadows the outer prefix's and the app's: `Admin/Reports/element/prefix_shadowed` | `testElementUnderNestedRoutingPrefixShadowsOuterPrefix` | 3, 4, 5, 6 |
| A routing prefix adds no element directory: under `admin`, an element only in `View/Admin/Elements` or `View/Elements/Admin` is not found | `testRoutingPrefixAddsNoElementDirectory` | 2 |
| The `plugin` option names the element's plugin: `element('plugin_only', array(), array('plugin' => 'Probe'))` renders the plugin's element | `testElementPluginOptionNamesThePlugin` | 2 |
| `'plugin' => false` does not stop a `Plugin.name` prefix being read: `element('Probe.plugin_only', [], ['plugin' => false])` renders the plugin's element | `testElementPluginOptionFalseStillReadsThePluginPrefix` | 3, 4, 5, 6 |
| `'plugin' => false` skips the controller's plugin for an unprefixed name: in a plugin controller's template, `element('shared', [], ['plugin' => false])` renders the app's element, not the plugin's | `testElementPluginOptionFalseSkipsTheControllerPlugin` | 3, 4, 5, 6 |
| An element does not read the view's `subDir`: under `JsonView`, `element('app_only')` renders `element/app_only` | `testElementIgnoresSubDir` | Same |
| Under `JsonView`, an element only in `element/json` is not found | `testElementInSubDirOfElementDirectoryIsNotFound` | 3, 4, 5, 6: `MissingElementException`. 2: a notice |
| An element name with `..` is resolved from the element directory, and can name a file that is not an element: `element('../Gadgets/view_all')` renders the template `Gadgets/view_all` | `testElementNameWithParentDirectory` | Same |
| An element name whose `..` leaves the templates directory, to a file that exists: `element('../../outside/escaped')` | `testElementNameLeavingTheTemplatesDirectory` | 4, 5, 6: `InvalidArgumentException`. 2, 3: renders the file, as nothing checks where an element is |

### `ViewToViewResolutionTest`

Relied on by view file line markers, and by navigation from `render()` in a view file.

| Behavior | Test method | Versions |
|---|---|---|
| A `render()` from a template finds a template in the controller's directory | `testRenderFromTemplateResolvesInControllerDirectory` | Same |
| A `render()` from a template outside the controller's directory still resolves in the controller's directory, not the calling file's | `testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory` | Same |
| A camelCase name passed to `render()` from a template is underscored: `render('otherView')` renders `other_view` | `testCamelCaseRenderNameFromTemplateIsUnderscored` | Same |
| A name with a slash passed to `render()` from a template is not underscored, and is relative to the controller's directory | `testRenderNameWithSlashFromTemplateIsNotUnderscored` | Same |
| A name with a leading slash passed to `render()` from a template is relative to the templates root | `testRenderNameWithLeadingSlashFromTemplateIsFromTemplatesRoot` | Same |
| In a plugin's template rendered by the plugin's controller, a name with a slash passed to `render()` is relative to the plugin's templates root: `render('Sub/viewAll')` in `Probe`'s `Things/nestedrendersub` renders the plugin's `Sub/viewAll`, not its `Things/Sub/viewAll` | `testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot` | Same |
| A `Plugin.name` name with a slash passed to `render()` from an app's template is relative to the plugin's templates root: `render('Probe.Sub/viewAll')` in `Nesting/prefixedrendersub` renders the plugin's `Sub/viewAll`, not its `Nesting/Sub/viewAll` | `testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot` | Same |
| In an app's template rendered by a plugin's controller, which has no template of its own, a name with a slash passed to `render()` is relative to the plugin's templates root: `render('Sub/viewAll')` in the app's `Joint/rendersub`, rendered by `Probe`'s `Joint`, renders the plugin's `Sub/viewAll` | `testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot` | Same |
| The same template rendered by the app's controller of that name puts the name under the controller's directory, so one call reaches a different file for each controller: it renders the app's `Joint/Sub/viewAll` | `testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory` | Same. 2 runs it in a separate process, since its two controller classes have one global name |
| A `render()` from an element finds a template in the controller's directory | `testRenderFromElementResolvesInControllerDirectory` | Same |
| A `render()` from a plugin controller's template finds the plugin's template | `testRenderFromPluginTemplateFindsPluginTemplate` | Same |
| A `render()` from a plugin controller's template falls back to the app's template | `testRenderFromPluginTemplateFallsBackToAppTemplate` | Same |
| An unprefixed `render()` in an app template rendered by a plugin controller finds the plugin's template | `testRenderFromFallbackTemplateResolvesInControllerPlugin` | Same |
| An unprefixed `render()` in a plugin template rendered by an app controller finds the app's template, not the plugin's | `testRenderFromPrefixedPluginTemplateResolvesInApp` | Same |
| Under a theme, a `render()` from a template finds the theme's template ahead of the app's | `testRenderFromTemplateFindsThemeTemplate` | Same. 3, 4, 5, 6: the theme is a plugin. 2: the theme's `View/Themed/Name` |
| The same for a `Plugin.name` `render()` from a template, ahead of the plugin's | `testPrefixedRenderFromTemplateFindsThemeTemplate` | Same |
| A `Plugin.name` `render()` from an app template finds the plugin's template | `testPrefixedRenderFromAppTemplateFindsPluginTemplate` | Same |
| A `Plugin.name` `render()` from a template, missing from the plugin, falls back to the app's template | `testPrefixedRenderFromTemplateFallsBackToAppTemplate` | Same |
| A `Plugin.name` `render()` from a template, of a loaded plugin that has no templates directory, falls back to the app's template | `testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate` | Same |
| When the controller overrides the template path, a relative `render()` from a template resolves in the overridden path, not the controller's directory or the calling file's | `testRelativeRenderFromTemplateFollowsOverriddenTemplatePath` | Same. 3, 4, 5, 6: `setTemplatePath()`. 2: `$this->viewPath` |
| A `render()` in a template naming a template no file exists for fails | `testRenderOfMissingTemplateFromTemplateFails` | 3, 4, 5, 6: `MissingTemplateException`. 2: `MissingViewException` |
| Under a view with a `subDir`, a `render()` in a template finds the template in the subdirectory once, where the calling template is: `render('sub_dir_other')` in `Widgets/json/subdirrender` renders `Widgets/json/sub_dir_other` | `testRenderFromTemplateUnderSubDirIsFoundInTheSubdirectory` | Same |
| The same for a name with a slash, with the subdirectory before the whole name: `render('Sub/viewAll')` in `Widgets/json/subdirrendersub` renders `Widgets/json/Sub/viewAll` | `testRenderNameWithSlashFromTemplateUnderSubDir` | Same |
| A `render()` in a template deeper in the subdirectory is still under the template path's subdirectory, not the calling template's directory: `render('sub_dir_other')` in `Widgets/json/Sub/nestedrender` renders `Widgets/json/sub_dir_other`, not `Widgets/json/Sub/sub_dir_other` or `Widgets/sub_dir_other` | `testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath` | Same |
| A `Plugin.name` name with `..` passed to `render()` from an app's template: `render('Probe.../Gadgets/view_all')` in `Nesting/prefixedrenderparent` | `testPrefixedRenderNameWithParentDirectoryFromTemplate` | 3, 4, 5, 6: `MissingTemplateException`, as the name is above the plugin's templates root. 2: the plugin's `Gadgets/view_all`, as the name loses its first three characters |
| The same under a view with a `subDir` renders the plugin's `Gadgets/view_all`, as the `..` leaves the subdirectory | `testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir` | Same. 2: by the rule for a leading dot |
| Under a view with a `subDir`, the first `..` of a name passed to `render()` from a template leaves the subdirectory: `render('../../Gadgets/view_all')` in `Widgets/json/subdirrenderparent` renders `Gadgets/view_all` | `testRenderNameWithTwoParentDirectoriesFromTemplateUnderSubDir` | 3, 4, 5, 6 |
| A relative `render()` in the app's override of a plugin's template resolves in the plugin, as it would from the plugin's own template: `render('other')` in the app's `plugin/Probe/Things/overriderender` renders the plugin's `Things/other` | `testRelativeRenderFromAppOverrideOfPluginTemplateResolvesInThePlugin` | Same. 2, 3: `Plugin/Probe/Things` |
| After the plugin's controller sets its template path, a name with a slash from the plugin's template is under that path in the plugin, not at the plugin's templates root: `render('Sub/viewAll')` in `Things/nestedrendersub` under the path `Gadgets` renders the plugin's `Gadgets/Sub/viewAll` | `testRenderNameWithSlashFromPluginTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin` | Same. 3, 4, 5, 6: `setTemplatePath()`. 2: `$this->viewPath` |
| In a plugin's controller under a routing prefix, a name with a slash from its template is under the prefixed template path: `render('Sub/viewAll')` in `Probe`'s `Admin/Things/nestedrendersub` renders the plugin's `Admin/Things/Sub/viewAll` | `testRenderNameWithSlashFromPluginTemplateUnderRoutingPrefixIsUnderThePrefixedPath` | 3, 4, 5, 6 |
| A `Plugin.name` name with a slash goes by the template path of the controller, not the directory of the calling template: `render('Probe.Sub/viewAll')` in `Nesting/prefixedrendersub`, rendered by `Admin/Nesting`, renders the plugin's `Admin/Nesting/Sub/viewAll`, not its `Sub/viewAll` | `testPrefixedRenderNameWithSlashFromTemplateOutsideThePrefixedControllerDirectoryIsUnderThePrefixedPath` | 3, 4, 5, 6 |
| A variable a template sets before its `render()` reaches the template it renders, for a name at the plugin's templates root | `testVariableSetInTemplateBeforeRenderReachesTemplateAtThePluginTemplatesRoot` | Same |
| A relative `render()` from a template follows a template path set in the controller's `initialize()` | `testRelativeRenderFromTemplateFollowsTemplatePathSetInInitialize` | 3, 4, 5, 6 |
| The same for a path set in `beforeFilter()` | `testRelativeRenderFromTemplateFollowsTemplatePathSetInBeforeFilter` | Same. 2: `$this->viewPath` |
| Two actions of one controller that render the same template under different template paths each reach their own: `render('other')` in `Nesting/pathed_rendering` renders `Shared/other` for one action and `Gadgets/other` for the other | `testRelativeRenderFromOneTemplateFollowsTheTemplatePathOfEachAction` | Same |
| A relative `render()` from a template follows a `$viewPath` property the controller declares | `testRelativeRenderFromTemplateFollowsDeclaredViewPathProperty` | 2, 3. 3 raises a deprecation when the action renders |
| The same for `$this->viewPath` assigned in the action | `testRelativeRenderFromTemplateFollowsViewPathPropertyAssignedInAction` | 3, where it raises a deprecation. 2 has it as `testRelativeRenderFromTemplateFollowsOverriddenTemplatePath` |
| A path set in `beforeFilter()` wins over one set in `initialize()`: `PathOrder::relative` renders `Shared/other`, not `Nesting/other` | `testRelativeRenderFromTemplateFollowsBeforeFilterOverInitialize` | 3, 4, 5, 6 |
| A `viewPath` set in `beforeFilter()` wins over a declared `$viewPath` property | `testRelativeRenderFromTemplateFollowsBeforeFilterOverDeclaredViewPathProperty` | 2 |
| So does one set in a parent's `beforeFilter()`, over a property the child declares | `testRelativeRenderFromTemplateFollowsParentBeforeFilterOverDeclaredViewPathProperty` | 2 |
| A path set in the action wins over all of them: `PathOrder::inaction` renders `Gadgets/other` | `testRelativeRenderFromTemplateFollowsActionOverBeforeFilter` | Same |
| A child's `beforeFilter()` that does not call its parent's leaves out the path the parent's sets: `SilentHook::relative` renders `SilentHook/other` | `testRelativeRenderFromTemplateIgnoresParentBeforeFilterTheChildDoesNotCall` | Same |
| One that calls its parent's takes that path: `Shared/other` | `testRelativeRenderFromTemplateFollowsParentBeforeFilterTheChildCalls` | Same |
| One that sets a path and then calls its parent's ends with the parent's: `Shared/other`, not `Gadgets/other` | `testRelativeRenderFromTemplateFollowsParentBeforeFilterCalledAfterTheChildSetsThePath` | Same |
| CakePHP 3's older `viewBuilder()->templatePath('X')` setter moves a relative `render()` from a template the same way | `testRelativeRenderFromTemplateFollowsOlderTemplatePathSetter` | 3 only; the setter is gone in 4 |

### `AssetUrlTest`

Relied on by asset navigation and asset related usages. Each asserts the URL a helper produces,
which names the webroot file.

| Behavior | Test method | Versions |
|---|---|---|
| A name gets its kind's directory, and its extension unless it is an image | `testNameGetsDirectoryAndExtension` | Same |
| A name already ending in the extension does not get it twice | `testExtensionAlreadyPresentIsNotRepeated` | Same |
| A query string stays on the URL, and a name with one gets no extension added | `testQueryStringIsKeptAndSuppressesTheExtension` | Same |
| A name with a leading slash is relative to the webroot, not the kind's directory | `testLeadingSlashSkipsAssetDirectory` | Same |
| An unprefixed name in a plugin's view is the app's asset, not the plugin's | `testUnprefixedNameInPluginViewIsAppAsset` | Same |
| A `Plugin.name` name is the plugin's asset | `testPrefixedNameIsPluginAsset` | Same |
| A `Vendor/Plugin.name` name is the vendor-namespaced plugin's asset | `testVendorPrefixedNameIsPluginAsset` | 3, 4, 5, 6 |
| A dotted prefix that is not a loaded plugin is part of the file name | `testPrefixOfUnloadedPluginIsPartOfFileName` | Same |
| A theme's asset shadows the app's asset of the same name | `testThemeAssetShadowsAppAsset` | Same. 3, 4, 5, 6: the theme is a plugin. 2: the theme's `View/Themed/Name/webroot` |
| A name the theme does not have is the app's asset | `testThemeFallsBackToAppAsset` | Same |
| `Html->css()` produces the same URL as `Url->css()` | `testHtmlHelperUsesTheSameUrl` | 3, 4, 5, 6 |
| The Html helper loaded under another alias produces the same URL | `testHtmlHelperUnderAnAliasUsesTheSameUrl` | 2 |

### `CellTest`

Relied on by cell navigation, the cell action line marker, cell view variables and view helper
resolution. Cells do not
exist on CakePHP 2, so "Same" here means 3, 4, 5 and 6.

| Behavior | Test method | Versions |
|---|---|---|
| A plugin cell's template comes from the plugin | `testPluginCellRendersTemplateFromPlugin` | Same |
| A plugin cell's template missing from the plugin falls back to the app's | `testPluginCellFallsBackToAppTemplate` | Same |
| The app's override directory wins over a plugin cell's template | `testAppOverrideWinsOverPluginCellTemplate` | Same |
| An app cell does not reach a plugin's template | `testAppCellDoesNotReachPluginTemplate` | Same |
| An app template's unprefixed `cell()` does not reach a plugin's cell | `testAppTemplateDoesNotReachPluginCellUnprefixed` | Same |
| A plugin template's unprefixed `cell()` does not reach that plugin's own cell | `testPluginTemplateDoesNotReachOwnPluginCellUnprefixed` | Same |
| A plugin template's unprefixed `cell()` finds the app's cell | `testPluginTemplateRendersAppCellUnprefixed` | Same |
| A plugin template's `cell()` of another plugin finds that plugin's cell | `testPluginTemplateRendersOtherPluginCell` | Same |
| Another plugin's cell does not fall back to the calling plugin's template | `testOtherPluginCellDoesNotFallBackToCallingPlugin` | Same |
| An unprefixed element in a plugin cell's template is the cell plugin's | `testElementInPluginCellTemplateResolvesInCellPlugin` | Same |
| An unprefixed element in a plugin cell's template found in the app is the cell plugin's | `testElementInFallbackCellTemplateResolvesInCellPlugin` | Same |
| An unprefixed element in a plugin cell called from another plugin's template, under an app controller, is the cell plugin's | `testElementInCellCalledFromOtherPluginTemplateResolvesInCellPlugin` | Same |
| An unprefixed element in an app cell called under a plugin controller is the app's | `testElementInAppCellCalledFromPluginResolvesInApp` | Same |
| An unprefixed element in a cell template named with `render()` is the cell plugin's | `testElementInNamedCellTemplateResolvesInCellPlugin` | Same |
| An element missing from a plugin cell's plugin falls back to the app's | `testElementInPluginCellFallsBackToAppElement` | Same |
| A helper a controller adds through `viewBuilder()` reaches its template | `testControllerHelperReachesItsTemplate` | Same |
| A controller's helper reaches the template of a cell called from its view | `testControllerHelperReachesCellTemplate` | Same |
| A controller's helper reaches an element in that cell's template | `testControllerHelperReachesElementInCellTemplate` | Same |
| A cell template lacks a helper its caller's controller did not add | `testCellTemplateHasNoHelperItsCallerLacks` | Same |
| A cell's `render('viewAll')` renders `view_all` | `testCellRenderNameIsUnderscored` | Same |
| A cell's `render()` name with `..` is joined to the cell's template directory and resolved by the file system: `cell('Lamp::own')->render('../Sconce/own')` renders `cell/Sconce/own` | `testCellRenderNameWithParentDirectoryRendersTheSiblingCellTemplate` | Same |
| A `cell()` with no action renders the `display` template | `testCellWithoutActionRendersDisplayTemplate` | Same |
| A cell has no check like `Controller::isAction()`: `cell('Lamp::initialize')` invokes the framework's own `initialize()` and renders `initialize` | `testCellInvokesAFrameworkMethodNamedAsItsAction` | Same |
| A cell method named like a `Controller` method is an ordinary action: `cell('Lamp::redirect')` renders `redirect` | `testCellMethodNamedLikeAControllerMethodIsAnAction` | Same |
| The public methods of the framework's `Cell`, traits included | `testFrameworkCellPublicMethodNames` | Same, with a list for each version |
| A `cell('Name::showAll')` renders `show_all` | `testCellActionTemplateIsTheUnderscoredActionName` | Same |
| A nested cell `Admin/Shelf` renders from `cell/Admin/Shelf/` | `testNestedCellTemplateIsUnderItsPath` | Same |
| A cell class with no method for the action fails when rendered: `cell('Lamp::nope')` throws `BadMethodCallException` | `testCellWithMissingActionFails` | Same |
| A cell with actions but no `display()` fails when called by its bare name: `cell('Framed')` throws `BadMethodCallException` | `testCellWithoutDisplayFailsWhenCalledBare` | Same |
| A protected or private cell method is an action where reflection invokes it, which is PHP 8.1 and later: `cell('Hooded::shaded')` renders `shaded` on the PHP 8.3 of 4 and 5 and the PHP 8.5 of 6. On the PHP 7.4 of 3 it throws the `BadMethodCallException` of a missing method | `testCellProtectedMethodIsAnAction`, `testCellPrivateMethodIsAnAction` (4, 5, 6), `testCellProtectedMethodIsNotAnAction`, `testCellPrivateMethodIsNotAnAction` (3) | 3 differs from 4, 5 and 6, by its PHP version |
| A static cell method is an action: `cell('Hooded::fixed')` renders `fixed` | `testCellStaticMethodIsAnAction` | Same |
| An action a cell inherits from a parent cell is reachable, and renders from the child's directory: `cell('Sconce::own')` renders `cell/Sconce/own` | `testCellActionInheritedFromParentCellIsReachable` | Same |
| A cell's `setTemplate()` naming a template the cell does not have fails | `testCellBuilderSetTemplateOfMissingTemplateFails` | 4, 5, 6: `MissingCellTemplateException`. 3: `MissingCellViewException` |
| A cell's data reaches its action positionally, so positional data needs no parameter: `cell('Lamp', [42])` renders a `display()` with none | `testCellPositionalDataNeedsNoParameter` | Same |
| A string key in a cell's data is a named argument on 5 and 6, so `cell('Lamp', ['id' => 42])` fails on a `display()` with no `$id`. 3 and 4 drop the keys first, and it renders | `testCellDataKeyWithoutParameterOfItsNameFails` (5, 6), `testCellDataKeyIsDroppedSoNeedsNoParameter` (3, 4) | 5 and 6 differ from 3 and 4 |
| A keyed value reaches the parameter of its name on 5 and 6, and the first parameter by position on 3 and 4 | `testCellDataKeyReachesParameterOfItsName` (5, 6), `testCellDataKeyReachesFirstParameterByPosition` (3, 4) | 5 and 6 differ from 3 and 4 |
| A variadic action takes any data: keyed by name on 5 and 6, as a list on 3 and 4 | `testCellDataKeyReachesVariadicParameterUnderItsKey` (5, 6), `testCellDataKeyReachesVariadicParameterWithoutItsKey` (3, 4) | 5 and 6 differ from 3 and 4 |
| A cell action's `setTemplate()` replaces its underscored action template | `testSetTemplateInCellActionReplacesActionTemplate` | Same |
| A cell action's `Plugin.name` `setTemplate()` is under the cell's directory in the plugin: `setTemplate('Probe.viewAll')` in `Lamp` renders the plugin's `cell/Lamp/view_all` | `testPluginSetTemplateInCellActionIsUnderTheCellDirectoryInThePlugin` | Same |
| A name with a slash is too, since a cell has no name for its template path to equal: `setTemplate('Probe.Sub/viewAll')` renders the plugin's `cell/Lamp/Sub/viewAll`, not its `Sub/viewAll` | `testPluginSetTemplateNameWithSlashInCellActionIsUnderTheCellDirectoryInThePlugin` | Same |
| An unprefixed name with a slash in a plugin's cell is under the cell's directory too: `setTemplate('Sub/viewAll')` in `Probe`'s `Gadget` renders the plugin's `cell/Gadget/Sub/viewAll`, not its `Sub/viewAll` | `testSetTemplateNameWithSlashInPluginCellActionIsUnderTheCellDirectory` | Same |
| A chained `render('name')` on a cell wins over the action's `setTemplate()` | `testCellRenderNameWinsOverSetTemplateInAction` | Same |
| A `$this->render('explicit')` in a cell's own method renders `cell/Lamp/explicit`, as a `setTemplate()` of the name does | `testRenderInCellMethodRendersTheNameUnderTheCellDirectory` | Same |
| A `$this->view = 'chosen'` in a cell action does not change its template, though it raises the deprecation of the controller's property: `Lamp::viewproperty` renders `viewproperty` | `testViewPropertyInCellActionDoesNotChangeItsTemplate` | 3 |
| A cell action's `setTemplatePath('Gadgets')` moves its template out of `cell/Name/`: with `setTemplate('moved_cell')` it renders `Gadgets/moved_cell` | `testSetTemplatePathInCellActionMovesCellTemplate` | Same |
| A cell action's `setTemplatePath('Gadgets')` alone renders the underscored action name under it: `Lamp::pathOnly` renders `Gadgets/path_only` | `testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt` | 3, 4, 5, 6 |
| A cell action's `setTemplatePath('Gadgets')` with a `setTemplate()` in a branch that is not taken renders the underscored action name under it | `testSetTemplatePathWithUntakenSetTemplateInCellActionRendersActionTemplateUnderIt` | 3, 4, 5, 6 |
| A cell action's `setTemplatePath('Gadgets')` after `setTemplate('moved_cell')` still applies: it renders `Gadgets/moved_cell` | `testSetTemplatePathAfterSetTemplateInCellActionStillApplies` | 3, 4, 5, 6 |
| A cell action's `$this->viewPath = 'Gadgets'` moves its template as `setTemplatePath()` does, with a deprecation: `Lamp::viewpath` renders `Gadgets/viewpath` | `testViewPathInCellActionMovesCellTemplate` | 3 |
| Under a theme, the theme's cell template wins over the app's | `testThemedCellTemplateWinsOverAppCellTemplate` | Same |
| Under a theme, the theme's cell template wins over a plugin cell's own | `testThemedCellTemplateWinsOverPluginCellTemplate` | Same |

### `ViewHelperTest`

Relied on by view helper resolution. Controller-side helpers on CakePHP 2 work differently, so
"Same" here means 3, 4, 5 and 6.

| Behavior | Test method | Versions |
|---|---|---|
| A view class's `addHelper()` in `initialize()` wins over a controller's helper of the same alias | `testViewAddHelperWinsOverControllerHelper` | 4, 5, 6. 3 has no `View::addHelper()` |
| A view class's `loadHelper()` wins over a controller's helper of the same alias without options | `testViewLoadHelperWinsOverControllerHelperWithoutOptions` | Same |
| A view class's `loadHelper()` raises an error when a controller gives the same alias another `className` | `testViewLoadHelperConflictsWithControllerClassName` | Same |
| The builder's helpers replace a `$helpers` property declared on the view class | `testControllerBuilderReplacesViewHelpersProperty` | Same |
| The controller's helpers replace a `$helpers` property declared on the view class | `testControllerHelpersReplaceViewHelpersProperty` | 2 only |
| A view built by hand, with no helpers passed, keeps its `$helpers` property | `testViewBuiltByHandKeepsHelpersProperty` | Same, and 2 |
| A controller's helper reaches a layout and an element in it | `testControllerHelperReachesLayoutAndItsElement` | Same |
| A cell's own `viewBuilder()` helper reaches its template | `testCellOwnHelperReachesItsTemplate` | Same |
| An app controller's helper reaches a plugin cell's template | `testControllerHelperReachesPluginCellTemplate` | Same |
| An app controller's helper reaches an element in a plugin cell's template | `testControllerHelperReachesElementInPluginCellTemplate` | Same |
| A plugin controller's helper reaches an app cell's template | `testPluginControllerHelperReachesAppCellTemplate` | Same |
| A controller's `$helpers` property reaches its template, merged with its parent's | `testControllerHelpersPropertyReachesTemplateMerged` | 3 |
| A controller's `$helpers` property raises a warning | `testControllerHelpersPropertyRaisesWarning` | 4 |
| A controller's `$helpers` property is ignored | `testControllerHelpersPropertyIsIgnored` | 5, 6 |
| A controller's `$helpers` property is not loaded once its warning is past | `testControllerHelpersPropertyIsNotLoadedPastTheWarning` | 4 |
| A cell's `initialize()` helper reaches its template | `testCellInitializeHelperReachesItsTemplate` | Same |
| The caller's helper wins over a cell's `initialize()` helper of the same alias | `testCallerHelperWinsOverCellInitializeHelper` | Same |
| A cell action's helper wins over the caller's of the same alias | `testCellActionHelperWinsOverCallerHelper` | Same |
| A `$helpers` property on a cell reaches its template | `testCellHelpersPropertyReachesItsTemplate` | 3 |
| A `$helpers` property on a cell wins over the caller's helper of the same alias | `testCellHelpersPropertyWinsOverCallerHelper` | 3 |
| A `$helpers` property on a cell is ignored | `testCellHelpersPropertyIsIgnored` | 4, 5, 6 |

### `RouteTargetTest`

Relied on by route target completion and navigation: the `controller`, `action`, `prefix` and
`plugin` keys of a route target array, in the route builder and in URL building. CakePHP 2 routes
differently and has its own table below, so "Same" here means 3, 4, 5 and 6. The app's routes use
`DashedRoute`, as the application skeleton does; "plain route" means the base `Route` class.
CakePHP 6 takes the params array of `scope()`, `prefix()` and `plugin()` after the callback rather
than before it, so its `routes.php` passes them in that order.

| Behavior | Test method | Versions |
|---|---|---|
| The `controller` key is the class's short name without `Controller` | `testControllerKeyIsTheClassShortName` | Same |
| A dashed route camelizes a lowercase `controller` key when it parses the request | `testDashedRouteCamelizesTheControllerKey` | Same |
| A lowercase `controller` key on a plain route is a missing controller | `testLowercaseControllerKeyDoesNotDispatchOnAPlainRoute` | Same |
| The `action` key is the method name as written | `testActionKeyIsTheMethodName` | Same |
| A dashed route camelizes an underscored `action` key when it parses the request | `testDashedRouteCamelizesTheActionKey` | Same |
| An underscored `action` key on a plain route is a missing action | `testUnderscoredActionKeyDoesNotDispatchOnAPlainRoute` | Same |
| An `action` key in the wrong case | `testActionKeyIsCaseSensitive`, `testActionKeyIsCaseInsensitive` | 4, 5, 6: a missing action. 3: dispatches to the method |
| The `prefix` key selects a sub-namespace under `Controller` | `testPrefixKeySelectsTheSubNamespace` | Same |
| A nested `prefix` key, `Admin/Reports`, selects nested namespaces | `testNestedPrefixKeyJoinsNamespacesWithASlash` | Same |
| A `prefix` key in another case than the namespace | `testLowercasePrefixKeyDoesNotDispatch`, `testLowercasePrefixKeyDispatchesWithADeprecation`, `testPrefixKeyIsCamelizedOnDispatch` | 5, 6: a missing controller. 4: dispatches, with a deprecation. 3: dispatches, each segment is camelized |
| The `plugin` key selects the plugin's `Controller` namespace | `testPluginKeySelectsThePluginNamespace` | Same |
| A vendor-namespaced `plugin` key, `Acme/Vendored`, selects the nested namespace | `testVendorPluginKeySelectsTheNestedNamespace` | Same |
| A public method of the app's own base controller is an action | `testInheritedActionDispatches` | Same |
| A method of `Cake\Controller\Controller` is not an action | `testBaseControllerMethodIsNotAnAction` | Same |
| A `prefix()` scope sets the prefix of the routes connected inside it | `testPrefixScopeAppliesToItsRoutes` | Same |
| The name given to `prefix()` becomes the `prefix` param | `testPrefixScopeNameIsKeptAsWritten`, `testPrefixScopeNameIsUnderscored` | 4, 5, 6: as written, `Admin`. 3: underscored, `admin`, and the `plugin` param of an app request is `false` rather than `null` |
| Nested `prefix()` scopes join their names with a slash | `testNestedPrefixScopesJoinWithASlash` | Same |
| A `'prefix' => null` key inside a `prefix()` scope connects an unprefixed route | `testNullPrefixKeyEscapesThePrefixScope` | Same |
| A `'prefix' => false` key inside a `prefix()` scope | `testFalsePrefixKeyEscapesThePrefixScope`, `testFalsePrefixKeyIsRejected` | 3, 4: connects an unprefixed route. 5, 6: `CakeException`, a prefix must be a string or null |
| A `scope()` with a `prefix` param sets the prefix of its routes | `testScopeParamsSetThePrefix` | Same |
| A `scope()` params array before the callback is rejected with a `TypeError` | `testScopeParamsBeforeTheCallbackAreRejected` | 6 only. 3, 4 and 5 take it before the callback |
| A `plugin()` scope sets the plugin of the routes connected inside it | `testPluginScopeAppliesToItsRoutes` | Same |
| A `scope()` with a `plugin` param sets the plugin of its routes | `testScopeParamsSetThePlugin` | Same |
| A `plugin()` scope with a vendor-namespaced name sets that plugin | `testVendorPluginScopeAppliesToItsRoutes` | Same |
| A `'plugin' => null` key inside a `plugin()` scope connects an app route | `testNullPluginKeyInPluginScopeTargetsTheApp` | Same |
| A `plugin` key naming another plugin inside a `plugin()` scope is rejected | `testOtherPluginKeyInPluginScopeIsRejected` | Same, `BadMethodCallException` |
| A `'plugin' => false` key inside a `plugin()` scope is rejected | `testFalsePluginKeyInPluginScopeIsRejected` | Same, `BadMethodCallException` |
| A string target `Controller::action` names the controller and action | `testStringTargetNamesControllerAndAction` | Same |
| A string target `Prefix/Controller::action` takes the prefix | `testStringTargetTakesAPrefix` | Same. 3 lowercases the prefix part |
| A string target `Plugin.Controller::action` takes the plugin | `testStringTargetTakesAPlugin` | Same |
| A string target `Vendor/Plugin.Controller::action` takes the vendor-namespaced plugin | `testStringTargetTakesAVendorPlugin` | Same |
| `resources()` takes the controller name | `testResourcesNameIsTheController` | Same |
| `resources()` inside a `prefix()` scope takes the prefix | `testResourcesInPrefixScopeTakesThePrefix` | Same |
| `Router::url()` with `controller` and `action` keys builds the route's URL | `testUrlControllerAndActionKeysBuildTheUrl` | Same |
| `Router::url()` with only an `action` key keeps the request's controller | `testUrlActionOnlyKeepsTheRequestController` | Same |
| `Router::url()` with no `action` key copies the request's action when the `controller` key is the request's controller name, even with another `plugin` key | `testUrlNoActionKeyCopiesTheRequestActionForTheSameController`, `testUrlNoActionKeyCopiesTheRequestActionAcrossPlugins` | Same |
| `Router::url()` with no `action` key copies the request's action across prefixes too | `testUrlNoActionKeyCopiesTheRequestActionAcrossPrefixes` | Same |
| `Router::url()` with no `action` key defaults to `index` for another controller | `testUrlNoActionKeyDefaultsToIndexForAnotherController` | Same |
| `Router::url()` keeps the request's prefix when the array has no `prefix` key | `testUrlKeepsTheRequestPrefix` | Same |
| `Router::url()` with `'prefix' => false` leaves the request's prefix | `testUrlFalsePrefixLeavesTheRequestPrefix` | Same |
| `Router::url()` keeps the request's plugin when the array has no `plugin` key | `testUrlKeepsTheRequestPlugin` | Same |
| `Router::url()` with `'plugin' => false` leaves the request's plugin | `testUrlFalsePluginLeavesTheRequestPlugin` | Same |
| `Router::url()` with a `plugin` key selects the plugin's routes | `testUrlPluginKeySelectsThePlugin` | Same |
| `Router::url()` matches the `prefix` key case-sensitively against the route | `testUrlPrefixKeyMustMatchTheRouteSpelling` | Same: `MissingRouteException`. 4, 5, 6 for `admin`, 3 for `Admin` |
| `Router::url()` on a dashed route matches `plugin` and `controller` keys in any case | `testUrlDashedRouteInflectsControllerAndPlugin` | Same |
| `Html->link()`, `Form->postLink()`, `Url->build()` and `Form->create()`'s `url` option build a target array like `Router::url()`, request defaults included | `testHelpersBuildUrlsLikeRouterUrl` | Same |
| `Controller::redirect()` builds a target array like `Router::url()` | `testControllerRedirectBuildsUrlsLikeRouterUrl` | Same |
| Helpers in a template rendered by a plugin controller keep the request's plugin | `testHelpersInPluginTemplateKeepTheRequestPlugin` | Same |
| Helpers in a template rendered by a prefixed controller keep the request's prefix | `testHelpersInPrefixedTemplateKeepTheRequestPrefix` | Same |
| A URL built in a cell's template takes the calling request's plugin and controller, not the cell's | `testUrlInCellTemplateTakesTheCallingRequest` | Same |
| `Router::url()` with `_name` builds the named route | `testUrlNameKeyBuildsTheNamedRoute` | Same |
| `Router::url()` with `_ext` adds the extension | `testUrlExtKeyAddsTheExtension` | Same |
| `Router::url()` with `'_full' => true` builds a full URL | `testUrlFullKeyBuildsAFullUrl` | Same |
| `Router::url()` with `?` adds the query string | `testUrlQueryKeyAddsTheQueryString` | Same |
| `Router::url()` with `#` adds the fragment | `testUrlFragmentKeyAddsTheFragment` | Same |
| `Router::url()` with `_host`, `_scheme` or `_port` builds a full URL with it | `testUrlHostKeyBuildsAFullUrlOnTheHost`, `testUrlSchemeKeyBuildsAFullUrlWithTheScheme`, `testUrlPortKeyBuildsAFullUrlOnThePort` | Same |
| `Router::url()` with `'_https' => true`, `'_ssl' => true` on 3, builds an https URL | `testUrlHttpsKeyBuildsAnHttpsUrl`, `testUrlSslKeyBuildsAnHttpsUrl` | 4, 5, 6: `_https`. 3: `_ssl` |
| `Router::url()` with `'_ssl' => true` still builds an https URL, with a deprecation | `testUrlSslKeyBuildsAnHttpsUrlWithADeprecation` | 4 |
| `Router::url()` with `'_base' => false` leaves out the app's base path | `testUrlFalseBaseKeyLeavesOutTheBase` | Same |
| `Router::url()` with `_path` names the controller and action like a string target | `testUrlPathKeyNamesTheControllerAndAction` | 4, 5, 6 |
| `Router::url()` with `_method` picks the route connected for that method, `GET` when left out | `testUrlMethodKeySelectsTheRouteConnectedForTheMethod` | Same |
| A `_method` key in a `connect()` target limits the route to that method | `testMethodKeyInConnectLimitsTheRouteToTheMethod` | Same |
| A route builder `redirect()` target is built by `Router::url()`, so it takes the URL keys | `testRedirectTargetTakesTheUrlKeys` | Same |

#### CakePHP 2

CakePHP 2 has no route builder: routes are connected with the static `Router::connect()`, the
controllers are global classes, and a prefix selects an `admin_` method rather than a namespace.
`Routing.prefixes` is `admin` in the suite's app.

| Behavior | Test method |
|---|---|
| An underscored `controller` key dispatches to the camelized class: `routed_things` is `RoutedThingsController` | `testUnderscoredControllerKeyDispatchesToTheCamelizedClass` |
| A CamelCase `controller` key dispatches to the same class | `testCamelCaseControllerKeyDispatchesToo` |
| An underscored `plugin` key selects the plugin's controllers | `testUnderscoredPluginKeySelectsThePlugin` |
| A CamelCase `plugin` key selects the plugin too | `testCamelCasePluginKeySelectsThePluginToo` |
| `'plugin' => null` targets the app | `testNullPluginKeyTargetsTheApp` |
| `'plugin' => false` targets the app | `testFalsePluginKeyTargetsTheApp` |
| A `plugin` key with no `controller` key names the controller of the plugin's own name | `testPluginKeyWithoutControllerKeyNamesThePluginsOwnController` |
| A `plugin` key does not reach a controller only the app has: `MissingControllerException` | `testPluginKeyDoesNotReachAnAppController` |
| A target with no `plugin` key does not reach a controller only a plugin has: `MissingControllerException` | `testNoPluginKeyDoesNotReachAPluginController` |
| With an app and a plugin controller of the same class name, the `plugin` key picks which file loads | `testNoPluginKeyPicksTheAppControllerOfASharedClassName`, `testPluginKeyPicksThePluginControllerOfASharedClassName` |
| The `action` key is the method name | `testActionKeyIsTheMethodName` |
| An `action` key in the wrong case dispatches to the method | `testActionKeyIsCaseInsensitive` |
| An underscored method whose first word is not a prefix, `view_all`, is an action | `testUnderscoredMethodIsAnAction` |
| A public method of the app's own base controller is an action | `testInheritedActionDispatches` |
| A method of `Controller` is not an action: `PrivateActionException` | `testBaseControllerMethodIsNotAnAction` |
| A method of `CakeObject`, such as `requestAction`, is not an action | `testCakeObjectMethodIsNotAnAction` |
| A protected method is not an action | `testProtectedMethodIsNotAnAction` |
| A public method starting with `_` is not an action | `testUnderscorePrefixedMethodIsNotAnAction` |
| `'action' => 'admin_index'` without the prefix is a private action | `testPrefixedMethodIsNotAnActionWithoutThePrefix` |
| A prefixed route does not reach an unprefixed method: `MissingActionException` | `testPrefixedRouteDoesNotReachAnUnprefixedMethod` |
| `'admin' => true` runs `admin_` + the action | `testPrefixFlagRunsThePrefixedMethod` |
| `'prefix' => 'admin'` runs `admin_` + the action | `testPrefixKeyRunsThePrefixedMethod` |
| A `prefix` key naming a prefix not in `Routing.prefixes` registers it and runs its method | `testPrefixKeyRegistersAnUnconfiguredPrefix` |
| A `'{name}' => true` flag for a name not in `Routing.prefixes` is not a prefix | `testFlagOfAnUnconfiguredPrefixIsNotAPrefix` |
| The Router reads `Routing.prefixes` when it loads or reloads, and any name on the list is a prefix | `testPrefixesAreReadWhenTheRouterLoads` |
| A `Routing.prefixes` written after the Router loaded is not read | `testPrefixesWrittenAfterTheRouterLoadedAreNotRead` |
| The Router is not loaded yet when `core.php` and `bootstrap.php` run, so a list written in either is read | `testRouterIsNotLoadedWhenCoreAndBootstrapRun` |
| The Router has read the list by the time `routes.php` runs, so a list written there is not | `testRouterIsLoadedWhenRoutesRun` |
| A later write replaces the list, and a `Routing` written without a `prefixes` key empties it | `testALaterWriteReplacesThePrefixes` |
| `Configure::write('Routing', array('prefixes' => ...))` writes the list | `testPrefixesMayBeWrittenUnderTheRoutingKey` |
| `Configure::write(array(...))` writes the list, as a `Routing.prefixes` key or a nested `Routing` one | `testPrefixesMayBeWrittenInAnArrayOfKeys` |
| A single prefix may be written as a string | `testASinglePrefixMayBeWrittenAsAString` |
| A request routed by the prefix flag has `action` `admin_x`, `prefix` `admin` and `admin` `true` | `testPrefixFlagRequestHasThePrefixedActionAndBothPrefixParams` |
| A request routed by the `prefix` key alone has no `admin` param | `testPrefixKeyRequestHasNoPrefixFlagParam` |
| `Router::url()` with `controller` and `action` keys builds the route's URL | `testUrlControllerAndActionKeysBuildTheUrl` |
| `Router::url()` with only an `action` key keeps the request's controller | `testUrlActionOnlyKeepsTheRequestController` |
| `Router::url()` with no `action` key copies the request's action when the `controller` key is the request's controller | `testUrlNoActionKeyCopiesTheRequestActionForTheSameController` |
| `Router::url()` with no `action` key defaults to `index` for another controller | `testUrlNoActionKeyDefaultsToIndexForAnotherController` |
| That comparison is on the key as written: `Routed` in a request to `routed` is another controller | `testUrlNoActionKeyComparesTheControllerKeyAsWritten` |
| `Router::url()` with no `action` key copies the request's action for the same controller name in another plugin | `testUrlNoActionKeyCopiesTheRequestActionAcrossPlugins` |
| The `controller` key is written into the URL as given: `Routed` builds `/Routed/other` | `testUrlControllerKeyIsWrittenIntoTheUrlAsGiven` |
| `'admin' => true` in a URL array selects the prefix | `testUrlPrefixFlagSelectsThePrefix` |
| `'prefix' => 'admin'` in a URL array does not: it becomes a named parameter | `testUrlPrefixKeyDoesNotSelectThePrefix` |
| `Router::url()` keeps the request's prefix | `testUrlKeepsTheRequestPrefix` |
| `'admin' => false` drops the request's prefix | `testUrlFalsePrefixFlagDropsTheRequestPrefix` |
| `'admin' => null` drops the request's prefix | `testUrlNullPrefixFlagDropsTheRequestPrefix` |
| The prefix of a request routed by the `prefix` key alone is not kept | `testUrlDoesNotKeepThePrefixOfARequestRoutedByPrefixKeyAlone` |
| `'action' => 'admin_edit'` builds the same URL as `'edit'` when the prefix is set or inherited | `testUrlPrefixedActionKeyIsStrippedWhenThePrefixIsSet`, `testUrlPrefixedActionKeyIsStrippedWhenThePrefixIsInherited` |
| With no `action` key in a prefixed request, the action copied is the request's without its prefix | `testUrlNoActionKeyCopiesTheRequestActionWithoutItsPrefix` |
| With `'admin' => false` as well, the action copied keeps the prefix: `/routed/admin_url` | `testUrlNoActionKeyWithFalsePrefixFlagCopiesThePrefixedAction` |
| `Router::url()` keeps the request's plugin | `testUrlKeepsTheRequestPlugin` |
| `'plugin' => null` drops the request's plugin | `testUrlNullPluginKeyDropsTheRequestPlugin` |
| `'plugin' => false` drops the request's plugin, unlike 3, 4, 5 and 6 | `testUrlFalsePluginKeyDropsTheRequestPlugin` |
| A `plugin` key selects the plugin's routes | `testUrlPluginKeySelectsThePlugin` |
| A CamelCase `plugin` key is written into the URL as given: `/Probe/probed/other` | `testUrlCamelCasePluginKeyIsWrittenIntoTheUrlAsGiven` |
| That URL does not parse back to the plugin: the default routes match only the underscored plugin name | `testUrlWithACamelCasePluginDoesNotParseBackToThePlugin` |
| `Html->url()`, `Html->link()`, `Form->postLink()`, `Form->postButton()` and `Form->create(false, ...)`'s `url` option build a target array like `Router::url()` | `testHelpersBuildUrlsLikeRouterUrl` |
| Helpers in a template rendered by a prefixed action keep the request's prefix | `testHelpersInPrefixedTemplateKeepTheRequestPrefix` |
| Helpers in a template rendered by a plugin controller keep the request's plugin | `testHelpersInPluginTemplateKeepTheRequestPlugin` |
| `Form->create('Gadget', ...)` fills a missing `controller` key from the model name, `gadgets`, not the request | `testFormCreateWithAModelTakesTheControllerFromTheModelName` |
| `Form->create('Gadget', ...)` keeps an explicit `controller` key | `testFormCreateWithAModelKeepsAnExplicitControllerKey` |
| `Form->create('Probe.Trinket', ...)` takes the controller from the model name alone, `trinkets`, and the plugin from the request | `testFormCreateWithAPluginModelTakesTheControllerFromTheModelNameAlone` |
| `Form->create()` with `null` or only an options array, in a controller with `$uses = false`, takes the request's controller | `testFormCreateWithNoModelTakesTheRequestControllerWhenTheControllerUsesNoModel` |
| With no model argument, the controller comes from the first model in the controller's `$uses` | `testFormCreateWithNoModelTakesTheControllerFromTheFirstModelTheControllerUses` |
| With no model argument and no `$uses` property, it comes from the controller's default model: `SprocketController` builds `/sprockets/...`, where a `false` model builds `/sprocket/...` | `testFormCreateWithNoModelTakesTheControllerFromTheDefaultModel` |
| `Controller::redirect()` builds a target array like `Router::url()` | `testControllerRedirectBuildsUrlsLikeRouterUrl` |
| `Router::redirect()` connects a `RedirectRoute` whose target has no request defaults, so no `action` key is `index` | `testRouterRedirectTargetHasNoRequestDefaults` |
| `Router::mapResources()` takes the underscored controller name | `testMapResourcesNameIsTheUnderscoredController` |
| `Router::mapResources()` underscores a CamelCase name | `testMapResourcesUnderscoresACamelCaseName` |
| `Router::mapResources()` takes a `Plugin.name` | `testMapResourcesTakesAPluginPrefixedName` |
| `Router::mapResources()` takes an array of names | `testMapResourcesTakesAnArrayOfNames` |
| `Router::url()` with `?` adds the query string | `testUrlQueryKeyAddsTheQueryString` |
| `Router::url()` with `#` adds the fragment | `testUrlFragmentKeyAddsTheFragment` |
| `Router::url()` with `ext` adds the extension | `testUrlExtKeyAddsTheExtension` |
| `Router::url()` with `'full_base' => true` builds a full URL | `testUrlFullBaseKeyBuildsAFullUrl` |
| `Router::url()` with `'base' => false` leaves out the app's base path | `testUrlFalseBaseKeyLeavesOutTheBase` |
| A `Router::redirect()` target is built by `Router::url()`, so it takes the URL keys | `testRouterRedirectTargetTakesTheUrlKeys` |

### `ControllerActionTest`

Relied on by the default template of a controller method, in the view file index, the view
variable index, the controller action line marker and the controller/view toggle. The dispatch
checks already in `RouteTargetTest` apply here too: a method of the framework's `Controller` is
not an action, and a public method of the app's own base controller is.

| Behavior | Test method | Versions |
|---|---|---|
| A hook the controller overrides, `beforeRender`, is not an action: a request for it is refused rather than rendering `before_render` | `testOverriddenHookIsNotAnAction` | Same. 3, 4, 5, 6: `MissingActionException`. 2: `PrivateActionException` |
| An overridden method that `Controller` takes from a trait, `viewBuilder`, is not an action either | `testOverriddenTraitMethodIsNotAnAction` | 3, 4, 5, 6 |
| A protected method is not an action | `testProtectedMethodIsNotAnAction` | 3, 4, 5, 6. 2 has it in `RouteTargetTest` |
| A protected method of `Controller` that the subclass overrides as public is not an action: `chooseViewClass` on 4, 5 and 6, `_viewPath` on 3 | `testPublicOverrideOfProtectedFrameworkMethodIsNotAnAction` | 3, 4, 5, 6 |
| A public method starting with `_` is an action, and renders the template of its name: `_hidden` renders `_hidden` | `testUnderscorePrefixedPublicMethodIsAnAction` | 3, 4, 5, 6. 2 refuses it, see `RouteTargetTest` |
| The public methods of the framework's `Controller`, traits included, which are the names a public controller method cannot be an action under | `testFrameworkControllerPublicMethodNames` | Same, with a list for each version |
| The methods of the framework's `Controller` that are not public, which a public override cannot be an action under either | `testFrameworkControllerNonPublicMethodNames` | 3, 4, 5, 6, with a list for each version. 6 renames 5's `_templatePath` to `templatePath` |
| Every method of `Controller` that is not public starts with `_`, so the `_` rule already refuses a public override | `testFrameworkControllerNonPublicMethodNamesStartWithAnUnderscore` | 2 |
| A `setTemplate()` in `beforeRender()` replaces the action's template | `testSetTemplateInBeforeRenderReplacesActionTemplate` | 3, 4, 5, 6 |
| A `$this->view` assignment in `beforeRender()` replaces the action's view | `testViewAssignmentInBeforeRenderReplacesActionView` | 2 |
| A `setTemplatePath('Gadgets')` in `beforeFilter()` moves the action's template: `index` renders `Gadgets/index`, never `Gadgets/before_filter` | `testSetTemplatePathInBeforeFilterMovesActionTemplate` | 3, 4, 5, 6 |
| A `render('early')` in `beforeFilter()` renders `early` in place of the action's template | `testRenderInBeforeFilterRendersInsteadOfTheAction`, `testRenderInBeforeFilterRendersInsteadOfTheActionView` | Same. 3 returns the response, 4, 5 and 6 set it as the event's result, 2 only calls `render()` |

### `TableLocatorTest`

Relied on by table locator types, navigation and completion. CakePHP 2 has no table locator, so
"Same" here means 3, 4, 5 and 6. `fetchTable()` does not exist on Cake 3, so its controller and cell
tests are 4, 5 and 6 only.

| Behavior | Test method | Versions |
|---|---|---|
| A `Plugin.Table` alias loads the plugin's table, with an app table of the same name present | `testPluginAliasLoadsPluginTable` | Same |
| A bare alias loads the app's table, with a plugin table of the same name present | `testBareAliasLoadsAppTable` | Same |
| A bare alias of a table only in a plugin is a generic `Table` | `testBareAliasDoesNotReachPluginTable` | Same |
| A bare `fetchTable()` in a plugin controller loads the app's table | `testPluginControllerBareFetchTableLoadsAppTable` | 4, 5, 6 |
| A `Plugin.Table` alias missing from the plugin is a generic `Table`, with no fallback to the app | `testPluginAliasDoesNotFallBackToAppTable` | Same |
| A plugin controller's alias of another plugin loads that plugin's table | `testPluginControllerLoadsOtherPluginTable` | Same |
| A `Vendor/Plugin.Table` alias maps the slash to a namespace separator | `testVendorPrefixedAliasMapsSlashesToNamespace` | Same |
| The last namespace segment of a vendor-prefixed plugin is a generic `Table`, because the plugin part is read as a namespace | `testLastSegmentOfVendorPluginIsGenericTable` | Same |
| A table in an autoloadable plugin that was never loaded still resolves | `testUnloadedPluginTableResolvesByNamespace` | Same |
| A lowercase plugin part in an alias | `testLowercasePluginAliasResolution` | 3: resolves, because the alias is camelized first. 4, 5, 6: a generic `Table` |
| A slash in the table part selects a sub-namespace, with or without a plugin | `testSlashInTableNameSelectsSubNamespace` | Same |
| An alias splits on its first dot only, so further dots give a generic `Table` | `testAliasSplitsOnFirstDotOnly` | Same |
| A `Plugin.Table` table has the short alias and the full registry alias | `testPluginAliasSetsShortAlias` | Same |
| A bare alias and a `Plugin.Table` alias of the same name are cached separately | `testBareAndPluginAliasesAreCachedSeparately` | Same |
| The `className` option accepts plugin notation and keeps the given alias | `testClassNameOptionAcceptsPluginNotation` | Same |
| The `className` option accepts a fully qualified class | `testClassNameOptionAcceptsFullyQualifiedClass` | Same |
| The `className` option wins over a `Plugin.Table` alias | `testClassNameOptionWinsOverAlias` | Same |
| A fully qualified class as the alias loads that class | `testFullyQualifiedAliasLoadsClass` | Same |
| A plugin table uses the plugin's entity | `testPluginTableUsesPluginEntity` | Same |
| A plugin table with no entity uses `Cake\ORM\Entity`, not the app's entity of that name | `testPluginTableDoesNotFallBackToAppEntity` | Same |
| `TableRegistry::get()` with a `Plugin.Table` alias loads the plugin's table | `testStaticRegistryGetLoadsPluginTable` | 3 |
| An alias with an empty plugin part, `.Table`, loads the app's table | `testEmptyPluginSegmentLoadsAppTable` | Same |
| A bare `fetchTable()` in a plugin cell loads the app's table | `testPluginCellBareFetchTableLoadsAppTable` | 4, 5, 6 |
| A plugin cell's `fetchTable()` of another plugin loads that plugin's table | `testPluginCellLoadsOtherPluginTable` | 4, 5, 6 |

### `EntityAccessorTest`

Relied on by entity virtual field types, completion and navigation
([entity-virtual-fields](../../../features/2026/10/entity-virtual-fields.md)). CakePHP 2 has no
entities, so "Same" here means 3, 4, 5 and 6.

| Behavior | Test method | Versions |
|---|---|---|
| `_getFullName()` answers `full_name`, `fullName` and `FullName` | `testGetterAnswersSnakeCamelAndTitleNames` | Same |
| A getter receives the stored value of the same field, or `null` | `testGetterReceivesStoredValueOrNull` | Same |
| A public `_get*` method is an accessor | `testPublicGetterIsFound` | Same |
| A private `_get*` method on an entity extending `Entity` is not | `testPrivateGetterIsNotFound` | Same |
| A private `_get*` method on a parent entity is not | `testPrivateGetterOnParentIsNotFound` | Same |
| A parent entity's protected getter is inherited | `testParentGetterIsInherited` | Same |
| A trait's protected getter is an accessor | `testTraitGetterIsFound` | Same |
| A child's getter overrides the parent's of the same name | `testChildGetterOverridesParent` | Same |
| Accessors on a class that uses `EntityTrait` directly, instead of extending `Entity` | `testGettersOnClassUsingEntityTraitDirectly` | 3, 4: found, its private getter included, because the scope is the class itself. 5, 6: none at all, because the trait's `static::class === self::class` guard resolves to the using class |
| On a child of that class, the parent's protected and private getters are found and the child's private getter is not | `testGettersOnChildOfClassUsingEntityTraitDirectly` | Same |
| `_setNickname()` runs on `$entity->nickname = ...` | `testSetterRunsOnAssignment` | Same |
| The field name is `Inflector::underscore()` of the method suffix: `_getURLSlug` is `u_r_l_slug`, `_getName2` is `name2` | `testGetterNameIsUnderscoredLikeInflector` | Same |
| `getNotAField()` is not an accessor | `testMethodWithoutUnderscoreIsNotAccessor` | Same |
| `$_virtual` is not needed for access; it only adds the field to `toArray()` | `testVirtualPropertyIsNotNeededForAccess` | Same |
| `has()` and `isset()` are true for a getter returning a value | `testHasAndIssetOnAccessorReturningValue` | Same |
| `has()` and `isset()` for a getter returning `null` | `testHasAndIssetOnAccessorReturningNull` | 3, 4: both false. 5, 6: `has()` true because the accessor exists, `isset()` false |

### `EntityAssociationPropertyTest`

Relied on by entity association property types, completion and navigation
([entity-virtual-fields](../../../features/2026/10/entity-virtual-fields.md), step 6). "Same"
means 3, 4, 5 and 6. The tests create `users` and `reviews` tables in the in-memory SQLite
connection, because `getProperty()` reads the source table's schema.

| Behavior | Test method | Versions |
|---|---|---|
| A `belongsTo` property is the singular, underscored alias: `Authors` is `author`, `ReviewAuthors` is `review_author`, `People` is `person` | `testBelongsToPropertyIsSingularUnderscored` | Same |
| A `hasOne` property is the singular, underscored alias | `testHasOnePropertyIsSingularUnderscored` | Same |
| A `hasMany` property is the underscored alias: `ReviewComments` is `review_comments` | `testHasManyPropertyIsUnderscoredAlias` | Same |
| A `belongsToMany` property is the underscored alias | `testBelongsToManyPropertyIsUnderscoredAlias` | Same |
| A `Plugin.Alias` association's property drops the plugin | `testPluginPrefixIsDroppedFromProperty` | Same |
| The `propertyName` option replaces the derived name | `testPropertyNameOptionOverrides` | Same |
| The property's entity is the target table's entity class, so `className` decides it and a plugin target gives the plugin's entity | `testTargetEntityIsTargetTablesEntityClass` | Same |
| A target with no table class gives `Cake\ORM\Entity` | `testTargetWithoutTableClassUsesBaseEntity` | Same |
| A `belongsTo` property holds the target entity, or `null` when nothing matched | `testBelongsToPropertyHoldsTargetEntityOrNull` | Same |
| A `hasOne` property holds the target entity, or `null` when nothing matched | `testHasOnePropertyHoldsTargetEntityOrNull` | Same |
| A `hasMany` property holds an array of target entities, empty when nothing matched | `testHasManyPropertyHoldsArrayOfTargetEntities` | Same |
| An accessor named for an association property receives the association's value | `testAccessorReceivesAssociationValue` | Same |
| A child's `initialize()` replaces its parent's association of the same alias, so only the child's property exists | `testChildInitializeReplacesParentAssociationOfSameAlias` | 3, 4 |
| A query method's association replaces the one of the same alias only once it runs, so either property can exist | `testQueryMethodReplacesAssociationOfSameAliasWhenItRuns` | 3, 4 |
| A child's `initialize()` that does not call its parent's has only its own association of the alias | `testChildInitializeWithoutParentCallSkipsParentAssociation` | 5, 6 |
| Configuring an alias a second time during `initialize()` throws | `testConfiguringAnAliasTwiceInInitializeThrows` | 5, 6 |
| A query method configuring an alias that already exists throws | `testQueryMethodConfiguringAnExistingAliasThrows` | 5, 6 |

### `InflectorTest`

Relied on by the plugin's `Inflector` port and the `camelCaseToUnderscore()`,
`tableToEntityClass()` and `entityToTableClass()` helpers, which derive virtual field names,
association property names and entity and table class names
([entity-virtual-fields](../../../features/2026/10/entity-virtual-fields.md)). "Same" means 3,
4, 5 and 6.

| Behavior | Test method | Versions |
|---|---|---|
| `underscore()` puts an underscore before each capital after the first character and lowercases: `fullName` and `FullName` are `full_name`, `uRLSlug` is `u_r_l_slug`, `name2` stays `name2` | `testUnderscoreOfCamelCaseNames` | Same |
| `singularize()` handles the irregular, special and uncountable plurals: `People` is `Person`, `Movies` is `Movie`, `Categories` is `Category`, `Statuses` is `Status`, `Sheep` stays | `testSingularizeIrregularAndSpecialPlurals` | Same |
| `pluralize()` inverts them | `testPluralizeIrregularAndSpecialSingulars` | Same |
| A table's default entity class is the singularized alias, so `PeopleTable` has `Person` | `testTableEntityClassIsTheSingularizedAlias` | Same |

### `ConfiguredNameTest`

Relied on by completion of the names in the strings that configure components, helpers, models
and associations
([configuration-string-completion](../../../features/2026/12/configuration-string-completion.md)).
"Same" means 3, 4, 5 and 6. CakePHP 2 classes are global, so its tests are separate rows.

| Behavior | Test method | Versions |
|---|---|---|
| `loadComponent('Plugin.Name')` loads the plugin's component under the alias `Name`, with an app component of the same name present | `testPluginComponentLoadsUnderShortAlias` | Same |
| A `Vendor/Plugin.Name` component maps the slash to a namespace separator | `testVendorPrefixedComponentMapsSlashesToNamespace` | Same |
| A bare component name loads the app's component, with a plugin component of the same name present | `testBareComponentNameLoadsAppComponent` | Same |
| A bare component name with no app class loads the framework's component | `testBareComponentNameLoadsCoreComponent` | Same |
| A bare name of a component only in a plugin throws `MissingComponentException` | `testBareComponentNameDoesNotReachPlugin` | Same, and 2 for a class not yet loaded |
| A slash in a component name selects a sub-namespace, and the whole name, slash included, is the alias | `testSlashInComponentNameSelectsSubNamespace` | Same |
| A component's `className` option accepts plugin notation and keeps the given alias | `testComponentClassNameOptionAcceptsPluginNotation` | Same |
| `loadHelper('Plugin.Name')` loads the plugin's helper under the alias `Name`, with an app helper of the same name present | `testPluginHelperLoadsUnderShortAlias` | Same |
| A `Vendor/Plugin.Name` helper maps the slash to a namespace separator | `testVendorPrefixedHelperMapsSlashesToNamespace` | Same |
| A bare helper name loads the app's helper, with a plugin helper of the same name present | `testBareHelperNameLoadsAppHelper` | Same |
| A bare helper name with no app class loads the framework's helper | `testBareHelperNameLoadsCoreHelper` | Same |
| A bare name of a helper only in a plugin throws `MissingHelperException` | `testBareHelperNameDoesNotReachPlugin` | Same, and 2 for a class not yet loaded |
| A slash in a helper name selects a sub-namespace, and the whole name, slash included, is the alias | `testSlashInHelperNameSelectsSubNamespace` | Same |
| A helper's `className` option accepts plugin notation and keeps the given alias | `testHelperClassNameOptionAcceptsPluginNotation` | Same |
| The view builder's helpers array reads plugin notation and the `className` option the same way | `testViewBuilderHelpersReadNamesAndClassNames` | Same. 4 uses `addHelpers()`, as its `setHelpers()` raises a deprecation |
| `belongsTo('Plugin.Name')` targets the plugin's table under the association name `Name` | `testPluginAssociationTargetsPluginTable` | Same |
| A bare association name targets the app's table, with a plugin table of the same name present | `testBareAssociationTargetsAppTable` | Same |
| A bare association name of a table only in a plugin targets a generic `Table` | `testBareAssociationDoesNotReachPluginTable` | Same |
| An association's `className` option accepts plugin notation and keeps the given name as the target's alias | `testAssociationClassNameAcceptsPluginNotation` | Same, and 2 |
| `addAssociations()` reads plugin notation and the `className` option the same way | `testAddAssociationsReadsNamesAndClassNames` | Same |
| `loadModel('Plugin.Name')` loads the plugin's table and sets it as the property `Name` | `testLoadModelAcceptsPluginNotation` | 3, 4, and 2 for a model. 4 raises a deprecation. 5 and 6 have no `loadModel()` |
| A bare `loadModel()` of a table only in a plugin is a generic `Table` | `testBareLoadModelDoesNotReachPluginTable` | 3, 4 |
| `$uses`, `$components` and `$helpers` accept `Plugin.Name` and load the class under the name `Name` | `testPluginNotationInPropertyArrays` | 2 |
| Bare names in `$uses`, `$components` and `$helpers` load the app's classes | `testBareNamesLoadAppClasses` | 2 |
| Bare names in `$components` and `$helpers` load the framework's classes | `testBareNamesLoadCoreClasses` | 2 |
| A bare name of a model only in a plugin is an `AppModel`, with no error | `testBareModelNameDoesNotReachPluginModel` | 2, for a class not yet loaded |
| A bare name reaches a plugin's component, helper or model once something has loaded the class by its plugin name | `testBareNamesReachPluginClassesAlreadyLoaded` | 2 |
| The `className` option of a component and a helper accepts plugin notation and keeps the given alias | `testClassNameOptionAcceptsPluginNotation` | 2 |
| An association property entry `Plugin.Model` targets the plugin's model under the alias `Model` | `testPluginAssociationTargetsPluginModel` | 2 |
| `bindModel()` reads plugin notation and the `className` option the same way | `testBindModelReadsNamesAndClassNames` | 2 |
| A bare association name of a model only in a plugin is an `AppModel` | `testBareAssociationDoesNotReachPluginModel` | 2, for a class not yet loaded |
