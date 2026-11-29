package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.model.CustomFinderGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.Method

class BehaviorFinderTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Model/Behavior/AuditBehavior.php",
            "cake5/src5/Model/Behavior/CounterCacheBehavior.php",
            "cake5/src5/Model/Behavior/FindersMappedBehavior.php",
            "cake5/src5/Model/Behavior/SluggableBehavior.php",
            "cake5/src5/Model/Table/ChildPagesTable.php",
            "cake5/src5/Model/Table/MoviesTable.php",
            "cake5/src5/Model/Table/PagesTable.php",
            "cake5/src5/Model/Table/RepeatPagesTable.php",
        )
    }

    private fun finderTargets(body: String): List<String> {
        configure(controller(body = body))
        return gotoTargets<CustomFinderGotoDeclarationHandler>()
            .map { it as Method }
            .map { "${it.containingClass!!.name}::${it.name}" }
    }

    fun `test find offers the finders of the attached behaviors`() {
        val result = completionsInController("\$this->Pages->find('<caret>');")

        assertContainsElements(result, "slugged", "audited", "children", "path", "treeList")
        assertEquals(1, result.count { it == "slugged" })
        assertDoesntContain(result, "latest", "oldest", "recent")
        assertEquals(" (AuditBehavior)", tailTextOf("audited"))
        assertEquals(" (TreeBehavior)", tailTextOf("children"))
    }

    fun `test a behavior finder navigates to the behavior method`() {
        assertEquals(
            listOf("AuditBehavior::findAudited"),
            finderTargets("\$this->Pages->find('aud<caret>ited');")
        )
    }

    fun `test a table finder shadows the behavior finder of the same name`() {
        assertEquals(
            listOf("PagesTable::findSlugged"),
            finderTargets("\$this->Pages->find('slug<caret>ged');")
        )
    }

    fun `test a core behavior finder navigates to the core class`() {
        assertEquals(
            listOf("TreeBehavior::findTreeList"),
            finderTargets("\$this->Pages->find('tree<caret>List');")
        )
    }

    fun `test find on a query offers the behavior finders`() {
        val result = completionsInController("\$this->Pages->find()->find('<caret>');")

        assertContainsElements(result, "slugged", "audited", "children", "path", "treeList")
    }

    fun `test a child table offers its parent's behavior finders`() {
        val result = completionsInController("\$this->ChildPages->find('<caret>');")

        assertContainsElements(result, "slugged", "audited", "children", "path", "treeList")
    }

    fun `test a table without behaviors offers only its own finders`() {
        val result = completionsInController("\$this->Movies->find('<caret>');")

        assertContainsElements(result, "ownedBy")
        assertDoesntContain(result, "audited", "children", "path", "treeList", "slugged")
    }

    fun `test a half-mapped behavior offers only its mapped finders`() {
        val result = completionsInController("\$this->RepeatPages->find('<caret>');")

        assertContainsElements(result, "recent", "audited", "slugged", "children")
        assertDoesntContain(result, "latest", "oldest")
    }

    fun `test a dotted alias with a className is a separate behavior`() {
        writeFile("cake5/src5/Model/Table/AliasedPagesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Table;

        class AliasedPagesTable extends Table
        {
            public function initialize(array ${'$'}config): void
            {
                ${'$'}this->addBehavior('Audit');
                ${'$'}this->addBehavior('Probe.Audit', ['className' => 'Sluggable']);
            }
        }
        """.trimIndent())

        val result = completionsInController("\$this->AliasedPages->find('<caret>');")

        assertContainsElements(result, "audited", "slugged")
    }

    private fun writeConstantConfigBehavior() {
        writeFile("cake5/src5/Model/Behavior/ConstantConfigBehavior.php", """
        <?php
        namespace App\Model\Behavior;

        use Cake\ORM\Behavior;
        use Cake\ORM\Query\SelectQuery;

        class ConstantConfigBehavior extends Behavior
        {
            protected const CONFIG = ['implementedFinders' => ['recent' => 'findLatest']];

            protected array ${'$'}_defaultConfig = self::CONFIG;

            public function findLatest(SelectQuery ${'$'}query): SelectQuery
            {
                return ${'$'}query;
            }

            public function findOldest(SelectQuery ${'$'}query): SelectQuery
            {
                return ${'$'}query;
            }
        }
        """.trimIndent())
    }

    private fun writeTable(name: String, initialize: String) {
        writeFile("cake5/src5/Model/Table/${name}Table.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Table;

        class ${name}Table extends Table
        {
            public function initialize(array ${'$'}config): void
            {
                $initialize
            }
        }
        """.trimIndent())
    }

    fun `test an explicit finder map is offered when the default config is unreadable`() {
        writeConstantConfigBehavior()
        writeTable("ConstantPages", "\$this->addBehavior('ConstantConfig', ['implementedFinders' => ['oldest' => 'findOldest']]);")

        val result = completionsInController("\$this->ConstantPages->find('<caret>');")

        assertContainsElements(result, "oldest")
        assertDoesntContain(result, "recent", "latest")
    }

    fun `test an unreadable default config without a finder map offers no finders`() {
        writeConstantConfigBehavior()
        writeTable("PlainConstantPages", "\$this->addBehavior('ConstantConfig');")

        val result = completionsInController("\$this->PlainConstantPages->find('<caret>');")

        assertDoesntContain(result, "oldest", "recent", "latest")
    }

    fun `test a behavior with an unread className offers no finders`() {
        writeTable("UnreadClassPages", "\$this->addBehavior('Audit', ['className' => \$auditClass]);")

        val result = completionsInController("\$this->UnreadClassPages->find('<caret>');")

        assertDoesntContain(result, "audited")
    }
}
