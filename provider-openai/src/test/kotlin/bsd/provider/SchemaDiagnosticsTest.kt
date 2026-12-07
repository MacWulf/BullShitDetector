package bsd.provider

import bsd.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.ExperimentalSerializationApi
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

@OptIn(ExperimentalSerializationApi::class)
class SchemaDiagnosticsTest {
    @Serializable
    data class Fixture(val candidates: List<Product>, val definitive: Boolean, val category: ClaimAssessment? = null)
    private val schema = Fixture.serializer().descriptor

    @Test fun distinguishesMissingWrongTypeMalformedUnknownAndEnumWithoutLeakingPayload() {
        val samples = listOf(
            """{"candidates":[]}""" to SchemaProblem(SchemaFailure.MISSING_FIELD,DiagnosticField.DEFINITIVE),
            """{"candidates":[],"definitive":"true"}""" to SchemaProblem(SchemaFailure.WRONG_TYPE,DiagnosticField.DEFINITIVE),
            """{"candidates":[{"brand":"secret","name":"secret","variant":[],"provenance":[]}],"definitive":true}""" to SchemaProblem(SchemaFailure.WRONG_TYPE,DiagnosticField.VARIANT),
            """{"candidates":[],"definitive":true,"Bearer secret":1}""" to SchemaProblem(SchemaFailure.UNKNOWN_FIELD,DiagnosticField.ROOT),
            """{"candidates":[],"definitive":true,"category":"secret"}""" to SchemaProblem(SchemaFailure.INVALID_ENUM,DiagnosticField.CATEGORY),
            "{" to SchemaProblem(SchemaFailure.INVALID_JSON,DiagnosticField.ROOT)
        )
        for ((body,expected) in samples) {
            val result=schemaProblem(body,schema)
            assertEquals(expected,result)
            assertFalse(result.toString().contains("secret"))
        }
    }
}
