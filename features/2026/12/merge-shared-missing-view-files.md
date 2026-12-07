# Merge the missing view files a shared literal names

## Goal

When one literal names the same missing default file through several calls, report it once
and offer the places every one of those calls can create it at. Today the second call's
other places are lost.

It follows on from the `missing-view-file-inspection` branch (PR #363), which it is based on.
See session #6 of `features/2026/12/missing-view-file-inspection.md` for how the inspection
came to key its warnings by literal and default path.

## The problem

`MissingViewFileInspection` registers one warning per literal and `MissingViewFile.path`, the
project-relative path of the default place (`createPaths.first().fullPath`).
`CreateViewFileQuickFix` carries that path, and finds its file again with
`MissingViewFile.of(literal, path)`, which takes the first missing file with that literal and
path.

Two missing files from one literal can share the default path and still differ in their other
places. In a controller, `render()` reads the `setTemplatePath()` calls before it
(`templatePathsBefore`), and `setTemplate()` reads every one in the method
(`templatePathsOfContainingMethod`):

```php
$name = 'x';
$this->viewBuilder()->setTemplatePath('A');
if ($quick) { $this->render($name); }
$this->viewBuilder()->setTemplatePath('B');
$this->viewBuilder()->setTemplate($name);
```

- `render($name)` can create `A/x`, then `Movie/x`.
- `setTemplate($name)` can create `A/x`, then `B/x`, then `Movie/x`.

The inspection keeps only the first, and the quick fix's popup offers `A/x` and `Movie/x`,
without `B/x`.

Nothing is reported wrongly. The default place is always one of the places a name is looked
for, so creating it satisfies every call that shares it, and the message, which names the
default, is the same. Only the other places of the calls after the first are lost.

A view-file call cannot do this. Its resolution depends only on the calling file, the method
and the name, so two `element()` calls with one name give the same places, and an `element()`
and a `render()` never share a default. The case is the controller forms reading one
variable under different template paths.

## Plan

### 1. One merged missing file

`MissingViewFile.of(literal, path)` collects every call the literal reaches (`callsOf`), takes
each missing file with that literal and default path, and merges them into one. Its places
are the default, then every other place of each in call order, without repeats by `fullPath`.
With no `path` it merges the files that share the first one's default.

### 2. The inspection

For each missing file of a call whose literal and path it has not reported, the visitor
registers `MissingViewFile.of(literal, path)` rather than the call's own. It still reports each
literal and path once. Whether the fix is offered in batch mode then depends on the merged
places: a file whose places become several gets no fix in batch mode.

### 3. The quick fix

Unchanged. It already finds its file with `of(literal, path)`, which now gives the merged
places, so the fix and the warning agree on them.

### 4. Tests

Cake5 first, then CakePHP 3, 4 and 6 (CakePHP 2 has no `setTemplate()` or template paths):

- The snippet above gives one warning on `'x'`, "View file 'A/x.php' not found".
- `MissingViewFile.of` for it offers `A/x`, `B/x` and `Movie/x`, in that order.
- The warnings of the existing tests are unchanged, including two calls naming the same
  file and two calls naming different files.

No changelog entry: the inspection is new in the same release.
