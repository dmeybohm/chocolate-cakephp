package com.daveme.chocolateCakePHP.ui

import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ElementProducer

/**
 * A toolbar for [table] whose add, edit and remove actions are set by the caller.
 */
internal fun <T> toolbarFor(table: TableView<T>): ToolbarDecorator =
    ToolbarDecorator.createDecorator(table, object : ElementProducer<T> {
        override fun createElement(): T? = null

        override fun canCreateElement(): Boolean = true
    })
