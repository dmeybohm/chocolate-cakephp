package com.daveme.chocolateCakePHP.test.cake2


abstract class HelperFixtureTestCase : Cake2BaseTestCase() {

    protected fun addHelpers(vararg htmlHelperSubclasses: String) {
        val subclasses = htmlHelperSubclasses.joinToString("\n") { "class $it extends HtmlHelper {}" }
        writeFile(
            "cake2/app/View/Helper/Helpers.php",
            "<?php\nclass HtmlHelper {}\n$subclasses\n"
        )
    }

    protected fun addController(name: String, parent: String, body: String) {
        writeFile("cake2/app/Controller/$name.php", "<?php\nclass $name extends $parent {\n$body\n}\n")
    }

    protected fun addPluginController(name: String, parent: String, body: String) {
        writeFile(
            "cake2/app/Plugin/Foo/Controller/$name.php",
            "<?php\nclass $name extends $parent {\n$body\n}\n"
        )
    }

    protected fun htmlAlias(className: String): String =
        "public \$helpers = array('Html' => array('className' => '$className'));\n"

    protected fun htmlTypeIn(path: String): Set<String> {
        configure(writeFile(path, "<?php\n\$this->H<caret>tml;\n"))
        return fieldTypeAtCaret()
    }
}
