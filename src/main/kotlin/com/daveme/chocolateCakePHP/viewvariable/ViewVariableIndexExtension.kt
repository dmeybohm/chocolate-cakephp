package com.daveme.chocolateCakePHP.viewvariable

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor

val VIEW_VARIABLE_INDEX_KEY: ID<ViewVariablesKey, ViewVariablesWithRawVars> =
    ID.create("com.daveme.chocolateCakePHP.viewvariableindex.v4")

/**
 * The variables each action and view file sets with calls such as `$this->set('movies', $movies)`, and
 * those passed to each element.
 */
class ViewVariableIndexExtension : FileBasedIndexExtension<ViewVariablesKey, ViewVariablesWithRawVars>() {

    override fun getName() = VIEW_VARIABLE_INDEX_KEY

    override fun getIndexer(): DataIndexer<ViewVariablesKey, ViewVariablesWithRawVars, FileContent> =
        ViewVariableDataIndexer

    override fun getKeyDescriptor(): KeyDescriptor<String> =
        EnumeratorStringDescriptor.INSTANCE

    override fun getValueExternalizer(): DataExternalizer<ViewVariablesWithRawVars> =
        ViewVariableDataExternalizer

    override fun getVersion(): Int = 30

    override fun getInputFilter(): FileBasedIndex.InputFilter =
        FileBasedIndex.InputFilter { file -> file.fileType.name == "PHP" }

    override fun dependsOnFileContent(): Boolean = true
}
