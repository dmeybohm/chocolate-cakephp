# View and template vocabulary

## Status

Planned 2026-12-23. Steps 1 to 7 are implemented. This follows
[code-organization](code-organization.md) and
[code-organization-view-split](code-organization-view-split.md), which settled where the files
and packages are and left the declarations' names alone. It is a plan for a series of small
changes, each its own branch and PR, stacked in the order of the steps. See
[Implementation Progress](#implementation-progress).

## The problem

Figures are from `main` at c60fe479, where the main source is 22,760 lines of Kotlin in 173
files.

The code that finds a template from a name, and the names back from a view file, is spread over
`cake/CakePaths.kt`, `cake/CakeView.kt`, `cake/ViewPaths.kt`, `cake/TemplatePath.kt`,
`cake/TemplateDirStructure.kt` and `view/template`. It was written in layers, and each layer
brought words of its own. The newer layer (`TemplateContext`, `TemplatePath`, `TemplateAnchor`,
`TemplateRoots`, `ViewFile`) has doc comments that use its words consistently. The older one
(`AllTemplatePaths`, `ViewPath`, `ViewPathPrefix`, `RenderPath`) is still underneath it, with
the same words meaning other things.

1. **"Template path" means three things.**

   | Meaning | Where |
   |---|---|
   | The framework's: the directory under a templates directory that a relative name is rendered from, which `setTemplatePath()` and CakePHP 2's `$viewPath` set | `TemplatePath`, `TemplateContext.templatePaths`, `TemplatePathSetter`, `templatePathsOf` |
   | A templates directory | `AllTemplatePaths`, `mainTemplatePaths`, `PluginAndThemeTemplatePaths`, `PluginTemplatePaths`, `allTemplatePathsFromTopSourceDirectory`, `allTemplatePathsOfSourceFile`, `appTemplatePaths` |
   | The path of a templates directory from the project root, as text | `TemplatesDirWithPath.templatesPath`, `ViewPath.templatePath` |

2. **"View path" means five things**, and a sixth in the framework.

   | Meaning | Where |
   |---|---|
   | Where a view file is, or can be created, with the labels a popup shows for it | `ViewPath`, `AllViewPaths`, `ViewCandidate.viewPath`, `createPaths` |
   | The template path a controller or cell has by default, such as `Movie/` | `ViewOwnerPath.viewPath`, which is what `TemplateContext.defaultPath` is given |
   | The directory a name in a file is put under when no template path is set: a controller's or cell's default template path, or for a view file its own directory under the templates directory, such as `Element/` for `templates/Element/card.php` | `viewPathPrefixFromSourceFile`, which gives a `ViewPathPrefix`. `TemplateContext` calls the same thing `defaultPath` |
   | The element directory, as the directory an element's name is put under | `elementPathPrefix`, which gives a `ViewPathPrefix` too |
   | A template key, as text to join or to resolve the `..` of | `joinViewPath`, `resolveViewPath` |
   | CakePHP 2's `$viewPath` property, which is a template path | `readsViewPathProperty`, `declaredViewPath` |

3. **`TemplateDirStructure` is not the structure of a directory.** Its doc comment says what it
   is: "the conventions one CakePHP version uses for view files". It has three instances, and
   it answers for layouts, cells, helpers and controller classes as well as directories.
   `ClassConventions` and `RouteRules` are the same kind of thing and say so. The name is in 54
   places in 11 files, and the property that holds one is called `structure` in 30 places in 10.

4. **A templates directory has a type for each version, which mirrors the conventions.**
   `CakeTwoTemplatesDir`, `CakeThreeTemplatesDir` and `CakeFourAndLaterTemplatesDir` map one to
   one onto the three instances of `TemplateDirStructure`, through `TemplateDirStructure.of()`
   (7 calls in 5 files). The code asks which class a directory is in 36 places in 9 files, in
   14 `when` blocks. Three symptoms:

   - `TemplateRoot.kind`, `TemplateRoots.kind` and `ClassTemplateLookup.kinds` hold a
     `TemplatesDir` for its class alone. The directory in it is not read.
   - `layoutDirectory` and `cellDirectory` are on the conventions, and `elementDirName` is on
     the directory.
   - The extension of a view file is worked out twice with the same `when`, in
     `addViewFilenameExtension` and `ViewFileIndexService.canonicalizeFilenameToKey`.

5. **The project's templates directories are worked out twice.**
   `allTemplatePathsFromTopSourceDirectory` is the older, and gives `AllTemplatePaths`.
   `TemplateRoots` is the newer, and gives the app's, a plugin's, the themes' and the
   framework's. The main source reads one thing from the older: the kinds of the main
   directories, `mainTemplatePaths.map { it.templatesDir }`, twice in `TemplateLookup.kt`. Its
   plugin and theme half runs on every call, under a `todo: optimize the filesystem traversals`
   comment, and only three tests read the result: `AnchoredPluginPathTest` for 5 and 6, and
   `ConfiguredPluginTest` for 2. With it go `TemplatesDirWithPath`,
   `PluginAndThemeTemplatePaths`, `PluginTemplatePaths` and `AppRootDirectory`.

6. **"Resolution" names two opposite directions.** `ViewCallResolution` is where a name is
   looked for. `ViewFileResolution` is whether a reference the index has for a template key is
   to a given view file. The index is keyed by the template key alone, so a reference under a
   key can be to another plugin's file of that key, or a relative `render()` that ends up
   somewhere else. The three walks back from a view file each make one to tell:
   `RenderingControllers`, `ContributingSourceWalk` and `directReferencesTo`.

7. **A controller or cell has three names**: `ViewOwnerPath`, `ActionOwnerKind`, and
   `RenderingControllers.Renderer`.

8. **The index's reference types are named for what they are made of.** `PsiElementAndPath` is a
   reference to a view file, found from a stored `ViewReferenceData`. `ElementType` is the kind
   of reference. `TemplateNameContext`, in `php`, holds the assignments of each scope of a file
   and nothing about templates, and is one word away from `TemplateContext`, which is
   unrelated.

9. **Some of it is no longer used.**

   | Declaration | State |
   |---|---|
   | `viewFilenameToActionName`, `ActionName`, `ActionNames`, `getControllerClassesOfPotentialControllerName`, `controllerMethodFromViewFilename`, `findNavigableControllerMethod` in `cake/CakeController.kt` | Reached only from each other. The earlier plan found this and left it, as removing it was not a move |
   | `underscoreToCamelCaseViewFile` in `cake/ViewPaths.kt` | No caller |
   | `AllTemplatePaths.allPaths` | No reader |
   | `findNestedChild` in `cake/CakePaths.kt` | Calls `findRelativeFile` with the same arguments, for one caller |
   | `TopSourceDirectory` and `AppOrSrcDirectory` | Two sealed interfaces with the same two implementations. The second is only the return type of a private function |
   | `ControllerInfo`, `lookupControllerFileInfo` | Wrap one Boolean for one caller, and for `AnchoredPluginPathTest` for 2 |
   | `ViewFilePathInfo`, `viewFilePathInfoFromPath` | Split a path at its last slash for one caller |
   | `isCakeViewFile` | `if (x != null) true else false` |

10. **Four files do not hold what their names say.** `cake/CakeView.kt` holds
    `ViewOwnerPath`, `ControllerPath`, `TemplatesDirWithPath`, `AllViewPaths` and `ViewPath`,
    and nothing about the view class. `cake/ViewPaths.kt` holds how a template name is
    inflected. `view/template/ViewFile.kt` is 386 lines, of which `ViewFile` and `viewFileOf`
    are the first 120 and the rest is the references back to a view file.
    `cake/CakePaths.kt` is 434 lines of app directories and templates directories.

## The vocabulary

One word for each thing, and one thing for each word. The words are the framework's where it
has one, and the plugin's user-facing one otherwise.

| Word | Means | In code |
|---|---|---|
| view file | A file under a templates directory. It is the word the inspection, the file template and the toggle action show | `ViewFile` |
| templates directory | A directory view files are under: `templates`, `src/Template`, `View`, or a CakePHP 2 theme's | `TemplatesDir` |
| template name | What the code writes: the argument of `render()`, `setTemplate()`, `element()` | `TemplateNameLiteral`, `GivenTemplateName` |
| template path | The directory under a templates directory that a relative name is rendered from. Nothing else | `TemplatePath` |
| template key | A view file's path under its templates directory, without the extension. It is what the index is keyed by | `ViewFile.templateKey` |
| default template path | The template path the framework gives a controller or cell that sets none, such as `Movie/` | `ActionOwnerPath.defaultTemplatePath`, now `ViewOwnerPath.viewPath` |
| default path | The directory a relative name in a file is put under when no template path is known: the default template path in a controller or cell, and a view file's own directory in a view file | `TemplateContext.defaultPath`, `defaultPathOfSourceFile`, now `viewPathPrefixFromSourceFile` |
| location | Where a view file is or can be created, as a path from the project root | `ViewFileLocation`, now `ViewPath` |
| conventions | What one CakePHP version does | `ClassConventions`, `ViewConventions`, now `TemplateDirStructure` |
| action owner | A controller or a cell | `ActionOwnerKind`, `ActionOwnerPath`, now `ViewOwnerPath` |
| looked for, matches | A name is looked for in places. A reference the index has matches a view file when its name finds that file | `ViewCallResolution`, `ViewReferenceMatcher`, now `ViewFileResolution` |

"View" on its own is the framework's view class, as in `viewClassReceivers` and
`isCalledOnViewBuilder`.

## Scope

In scope: what the declarations of the template lookup are called, the removal of the ones
nothing uses, and the two places in problems 4 and 5 where one concept has two representations.

Out of scope:

- Any change in behaviour. The existing tests are the check that nothing changed. No step
  depends on anything the framework does that the code does not already depend on, so the plan
  names no assumption tests.
- Persisted names: the ids of the indexes and the actions, the names `ViewFileCache` and
  `VIEW_FILE_KEY` are created with, the inspections' short names, the file templates' names and
  the class names `plugin.xml` registers. `ViewFileIndex`, `ViewFileIndexService` and
  `ViewFileDataIndexer` keep their names.
- The layout of the tests and the fixtures. Their imports and the names they use follow.
- The types whose names already fit the vocabulary: `ViewFile`, `TemplatePath`,
  `TemplateContext`, `TemplateAnchor`, `ViewCandidate`, `ClassTemplateLookup`,
  `TemplateNameLiteral`, `GivenTemplateName`, `MethodTemplateNames`, `RelativeRender`,
  `ViewReferenceData`.

## Plan

The steps are ordered so that the ones that only delete or rename come before the two that
change a representation, and each of those two has the name it needs from a step before it.
Each can merge on its own.

### Step 1: remove what nothing uses (`view-vocabulary-unused`)

- Delete the six dead declarations of `cake/CakeController.kt`. What is left is
  `conditionalCamelCaseToUnderscore`, which `cake/ViewPaths.kt` uses and which moves there, so
  the file goes.
- Delete `underscoreToCamelCaseViewFile` and `AllTemplatePaths.allPaths`.
- Replace `findNestedChild` with the `findRelativeFile` call it makes.
- Keep `TopSourceDirectory` and make `AppDirectory` and `SrcDirectory` implement it directly,
  without `AppOrSrcDirectory`.
- Replace `lookupControllerFileInfo(file, settings).isCakeTwo` with the private
  `isCakeTwoController` it wraps, made internal, and delete `ControllerInfo`. The 2 test follows.
- Give `isCakeViewFile` the expression as its body.

`ViewFilePathInfo` stays until step 5, which renames what is around it.

Check with a search of `src/main` and `src/test` that each deleted name has no other use
before deleting it, since the figures above are from one commit.

### Step 2: `ViewConventions` (`view-vocabulary-conventions`)

A rename and nothing else.

| Now | Becomes |
|---|---|
| `TemplateDirStructure` | `ViewConventions` |
| `TemplateDirStructure.CakeTwo`, `.CakeThreeAndLater` | `ViewConventions.CakeTwo`, `.CakeThreeAndLater` |
| `ViewFile.structure`, `TemplateContext.structure`, `ReferencePluginContext.structure` and the parameters and locals called `structure` | `conventions` |
| `ofRenderingFile`, `ofSourceFile`, `ofId`, `pluginOfClassFile` | unchanged |
| `layoutStructuresOf` | `layoutConventionsOf` |
| `cake/TemplateDirStructure.kt` | `cake/ViewConventions.kt` |

The `id` characters `'2'`, `'3'` and `'4'` that `ViewFile.encode` writes into a type signature
are unchanged. `ViewVariableCallsTest` for each version uses the type by name and follows.

### Step 3: one type for a templates directory (`view-vocabulary-templates-dir`)

Not a rename: the three classes become one, and the version is read from the conventions.

- `TemplatesDir` becomes `data class TemplatesDir(val directory: VirtualFile, val conventions:
  ViewConventions)`, and `CakeTwoTemplatesDir`, `CakeThreeTemplatesDir` and
  `CakeFourAndLaterTemplatesDir` go. The 19 places that construct one pass the conventions
  instead. The two instances for 3 and for 4 and later are private to the companion now, and
  become internal.
- `ViewConventions.of(templatesDir)` goes, for `templatesDir.conventions`.
- `elementDirName` becomes `ViewConventions.elementDirectory`, beside `layoutDirectory` and
  `cellDirectory`.
- The extension becomes one member, `ViewConventions.templateExtension(settings)`, which
  `addViewFilenameExtension` and `canonicalizeFilenameToKey` both read.
- `pluginRootDirectoryFromTemplatesDir` becomes a member too: how many directories up the
  plugin's root is.
- `TemplateRoot.kind`, `TemplateRoots.kind` and `ClassTemplateLookup.kinds` hold a
  `ViewConventions`. Each `when (kind)` in `TemplateRoots` that picks a directory name by
  version stays a `when`, over the conventions. Moving those names onto the conventions is a
  further step, and is left until the `when` blocks can be counted again.

Two things to check, since equality is used: `ViewCandidate` is a data class holding a
`TemplatesDir`, and the lookups call `distinct()` on candidates. A directory is equal to another
of the same class and directory now, and of the same conventions and directory after. The
conventions are three single instances, so the two are the same as long as nothing constructs a
fourth. Make the constructor of `CakeThreeAndLater` private to hold that.

### Step 4: one list of the project's templates directories (`view-vocabulary-template-roots`)

Not a rename, and the one step that moves what three tests are about.

- `allTemplatePathsFromTopSourceDirectory` becomes `mainTemplatesDirs(project, settings,
  topDir): List<TemplatesDir>`, with the first half of its body. `allTemplatePathsOfSourceFile`
  and `appTemplatePaths` in `TemplateLookup.kt` become `mainTemplatesDirsOfSourceFile` and
  `appTemplatesDirs`.
- `AllTemplatePaths`, `PluginAndThemeTemplatePaths`, `PluginTemplatePaths`,
  `TemplatesDirWithPath`, `AppRootDirectory` and the private `pluginAndThemeTemplatePaths()`
  go.
- `appRootDirectoryFromViewFile`, whose one caller is `AssetCompletionContributor`, returns the
  directory itself. `PluginRootDirectory` goes the same way.
- `AnchoredPluginPathTest` for 5 and 6 and `ConfiguredPluginTest` for 2 assert which plugin
  templates directories are found. They move to `TemplateRoots`, which is what the lookups
  read. If one of their cases fails there, it is a finding about `TemplateRoots` and stops the
  step: the old code is then not dead weight but the only correct copy.

The two do not answer the same question, so the tests cannot move call for call:

| | `AllTemplatePaths` | `TemplateRoots.plugin()` |
|---|---|---|
| Gives | The templates directories that exist | A `TemplateRoot` for each directory the plugin can be in, whether or not it has a templates directory. `TemplateRoot.templatesDir()` is the check that it exists |
| Asked by | A plugin's config, or for every plugin and theme at once | A plugin's name, for one kind of templates directory |
| Looks in | The configured path | The configured path and `plugins/Name` under the root, and for 2 the plugin's `CakeTwoUnit` |

Both read the plugin configs. The name is only how `plugin()` finds the config: it calls
`findPluginConfigByName`, and takes the config's `pluginPath`, and its `srcPath` for 3. For 2 it
takes the configured `CakeTwoPluginConfig`s through `cakeTwoUnits`. The themes come from
`themeConfigs`. A config with neither a name nor a namespace to derive one from is the one kind
it cannot be asked for, and no code can name such a plugin either.

A root that does not exist is not a mistake in `TemplateRoots`: `lookUp` takes the first root of
a plugin as where its view file is created, which has to work before the directory is there. So
the moved tests assert two things apart:

- **The directories that exist**: `plugin(name).mapNotNull { it.templatesDir() }`, with the path
  of each from `TemplateRoot.path()`. This is what the three tests assert now. For
  `ConfiguredPluginTest` it is asked for each plugin, as there is no list of them all: `Shop`
  has `cake2/lib/Shop/View`, and `Blog`, which is configured as a CakePHP 3 plugin, has none.
- **The roots**, for the two cases with no templates directory. A blank path gives a plugin no
  root from its config, and the app's templates directory is not taken for one. The plugin can
  still have a root from `plugins/Name` under the project root. The `Legacy` of
  `AnchoredPluginPathTest` has no root at all only because the fixture has no `plugins/Legacy`,
  and the moved test says that it depends on that. A plugin whose configured directory exists
  and has no templates directory has a root and no directory that exists. This second case is
  new: neither test has it now, and it is the one that tells a root from a directory.

The assertions go in one helper in `BaseTestCase`, since three test classes need it, which
gives the paths of a plugin's templates directories that exist for a kind.

After this, "template path" in a name means the framework's template path and nothing else.

### Step 5: "view path" by its five meanings (`view-vocabulary-view-path`)

A rename and nothing else.

| Now | Becomes |
|---|---|
| `ViewPath` | `ViewFileLocation` |
| `ViewPath.templatePath` | `templatesDirPath` |
| `ViewPath.pathWithoutTemplate` | `pathInTemplatesDir` |
| `ViewPath.prefix`, `relativePath`, `fullPath`, `label`, `altLabel` | unchanged |
| `AllViewPaths`, `defaultViewPaths`, `otherViewPaths`, `dataViewPaths`, `defaultViewPath` | `ViewFileLocations`, `defaults`, `others`, `dataViews`, `default` |
| `ViewCandidate.viewPath`, `TemplateRootPaths.viewPath()` | `location`, `location()` |
| `ViewCallResolution.createPaths`, `MissingViewFile.createPaths`, `ControllerTemplateName.createPaths` | `createLocations` |
| `ViewOwnerPath` | `ActionOwnerPath` |
| `ViewOwnerPath.viewPath` | `defaultTemplatePath` |
| `viewOwnerPathFromFile` | `actionOwnerPathFromFile` |
| `joinViewPath`, `resolveViewPath` | `joinTemplateKey`, `resolveTemplateKey` |
| `ViewPathPrefix` | goes: a `String`, called `defaultPath` where it is the file's and `elementDirectory` where it is the element directory |
| `viewPathPrefixFromSourceFile` | `defaultPathOfSourceFile` |
| `viewPathToTemplatesDirRoot` | `directoryInTemplatesDir` |
| `elementPathPrefix` | goes: `conventions.elementDirectory + "/"` at its two callers |
| `RenderPath` | goes: a template name, with `startsWith("/")` where `isAbsolute` was read |
| `fullExplicitViewPath(viewPathPrefix, renderPath)` | `templateKeyOfName(directory, name)`, as it is given a default path at some calls and the element directory at others |
| The private `setViewPath` of `ViewFileDataIndexer`, which adds the references of the calls it is given, and is given the `element()` calls by its one caller | `addCallReferences` |
| `fullImplicitViewPath(viewPathPrefix, methodName)` | `templateKeyOfAction(defaultPath, action)` |
| `filenameKey` parameters, `canonicalizeFilenameToKey` | `templateKey`, `templateKeyOfPath` |
| `ViewFilePathInfo`, `viewFilePathInfoFromPath` | go: `substringBeforeLast('/')` and `substringAfterLast('/')` at the one caller, which keeps the null for a path with no slash |

`ControllerPath` and `CellPath` keep their names. `readsViewPathProperty` and
`declaredViewPath` keep theirs, as `viewPath` there is the property's own name.
`StringsTest` uses `joinViewPath` and `resolveViewPath` in 35 places and
`ClassTemplateLookupTest` uses `pathWithoutTemplate`, and both follow.

`defaultPathOfSourceFile` is not called `defaultTemplatePathOf`, which the first draft of
this plan had. It has three branches: a controller's default template path, a cell's, and for any
other file the directory it is in under the templates directory. The third is not a template
path. It is where the plugin puts a relative name when it knows of nothing that renders the
file, which is what `TemplateContext.defaultPath` already means and what `ownDirectoryContext`
gives it for a view file. The function keeps its three branches, and takes the name of what
they have in common.

Three pairs now turn out to do overlapping work by rules that are not quite the same. Whether
one of each pair can be the other is a question of behaviour, and is not this plan:

- The indexer's `templateKeyOfName` and the lookup's `templateKeysOf` both turn a name into a
  key.
- `directoryInTemplatesDir` walks up to a directory called `templates`, `Template` or `View`,
  and `ViewFile.directory` is read from the template key, which has no data view directory and
  no override prefix.
- The first two branches of `defaultPathOfSourceFile` are `actionOwnerPathFromFile` without its
  check that CakePHP 3 or later is enabled before a file is taken for a cell.

### Step 6: the references and the last words (`view-vocabulary-references`)

A rename and nothing else.

| Now | Becomes |
|---|---|
| `PsiElementAndPath` | `ViewReference` |
| `ElementType` | `ViewReferenceKind`, with its constants and their order unchanged |
| `ViewReferenceData.elementType`, `ViewReference.elementType` | `kind` |
| `ViewFileResolution` | `ViewReferenceMatcher` |
| `TemplateNameContext` | `ScopeAssignments` |

`ViewReferenceMatcher` pairs with `ViewReference`: the index gives the references under a key,
and the matcher says which of them are to the file. Its methods `resolvesTo`, `directlyReaches`
and `relativelyReaches` keep their names.

`ViewReferenceDataExternalizer` writes the kind by its ordinal, so the rename does not change
what is stored, and the index's version stays. `ElementType` is in 38 places in 12 test files,
which follow.

### Step 7: files named for what they hold (`view-vocabulary-files`)

A move and nothing else, as the steps of the earlier plans were.

| File | Holds |
|---|---|
| `cake/AppDirectories.kt` | `TopSourceDirectory`, `AppDirectory`, `SrcDirectory`, `topSourceDirectoryFromSourceFile` and the `matches...AppDirectory` functions, from `CakePaths.kt` |
| `cake/TemplatesDir.kt` | `TemplatesDir`, `mainTemplatesDirs`, `templatesDirectoryOfViewFile`, `isCakeViewFile` and the plugin root functions, from `CakePaths.kt`, which goes |
| `cake/ActionOwnerPath.kt` | `ActionOwnerPath`, `ControllerPath` and the functions that find them, from `CakeView.kt`, which goes. `CellPath` stays in `CakeCell.kt` |
| `cake/TemplateNames.kt` | `renderedTemplateName`, `inflectedTemplateName`, `templateNamesUnderPaths`, `addViewFilenameExtension`, `joinTemplateKey` and `resolveTemplateKey`, from `ViewPaths.kt`, which goes |
| `view/template/ViewFileLocation.kt` | `ViewFileLocation` and `ViewFileLocations`, from `CakeView.kt`. Nothing in `cake` uses them |
| `view/template/ViewFileReferences.kt` | `ViewReferenceMatcher`, `RelativeRender` and the `...ReferencesTo` functions, from `ViewFile.kt`, which keeps `ViewFile` and `viewFileOf` |
| `view/template/TemplateRoots.kt` | `TemplateRoot`, `TemplateRoots` and `TemplateRootPaths`, from `ViewCallResolution.kt` |

Nothing in `cake` outside `CakeView.kt` uses `ViewPath` or `AllViewPaths` now, so the move keeps
`cake` from importing `view`. `isCakeControllerFile` goes to `CakeActions.kt`, beside
`isCakeTwoControllerFile`.

## Open questions

- **`TemplateKey`.** A template key is a string everywhere but in this class, which is a key
  with the plugin its prefix names and the anchor that placed it, so its uses read `key.key`.
  `AnchoredTemplateKey` would say what it adds. It is in 14 places in 2 files and its doc
  comment is clear, so it is the weakest case here and is left out of the steps.
- **`ViewCallResolution`.** It is also what a controller's, a cell's and a helper's lookups
  return, through `ClassTemplateLookup.resolution`, `cellCallResolution` and
  `outsideViewResolution`, so "view call" is narrower than its use. Step 6 removes the clash by
  renaming the other `Resolution` to `ViewReferenceMatcher`. A name such as
  `TemplateCandidates` would fit better and costs five test classes named for it.
- **`ViewConventions` or `TemplateConventions`.** The type answers for helpers, layouts, cells
  and controller classes as well as templates directories, which is why the plan has the first.
- **`RenderingControllers`.** It finds cells too, and its `Renderer` is a third name for an
  action owner. It is left, since a renderer is an action owner that is known to render one
  file, which is more than its kind.

## Implementation Progress

### Session #1

- Wrote this plan, on the branch `view-vocabulary` in the worktree `worktree/view-vocabulary`.
  No source file is changed.
- Changed two steps after review. Step 4 said the three tests move to `TemplateRoots.plugin()`,
  which also gives roots that do not exist, so it now says which assertions are about the
  directories that exist and adds the case of a plugin with no templates directory. Step 5
  named the indexer's prefix a default template path, which it is not for a view file, so the
  function is `defaultPathOfSourceFile` and the element directory has its own name.

### Session #2

- Step 1, on `view-vocabulary-unused`: removed `cake/CakeController.kt`,
  `underscoreToCamelCaseViewFile`, `AllTemplatePaths.allPaths`, `findNestedChild`,
  `AppOrSrcDirectory`, `ControllerInfo` and `lookupControllerFileInfo`. A search of `src/main`
  and `src/test` found no use of them the plan had not named. `findFirstMethodWithName` in
  `php/PhpClasses.kt` had `controllerMethodFromViewFilename` as its one caller, so it went
  too, which the plan had not listed.
- Step 2, on `view-vocabulary-conventions`: renamed `TemplateDirStructure` to
  `ViewConventions`, its file, `layoutStructuresOf` and every `structure` that held one. The doc
  comments that said "structure" say "conventions".
- Step 3, on `view-vocabulary-templates-dir`: `TemplatesDir` is one data class with its
  conventions. `ViewConventions` has `templateExtension(settings)`, `elementDirectory` and
  `templatesDirDepth`, which is how many directories up the root of the app or plugin is. A
  nested class's private constructor is not visible to the outer companion, so the two instances
  are in the companion of `CakeThreeAndLater`, and `ViewConventions.cakeThree` and
  `cakeFourAndLater` read them. `cellCallResolution` and `outsideViewResolution`'s `keyOf` take
  the conventions too, as they read a `TemplatesDir` for its class alone, and `cellDirName` is on
  the conventions for the same reason.
- `TemplatesDir` went from an interface to a class, and Gradle's build cache gave back test
  classes compiled against the interface, which fail with `IncompatibleClassChangeError`.
  `./gradlew compileTestKotlin --rerun --no-build-cache` recompiles them.
- Step 4, on `view-vocabulary-template-roots`: `mainTemplatesDirs(settings, topDir)` gives the
  app's templates directories, and `AllTemplatePaths`, `PluginAndThemeTemplatePaths`,
  `PluginTemplatePaths`, `TemplatesDirWithPath`, `AppRootDirectory` and `PluginRootDirectory` are
  gone. It takes no `project`, which the plan gave it: the project directory was read for the
  paths as text, which nothing reads now, and both callers return before the call when there is
  none.
- The three tests moved to `TemplateRoots` and pass there, so the old code was not the only
  correct copy. `BaseTestCase` has `pluginTemplatesDirs(plugin, conventions)` for the
  directories that exist and `pluginTemplateRoots(plugin, conventions)` for every root.
  `AnchoredPluginPathTest` for 5 and 6 has the new case of a configured plugin whose directory
  has no templates directory: one root, and no directory that exists.
- Step 5, on `view-vocabulary-view-path`: the renames of the table, with `ViewPathPrefix`,
  `RenderPath`, `elementPathPrefix`, `ViewFilePathInfo` and `viewFilePathInfoFromPath` gone.
  Three names the table did not have followed, as they were named for a type that was renamed:
  `allViewPaths` properties and locals are `locations`, `createViewActionPopupFromAllViewPaths`
  is `createViewActionPopupFromLocations`, and `allViewPathsOf` in `ViewFileLineMarker` is
  `locationsOf`.
- Left as they are, and a further meaning of "view path" the plan did not count:
  `lookupVariablesFromViewPathInSmartReadAction`, `lookupVariableTypeFromViewPathInSmartReadAction`
  and `variableExistsInViewPath` in `ViewVariableIndexService`, where it is a view file. They
  are in `view/variable`, outside the template lookup.
- Step 6, on `view-vocabulary-references`: `PsiElementAndPath` is `ViewReference`,
  `ElementType` is `ViewReferenceKind` with its constants and their order as they were,
  `elementType` is `kind`, `ViewFileResolution` is `ViewReferenceMatcher` and
  `TemplateNameContext` is `ScopeAssignments`. The properties and locals that held a matcher
  were called `resolution`, and are `matcher`.
- Step 7, on `view-vocabulary-files`: the declarations are in the files of the table. Each
  moved with its comments and without a change: the lines of the old files and of the new are
  the same set. `ViewFileLocation` and `ViewFileLocations` changed package, to `view.template`,
  and nothing in `cake` imports `view`. The three files that came from `CakePaths.kt` and
  `CakeView.kt` import `Settings` by name where those imported the root package whole.
- Two cleanups from review, on `view-vocabulary-cleanups`. `TemplateRoot.kind` and
  `TemplateRoots.kind` are `conventions`, as #439 has `kind` for a `ViewReferenceKind`.
  `ClassTemplateLookup` already has the `conventions` of the class's own file, so its `kinds`
  is `templatesDirConventions`, and one of them is `dirConventions`.
  `mainTemplatesDirsOfSourceFile` is private, as only `TemplateLookup.kt` calls it.
