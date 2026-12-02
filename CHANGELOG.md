<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# Chocolate CakePHP Changelog

## [Unreleased]

## [1.2.0] - 2026-12-02

### Added
- Complete and type-infer variables passed to elements through the `$this->element($name, $data)` data array (array literal, `compact()`, or a variable holding either) from templates, layouts and nested elements, and variables set with `$this->set()` inside view files
- Support ternary and `match` expressions, and local variables assigned a template name, in `render()`, `setTemplate()`, `setTemplatePath()` and `$this->view` so every possible template is navigable and indexed
- Add a CakePHP version selector to the plugin settings dialog, and a version column to the plugin settings table
- Support `Plugin.Table` aliases and the `className` option in `fetchTable()`, `getTableLocator()->get()` and `TableRegistry::get()`, for return types, navigation and completion
- Resolve helpers configured from CakePHP 3 to 5 controllers, through `viewBuilder()` and CakePHP 3's `$helpers` property, in the templates and elements they render, in cells those call, and in layouts, and helpers configured from cells in their own templates
- Type, complete and navigate entity virtual fields from their `_get` and `_set` accessors, and the properties an entity gets from its table's associations, on CakePHP 3 to 5, and stop the magic property warning on them
- Complete and navigate the `controller`, `action`, `plugin` and `prefix` keys of route target arrays in `connect()`, the HTTP verb methods, `redirect()` and `resources()` on a route builder, following the enclosing `scope()`, `prefix()` and `plugin()` closures, and in `Router::url()`, `$this->Html->link()`, `$this->Form->postLink()`, `$this->Form->create()`'s `url` option, `$this->Url->build()` and `$this->redirect()`, following the enclosing controller or the template's rendering controllers, on CakePHP 3 to 5
- Add a CakePHP version setting, used when composer.json does not give one, and show the detected version in the settings dialog
- Support view cells on CakePHP 3 to 5: complete and navigate cell names in `$this->cell()`, navigate between a cell's actions and their templates, and complete and type-infer the cell's view variables in its templates
- Resolve components, tables, helpers and associations from the code that configures them, such as `loadComponent()`, `$helpers` and `belongsTo()`, and CakePHP 2's `$components`, `$uses`, `$helpers` and association properties, including `className` aliases, for types, completion and navigation
- Complete and navigate association paths in `contain()`, `matching()`, `notMatching()`, `innerJoinWith()` and `leftJoinWith()`, following the associations each table configures
- Navigate between layouts and the controllers and templates that name them, with "Go to related" and the cake icon in the editor toolbar
- Add a cake icon to stylesheets, scripts and images under a webroot, and a "Go to related" entry, for going to the `css()`, `script()` and `image()` calls that include them
- Complete the keys of route target arrays, including special keys such as `_name`, `_ext`, `?` and `#`
- Complete and navigate route targets on CakePHP 2, with a routing prefixes setting that shows the prefixes detected from the app's configuration
- Add gutter icons to `$this->element()` and `$this->render()` calls in templates, elements and layouts, for going to the file or creating it when it is missing, and Ctrl+B on `render()` in view files

### Changed
- Keep the view variables and related items of app and plugin classes with the same name apart, following how CakePHP falls back from a plugin to the app, and support templates in the app's plugin override directory
- If both CakePHP 2 and CakePHP 3+ are enabled, check the version column in the plugin settings: an existing CakePHP 2 plugin with no namespace outside the CakePHP 2 app directory is treated as CakePHP 3+ until you select CakePHP 2 for it
- A table locator alias without a plugin prefix now navigates only to the app's table, as CakePHP loads it, and completion inserts the `Plugin.Table` alias for plugin tables
- Add a composer.json setting, defaulting to `composer.json`, naming the file CakePHP is detected from. Plugin and theme paths are relative to the directory containing it, so a copy of a configured plugin elsewhere in the project, such as in another package's `vendor` directory, is no longer taken for it. If your app is in a subdirectory of the project and you entered plugin paths relative to that subdirectory, point the setting at its composer.json
- One "Auto-detect CakePHP from composer.json" checkbox, beside the composer.json setting, replaces the separate CakePHP 2 and CakePHP 3+ auto-detect checkboxes. It takes the CakePHP 3+ checkbox's saved value, so a project that had only CakePHP 2 auto-detection turned off detects CakePHP 2 again; use force enable or turn auto-detection off
- Auto-detection reads the `cakephp/cakephp` version constraint in composer.json, so an app requiring CakePHP 2 through composer is detected as CakePHP 2 instead of CakePHP 3+

