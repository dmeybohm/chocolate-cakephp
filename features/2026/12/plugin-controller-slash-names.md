# Unprefixed names with a slash in a plugin

## Goal

Look up a template name with a slash and no plugin prefix, given in a plugin's controller, where
CakePHP renders it from. Today the missing view file inspection can report such a template when it
exists. The inspection is new in 1.2.0, so this should ship with it.

It builds on [`unify-template-lookup`](unify-template-lookup.md) and
[`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md), and is to merge
after them.

## What CakePHP does

`View::pluginSplit()` gives a name without a prefix the plugin of the controller. The root rule then
applies to it as to a prefixed name: while the template path is the controller's own name, a name
with a slash is under the templates root. `render('Sub/viewAll')` in the plugin's `ThingsController`
is the plugin's `Sub/viewAll`, not its `Things/Sub/viewAll`
(`testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot`).

An app controller has no plugin, so the same name there is under the controller's directory
(`testRenderNameWithSlashIsNotUnderscored`).

## What the plugin does

The index, the marker, the toggle action, goto declaration and the inspection all put the name under
the controller's directory, whichever kind of controller it is in.

## Plan

### 1. Assumption tests

On every version unless noted:

- The name falls back to the app's templates root, `Sub/inApp`, and the app's override directory
  for the plugin wins.
- After `setTemplatePath('Gadgets')` it is under that path, and under a routing prefix it is under
  the prefixed path (3 to 6).
- In a plugin's cell it is under the cell's directory (3 to 6).
- A view file's own `render()` goes through the same framework function. Pin a name with a slash in
  a plugin's template, and a prefixed one, `render('Probe.Sub/viewAll')`, in an app's template.
  `viewCallResolution` puts both under the calling file's directory.

### 2. The names

In the names function, the root rule takes the plugin of the prefix or, without one, the plugin of
the context. That is what `View::pluginSplit()` does, and is the whole change for controllers and
cells. The index, the marker, the toggle action, goto declaration and the inspection follow.

The index has to know the plugin from the file being indexed and the settings alone, so check first
that `TemplateDirStructure.pluginOfClassFile` gives it there. The name keeps no `pluginPrefix` in the
index, since its readers already take the plugin of the class. `ViewFileIndex` bumps its version.

### 3. View files

If step 1 finds the root rule in view files, the context of their `render()` calls needs the name of
the controller. That depends on the controller rendering the file, which the index does not know, so
decide then what the index records.

### 4. Tests

Cake5 first, then the other versions: the index, marker, goto and inspection for a plugin's
controller, with the same name in an app controller unchanged.

### 5. Changelog

A "Fixed" entry under 1.2.0: a template name with a slash in a plugin's controller is found from the
plugin's templates directory.

## Related plans

The template lookup branches for 1.2.0, in the order they merge. The last three can merge in any
order.

1. [`unify-template-lookup`](unify-template-lookup.md): one lookup for template names, used by all the others.
2. [`plugin-prefixed-controller-templates`](plugin-prefixed-controller-templates.md): plugin-prefixed names in controllers, and themes for them.
3. `plugin-controller-slash-names` (this plan): unprefixed names with a slash in a plugin.
4. [`detect-themes`](detect-themes.md): themes read from the code that sets them.
5. [`cell-template-goto`](cell-template-goto.md): goto declaration for template names in a cell class.
6. [`normalize-view-index-keys`](normalize-view-index-keys.md): `..`, `.` and double slashes in the index.
7. [`data-view-slash-names`](data-view-slash-names.md): data views of names with a slash.
