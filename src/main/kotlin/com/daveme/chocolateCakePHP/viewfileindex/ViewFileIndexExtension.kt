package com.daveme.chocolateCakePHP.viewfileindex

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor

val VIEW_FILE_INDEX_KEY: ID<String, List<ViewReferenceData>> =
    ID.create("com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndex.v2")

/**
 * The references to each template, by its template key, from calls such as `$this->render('index')` and
 * from the actions that render it by their name.
 */
class ViewFileIndexExtension : FileBasedIndexExtension<String, List<ViewReferenceData>>() {

    override fun getName() = VIEW_FILE_INDEX_KEY

    override fun getIndexer(): DataIndexer<String, List<ViewReferenceData>, FileContent> =
        ViewFileDataIndexer

    override fun getKeyDescriptor(): KeyDescriptor<String> =
        EnumeratorStringDescriptor.INSTANCE

    override fun getValueExternalizer(): DataExternalizer<List<ViewReferenceData>> =
        ViewFileDataExternalizer

    override fun getVersion(): Int = 43

    override fun getInputFilter(): FileBasedIndex.InputFilter =
        FileBasedIndex.InputFilter { file -> file.fileType.name == "PHP" }

    override fun dependsOnFileContent(): Boolean = true
}