### Fixed
- Label an implicitly rendered controller action with its method name in "Go to related" from a template
- Link and navigate to the underscored template CakePHP renders for a camelCase name in `render()`, `setTemplate()`, `$this->view` and a cell's `render()`, and for a camelCase action on CakePHP 2, while keeping names with a slash as written
- Navigate from the templates, layouts and elements of a configured CakePHP 2 plugin outside the app directory, such as one under `plugins/` or loaded from an explicit path, and complete its view variables and helpers
- Stop CakePHP's own `__get()` return type from diluting the type and completions of components, tables, models and helpers
- Fix element references and CakePHP 2 controllers being missed depending on which directories existed when a file was indexed
- An element named without a plugin prefix now navigates to the element of the plugin rendering the view, or the app's, as CakePHP resolves it, instead of to every plugin's element of that name, and a plugin's views now reach the app's elements
- Stop indexing the PHP files of projects where the plugin is not enabled
- Keep the detected CakePHP settings while composer.json is mid-edit or has a syntax error, instead of losing what follows the error

## [1.1.0] - 2026-04-09

### Added
- Add "Go to Related Symbol" navigation between views, controllers, and elements
- Add autocompletion and go-to-declaration for table names in `contain()` method calls
- Add plugin name column to plugin settings table
- Add duplicate plugin name validation in plugin settings dialog
- Add path resolution hints to Plugins/Themes settings UI

### Fixed
- Fix CakePHP 2 themed view to controller navigation
- Fix "Create View File" popup showing "Nothing to show" in remote development
- Fix duplicate menu items in remote development
- Fix plugin template filtering to prevent prefix collisions
- Fix plugin path resolution for assets, elements, and templates

## [1.0.1] - 2026-01-16

### Added
- Add automatic index rebuild when plugin settings change

### Fixed
- Fix plugin name
- Fix nested app directory path resolution for CakePHP 2 and 3+

### Changed
- Expand plugin compatibility back to PhpStorm / IntelliJ Ultimate 2023.2

## [1.0.0] - 2025-10-31

### Added
- Add ability to navigate to table from `fetchTable()` calls
- Add autocompletion for tables for `fetchTable()` calls
- Add ability to navigate from `TableLocator::get()` to table classes
- Add autocompletion for `TableRegistry::get()` and `TableRegistry::getTableLocator()->get()`
- Add autocompletion and type hints for view variables in templates
- Add support for navigating to and from data views (JSON/XML)
- Add support for navigating / autocompletion from asset helper methods to asset files
- Add auto-detection of CakePHP version and configuration from composer.json
- Add auto-detection of app namespace from AppController
- Add support for configuring theme paths in plugin settings
- Add support for controllers nested not at the top-level for various features
- Add support for implicit render in controllers
- Add support for `ViewBuilder()->setTemplate()` and `ViewBuilder()->setTemplatePath()` in CakePHP 3+ controllers
- Add support for `$this->view` field assignment in CakePHP 2 controllers

### Changed
- Change default keyboard shortcut for toggling between controller and view,
which was broken on Windows/Linux to
to `Ctrl-Alt-Shift-Home` (Windows/Linux) and on macOS from `Cmd-Option-Up` to `Ctrl-Cmd-Shift-Up` (Mac) to avoid conflicts
- Rename toggle action from "Toggle between controller and view" to more descriptive name
- Improve handling of nested elements in templates
- Improve flexibility when handling plugin and theme template paths

### Fixed
- Fix view variable type hints in JSON/XML data views
- Fix Cake icon appearing in inappropriate file contexts
- Fix auto-detection settings not saving properly for new projects
- Fix plugin running during IDE indexing (dumb mode)

## [0.9.2] - 2024-11-07

### Fixed
- Fix exception thrown during indexing

## [0.9.1] - 2024-06-19

### Fixed
- Fix navigation between controller and view when path contains a slash

## [0.9.0] - 2024-05-17

