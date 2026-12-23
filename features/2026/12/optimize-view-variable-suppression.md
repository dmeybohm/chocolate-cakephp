# Faster undefined variable suppression in view files

## Status

Planned and implemented 2026-12-23.

## The problem

PhpStorm reports every variable of a view file as undefined, and asks
`UndefinedViewVariableInspectionSuppressor` about each one. The suppressor kept its answers in
`ViewVariableCache`, a map on the view's `PsiFile`. That cache had four weaknesses:

- The map depended on the view's `PsiFile`, so each edit to the template emptied it.
- Each miss walked the contributing sources and queried the view variable index once per source,
  so a template with many variables made variables × sources index queries on each pass.
- The map depended on `PhpFilesModificationTracker` for the other files, which only changes when
  a file is saved. An unsaved `$this->set()` in a controller did not reach the view.
- The map was a plain `HashMap`, read and written by the inspection threads at once.

The suppressor also resolved the view file before looking in the cache, on every call. That walks
up the directories of the file and calls `guessProjectDir()` three times.
`ViewVariableTypeProvider.getType` and `ViewHelperInViewTypeProvider.getType` do the same walk,
and PhpStorm calls them for the variables and field references of every PHP file.

Last, the suppressor caught `Exception`, which includes `ProcessCanceledException`, and printed
it to stdout.

## Plan

### Step 1: one set of names per view file

`ViewVariableIndexService.variableExistsInViewPath` reads a `ViewFileCache<Set<String>>` holding
the names of every variable the view file's sources give it. Once the set is stored, each
suppression check is a lookup in it. Threads that ask for it at the same time, before it is
stored, may each compute it: the cache does not hold a lock while it reads the index and the PSI,
as the platform's cached values do not. Like the cache of the sources, it also depends
on the PSI modification count of PHP, because the names come from the index and from the PSI of
the sources, and both follow unsaved edits. `ViewVariableCache` is removed.

Computing the whole set gives up the early exit the per-variable lookup had. That exit only
helped for a variable that was found, and a view file asks about all of its variables anyway.

### Step 2: rethrow cancellation

The suppressor rethrows `ProcessCanceledException`, and logs any other exception as a warning
instead of printing it.

### Step 3: remember the view file of a `PsiFile`

`viewFileOf(project, settings, psiFile)` keeps the `ViewFile` of a `PsiFile` in a cached value on
the file. It depends on what the path of a file means: the VFS structure, the project roots, the
settings, and the auto-detected CakePHP files. The suppressor and the two type providers use it.
The indexers and the other callers keep the uncached function.

### Step 4: keep the plugin configs of a stored list

`Settings.pluginConfigs` built its list on every read. It now keeps the list it built for the
stored list it was built from. The state can be changed without `loadState`, so the list is not
built there: it is rebuilt when the stored list or the legacy namespaces no longer equal the
copies kept of them, whether they were replaced or edited in place, and, when there is a legacy
entry, when what classifies it changes.

### Step 5: one set of primitive types

`ViewVariableCompletionContributor` built its set of primitive types for every variable. It uses
`PRIMITIVE_TYPES`, which holds the same names.

## Assumption tests

None. The change is to how the plugin caches what it already computes, and relies on no framework
behaviour.

## Tests

`ViewVariableSourcesCacheTest` in each version gains
`test an undefined variable warning follows an edit to the action` and
`test a template that is moved takes the variables of its new action`. The existing
`ViewVariableTest`, `ViewVariableCallsTest` and `PluginAwareViewKeysTest` cover the rest of the
suppression.

## Implementation Progress

### Session #1

- Step 1 and step 2 done.
- Step 3 done. `ViewHelperInViewTypeProvider.getType` no longer has a branch for a view file
  without a `ViewFile`: a file with a templates directory always has one.
- Step 4 and step 5 done.

### Session #2

After #408 merged, from review comments on this document:

- `Settings.pluginConfigs` compared the stored lists by identity, so a list edited in place kept
  its old result. It compares them with copies by content. `SettingsTest` covers both lists.
- Step 1 said the names are computed once per view file, which concurrent first reads do not
  keep to. The wording is corrected and the cache is left as it is.
