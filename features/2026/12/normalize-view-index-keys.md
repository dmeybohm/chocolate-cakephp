# Normalize the paths of the view file index

## Goal

Link a template back to the code that names it when the name has `..`, `.` or a double slash, as in
`setTemplate('../Gadgets/view_all')`.

It builds on [`unify-template-lookup`](unify-template-lookup.md), and is to merge
after it.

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
- **The lookup of files**, for the marker, goto declaration and the inspection, follows `..` from
  directory to directory (`findRelativeFile`). A throwaway test on CakePHP 5 found
  `Gadgets/view_all` from `render()` and `setTemplate()` of `'../Gadgets/view_all'` in `Movie`. When
  the file is missing, the path offered for it is `Movie/../Gadgets/view_all.php`.
- **The inspection** never reports a name that starts with `..`. `isReported` takes the first dot as
  a plugin prefix that names no plugin.

## Plan

### 1. Assumption tests

- `'../Gadgets/view_all'` from `render()`, `setTemplate()` and an `element()`, on each version it
  applies to.
- The same under a nested template path, where 2 differs.
- A name whose `..` leaves the templates directory fails.
- `'Sub//viewAll'` renders `Sub/viewAll`.

### 2. The names

Resolve `.`, `..` and empty parts as the last step of the names function. The index, the marker, goto
declaration, the inspection and the paths offered for a missing file then all have the same path. A
name whose `..` goes above the templates directory gives nothing.

It has to be the last step. CakePHP compares the template path with the controller's name as written
(`plugin-prefixed-controller-templates`, step 2), so a path must not be cleaned up before that.

Elements and layouts do not go through that function, so their keys are resolved by the same helper
where the index adds them. `ViewVariableIndex` keys element data by name as well, so check whether it
needs the same.

`ViewFileIndex` bumps its version.

`isReported` stops reading a leading `..` as a prefix.

### 3. Tests

Cake5 first, then the other versions: the index, and the link back from the template, for each form
in step 1. The marker and goto for a name with `..`, which pass already. The inspection reports a
missing `'../Gadgets/nowhere'`, and offers the resolved path.

### 4. Changelog

A "Fixed" entry under 1.2.0: templates named with `..` or a double slash are linked back to the code
that names them.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
6. `normalize-view-index-keys` (this plan): `..`, `.` and double slashes in the index.
7. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.
