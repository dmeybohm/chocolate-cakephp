package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.helper.ViewHelperInViewTypeProvider
import com.daveme.chocolateCakePHP.view.variable.ViewVariableTypeProvider
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Variable

class DisabledPluginTypeProvidersTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/Controller/Component/MovieMetadataComponent.php",
            "cake5/src5/View/AppView.php",
            "cake5/src5/Model/Table/MoviesTable.php",
        )
    }

    private fun disablePlugin() = updateSettings {
        autoDetect = false
        cakeThreeOrLaterForceEnabled = false
        cakeTwoForceEnabled = false
    }

    fun `test a view variable is not completed while the plugin is disabled`() {
        configure(template("Movie/film_director", "echo \$moviesTable<caret>;"))
        val variable = PsiTreeUtil.getParentOfType(
            myFixture.file.findElementAt(myFixture.caretOffset - 1), Variable::class.java
        )!!
        val provider = ViewVariableTypeProvider()
        val signature = provider.getType(variable)!!.types.single()
        assertNotNull(provider.complete(signature, project))

        disablePlugin()

        assertNull(provider.complete(signature, project))
    }

    fun `test a helper of a view is not completed while the plugin is disabled`() {
        configure(template("Movie/film_director", "echo \$this->Html<caret>;"))
        val field = PsiTreeUtil.getParentOfType(
            myFixture.file.findElementAt(myFixture.caretOffset - 1), FieldReference::class.java
        )!!
        val provider = ViewHelperInViewTypeProvider()
        val signature = provider.getType(field)!!.types.single()
        assertNotNull(provider.complete(signature, project))

        disablePlugin()

        assertNull(provider.complete(signature, project))
    }
}
