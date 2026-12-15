# Normalize the paths of the view file index

## Goal

Link a template back to the code that names it when the name has `..`, `.` or a double slash, as in
`setTemplate('../Gadgets/view_all')`.

## What CakePHP does

It joins the name to the template path and lets the file system resolve it. From `_checkFilePath()`
on 3 to 6, a path with `..` is allowed as long as the file is within a templates directory. On 2 a
name that starts with a dot and has a slash loses its first three characters and is looked for from
the templates root, so `'../Gadgets/view_all'` is `Gadgets/view_all` whatever the template path is.
None of this is pinned yet.

## What the plugin does

- **The index** keys a name as written. `setTemplate('../Gadgets/view_all')` in `Widgets` is
  `Widgets/../Gadgets/view_all`, and the template's own key is `Gadgets/view_all`, so the template
  has no link back and gets no view variables from there.
- **Double slashes** are dropped by `joinViewPath` when a template path is joined to a name.
  `setTemplate('Sub//viewAll')` with no path set keeps them.
- **The lookup of files**, for the marker and goto, splits the path and follows `..` from directory
  to directory (`findRelativeFile`), so it should find the file. No test covers it.

## Plan

### 1. Assumption tests

- `'../Gadgets/view_all'` from `render()`, `setTemplate()` and an `element()`, on each version it
  applies to.
- The same under a nested template path, where 2 differs.
- A name whose `..` leaves the templates directory fails.
- `'Sub//viewAll'` renders `Sub/viewAll`.

### 2. The keys

Resolve `.`, `..` and empty parts in `addViewReference` (`ViewFileDataIndexer`), where every key is
stored. That covers `render()`, `setTemplate()`, `$this->view`, `element()` and layouts. A key whose
`..` goes above the templates directory is not recorded.

`ViewVariableIndex` keys element data by name as well, so check whether it needs the same.

`ViewFileIndex` bumps its version.

Only the finished key is resolved. CakePHP compares the template path with the controller's name as
written (`features/2026/12/plugin-prefixed-controller-templates.md`, step 2, on its own branch), so a
path must not be cleaned up before that.

### 3. Tests

Cake5 first, then the other versions: the index, and the link back from the template, for each form
in step 1. The marker and goto for a name with `..`, which should pass already.
