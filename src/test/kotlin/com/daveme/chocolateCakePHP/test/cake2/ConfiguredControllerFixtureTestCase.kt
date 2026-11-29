package com.daveme.chocolateCakePHP.test.cake2

abstract class ConfiguredControllerFixtureTestCase : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.addFileToProject("app/Classes.php", """
            <?php
            class AppComponent extends Component {}
            class MovieMetadataComponent extends AppComponent {
                public function generateMetadata() {}
            }
            class UnloadedComponent extends AppComponent {}
            class MyAuthComponent extends AppComponent {}
            class AppModel extends Model {}
            class Movie extends AppModel {}
            class Artist extends AppModel {}
            class User extends AppModel {}
        """.trimIndent())
    }

    protected fun appController(body: String = "") {
        myFixture.addFileToProject("app/Controller/AppController.php", "<?php\nclass AppController extends Controller {\n$body\n}\n")
    }

    protected fun configureController(body: String, action: String) {
        myFixture.configureByText("MoviesController.php", """
            <?php
            class MoviesController extends AppController {
                $body
                public function index() {
                    $action
                }
            }
        """.trimIndent())
    }
}
