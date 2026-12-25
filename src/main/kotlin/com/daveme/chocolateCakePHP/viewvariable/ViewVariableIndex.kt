package com.daveme.chocolateCakePHP.viewvariable

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor

/**
 * The variables each action and view file sets with calls such as `$this->set('movies', $movies)`, and
 * those passed to each element.
 */
class ViewVariableIndex : FileBasedIndexExtension<ViewVariablesKey, ViewVariablesWithRawVars>() {

    override fun getName() = VIEW_VARIABLE_INDEX_KEY

    override fun getIndexer(): DataIndexer<ViewVariablesKey, ViewVariablesWithRawVars, FileContent> =
        ViewVariableDataIndexer

    override fun getKeyDescriptor(): KeyDescriptor<String> =
        EnumeratorStringDescriptor.INSTANCE

    override fun getValueExternalizer(): DataExternalizer<ViewVariablesWithRawVars> =
        ViewVariableDataExternalizer

    override fun getVersion(): Int = 30

    override fun getInputFilter(): FileBasedIndex.InputFilter =
        FileBasedIndex.InputFilter { file ->
            val isEqual = file.fileType.name == "PHP"
            isEqual
        }

    override fun dependsOnFileContent(): Boolean = true
}
