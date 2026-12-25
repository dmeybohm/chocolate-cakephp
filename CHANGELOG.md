<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# Chocolate CakePHP Changelog

## [Unreleased]

## [1.2.0] - 2026-12-06

### Added
- Complete and type-infer variables passed to elements through `$this->element()`'s data array, and variables set with `$this->set()` inside view files
- Follow ternary and `match` expressions, and local variables holding a template name, in `render()`, `setTemplate()`, `setTemplatePath()` and `$this->view`
- Add a CakePHP version setting for the app and for each configured plugin, and show the detected version in the settings dialog
- Treat CakePHP 6 as CakePHP 5, and offer it in the CakePHP version setting
- Support `Plugin.Table` aliases and the `className` option in `fetchTable()`, `getTableLocator()->get()` and `TableRegistry::get()`
- Resolve helpers configured in controllers and cells in the templates, elements and layouts they render, on CakePHP 3 to 5
- Type, complete and navigate entity virtual fields and association properties on CakePHP 3 to 5
- Complete and navigate route target arrays and their keys in route definitions, `Router::url()`, `redirect()` and the link, form and URL helpers
- Support view cells on CakePHP 3 to 5: complete and navigate cell names and their actions in `$this->cell()`, navigate between a cell's actions and templates, and complete the cell's view variables in its templates
- Complete the keys of `$this->cell()`'s data array with the cell action's parameters on CakePHP 5
- Offer to create a missing cell's class, action and templates from a popup on `$this->cell()` calls, and report a missing cell action with a quick fix that adds it
- Resolve components, tables, helpers and associations from the code that configures them, including `className` aliases
- Complete and navigate association paths in `contain()`, `matching()` and the other association query methods
- Navigate between layouts and the controllers and templates that name them
- Navigate from stylesheets, scripts and images under a webroot to the `css()`, `script()` and `image()` calls that include them
- Add gutter icons to `$this->element()`, `$this->render()` and `$this->cell()` calls in view files, for going to the file or creating it when it is missing
- Navigate from the helper names in `viewBuilder()->addHelper()`, `addHelpers()` and `setHelpers()` calls to the helper classes
- Complete the names of components, helpers, tables, models and associations in the strings that configure them, such as `loadComponent()`, `$helpers`, `belongsTo()` and `$uses`, and their `className` options
- Navigate from the names in CakePHP 2 association properties, `bindModel()` and `addAssociations()` to their classes
- Report `element()`, `render()`, `setTemplate()` and `$this->view` calls naming a view file that does not exist, with a quick fix that creates it
- Navigate from the template names in a cell class to the templates
- Give navigation, gutter icons and missing file warnings to template and element names built from a variable whose values are known, as in `element("cards/$type")` or `element('cards/' . $type)`

### Changed
- Keep app and plugin classes with the same name apart, following how CakePHP falls back from a plugin to the app
- A table alias without a plugin prefix now navigates only to the app's table, and completion inserts the `Plugin.Table` alias for plugin tables
- Add a composer.json setting naming the file CakePHP is detected from. Plugin and theme paths are now relative to its directory, so point it at your app's composer.json if the app is in a subdirectory of the project
- One "Auto-detect CakePHP from composer.json" checkbox replaces the separate CakePHP 2 and CakePHP 3+ checkboxes, and takes the CakePHP 3+ checkbox's saved value
- Auto-detection reads the `cakephp/cakephp` version constraint, so an app requiring CakePHP 2 through composer is detected as CakePHP 2
- If both CakePHP 2 and CakePHP 3+ are enabled, check the version of each plugin in the settings: a CakePHP 2 plugin outside the app directory is treated as CakePHP 3+ until you select CakePHP 2 for it

### Fixed
- Navigate to the underscored template CakePHP renders for a camelCase template or action name
- Support CakePHP 2 plugins outside the app directory
- Resolve an element named without a plugin prefix to the rendering plugin's element or the app's, instead of every plugin's
- Stop CakePHP's own `__get()` return type from diluting the types and completions of components, tables, models and helpers
- Fix element references and CakePHP 2 controllers sometimes being missed by indexing
- Stop indexing the PHP files of projects where the plugin is not enabled
- Keep the detected CakePHP settings while composer.json has a syntax error
- Label an implicitly rendered action with its method name in "Go to related"
- Default to the last `setTemplatePath()` and `setTemplate()` of a method for its templates
- Stop reading a template name, view variable or configured member written as an interpolated string, such as `"cards/$type"`, by a fragment of its text
- Find a plugin controller's templates in the app and its override directory, and stop offering an unrelated plugin's template beside the app's
- Rebuild the indexes when the detected CakePHP version, namespace or app directory changes
- Find a template name with a plugin prefix, such as `render('Blog.other')`, where CakePHP renders it from, in the controller's gutter icons, goto declaration and the links from the plugin's template
- Find a template name with a slash in a plugin's controller, such as `render('Sub/view')`, from the plugin's templates directory
- Find the data view templates, such as those in `json/`, of a template name with a slash, and link them back to the controller
- Go to a template's data views from its name in a controller
- Link a template named with `..`, `.` or a double slash, such as `render('../Gadgets/view_all')`, back to the code that names it
- Look for a CakePHP 2 action's templates under the directory it sets with `$this->viewPath`
- Look for a CakePHP 3 action's templates under the directory it sets with `viewBuilder()->templatePath()`
- Update the undefined variable warnings of a view file as the code that sets its variables is edited, before it is saved
- Look for a template that a view file or an element renders, as with `$this->render('other')`, under the template path of the controller rendering it
- Link a template that a view file renders back to that view file, its controllers and its view variables wherever the view file is, such as in another controller's directory
- Link a template named by the condition of a short ternary, as in `render($name ?: 'index')`, back to the code that names it
- Create the missing view file from a name assigned to the variable a short ternary tests, as in `$name = 'index'; $this->render($name ?: 'other');`
- Stop looking for a controller's templates in the other version's templates directory when both CakePHP 2 and CakePHP 3+ are enabled
- Stop offering a component twice in a controller's completion when the controller declares it as a field, or an interface it implements declares it with `@property`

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
