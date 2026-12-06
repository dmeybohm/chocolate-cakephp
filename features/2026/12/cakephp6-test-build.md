# Add CakePHP 6 to the test build

Run the Kotlin tests and the assumption tests against CakePHP 6 source, as they run against
2, 3, 4 and 5. This follows `cakephp6-forward-compat.md`, which made the plugin read version 6
as "5 and later" but could not check the framework itself: no CakePHP 6 source was in the build.

## Is it possible?

Yes, with a commit pin rather than a release pin.

As of 2026-12-06 CakePHP 6 has no tag of any kind, not even an alpha: `git ls-remote --tags`
gives nothing under `6*`, and Packagist offers only `6.x-dev`. The `6.x` branch is active
(`VERSION.txt` says `6.0.0-dev`) and was at `9328d551ab3848c554788be61ddcd1b6c52ff136` when this
was written.

What was checked against that commit:

- `https://codeload.github.com/cakephp/cakephp/zip/<commit>` serves the tree. Two downloads gave
  the same SHA-256, `ab4f3a9b04177f64b3c78d36406364294abe972b2a9909c9d2e9548ec2f265a4`, so the
  checksum pin in `FetchCakePhpVendor` works for a commit as it does for a tag.
- The archive has the same layout as 5.x, with the framework in `src/`. Its root directory is
  `cakephp-<commit>`, where a tag's is `cakephp-<version>`.
- It requires PHP `>=8.5`, `phpunit/phpunit: ^13.0`, and `cakephp/chronos: 4.x-dev`. The
  assumption tests need a PHP 8.5 image, and Composer needs `minimum-stability: dev` to resolve
  chronos.
- Every `\Cake\...` class named in `src/main` still has its file, except `\Cake\ORM\Query`,
  which 6.x removes. `Strings.kt` and `TableLocatorTypeProvider.kt` name it for CakePHP 3 and 4
  beside `\Cake\ORM\Query\SelectQuery`, so nothing should depend on it on 6, but the tests
  should show that.

Differences between 5.4.3 and that commit, in the directories the plugin reads, that later work
may care about:

| Change | Where |
|---|---|
| Removed | `ORM/Query.php`, `View/Widget/FileWidget.php`, `Controller/Exception/SecurityException.php`, `Controller/Exception/AuthSecurityException.php` |
| Added | `Routing/Attribute/*` (`Route`, `Get`, `Post`, `Prefix`, `Scope`, `Resource`, ...) and `Routing/AttributeRouteConnector.php` |
| Added | `View/functions.php`, `View/HtmlString.php`, `View/HtmlStringable.php`, `View/Helper/TreeHelper.php` |

Attribute routes are a new way to declare a route target, which the plugin's route support does
not read. That is a feature of its own and is not part of this work.

## Constraints of a commit pin

- The pin is a moving pre-release. Each bump can change behaviour, so a failing test after a
  bump is a change in CakePHP 6 to review, as the README says of any pin move.
- GitHub does not promise byte-stable archives. That is already true of the tag archives the
  other versions use. A mismatch fails the build with the actual checksum in the message.
- When 6.0.0 (or an RC) is tagged, the pin becomes an ordinary release pin and the commit
  support can stay unused or be removed.

## Plan

### 1. Gradle

- `CakeRelease` gets an optional `commit`. When set, `FetchCakePhpVendor` downloads
  `zip/<commit>`, caches it as `cakephp-<commit>.zip`, and strips `cakephp-<commit>/` rather
  than `cakephp-<version>/`. `version` stays as the display name, `6.0.0-dev`.
- Add `6 to CakeRelease("6.0.0-dev", "<sha256>", commit = "<commit>")` to `cakeReleases`. The
  `fetchCake6Vendor` task, the `chocolateCakePHP.vendor.cake6` property and `-PtestCake=6`
  follow from the map.

### 2. Kotlin tests

- `src/test/fixtures/cake6` and `cake6_nested`, copied from the cake5 fixtures, with
  `composer.json` requiring `^6.0` and the source directory named `src6`.
