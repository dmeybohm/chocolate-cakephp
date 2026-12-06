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
