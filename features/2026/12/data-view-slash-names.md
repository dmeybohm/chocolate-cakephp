# Data views of names with a slash

## Goal

Find the data view templates, such as `json/`, of a template name with a slash, and link them back
to the code that renders them.

It builds on `unify-template-lookup` and `plugin-prefixed-controller-templates`, whose plans are in
this directory, and is to merge after them. The second places the subdirectory for a prefixed name.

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
