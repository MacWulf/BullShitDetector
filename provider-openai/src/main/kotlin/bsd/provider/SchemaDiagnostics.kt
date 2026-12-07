package bsd.provider

import bsd.core.DiagnosticEvent
import bsd.core.DiagnosticField
import bsd.core.Diagnostics
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.json.*
import java.util.Locale

internal enum class ResponseStage { IDENTIFICATION, EXTRACTION, RESEARCH }
internal enum class SchemaFailure { FRAMING, INVALID_JSON, MISSING_FIELD, UNKNOWN_FIELD, WRONG_TYPE, INVALID_ENUM, OTHER }

internal data class SchemaProblem(val failure: SchemaFailure, val field: DiagnosticField)

@OptIn(ExperimentalSerializationApi::class)
internal fun schemaProblem(body: String, schema: SerialDescriptor): SchemaProblem {
    val tree = try { Json.parseToJsonElement(body) } catch (_: IllegalArgumentException) {
        return SchemaProblem(SchemaFailure.INVALID_JSON, DiagnosticField.ROOT)
    }
    fun knownField(name: String): DiagnosticField {
        val key = name.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").uppercase(Locale.ROOT)
        return DiagnosticField.entries.firstOrNull { it.name == key } ?: DiagnosticField.OTHER_KNOWN_FIELD
    }
    fun inspect(node: JsonElement, desc: SerialDescriptor, field: DiagnosticField, depth: Int): SchemaProblem? {
        // Bound diagnostic-only traversal independently from production validation.
        if (depth > 12) return SchemaProblem(SchemaFailure.OTHER,field)
        fun wrong() = SchemaProblem(SchemaFailure.WRONG_TYPE,field)
        if (node == JsonNull) return if (desc.isNullable) null else wrong()
        return when (desc.kind) {
            StructureKind.CLASS, StructureKind.OBJECT -> {
                if (node !is JsonObject) return wrong()
                val fields = (0 until desc.elementsCount).associateBy { desc.getElementName(it) }
                if (node.keys.any { it !in fields }) return SchemaProblem(SchemaFailure.UNKNOWN_FIELD,field)
                for ((name,index) in fields) {
                    val child = node[name]
                    val location = knownField(name)
                    if (child == null) {
                        if (!desc.isElementOptional(index)) return SchemaProblem(SchemaFailure.MISSING_FIELD,location)
                    } else inspect(child,desc.getElementDescriptor(index),location,depth+1)?.let { return it }
                }
                null
            }
            StructureKind.LIST -> {
                if (node !is JsonArray) return wrong()
                for (child in node.take(64)) inspect(child,desc.getElementDescriptor(0),field,depth+1)?.let { return it }
                null
            }
            SerialKind.ENUM -> {
                if (node !is JsonPrimitive || !node.isString) return wrong()
                if ((0 until desc.elementsCount).none { desc.getElementName(it) == node.content })
                    SchemaProblem(SchemaFailure.INVALID_ENUM,field) else null
            }
            is PrimitiveKind -> {
                if (node !is JsonPrimitive) return wrong()
                val valid = when(desc.kind) {
                    PrimitiveKind.STRING, PrimitiveKind.CHAR -> node.isString
                    PrimitiveKind.BOOLEAN -> !node.isString && node.booleanOrNull != null
                    PrimitiveKind.BYTE, PrimitiveKind.SHORT, PrimitiveKind.INT -> !node.isString && node.intOrNull != null
                    PrimitiveKind.LONG -> !node.isString && node.longOrNull != null
                    PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> !node.isString && node.doubleOrNull?.isFinite() == true
                    else -> true
                }
                if (valid) null else wrong()
            }
            else -> null
        }
    }
    return inspect(tree,schema,DiagnosticField.ROOT,0) ?: SchemaProblem(SchemaFailure.OTHER,DiagnosticField.ROOT)
}

internal fun reportSchema(stage: ResponseStage, problem: SchemaProblem) {
    Diagnostics.record(DiagnosticEvent.STRUCTURED_SCHEMA_DETAIL, stage.ordinal+1, problem.failure.ordinal+1, problem.field.ordinal)
}
