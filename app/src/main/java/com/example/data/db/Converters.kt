package com.example.data.db

import com.example.data.model.ColumnType
import com.example.data.model.SaveColumnConfig
import com.example.data.model.defaultSaveColumns
import org.json.JSONArray
import org.json.JSONObject

object Converters {
    fun fromSaveColumns(columns: List<SaveColumnConfig>): String {
        val arr = JSONArray()
        columns.forEach { col ->
            val obj = JSONObject()
            obj.put("type", col.type.name)
            obj.put("label", col.label)
            obj.put("value", col.value)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun toSaveColumns(raw: String): List<SaveColumnConfig> {
        if (raw.isBlank()) return defaultSaveColumns()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<SaveColumnConfig>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val typeStr = obj.optString("type", ColumnType.COOKIE_KEY_VALUE.name)
                val type = ColumnType.entries.firstOrNull { it.name == typeStr } ?: ColumnType.CUSTOM
                val label = obj.optString("label", type.displayName)
                val value = obj.optString("value", "")
                result.add(SaveColumnConfig(type = type, label = label, value = value))
            }
            if (result.isEmpty()) defaultSaveColumns() else result
        }.getOrElse { defaultSaveColumns() }
    }
}
