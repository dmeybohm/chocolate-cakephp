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

The two experimental `VFilePropertyChangeEvent.isRename()` usages the verifier also reports
against IU-243 are not part of this change.

## Implementation Progress

### Session #1

- Replaced `addAll(viewActions)` with `addAll(*viewActions.childActionsOrStubs)`.