- `test/cake6/Cake6BaseTestCase`, as `Cake5BaseTestCase` with `cakeMajorVersion = 6`.
  `RealCakeVendorProjectDescriptor` already takes any major.
- Move `cake5/CakeSixForwardCompatTest` to the `cake6` package, on the cake6 fixture, so it no
  longer rewrites the cake5 `composer.json`.
- Copy every cake5 test file to the `cake6` package, so that cake6 has its own copy of each as
  the other versions do. Each copy extends `Cake6BaseTestCase` and names the `cake6` fixtures
  and `src6`. A fixture file a test needs is duplicated under `cake6`, never shared with cake5.
- Edit a copy where CakePHP 6 differs, such as a test that names a class 6.x removed, and
  record each such edit in the implementation progress below, since it is a difference the
  plugin may need to follow.
- Port in two groups, to find framework breakage early. First the tests that resolve types
  through the framework source: `FetchTableTest`, `GetTableLocatorTest`,
  `LocatorAwareTraitTest`, `StaticTableRegistryGetTableLocatorTest`, `AssociatedTableTest`,
  `CustomFinderTest`, `ConfiguredHelperTest`, `ConfiguredComponentTest`, `CellCompletionTest`,
  `ViewVariableTest`, `FrameworkNotIndexedControllerHelperTest`. Then the rest.

### 3. Assumption tests

- `src/test/php/images/php85/Containerfile`, as `php83` on `php:8.5-cli`.
- `src/test/php/cake6`, copied from `cake5`, requiring `"cakephp/cakephp": "6.x-dev#<commit>"`
  with `minimum-stability: dev` and `prefer-stable: true`, and PHPUnit `^13.0`.
- Regenerate `cake6/composer.lock` with `composer update` in the `php85` image and commit it.
  The copied lockfile pins CakePHP 5.4.3 and its dependencies, and the runner installs with
  `composer install`, which would fail against the changed `composer.json` before any test ran.
- Update the copied `FrameworkVersionTest`, which asserts `5.4.3`. `Configure::version()` on
  the 6.x branch gives `6.0.0-dev` whatever the commit, so assert that, and assert the pinned
  commit with `Composer\InstalledVersions::getReference('cakephp/cakephp')`. Do this before
  the run below, so that every remaining failure is a framework behaviour.
- `scripts/run-cakephp-assumption-tests.sh`: add 6 to `ALL_VERSIONS`, `parse_versions`,
  `image_name_for` and the usage text. `check-pins` compares the commit for a release that has
  one, and the version otherwise.
- Run the copied tests. Each one that fails is a behaviour CakePHP 6 changed: record it in the
  catalogue's "Versions" column and here, and decide whether the plugin needs to follow.
  The catalogue's "Same" then means all five versions.

Still to verify when this step starts: that `cakephp/plugin-installer: ^2.0` installs with
CakePHP 6, and that the `php:8.5-cli` image builds with `intl`.

### 4. CI and docs

- `.github/workflows/build.yml`: add 6 to the test matrix. The assumptions job and the pin
  check pick it up from the script.
- `AGENTS.md` and `src/test/php/README.md`: name `cake6` beside the other versions, and say how
  to move a commit pin.

### Order

Step 1 with `Cake6BaseTestCase` and one ported test first, to prove the library attaches and
indexes. Then step 3, since the assumption tests say what changed in the framework before the
Kotlin tests are ported against it. Then the rest of step 2, then step 4.

## Decisions

- cake6 gets a full copy of the cake5 tests and fixtures now, while CakePHP 6 is unreleased,
  rather than a subset until a release is tagged (decided 2026-12-06).

## Open decisions

- How often to move the pin before 6.0.0 is tagged.

## Implementation Progress

### Session #1

All four steps are done. The Kotlin tests and the assumption tests run against CakePHP 6 at
commit `9328d551ab3848c554788be61ddcd1b6c52ff136`, and pass: 953 Kotlin tests in 67 classes
under `-PtestCake=6`, and 295 assumption tests.

