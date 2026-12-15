# Unprefixed names with a slash in a plugin

## Goal

Look up a template name with a slash and no plugin prefix, given in a plugin's controller, where
CakePHP renders it from. Today the missing view file inspection can report such a template when it
exists. The inspection is new in 1.2.0, so this should ship with it.

It is based on `plugin-prefixed-controller-templates`
(`features/2026/12/plugin-prefixed-controller-templates.md`), for the names function of its step 2.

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

Use the names function for an unprefixed name with a slash when the controller is in a plugin. The
plugin comes from the controller's file. The index has to know it from the file being indexed and
the settings alone, so check first that `TemplateDirStructure.pluginOfClassFile` gives it there.

An unprefixed name keeps no `pluginPrefix` in the index, since its readers already take the plugin
of the class.

### 3. View files

If step 1 finds the root rule in view files, `viewCallResolution` and the index keys of their
`render()` calls follow it. That rule depends on the controller rendering the file, which the index
does not know, so decide then what the index records.

### 4. Tests

Cake5 first, then the other versions: the index, marker, goto and inspection for a plugin's
controller, with the same name in an app controller unchanged.