### Added
- Add ability to create new view files from the controller
- Show pop-up menu in controller when multiple view files could be associated
- Add support for data views (JSON or XML by default)
- Add floating Cake icon in views for navigating back to the controller
- Add shortcut `Ctrl-Alt-Up` / `Cmd-Option-Up` for navigating from view back to controller
- Add configuration for adding additional data views types (e.g RSS, CSV etc)
- Add support for navigating to custom finders in `find` methods on tables
- Added support for autocompleting tables in CakePHP 3-5
- Add autocompletion for other ViewHelpers in ViewHelpers

### Changed
- Diabled CakePHP 2 support by default

### Removed
- Remove autocomplete for app namespace in settings

### Fixed
- Remove nested completion on components in controllers

## [0.8.3] - 2023-11-11

### Changed
- Fix problems with setting namespace field in the main config UI form

## [0.8.2] - 2022-05-29

### Changed
- Fix problem with completion models and components from controllers

## [0.8.1] - 2022-04-26

### Changed
- Update for PhpStorm 2022.1
- Map from camel-cased action names to underscored names for view files
- Fix handling of extension between CakePHP 3 and CakePHP 4.

## [0.8.0] - 2022-03-11

### Added
- Add completion for nested Cake 2 models
- Add completion for first argument of `find()` in Cake2 models

### Changed
- Fix warning when upgrading plugin to PhpStorm 2021.3.2
- Update build system to make upgrading plugin easier and improve QA
- Remove deprecated API usages

## [0.7.0] - 2021-08-09

### Added
- Add more support for Cake 4
- Add ClassRegistry::init() navigation to models
- Port to newer version of PhpStorm
- Fix bugs in plugin handling so it works now
- Add basic cake4 support

## [0.6.3] - 2020-12-17

### Changed
- Fix some problems with PhpStorm 2020.3

## [0.6.2] - 2020-05-04

### Changed
- Fix exception saving settings
- Revert some plugin UI changes that aren't ready yet

## [0.6.1] - 2020-05-02

### Changed
- Fix a bug in plugin.xml that caused plugin to be 
incompatible with IntellIJ Ultimate/PhpStorm 2020+.

## [0.6.0] - 2020-04-18

### Added
- Added plugin support for CakePHP 3
- Made Cake 2 and Cake 3 support individually toggleable per project.

## [0.5.0] - 2019-12-16

### Changed
- Fix failures related to settings changed interface on PhpStorm 2019.3
- Fix gutter cake icon to load view on cake2
- Fix line marker interface to not be so slow

## [0.4.0] - 2019-02-22

### Added
- Add support for view helpers and component in Cake 3

## [0.3.0] - 2018-09-01

### Added
- Add ControllerCompletionContributor that suggests models and components when you 
type `$this->` inside a controllers and adds models and components to the `$uses` 
and `$components` variables if a completion suggestion is accepted.
- Add a typeProvider for other view helpers when inside a view helper (still 
need to add a completion contributor for this to suggest the view helpers).
- Add a `ViewHelperCompletionContributor` for completing view helpers inside views

## [0.2.0] - 2017-11-05

### Added
- Fix navigation for projects with symlinks outside of project root
- Enable navigation/autocomplete for view helpers
- Better implementation of typeProvider3 interface that supports completion 
on values returned from dynamic properties

## [0.1.0] - 2017-09-04

### Added
- Initial release supporting CakePHP 2

[Unreleased]: https://github.com/dmeybohm/chocolate-cakephp/compare/v1.1.0...HEAD
[1.1.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v1.0.1...v1.1.0
[1.0.1]: https://github.com/dmeybohm/chocolate-cakephp/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.9.2...v1.0.0
[0.9.2]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.8.3...v0.9.0
[0.8.3]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.8.2...v0.8.3
[0.8.2]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.8.1...v0.8.2
[0.8.1]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.8.0...v0.8.1
[0.8.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.6.3...v0.7.0
[0.6.3]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.6.2...v0.6.3
[0.6.2]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.6.1...v0.6.2
[0.6.1]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.6.0...v0.6.1
[0.6.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/dmeybohm/chocolate-cakephp/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/dmeybohm/chocolate-cakephp/commits/v0.1.0
