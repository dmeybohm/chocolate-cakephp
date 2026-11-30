# Support for `$this->extend()` in view files

## Context

A template, element or layout can name a parent with `$this->extend('name')`. The plugin reads
`render()`, `element()` and `cell()` calls in view files, and nothing reads `extend()`: there is no
goto declaration for it, no gutter icon, and no entry in the view file index, so a parent does not
know which views extend it.

This was first planned as part of [view-file-line-markers](view-file-line-markers.md) (#95) and
taken out. The forward direction is small, but the reverse direction needs new index entries and
decisions that deserve their own design rather than being settled on the way to a line marker.
The notes below are what that planning found. They are a starting point, not a settled plan.

## How CakePHP resolves an `extend()` name

Pinned by `ViewToViewResolutionTest` and `ElementResolutionTest` in `src/test/php` on 2.10, 3.10,
4.6 and 5.4, written during the line marker work. The rules are the same on all four versions.

- The kind of the calling file decides: a template extends a template, an element extends an
  element, and a layout extends a layout, each ahead of a template of the same name
  (`testExtendFromElementResolvesInElementDirectory`,
  `testExtendFromLayoutResolvesInLayoutDirectory`).
- A leading `/` means a template from the templates root whatever kind of file calls it
  (`testExtendNameWithLeadingSlashIsFromTemplatesRoot`,
  `testExtendNameWithLeadingSlashFromElementIsATemplate`,
  `testExtendNameWithLeadingSlashFromLayoutIsATemplate`).
- From a template, an unslashed name is underscored and looked up in the rendering controller's
  template directory, not the calling file's
  (`testExtendFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory`). A name with
  a slash is not underscored. Element and layout names are never underscored.
- A controller that overrides its template path moves relative names with it
  (`testRelativeExtendFromTemplateFollowsOverriddenTemplatePath`).
- An unprefixed name resolves in the rendering controller's plugin and then the app, and
  `Plugin.name` in that plugin and then the app (the `testExtendFromPluginTemplate...`,
  `testExtendFromFallbackTemplate...`, `testExtendFromPrefixedPluginTemplate...` and
  `testPrefixedExtend...` rows).
- A theme's template shadows the app's (`testExtendFromTemplateFindsThemeTemplate`).
- An unprefixed element in an app parent that a plugin controller's template extends is the
  plugin's (`testElementInExtendedParentResolvesInControllerPlugin`).

## What the line marker branch leaves in place

- A shared function for the candidate paths of a call in a view file, with the template roots
  built from the rendering plugins. `extend()` needs two more path rules in it: the element
  directory in an element and the layout directory in a layout, with the leading `/` rule ahead
  of both.
- `ViewFileLineMarker` and goto declaration for `render()` in a view file, which `extend()` can
  join through an `ExtendMethodPattern`.
- The relative-link check in `RenderingControllers` and `ViewFileResolution.directlyReaches`,
  written for `render()` in a view file. A directory-relative `extend()` in a template has the
  same shape and can use it unchanged.

## What needs designing here

### `extend()` in the view file index

`ViewFileDataIndexer` would record `$this->extend('name')` as a reference to the parent, with the
index version going up. In `RenderingControllers` the child then joins the walk like an including
view does, which removes the limit the line marker branch documents: a parent reached only through
`extend()` looks unrendered and falls back to its own plugin's roots.

Everything reading the index sees the new references. A parent would list the views extending it
under Related Symbol and the toggle action, and helper lookup in a parent would find the
controllers of its children.

### Directory-relative names

An indexer sees one file, so an unslashed `extend('parent')` in a template can only be keyed by
the calling file's directory, while the framework looks in the rendering controller's. In the
assumption tests `Shared/extending` extends `parent`, `NestingController` renders it, and the
parent reached is `Nesting/parent`; `Shared/parent` is a decoy.

The relative-link check removes the wrong link to the decoy. It leaves the right one missing:
`Nesting/parent` does not learn that `Shared/extending` extends it. The line marker branch accepts
that for `render()`. Whether to accept it for `extend()`, where a shared child with a different
parent per controller is a more natural pattern, is the main open question. Closing it would need
the index keyed by bare name as well, with each candidate child's controllers resolved at query
time.

### Template paths set outside the class

The check excludes a controller class that overrides its template path. A path set in a parent
class, a component or an event listener is not seen, and can still give a wrong link.

## Scope

To be planned. The order the line marker work suggests is the index entry and its consumers
first, since that is where the design is, then the forward direction (path rules, marker, goto
declaration), which is mechanical once the shared function exists.
