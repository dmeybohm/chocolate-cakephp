package com.daveme.chocolateCakePHP.view.template.index

import com.intellij.util.io.DataExternalizer
import java.io.DataInput
import java.io.DataOutput

object ViewReferenceDataExternalizer : DataExternalizer<List<ViewReferenceData>> {

    override fun save(out: DataOutput, value: List<ViewReferenceData>) {
        out.writeInt(value.size)
        value.forEach { data ->
            out.writeUTF(data.methodName)
            out.writeByte(data.elementType.ordinal)
            out.writeInt(data.offset)
            out.writeBoolean(data.pluginPrefix != null)
            data.pluginPrefix?.let { out.writeUTF(it) }
            out.writeBoolean(data.containingMethod != null)
            data.containingMethod?.let { out.writeUTF(it) }
            out.writeBoolean(data.relativeName != null)
            data.relativeName?.let { out.writeUTF(it) }
        }
    }

    override fun read(`in`: DataInput): List<ViewReferenceData> {
        val size = `in`.readInt()
        return List(size) {
            ViewReferenceData(
                methodName = `in`.readUTF(),
                elementType = ElementType.values()[`in`.readByte().toInt()],
                offset = `in`.readInt(),
                pluginPrefix = if (`in`.readBoolean()) `in`.readUTF() else null,
                containingMethod = if (`in`.readBoolean()) `in`.readUTF() else null,
                relativeName = if (`in`.readBoolean()) `in`.readUTF() else null
            )
        }
    }

}