package com.daveme.chocolateCakePHP.configuredmember

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor

val CONFIGURED_MEMBER_INDEX_KEY: ID<String, ClassConfiguration> =
    ID.create("com.daveme.chocolateCakePHP.configuredmemberindex.ConfiguredMemberIndex")

/**
 * The members each class is configured to load, by the name of the class, from calls such as
 * `$this->loadComponent('Flash')` and properties such as `$components`.
 */
class ConfiguredMemberIndex : FileBasedIndexExtension<String, ClassConfiguration>() {

    override fun getName() = CONFIGURED_MEMBER_INDEX_KEY

    override fun getIndexer(): DataIndexer<String, ClassConfiguration, FileContent> =
        ConfiguredMemberDataIndexer

    override fun getKeyDescriptor(): KeyDescriptor<String> =
        EnumeratorStringDescriptor.INSTANCE

    override fun getValueExternalizer(): DataExternalizer<ClassConfiguration> =
        ConfiguredMemberDataExternalizer

    override fun getVersion(): Int = 6

    override fun getInputFilter(): FileBasedIndex.InputFilter =
        FileBasedIndex.InputFilter { file ->
            file.fileType.name == "PHP"
        }

    override fun dependsOnFileContent(): Boolean = true
}
