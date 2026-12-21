package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.test.ViewNavigation

class ViewToControllerGotoRelatedTest : Cake2BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
        )
    }

    fun `test view navigates to the action it is the default of`() {
        assertEquals(
            setOf("Controllers: MovieController::film_director()"),
            navigation.related(template("Movie/film_director"))
        )
    }

    fun `test view named by the view property navigates to every action that uses it`() {
        assertEquals(
            setOf("Controllers: MovieController::artist()", "Controllers: MovieController::viewFieldTest()"),
            navigation.related(template("Movie/artist"))
        )
    }

    fun `test view named by render navigates to the action`() {
        controller("Director", action = "show", body = "\$this->render('details');")

        assertEquals(
            setOf("Controllers: DirectorController::show()"),
            navigation.related(template("Director/details"))
        )
    }

    fun `test controller file has no related controllers`() {
        template("Director/details")

        assertEmpty(navigation.related(controller("Director", action = "show", body = "\$this->render('details');")))
    }

    fun `test view named in a ternary navigates to the action`() {
        for (view in listOf("ternary_one", "ternary_two")) {
            assertEquals(
                setOf("Controllers: MovieController::ternary_view_test()"),
                navigation.related(template("Movie/$view"))
            )
        }
    }

    fun `test view named in a match navigates to the action`() {
        for (view in listOf("match_one", "match_two")) {
            assertEquals(
                setOf("Controllers: MovieController::match_view_test()"),
                navigation.related(template("Movie/$view"))
            )
        }
    }

    fun `test view named through a local variable navigates to the action`() {
        for (view in listOf("variable_one", "variable_two")) {
            assertEquals(
                setOf("Controllers: MovieController::variable_view_test()"),
                navigation.related(template("Movie/$view"))
            )
        }
    }
}
