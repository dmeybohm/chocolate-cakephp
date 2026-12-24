package com.daveme.chocolateCakePHP.asset

import com.intellij.util.io.DataExternalizer
import java.io.DataInput
import java.io.DataOutput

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
