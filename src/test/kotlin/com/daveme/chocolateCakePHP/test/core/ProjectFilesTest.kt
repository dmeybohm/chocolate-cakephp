package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class ProjectFilesTest : BasePlatformTestCase() {

    private lateinit var file: VirtualFile
    private lateinit var root: VirtualFile

    override fun setUp() {
        super.setUp()
        file = myFixture.addFileToProject("app/Config/routes.php", "<?php\n").virtualFile
        root = file.parent.parent.parent
    }

    fun `test findRelativeFile finds a file and a directory`() {
        assertEquals(file, findRelativeFile(root, "app/Config/routes.php"))
        assertEquals(file.parent, findRelativeFile(root, "app/Config"))
    }

    fun `test findRelativeFile ignores a leading, a trailing and a doubled slash`() {
        assertEquals(file.parent, findRelativeFile(root, "/app/Config"))
        assertEquals(file.parent, findRelativeFile(root, "app/Config/"))
        assertEquals(file.parent, findRelativeFile(root, "app//Config"))
    }

    fun `test findRelativeFile gives the directory itself for a path with no names`() {
        assertEquals(root, findRelativeFile(root, ""))
        assertEquals(root, findRelativeFile(root, "/"))
    }

    fun `test findRelativeFile gives null for a path that names no file`() {
        assertNull(findRelativeFile(root, "app/Config/missing.php"))
        assertNull(findRelativeFile(null, "app/Config/routes.php"))
    }
}