- Gradle: `CakeRelease` takes an optional `commit`, which `FetchCakePhpVendor` downloads and
  caches by in place of the tag. The checksum from the plan matched.
- `check-pins` reads the `CakeRelease` entry as a whole, since the cake6 one spans several
  lines, and compares its `commit` with the part of the composer constraint after `#`.
- Both things left to verify hold: `php:8.5-cli` builds with `intl`, and
  `cakephp/plugin-installer: ^2.0` installs with CakePHP 6 and records the `acme/installed`
  package.
- `CakeSixForwardCompatTest` moved to the `cake6` package and no longer rewrites
  `composer.json`, since the cake6 fixture requires `^6.0`.

#### Where the cake6 copies differ from cake5

Assumption tests:

| Change | Why | Plugin |
|---|---|---|
| `config/routes.php` passes the params array of `scope()` and `plugin()` after the callback | 6.x types the second argument of `scope()`, `prefix()` and `plugin()` as `Closure`, with the params array third. The 5.x order is a `TypeError` | Does not follow: `routeScopeOf` reads the params only from the second argument, so a 6.x `scope('/x', fn, ['prefix' => 'Admin'])` gives no prefix or plugin. Pinned by the new `testScopeParamsBeforeTheCallbackAreRejected` |
| `testFrameworkControllerNonPublicMethodNames` lists `templatePath` where 5 has `_templatePath` | 6.x renames the protected method | Does not follow: `controllerMethodNames` in `CakeActions.kt` has `_templatePath` only, so a public `templatePath()` in an app controller is offered as an action, which CakePHP 6 refuses |
| `ActionsController::beforeFilter()` and `beforeRender()` declare `: void` | 6.x declares the return type on the hooks, so the untyped override is a fatal error | Nothing to follow |
| `RouteTargetTest` reads `$this->response` rather than `$this->_response` | 6.x renames the property of `IntegrationTestTrait` | Test harness only |
| `FrameworkVersionTest` asserts `6.0.0-dev` and the pinned commit | As planned | Test harness only |

Every other copied assumption test passes unchanged, so each catalogue row that named 5 now
names 6 as well, and "Same" means all five versions.

Kotlin tests:

- `AutoDetectionGatingTest` and `NestedAppDirectoryTest` set `cakeMajorVersion = 6`, and the
  former's `composer.json` requires `^6.0`.
- `RouteTargetModelTest`'s nested prefix test passes the `prefix()` params after the callback,
  as 6.x does. It passes, since the prefix name is the first argument. The scope params test
  still writes the 5.x order: in the 6.x order it would fail, for the `routeScopeOf` gap above.
- Test names and comments that said CakePHP 5 say 6.

No test names `\Cake\ORM\Query`, and nothing failed for its removal.

#### Follow-up

The two "Does not follow" rows are plugin changes, made in session 2.

### Session #2

- `controllerMethodNames` in `CakeActions.kt` has `templatePath`, so a public override is a hook
  rather than an action. The list is a union across 3 to 6, as it already was for `loadModel`
  and `_viewPath`, so a public `templatePath()` is a hook on 3 to 5 as well. Tested by the cake6
  `ControllerActionMethodTest`.
- A review pointed out that on 3 to 5 a public `templatePath()` is an action, which now loses
  its navigation. Decided to keep the shared list (2026-12-06): the view file and view variable
  indexes filter actions through it, and an index can't depend on the project's CakePHP
  version. The list already makes the same trade for `loadModel`, `setAction` and
  `chooseViewClass`. A version-aware filter would need the indexes to store every public method
  and filter by version at query time, which is a change of its own. The comment on
  `controllerMethodNames` says why the list holds every version's names.
- `routeScopeOf` takes the params from whichever of the second and third arguments is an array
  literal: the second up to 5, the third on 6. The other order is a `TypeError` on each, so this
  needs no version check. The cake6 `RouteTargetModelTest` scope params test now writes the 6.x
  order.
- CI no longer uploads the Kover report to Codecov, which often failed with 429.
