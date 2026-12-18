# Data views of names with a slash

## Goal

Find the data view templates, such as `json/`, of a template name with a slash, and link them back
to the code that renders them.

It builds on [`unify-template-lookup`](unify-template-lookup.md) and
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md), and is to merge
after them.
The second places the subdirectory for a prefixed name.

## What CakePHP does

From `View::_getTemplateFileName()`. The subdirectory goes after the template path and before the
whole name, so `render('Sub/viewAll')` in `Widgets` under `JsonView` reads as
`Widgets/json/Sub/viewAll`. No test pins that yet.

A prefixed name under the plugin's templates root is `json/Sub/viewAll` on 3 to 6, and has no
subdirectory on 2 (`testPluginRenderNameWithSlashUnderSubDir`).

## What the plugin does

This is the code before `unify-template-lookup`, which is to keep the same results.

- `allViewPathsFromController` builds the data view paths from the last part of the name. It looks
  for `Widgets/json/viewAll`, leaving `Sub/` out. For an absolute name, which a name under a
  template path is, it looks for `Gadgets/Sub/json/viewAll`.
- It gives data view paths for the default name only, and not for the others of a call.
- `canonicalizeFilenameToKey` drops a data view's directory only when it is the file's own. So
  `Widgets/json/Sub/viewAll` and `json/Sub/viewAll` keep it in their keys, and have no link back.

## Plan

### 1. Assumption tests

On every version unless noted:

- `render('Sub/viewAll')` under `JsonView` is `Widgets/json/Sub/viewAll`.
- The same after `setTemplatePath('Gadgets')`: `Gadgets/json/Sub/viewAll` (3 to 6).
- `render('/Shared/outer')` under `JsonView`. The source reads that an absolute name has no
  subdirectory.

### 2. The lookup

The names function applies the template path, so it knows where the path ends. It gives each name's
template path and the rest of the name apart, and the subdirectory goes between them. An unprefixed
name then follows the rule a prefixed one has, for every name of a call and not only the default.

### 3. The keys

A template key has to lose the subdirectory wherever it is. A directory named `json` or `xml` may
also be an ordinary one, and the file's path does not say which. Looking a file up under both keys
is safer than changing its key.

### 4. Tests

Cake5 first, then the other versions: the marker, the toggle action and the link back from the
template, for a name with a slash with and without a template path.

### 5. Changelog

A "Fixed" entry under 1.2.0: data view templates are found for a name with a slash.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. [`plugin-controller-slash-names`](plugin-controller-slash-names.md): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
6. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
7. `data-view-slash-names` (this plan): data views of names with a slash.
