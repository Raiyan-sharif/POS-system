package com.supperpos.core.data.repository

import com.supperpos.core.common.UuidV7
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.model.OutboxOperation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object OutboxPayloadHelper {
    fun createOutboxEntry(
        entityType: String,
        entityId: String,
        operation: OutboxOperation,
        nowMillis: Long,
        fields: Map<String, String>
    ): OutboxEntity {
        val json: JsonObject = buildJsonObject {
            put("id", entityId)
            put("entityType", entityType)
            put("operation", operation.name)
            put("updatedAt", nowMillis)
            fields.forEach { (key, value) -> put(key, value) }
        }
        return OutboxEntity(
            id = UuidV7.generate(nowMillis),
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            payloadJson = json.toString(),
            createdAt = nowMillis
        )
    }

    fun buildFtsPrefixQuery(rawQuery: String): String {
        val tokens = rawQuery.trim()
            .split(Regex("\\s+"))
            .map { token -> token.replace(Regex("[\"*():^~-]"), "").trim() }
            .filter { it.isNotEmpty() }
        return tokens.joinToString(" ") { "$it*" }
    }
}
