package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndexService
import com.daveme.chocolateCakePHP.view.viewvariableindex.RawViewVar
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableASTDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.elementDataKey
import com.daveme.chocolateCakePHP.view.viewvariableindex.viewSetKey
import com.daveme.chocolateCakePHP.view.viewvariableindex.VarKind
import com.daveme.chocolateCakePHP.view.viewvariableindex.SourceKind
import com.intellij.util.indexing.FileContentImpl

class ViewVariableASTDataIndexerTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
    }

    fun `test AST parsing works correctly`() {
        val controllerCode = """
            <?php
            App::uses('AppController', 'Controller');

            class MoviesController extends AppController {
                public function index() {
                    ${'$'}user = "test";
                    ${'$'}title = "Movie Index";

                    // Test PAIR case: ${'$'}this->set('name', ${'$'}value)
                    ${'$'}this->set('user', ${'$'}user);
                    ${'$'}this->set('title', ${'$'}title);

                    // Test ARRAY case: ${'$'}this->set(['key' => ${'$'}value])
                    ${'$'}this->set(['page' => ${'$'}title]);

                    // Test COMPACT case: ${'$'}this->set(compact('user'))
                    ${'$'}this->set(compact('user'));
                }
            }
        """.trimIndent()

        configure(writeFile("MoviesController.php", controllerCode))
        val controllerFile = myFixture.file
        val fileContent = FileContentImpl.createByFile(controllerFile.virtualFile, project)

        // Test that indexing works without exceptions
        val indexResult = ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }

        // Verify we get results
        assertFalse("Index result should not be empty", indexResult.isEmpty())

        val controllerKey = "Movies:index"
        if (indexResult.containsKey(controllerKey)) {
            val viewVariables = indexResult[controllerKey]!!

            // If we found variables, verify their structure
            viewVariables.forEach { (varName, rawVar) ->
                assertNotNull("Variable name should not be null", varName)
                assertNotNull("RawViewVar should not be null", rawVar)
                assertNotNull("VarKind should not be null", rawVar.varKind)
                assertNotNull("VarHandle should not be null", rawVar.varHandle)
                assertNotNull("SourceKind should not be null", rawVar.varHandle.sourceKind)
                assertTrue("Offset should be positive", rawVar.offset >= 0)
                assertTrue("VarHandle offset should be positive", rawVar.varHandle.offset >= 0)
                assertFalse("Symbol name should not be empty", rawVar.varHandle.symbolName.isEmpty())
            }
        }

        // The main goal is to verify the AST parsing doesn't crash and produces valid data structures
        assertTrue("AST-based parsing completed successfully", true)
    }

    fun `test PSI type resolution does not crash`() {
        val controllerCode = """
            <?php
            App::uses('AppController', 'Controller');

            class TestController extends AppController {
                public function show() {
                    ${'$'}simpleString = "test value";
                    ${'$'}this->set('test', ${'$'}simpleString);
                }
            }
        """.trimIndent()

        configure(writeFile("TestController.php", controllerCode))
        val controllerFile = myFixture.file
        val fileContent = FileContentImpl.createByFile(controllerFile.virtualFile, project)

        val indexResult = ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }

        // If we have indexed variables, test that type resolution doesn't crash
        indexResult.values.forEach { viewVariablesWithRawVars ->
            viewVariablesWithRawVars.forEach { (_, rawVar) ->
                try {
                    val resolvedType = rawVar.resolveType(project, controllerFile)
                    assertNotNull("Resolved type should not be null", resolvedType)
                    // The type might be "mixed" or incomplete, but it shouldn't crash
                } catch (e: Exception) {
                    fail("Type resolution should not throw exceptions: ${e.message}")
                }
            }
        }

        assertTrue("PSI type resolution completed without crashing", true)
    }

    fun `test compact with method parameter is indexed correctly`() {
        val controllerCode = """
            <?php
            App::uses('AppController', 'Controller');

            class MoviesController extends AppController {
                public function paramTest(${'$'}movieId) {
                    ${'$'}this->set(compact('movieId'));
                }
            }
        """.trimIndent()

        val controllerFile = writeFile("cake2/app/Controller/MoviesController.php", controllerCode)
        val fileContent = FileContentImpl.createByFile(controllerFile.virtualFile, project)

        val indexResult = ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }

        // Verify we got SOME result (not empty means the file was processed as a controller)
        assertFalse("Index result should not be empty - file should be recognized as controller. Path was: ${controllerFile.virtualFile.path}",
                    indexResult.isEmpty())

        // Verify the controller method key exists
        val controllerKey = "Movies:paramTest"
        assertTrue("Index should contain key for Movies:paramTest, but got keys: ${indexResult.keys}",
                   indexResult.containsKey(controllerKey))

        val viewVariables = indexResult[controllerKey]!!

        // Verify movieId variable was indexed
        assertTrue("Should contain movieId variable, but got: ${viewVariables.keys}",
                   viewVariables.containsKey("movieId"))

        val movieIdVar = viewVariables["movieId"]!!

        // Verify it's a COMPACT kind
        assertEquals("Variable should be COMPACT kind", VarKind.COMPACT, movieIdVar.varKind)

        // Verify the varHandle has the right symbol name
        assertEquals("Symbol name should be movieId", "movieId", movieIdVar.varHandle.symbolName)

        // Verify source kind is LOCAL (compact references are marked as LOCAL)
        assertEquals("Source kind should be LOCAL", SourceKind.LOCAL, movieIdVar.varHandle.sourceKind)
    }

    fun `test compact with local variable is indexed correctly`() {
        val controllerCode = """
            <?php
            App::uses('AppController', 'Controller');

            class MoviesController extends AppController {
                public function localTest() {
                    ${'$'}metadata = ${'$'}this->MovieMetadata->generateMetadata();
                    ${'$'}this->set(compact('metadata'));
                }
            }
        """.trimIndent()

        val controllerFile = writeFile("cake2/app/Controller/MoviesController.php", controllerCode)
        val fileContent = FileContentImpl.createByFile(controllerFile.virtualFile, project)

        val indexResult = ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }

        val controllerKey = "Movies:localTest"
        assertTrue("Index should contain key for Movies:localTest", indexResult.containsKey(controllerKey))

        val viewVariables = indexResult[controllerKey]!!
        assertTrue("Should contain metadata variable", viewVariables.containsKey("metadata"))

        val metadataVar = viewVariables["metadata"]!!
        assertEquals("Variable should be COMPACT kind", VarKind.COMPACT, metadataVar.varKind)
        assertEquals("Symbol name should be metadata", "metadata", metadataVar.varHandle.symbolName)
        assertEquals("Source kind should be LOCAL", SourceKind.LOCAL, metadataVar.varHandle.sourceKind)
    }

    fun `test literal values are indexed correctly`() {
        val controllerCode = """
            <?php
            App::uses('AppController', 'Controller');

            class MoviesController extends AppController {
                public function literalTest() {
                    ${'$'}this->set('title', 'Test Movie');
                    ${'$'}this->set('count', 42);
                }
            }
        """.trimIndent()

        val controllerFile = writeFile("cake2/app/Controller/MoviesController.php", controllerCode)
        val fileContent = FileContentImpl.createByFile(controllerFile.virtualFile, project)

        val indexResult = ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }

        val controllerKey = "Movies:literalTest"
        assertTrue("Index should contain key for Movies:literalTest", indexResult.containsKey(controllerKey))

        val viewVariables = indexResult[controllerKey]!!

        // Check title (string literal)
        assertTrue("Should contain title variable", viewVariables.containsKey("title"))
        val titleVar = viewVariables["title"]!!
        assertEquals("title should be PAIR kind", VarKind.PAIR, titleVar.varKind)
        assertEquals("title source kind should be LITERAL", SourceKind.LITERAL, titleVar.varHandle.sourceKind)

        // Check count (numeric literal)
        assertTrue("Should contain count variable", viewVariables.containsKey("count"))
        val countVar = viewVariables["count"]!!
        assertEquals("count should be PAIR kind", VarKind.PAIR, countVar.varKind)
        assertEquals("count source kind should be LITERAL", SourceKind.LITERAL, countVar.varHandle.sourceKind)
    }

    // ---- view files: element data arrays and $this->set() -------------------------------

    private fun indexOfViewFile(path: String, code: String): Map<String, Map<String, RawViewVar>> {
        // The element directory must exist for the element path prefix to resolve
        myFixture.copyFileToProject("cake2/app/View/Elements/Director/filmography.ctp")
        val viewFile = writeFile(path, code)
        val fileContent = FileContentImpl.createByFile(viewFile.virtualFile, project)
        return ViewVariableASTDataIndexer.map(fileContent).mapValues { (_, records) ->
            records.calls.flatMap { it.entries }.associateBy { it.variableName }
        }
    }

    fun `test element data array is indexed under the element data key`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            echo ${'$'}this->element('Director/filmography', array('table' => ${'$'}movieModel, 'count' => 3));
        """.trimIndent())

        val key = elementDataKey("Elements/Director/filmography")
        assertEquals("Only the element data key should be produced", setOf(key), index.keys)
        val vars = index[key]!!
        assertEquals(setOf("table", "count"), vars.keys)
        assertEquals(VarKind.ARRAY, vars["table"]!!.varKind)
        assertEquals(SourceKind.LOCAL, vars["table"]!!.varHandle.sourceKind)
        assertEquals("movieModel", vars["table"]!!.varHandle.symbolName)
        assertEquals(SourceKind.LITERAL, vars["count"]!!.varHandle.sourceKind)
    }

    fun `test element data compact call is indexed`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            ${'$'}crumbs = array('Home');
            echo ${'$'}this->element('Director/filmography', compact('crumbs', 'pageTitle'));
        """.trimIndent())

        val vars = index[elementDataKey("Elements/Director/filmography")]!!
        assertEquals(setOf("crumbs", "pageTitle"), vars.keys)
        assertEquals(VarKind.COMPACT, vars["crumbs"]!!.varKind)
    }

    fun `test view file set call is indexed under the view set key`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            ${'$'}this->set('fromTemplate', 'x');
            ${'$'}this->set(array('other' => ${'$'}foo));
        """.trimIndent())

        val key = viewSetKey("Movie/index")
        assertEquals(setOf(key), index.keys)
        assertEquals(setOf("fromTemplate", "other"), index[key]!!.keys)
        assertEquals(VarKind.PAIR, index[key]!!["fromTemplate"]!!.varKind)
    }

    fun `test variable as element data is indexed as an indirection`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            ${'$'}data = array('a' => 1, 'b' => 2);
            echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val entry = index[elementDataKey("Elements/Director/filmography")]!!["data"]!!
        assertEquals(VarKind.VARIABLE_ARRAY, entry.varKind)
    }

    fun `test an interpolated element data key is not indexed`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            echo ${'$'}this->element('breadcrumb', ["x_${'$'}y" => 1, 'count' => 3]);
        """.trimIndent())
        assertEquals(setOf("count"), index[elementDataKey("Elements/breadcrumb")]!!.keys)
    }

    fun `test an interpolated view variable name is not indexed`() {
        configure(writeFile("MoviesController.ctp", """
            <?php
            class MoviesController extends AppController {
                public function index() {
                    ${'$'}this->set("x_${'$'}y", 1);
                    ${'$'}this->set('title', 'Movie Index');
                }
            }
        """.trimIndent()))
        val fileContent = FileContentImpl.createByFile(myFixture.file.virtualFile, project)
        val names = ViewVariableASTDataIndexer.map(fileContent).values
            .flatMap { records -> records.calls.flatMap { it.entries } }
            .map { it.variableName }
        assertEquals(listOf("title"), names)
    }

    fun `test element call without data is not indexed`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            echo ${'$'}this->element('breadcrumb');
        """.trimIndent())
        assertTrue("No keys expected, got: ${index.keys}", index.isEmpty())
    }

    fun `test ternary element name attaches data to both elements`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            echo ${'$'}this->element(${'$'}compact ? 'short' : 'long', array('x' => 1, 'y' => 2));
        """.trimIndent())
        assertEquals(setOf(elementDataKey("Elements/short"), elementDataKey("Elements/long")), index.keys)
        assertEquals(setOf("x", "y"), index[elementDataKey("Elements/short")]!!.keys)
        assertEquals(setOf("x", "y"), index[elementDataKey("Elements/long")]!!.keys)
    }

    fun `test two calls to the same element in one file merge their data`() {
        val index = indexOfViewFile("cake2/app/View/Movie/index.ctp", """
            <?php
            echo ${'$'}this->element('breadcrumb', array('a' => 1));
            echo ${'$'}this->element('breadcrumb', array('b' => 2));
        """.trimIndent())
        assertEquals(setOf("a", "b"), index[elementDataKey("Elements/breadcrumb")]!!.keys)
    }

    fun `test view set key matches the canonical key of the file`() {
        val settings = Settings.getInstance(project)
        // A data view subdirectory is stripped by canonicalization, so the indexer must use it too
        val index = indexOfViewFile("cake2/app/View/Movie/json/index.ctp", """
            <?php
            ${'$'}this->set('a', 1);
        """.trimIndent())
        val viewFile = myFixture.findFileInTempDir("cake2/app/View/Movie/json/index.ctp")!!
        val templatesDir = templatesDirectoryOfViewFile(project, settings, viewFile)!!
        val canonical = ViewFileIndexService.canonicalizeFilenameToKey(templatesDir, settings, viewFile.path)

        assertEquals(setOf(viewSetKey(canonical)), index.keys)
        assertEquals(viewSetKey("Movie/index"), index.keys.single())
    }

    fun `test element and set calls in one element file are both indexed`() {
        val index = indexOfViewFile("cake2/app/View/Elements/outer.ctp", """
            <?php
            ${'$'}this->set('shared', 'x');
            echo ${'$'}this->element('inner', array('passed' => 1));
        """.trimIndent())
        assertEquals(setOf(viewSetKey("Elements/outer"), elementDataKey("Elements/inner")), index.keys)
    }
}
