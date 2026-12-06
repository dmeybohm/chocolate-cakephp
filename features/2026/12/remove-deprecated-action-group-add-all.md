# Remove the deprecated `DefaultActionGroup.addAll(ActionGroup)` call

The plugin verifier reports one deprecated API usage for 1.2.0 against PS-262:
`DefaultActionGroup.addAll(ActionGroup)`, called in
`NavigateToViewPopupHandler.createActionGroup()`. It is called when a gutter icon has its own
create actions, such as "Create Cell...", to put them above the view file actions in one popup.

## Plan

The deprecated method only does `addAll(group.getChildren(null))`, as its bytecode in the pinned
2023.2 platform shows. The group passed is the `DefaultActionGroup` that
`createViewActionPopupFromAllViewPaths` builds, so pass its children to the `vararg AnAction`
overload through `childActionsOrStubs`. That keeps the separators and the order, and exists in
every supported platform, from 232 on.

The verifier also reports two usages of the experimental `VFilePropertyChangeEvent.isRename()`
against IU-243, in `PhpFilesModificationTracker.affectsPhpFile` and
`CakePhpFilesModificationTracker.affectsTarget`. `isRename()` is true when the changed property
is the name and the event is not a forced reload, which the platform sends as a rename to the
same name. Compare `propertyName` to `VirtualFile.PROP_NAME` instead. Both callers check the
file's current name before the new one, so a forced reload gives the same answer either way.

## Implementation Progress

### Session #1

- Replaced `addAll(viewActions)` with `addAll(*viewActions.childActionsOrStubs)`.

### Session #2

- Replaced both `e.isRename` checks with `e.propertyName == VirtualFile.PROP_NAME`.
- `SettingsTest`, which renames a file to `composer.json`, and the cake5
  `TableLocatorPluginNotationTest` pass.

### Session #3

Also on this branch, cancel superseded CI runs. Pushing a new commit to a pull request started
a new Build run while the run for the previous commit carried on, holding runners the new run
then waited for.

- Added a `concurrency` block to `.github/workflows/build.yml`. The group is the workflow name
  and `github.ref`, which is `refs/pull/N/merge` for a pull request, so each pull request has
  its own group.
- `cancel-in-progress` is true only for `pull_request` events. Runs on `main` are left to
  finish, so every merge keeps its own result.
- `run-ui-tests.yml` only runs when started by hand, so it is left alone.
