package com.example.new_plugin.webhook

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WebhookRoutesTest {
    private val secret = "test-webhook-secret"
    private val testDirectories = mutableListOf<java.nio.file.Path>()

    @AfterTest
    fun cleanUp() {
        testDirectories.forEach { directory ->
            val database = directory.resolve("test.sqlite")
            Files.deleteIfExists(database.resolveSibling("test.sqlite-wal"))
            Files.deleteIfExists(database.resolveSibling("test.sqlite-shm"))
            Files.deleteIfExists(database)
            Files.deleteIfExists(directory)
        }
        testDirectories.clear()
    }

    @Test
    fun `accepts a correctly signed event and stores it once`() = testApplication {
        val store = newStore()
        application { edfaPayWebhookModule(secret, store) }
        val body = """{"transactionId":"tx-1","orderId":"order-1","amount":12.5,"currencyCode":"682","status":"Approved","type":"Purchase"}"""

        val response = client.post("/webhooks/edfapay") {
            contentType(ContentType.Application.Json)
            header("X-EdfaPay-Signature", signature(body))
            setBody(body)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1L, store.eventCount())
    }

    @Test
    fun `rejects an invalid signature without storing the event`() = testApplication {
        val store = newStore()
        application { edfaPayWebhookModule(secret, store) }

        val response = client.post("/webhooks/edfapay") {
            contentType(ContentType.Application.Json)
            header("X-EdfaPay-Signature", "0".repeat(64))
            setBody("""{"transactionId":"tx-1","status":"Approved"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(0L, store.eventCount())
    }

    @Test
    fun `acknowledges repeated delivery without duplicating the event`() = testApplication {
        val store = newStore()
        application { edfaPayWebhookModule(secret, store) }
        val body = """{"trans_id":"tx-2","order_id":"order-2","result":"SUCCESS","action":"SALE"}"""

        repeat(2) {
            val response = client.post("/webhooks/edfapay") {
                contentType(ContentType.Application.Json)
                header("X-EdfaPay-Signature", signature(body))
                setBody(body)
            }
            assertEquals(HttpStatusCode.OK, response.status)
        }

        assertEquals(1L, store.eventCount())
    }

    @Test
    fun `does not replace a final transaction state with a late intermediate event`() = testApplication {
        val store = newStore()
        application { edfaPayWebhookModule(secret, store) }
        val finalBody = """{"transactionId":"tx-4","orderId":"order-4","status":"Approved","type":"Purchase"}"""
        val lateBody = """{"transactionId":"tx-4","orderId":"order-4","status":"Pending","type":"Purchase"}"""

        listOf(finalBody, lateBody).forEach { body ->
            val response = client.post("/webhooks/edfapay") {
                contentType(ContentType.Application.Json)
                header("X-EdfaPay-Signature", signature(body))
                setBody(body)
            }
            assertEquals(HttpStatusCode.OK, response.status)
        }

        assertEquals("Approved", store.transactionStatus("tx-4"))
        assertEquals(2L, store.eventCount())
    }

    @Test
    fun `rejects payloads larger than the configured limit`() = testApplication {
        val store = newStore()
        application { edfaPayWebhookModule(secret, store) }
        val body = """{"transactionId":"tx-3","status":"Approved","padding":"${"x".repeat(70 * 1024)}"}"""

        val response = client.post("/webhooks/edfapay") {
            contentType(ContentType.Application.Json)
            header("X-EdfaPay-Signature", signature(body))
            header(HttpHeaders.ContentLength, body.toByteArray().size.toString())
            setBody(body)
        }

        assertEquals(HttpStatusCode(413, "Payload Too Large"), response.status)
        assertEquals(0L, store.eventCount())
    }

    private fun newStore(): WebhookStore {
        val directory = Files.createTempDirectory("edfapay-webhook-test")
        testDirectories.add(directory)
        return WebhookStore("jdbc:sqlite:${directory.resolve("test.sqlite")}")
    }

    private fun signature(body: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(body.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }
}
