package com.daveme.chocolateCakePHP.view.asset

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.isRecognizedAsset
import com.daveme.chocolateCakePHP.cake.webrootOfFile
import com.daveme.chocolateCakePHP.navigation.getScreenPoint
import com.daveme.chocolateCakePHP.navigation.openNavigationTargets
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.psi.PsiElement
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.concurrency.AppExecutorUtil
import java.awt.Point
import java.awt.event.MouseEvent
import kotlin.math.max

/**
 * Navigates from an asset file to the view helper calls that include it.
 */
class GotoAssetUsagesAction : AnAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
        if (project == null || file == null) {
            e.presentation.isEnabledAndVisible = false
            return
        }
        val settings = Settings.getInstance(project)
        val webroot = if (settings.enabled) webrootOfFile(settings, file) else null
        e.presentation.isEnabledAndVisible = webroot != null && isRecognizedAsset(file, webroot)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val settings = Settings.getInstance(project)
        val editor = e.getData(CommonDataKeys.EDITOR)
        val point = (e.inputEvent as? MouseEvent)?.getScreenPoint()

        ReadAction.nonBlocking<List<PsiElement>> {
            assetUsages(project, settings, file)
        }
            .inSmartMode(project)
            .expireWith(settings)
            .finishOnUiThread(ModalityState.defaultModalityState()) { targets ->
                openNavigationTargets(project, targets, editor, point?.let {
                    RelativePoint(Point(max(0, it.x - 400), it.y))
                })
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }
}
