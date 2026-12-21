package com.daveme.chocolateCakePHP.test.cake2

/**
 * Smoke tests for the fast paths that decide whether a variable is set for a view.
 */
class ViewVariablePerformanceTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    fun `test static pattern suppression works`() {
        controller(action = "artist", body = "\$metadata = array(); \$this->set(compact('metadata'));")
        assertEmpty(undefinedVariables(template("Movie/artist", "echo \$metadata;")))
    }

    fun `test dynamic pattern suppression works`() {
        controller(action = "artist", body = "\$vars = array('movie' => 'Up'); \$this->set(\$vars);")
        assertEmpty(undefinedVariables(template("Movie/artist", "echo \$movie;")))
    }
}
