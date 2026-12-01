package com.example.new_plugin.webhook

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private const val MAX_WEBHOOK_BYTES = 64 * 1024
private const val SIGNATURE_HEADER = "X-EdfaPay-Signature"

fun Application.edfaPayWebhookModule(secret: String, store: WebhookStore) {
    require(secret.isNotBlank()) { "EDFAPAY_WEBHOOK_SECRET must be set." }

    routing {
        get("/health") {
            call.respondJson(HttpStatusCode.OK, """{"status":"ok"}""")
        }

        post("/webhooks/edfapay") {
            if (!call.request.contentType().match(ContentType.Application.Json)) {
                call.respondJson(HttpStatusCode.UnsupportedMediaType, """{"error":"expected application/json"}""")
                return@post
            }
            val contentLength = call.request.contentLength()
            if (contentLength != null && contentLength > MAX_WEBHOOK_BYTES) {
                call.respondJson(HttpStatusCode(413, "Payload Too Large"), """{"error":"payload too large"}""")
                return@post
            }

            val rawBody = call.receiveChannel()
                .toInputStream()
                .use { it.readNBytes(MAX_WEBHOOK_BYTES + 1) }
            if (rawBody.size > MAX_WEBHOOK_BYTES) {
                call.respondJson(HttpStatusCode(413, "Payload Too Large"), """{"error":"payload too large"}""")
                return@post
            }

            val receivedSignature = call.request.headers[SIGNATURE_HEADER]
            if (!verifySignature(secret, rawBody, receivedSignature)) {
                call.respondJson(HttpStatusCode.Unauthorized, """{"error":"invalid webhook signature"}""")
                return@post
            }

            val event = try {
                parseEvent(rawBody)
            } catch (failure: SerializationException) {
                call.respondJson(HttpStatusCode.BadRequest, """{"error":"invalid JSON payload"}""")
                return@post
            } catch (failure: IllegalArgumentException) {
                call.respondJson(HttpStatusCode.BadRequest, """{"error":"invalid webhook payload"}""")
                return@post
            }

            val accepted = store.record(event)
            call.respondJson(
                HttpStatusCode.OK,
                if (accepted) """{"accepted":true,"duplicate":false}"""
                else """{"accepted":true,"duplicate":true}""",
            )
        }
    }
}

private suspend fun io.ktor.server.application.ApplicationCall.respondJson(
    status: HttpStatusCode,
    body: String,
) {
    respondText(body, ContentType.Application.Json, status)
}

private fun verifySignature(secret: String, body: ByteArray, signature: String?): Boolean {
    if (signature == null || !signature.matches(Regex("^[0-9a-fA-F]{64}$"))) return false
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val expected = mac.doFinal(body)
    val supplied = signature.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    return MessageDigest.isEqual(expected, supplied)
}

private fun parseEvent(rawBody: ByteArray): EdfaPayEvent {
    val json = Json.parseToJsonElement(rawBody.toString(Charsets.UTF_8)).jsonObject
    fun field(vararg names: String): String? =
        names.firstNotNullOfOrNull { name -> json[name]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

    val transactionId = field("transactionId", "trans_id")
        ?: throw IllegalArgumentException("missing transaction ID")
    val status = field("status", "result")
        ?: throw IllegalArgumentException("missing transaction status")
    val eventHash = MessageDigest.getInstance("SHA-256")
        .digest(rawBody)
        .joinToString("") { byte -> "%02x".format(byte) }

    return EdfaPayEvent(
        transactionId = transactionId,
        orderId = field("orderId", "order_id"),
        amount = field("amount"),
        currency = field("currencyCode", "currency"),
        status = status,
        type = field("type", "action"),
        eventHash = eventHash,
    )
}
