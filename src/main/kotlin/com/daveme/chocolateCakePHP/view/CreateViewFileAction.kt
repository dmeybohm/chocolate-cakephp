package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.core.CakeIcons
import com.daveme.chocolateCakePHP.core.createDirectoriesIfMissing
import com.daveme.chocolateCakePHP.core.showErrorDialog
import com.intellij.ide.fileTemplates.FileTemplateManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.InputValidator
import com.intellij.openapi.ui.Messages
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.PsiManager
import com.intellij.psi.codeStyle.CodeStyleManager

/**
 * Work done in the command that created a view file, beyond the file itself.
 */
fun interface ViewFileCreatedHandler {

    /**
     * Called after creating the view file offered at [destinationPath]. Returns where to open
     * in place of the new file, or null to open the file.
     */
    fun viewFileCreated(project: Project, destinationPath: String): Navigatable?
}

/**
 * Creates the view file at [destinationPath] and opens it, asking for the path first when [allowEdit]
 * is set.
 */
class CreateViewFileAction(
    val destinationPath: String = "",
    title: String = "Create Default View File",
    val allowEdit: Boolean = false,
    val onCreated: ViewFileCreatedHandler? = null,
) : AnAction(title, "Create view file", CakeIcons.LOGO_PNG) {

    private val _title = title
    val title: String get() = _title

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.getData(CommonDataKeys.PROJECT) ?: return

        val filePath = if (allowEdit) {
            val userInput = Messages.showInputDialog(
                project,
                "View file path",
                "Create View File",
                Messages.getQuestionIcon(),
                destinationPath,
                object : InputValidator {
                    override fun checkInput(inputString: String?): Boolean = true
                    override fun canClose(inputString: String?): Boolean = true
                }
            )
            if (userInput != null) userInput else null
        } else {
            destinationPath
        } ?: return

        WriteCommandAction.runWriteCommandAction(project, "Create View File", null, Runnable {
            val file = createViewFile(project, filePath) ?: return@Runnable
            val target = onCreated?.viewFileCreated(project, destinationPath)
                ?: OpenFileDescriptor(project, file.virtualFile)
            target.navigate(true)
        })
    }

    override fun update(event: AnActionEvent) {
        val project = event.getData(CommonDataKeys.PROJECT)
        if (project == null || destinationPath == "") {
            event.presentation.isEnabledAndVisible = false
            return
        }
        event.presentation.setEnabledAndVisible(true)
        event.presentation.text = title.mnemonicEscape()
    }
}

/**
 * Creates a view file at the project-relative [filePath] from the view file template, or reports
 * why it could not. Must be called in a write action.
 */
fun createViewFile(project: Project, filePath: String): PsiFile? {
    val text = FileTemplateManager.getInstance(project)
        .getInternalTemplate("CakePHP View File.php")
        .text
    return createProjectFile(project, filePath, text, "Create View File")
}

/**
 * Creates a file containing [text] at the project-relative [filePath], making its directories,
 * or reports why it could not under [errorTitle]. An existing file is left alone. Must be
 * called in a write action.
 */
fun createProjectFile(project: Project, filePath: String, text: String, errorTitle: String): PsiFile? {
    val baseDir = project.guessProjectDir() ?: return null
    if (!filePath.contains('/')) {
        return null
    }
    val filename = filePath.substringAfterLast('/')
    val parentDir = createDirectoriesIfMissing(baseDir, filePath.substringBeforeLast('/'))
    if (parentDir == null) {
        showErrorDialog("Failed to create directories", errorTitle)
        return null
    }
    val parentPsiDir = if (parentDir.isDirectory) PsiManager.getInstance(project).findDirectory(parentDir) else null
    if (parentPsiDir == null) {
        showErrorDialog("Failed to find directory", errorTitle)
        return null
    }
    val child = parentDir.findChild(filename)
    if (child != null && child.exists()) {
        showErrorDialog("File already exists", errorTitle)
        return null
    }
    val psiFile = PsiFileFactory.getInstance(project)
        .createFileFromText(filename, FileTypeManager.getInstance().getFileTypeByFileName(filename), text)
    CodeStyleManager.getInstance(project).reformat(psiFile)
    return parentPsiDir.add(psiFile) as? PsiFile
}

private fun String.mnemonicEscape(): String =
    this.replace("_", "__")

fun createViewActionPopupFromLocations(
    locations: ViewFileLocations,
    useAltLabel: Boolean = false,
    onCreated: ViewFileCreatedHandler? = null,
): DefaultActionGroup {
    val defaultActionGroup = DefaultActionGroup()
    val defaultOptionTitle = if (useAltLabel) {
        "Create ${locations.default.altLabel}"
    } else {
        "Create ${locations.default.label}"
    }
    defaultActionGroup.add(
        CreateViewFileAction(
            title = defaultOptionTitle,
            destinationPath = locations.default.fullPath,
            allowEdit = false,
            onCreated = onCreated,
        )
    )
    locations.others.distinctBy { it.label }.map { other ->
        defaultActionGroup.add(
            CreateViewFileAction(
                title = "Create ${other.label}",
                destinationPath = other.fullPath,
                allowEdit = false,
                onCreated = onCreated,
            )
        )
    }
    defaultActionGroup.addSeparator()
    defaultActionGroup.add(
        CreateViewFileAction(
            title = "Create Custom View File",
            destinationPath = locations.default.fullPath,
            allowEdit = true,
            onCreated = onCreated,
        )
    )
    // A label that can be created in several places has an action for each, spelled out in full:
    val dataViews = locations.dataViews.distinctBy { it.fullPath }
    val repeatedLabels = dataViews.groupBy { it.label }.filterValues { it.size > 1 }.keys
    dataViews.map { dataView ->
        val title = if (dataView.label in repeatedLabels) {
            "Create ${dataView.label} View File ${dataView.fullPath}"
        } else {
            "Create ${dataView.label} View File"
        }
        defaultActionGroup.add(
            CreateViewFileAction(
                title = title,
                destinationPath = dataView.fullPath,
                allowEdit = false,
                onCreated = onCreated,
            )
        )
    }
    return defaultActionGroup
}
