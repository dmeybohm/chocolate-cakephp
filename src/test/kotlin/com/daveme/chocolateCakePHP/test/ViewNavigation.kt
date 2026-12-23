package com.daveme.chocolateCakePHP.test

import com.daveme.chocolateCakePHP.navigation.CakeGotoRelatedItem
import com.daveme.chocolateCakePHP.view.navigation.ToggleBetweenControllerAndViewAction
import com.daveme.chocolateCakePHP.view.navigation.ViewToControllerGotoRelatedProvider
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.TestDialog
import com.intellij.openapi.ui.TestDialogManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.CodeInsightTestFixture

/**
 * The navigation between view files and whatever refers to them.
 */
class ViewNavigation(private val fixture: CodeInsightTestFixture) {

    /**
     * What the toggle action did from a view file.
     */
    data class ToggleResult(val openedFile: String?, val message: String?)

    /**
     * The "go to related" items of [file], as `group: name`.
     */
    fun related(file: PsiFile): Set<String> =
        ViewToControllerGotoRelatedProvider().getItems(file.firstChild)
            .map { "${it.group}: ${(it as CakeGotoRelatedItem).customName}" }
            .toSet()

    /**
     * The elements the "go to related" items of [file] navigate to.
     */
    fun relatedElements(file: PsiFile): List<PsiElement> =
        ViewToControllerGotoRelatedProvider().getItems(file.firstChild).mapNotNull { it.element }

    /**
     * Opens [file], performs the toggle action at its caret, and returns the open files under
     * [templatesRoot], as paths from it.
     */
    fun toggledTemplates(file: PsiFile, templatesRoot: String): List<String> {
        fixture.configureFromExistingVirtualFile(file.virtualFile)
        val action = ToggleBetweenControllerAndViewAction()
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, fixture.project)
            .add(CommonDataKeys.EDITOR, fixture.editor)
            .add(CommonDataKeys.VIRTUAL_FILE, file.virtualFile)
            .build()
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
        return FileEditorManager.getInstance(fixture.project).openFiles
            .filter { it.path.contains(templatesRoot) }
            .map { it.path.substringAfter(templatesRoot) }
    }

    /**
     * Performs the toggle action from [file] and waits for it to finish.
     */
    fun toggle(file: PsiFile): ToggleResult {
        fixture.openFileInEditor(file.virtualFile)
        val project = fixture.project
        var message: String? = null
        val previousDialog = TestDialogManager.setTestDialog(TestDialog { shown ->
            message = shown
            Messages.OK
        })
        try {
            val action = ToggleBetweenControllerAndViewAction()
            val context = SimpleDataContext.builder()
                .add(CommonDataKeys.PROJECT, project)
                .add(CommonDataKeys.EDITOR, fixture.editor)
                .add(CommonDataKeys.VIRTUAL_FILE, file.virtualFile)
                .build()
            action.actionPerformed(TestActionEvent.createTestEvent(action, context))

            val editors = FileEditorManager.getInstance(project)
            fun openedFile() = editors.selectedFiles.firstOrNull()?.takeIf { it != file.virtualFile }
            val deadline = System.currentTimeMillis() + 10_000
            while (message == null && openedFile() == null && System.currentTimeMillis() < deadline) {
                PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
                Thread.sleep(10)
            }
            return ToggleResult(openedFile()?.name, message)
        } finally {
            TestDialogManager.setTestDialog(previousDialog)
        }
    }
}
