# Treat CakePHP 6 as CakePHP 5 and later

A CakePHP 6 release should get the plugin's CakePHP 5 behaviour, so every check that
singles out version 5 should read as "5 and later".

## Audit

Every place in `src/main` that reads the major version, and what a project that requires
`cakephp/cakephp: ^6.0` gets from it:

| Where | Check | Version 6 |
|---|---|---|
| `Settings.kt`, `CakePhpAutoDetector` | `cake3OrLaterPresent` when a major is `>= 3`, `cake3OrLaterMajorVersion` takes the composer major when `>= 3` | Detected as CakePHP 3+, major version 6 |
| `cake/CakeRoutes.kt` `resolveInScope` | `'prefix' => false` rejected when `>= 5` | Rejected, as on 5 |
| `cake/CakeRoutes.kt` prefix namespace path | Prefix read as written when `>= 5`, camelized per segment before | As written, as on 5 |
| `routing/CakeThreeRouteRules.kt` `urlKeys` | `_https` and `_path` when `>= 4`, `_ssl` when `<= 4` | `_https` and `_path`, no `_ssl`, as on 5 |
| `Strings.kt` `underscoreToCamelCaseViewFile` | `> 2` | As on 3, 4 and 5 |
| `ConfigForm.java` version combo box | Offers 3, 4 and 5 | 6 cannot be picked by hand |

There are no `== 5`, `when (version)` or range checks. Template directories are found by
their layout (`templates/` or `src/Template`), not by version. The `v1`/`v2`/`v3` tags in
`AssociatedTableTypeProvider` are signature formats, not CakePHP versions.

A pre-release constraint such as `^6.0@RC` or `6.x-dev` gives no specific major, so the
configured version is used, which defaults to 5. That is the same for every version and gives
5+ behaviour here.

What the audit cannot cover is whether CakePHP 6 renames or removes the framework classes and
methods the plugin depends on, such as the `SelectQuery` names in `Strings.kt` or the base
classes in `Classes.kt`. That needs assumption tests against a pinned 6.x release once one
exists.

## Plan

- Offer 6 in the CakePHP version combo box in the settings, for a project whose composer.json
  does not give a version.
- Pin the behaviour with tests:
  - `ComposerJsonTest`: `^6.0` and `~6.1` give major version 6.
  - `cake5/CakeSixForwardCompatTest`: a cake5 fixture whose composer.json requires `^6.0` is
    detected as major version 6 and gets the CakePHP 5 behaviour of each check above.

No assumption tests: no CakePHP 6 release exists to run them against, and the tests here pin
the plugin's own reading of the version, not framework behaviour.

## Implementation Progress

### Session #1

- The audit found no check that a CakePHP 6 project would fail: all of them already compare with
  `>=` or `<=`, so 6 gets the behaviour of 5.
- Added 6 to the version combo box in `ConfigForm.java`.
- `ComposerJsonTest` pins `^6.0`, `~6.1` and `^5.0 || ^6.0` as major version 6.
- `cake5/CakeSixForwardCompatTest` rewrites the cake5 fixture's composer.json to require `^6.0`
  and checks the detected version, the rejected `'prefix' => false`, the prefix read as
  written, and the URL keys. All pass.
