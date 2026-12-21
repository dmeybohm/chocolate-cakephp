# Links back from a template another template renders

Status: options for discussion. Nothing is implemented, and the open questions at the end come first.

## Goal

Link a template to the templates whose own `$this->render()` reaches it, so that it gets their
rendering controllers and view variables, and "Go to related" and the toggle action lead back.
[`plugin-controller-slash-names`](plugin-controller-slash-names.md) fixed the way there (goto
declaration, the marker and the inspection) and left the way back as a known limitation. This branch
is based on it.

## What happens now

The index sees only the calling file, so it records the name under the calling file's directory. The
right path depends on the controller rendering the caller, which the index can't know.

A throwaway test on CakePHP 5 gave these results. Each caller sets a variable, then renders.

| Caller and name | Template reached | Linked now |
|---|---|---|
| The plugin's `Articles/index`, `Sub/viewAll` | The plugin's `Sub/viewAll` | No. The plugin's `Articles/Sub/viewAll` is, with the caller's controller and variables |
| The app's `Pages/index`, `Blog.Sub/viewAll` | The plugin's `Sub/viewAll` | No. The plugin's `Pages/Sub/viewAll` is, with the caller's controller and variables |
| The app's `Joint/index`, rendered by the app's and the plugin's `Joint`, `Sub/viewAll` | The app's `Joint/Sub/viewAll`, and the plugin's `Sub/viewAll` | Only the app's, and with both controllers instead of its own |
| The app's override `plugin/Blog/Articles/index`, `other` | The plugin's `Articles/other` | No, even with no slash: the key keeps `plugin/Blog/` |
| `Shared/outer`, rendered by `Nesting` with `/Shared/outer`, `other` | `Nesting/other` | No. `RelativeRenderLinkTest` pins this one as missing on purpose |

So there are two problems:

1. **Missing links**, in every row.
2. **Wrong links.** The first three rows link a template, or a controller, that the call does not
   reach. In the last row, `Shared/other` has no controllers, as it should, but still gets the view
   variables of `Nesting`'s action. `RenderingControllers` checks the caller's directory against the
   controller, and `ContributingSourceWalk` does not.

## What any option needs

Every option finds candidate callers, then has to check each one against the controllers rendering
it. That check is the same work whichever is chosen:

- `RenderingControllers.Search` carries the directories a controller must have (`Step.directories`).
  It would carry a condition instead: the directory, and whether the root rule applies. The rule
  applies when the name has a slash, the prefix or the controller gives a plugin, and the controller's
  template path is its own name.
- `ContributingSourceWalk` needs the same condition, which it lacks today.
- `ViewFileResolution.directlyReaches`, for "Go to related" and the toggle action, needs it too.
- With no known controller, the calling file's directory and plugin stand in, as now.

The check can't call `viewCallResolution` from inside the walk. That asks `RenderingControllers` for
the caller's controllers, so two templates rendering each other would recurse without end. The walk
has to carry the condition until it reaches a class, as it does with `pending`.

## Options

### A. Check only

Add the condition to the consumers and leave the index alone.

- Removes the wrong links in the first three rows and the wrong variables in the last.
- Adds no missing link, so a template reached only this way still has none.
- Smallest change, no index rebuild, and the first step of every option except D.

### B. Record both paths

For a name with a slash in a template one directory deep, record the templates root as well as the
calling file's directory. Consumers use the check to choose.

- Fixes the first three rows. The key is also a natural place to drop the override directory, which
  fixes the fourth.
- Leaves the last row, since neither path is under the rendering controller's directory.
- Lookups stay as they are: one key for each template. The version goes up, and entries grow only for
  slash names, which are rare.
- Every app template with such a name becomes a candidate for a template at the root, and is
  then rejected by the check. `ContributingSourceWalk` stops after 15 lookups, so candidates should be
  rejected before they count where the prefix alone decides it.

### C. Record the name as written

Record a view file's relative `render()` under its own name (`Sub/viewAll`, `other`), in a key space
apart from the paths. A template looks up each ending of its key: `Articles/Sub/viewAll` looks up
itself, `Sub/viewAll` and `viewAll`. What is left in front is the directory the controller must have,
and nothing in front means the root rule.

- Fixes every row, including the one `RelativeRenderLinkTest` leaves for "when the reverse direction
  is done", and a relative `render()` in an element, which has no directory of its own.
- The index stops guessing a directory, so it can't record a wrong one.
- Two or three lookups for each template instead of one. A common name such as `index` brings in every
  template that renders it, but only `render()` calls in view files are recorded this way.
- The largest change. `relativeRenderDirectory` and the consumers move to the new lookup together.
- Goto declaration still starts from the calling file's directory, so for the last row the way back
  would be right while the way there is not. `viewCallResolution` would need the same directory rule.

### D. Decide while indexing, from the calling file

Apply the root rule when the caller is a plugin's template, or the name has a prefix, and the caller
is one directory deep.

- Fixes the first two rows with no change to the consumers.
- Guesses that a plugin's template is rendered by the plugin's controller of the same name. The third
  row shows where that fails: an app template a plugin's controller falls back to. A plugin template
  an app controller renders fails too.
- It can swap one wrong link for another, which is what the previous plan avoided.

### E. Search the existing keys

Leave the index alone. For `Sub/viewAll`, look up `Name/Sub/viewAll` for each controller name, or
scan all keys for that ending.

- Fixes the first three rows with no rebuild.
- Costs a lookup for each controller, or a scan of every key, for each step of a walk. Both grow with
  the project, for a rare call.
- The last two rows stay, since the key still has the calling file's directory in it.

### Compared

| | Wrong links gone | Plugin slash names | Shared template | Override caller | Caller outside the directory | Index |
|---|---|---|---|---|---|---|
| A | Yes | No | No | No | No | Unchanged |
| B | Yes | Yes | Yes | Yes | No | Version, one more key |
| C | Yes | Yes | Yes | Yes | Yes | Version, new keys |
| D | Partly | Yes | No | If normalized | No | Version |
| E | Yes | Yes | Yes | No | No | Unchanged |

## Recommendation

A, then C, as two steps that can each merge.

A is worth having alone: a wrong link is worse than a missing one, and its check is needed by B, C
and E. After it, C costs little more than B, because both change what the index records and
what the consumers look up, and C also closes the gap that is already pinned. B is the choice if the
extra lookups in C turn out to matter.

## Tests to plan for

These assumption tests already exist in `ViewToViewResolutionTest`:

- `testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot`
- `testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot`
- `testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot`
- `testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory`
- `testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory`
- `testRenderFromElementResolvesInControllerDirectory`

To write first:

- A relative `render()` in the app's override of a plugin's template.
- A name with a slash in a plugin's template after `setTemplatePath()`, and under a routing prefix.
- That a variable set in the calling template before `render()` reaches the template it renders, for a
  name at the templates root.

In the plugin, one test for each row of the first table, checking the linked files, the controllers
and the view variables, for the template reached and the one that is not. Two templates that render
each other should also be covered. `test the template actually reached does not learn the calling file`
turns around with C.

## Open questions

1. Is A enough for now, with C later, or should they ship together?
2. Should C also correct goto declaration for a caller outside the controller's directory, or is that
   a branch of its own?
3. Does this wait until after 1.2.0? It is not one of the template lookup branches 1.2.0 is waiting
   for, and [`normalize-view-index-keys`](normalize-view-index-keys.md) and
   [`data-view-slash-names`](data-view-slash-names.md) change the same index keys, so it is easier
   after them.
