package com.daveme.chocolateCakePHP.view.asset.index

import com.daveme.chocolateCakePHP.view.asset.AssetKind
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor
import java.io.DataInput
import java.io.DataOutput

val ASSET_USAGE_INDEX_KEY: ID<String, List<AssetUsageData>> =
    ID.create("com.daveme.chocolateCakePHP.view.assetusageindex.AssetUsageIndex")

/**
 * A string literal naming an asset in a view helper call, at [offset] in its file.
 */
data class AssetUsageData(
    val kind: AssetKind,
    val offset: Int,
)

/**
 * The asset helper calls in PHP files, keyed by the name of the file each one can end up at.
 */
class AssetUsageIndex : FileBasedIndexExtension<String, List<AssetUsageData>>() {

    override fun getName() = ASSET_USAGE_INDEX_KEY

    override fun getIndexer(): DataIndexer<String, List<AssetUsageData>, FileContent> =
        AssetUsageDataIndexer

    override fun getKeyDescriptor(): KeyDescriptor<String> =
        EnumeratorStringDescriptor.INSTANCE

    override fun getValueExternalizer(): DataExternalizer<List<AssetUsageData>> =
        AssetUsageDataExternalizer

    override fun getVersion(): Int = 1

    override fun getInputFilter(): FileBasedIndex.InputFilter =
        FileBasedIndex.InputFilter { file -> file.fileType.name == "PHP" }

    override fun dependsOnFileContent(): Boolean = true
}

object AssetUsageDataExternalizer : DataExternalizer<List<AssetUsageData>> {

    override fun save(out: DataOutput, value: List<AssetUsageData>) {
        out.writeInt(value.size)
        value.forEach { data ->
            out.writeByte(data.kind.ordinal)
            out.writeInt(data.offset)
        }
    }

    override fun read(`in`: DataInput): List<AssetUsageData> {
        val size = `in`.readInt()
        val kinds = AssetKind.values()
        return List(size) {
            AssetUsageData(
                kind = kinds[`in`.readByte().toInt()],
                offset = `in`.readInt(),
            )
        }
    }
}
