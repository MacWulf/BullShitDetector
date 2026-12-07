package bsd.core

import org.junit.Test

class ModelMessageRedactionTest {
    @Test fun masksSecretsWithoutRemovingUsefulContext() {
        val text="""{"original":"Sugar-free","access_token":"arbitrary-private","client_secret":"another-secret","page":"https://example.org/item?code=private#hidden","email":"a@example.net"}
            |Authorization: Bearer abcdef123456
            |data:image/jpeg;base64,QUJD
            |sk-secretValue9
        """.trimMargin()
        val out=ModelMessageRedaction.redact(text)
        check("Sugar-free" in out && "https://example.org/item" in out)
        listOf("arbitrary-private","another-secret","code=private","hidden","a@example.net","abcdef123456","QUJD","secretValue9")
            .forEach { check(it !in out) { "Unmasked fixture" } }
        check("[truncated]" in ModelMessageRedaction.redact("a".repeat(500_001)))
    }
}
