package com.example.new_plugin.webhook

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.nio.file.Files
import java.nio.file.Path

fun main() {
    val secret = requireNotNull(System.getenv("EDFAPAY_WEBHOOK_SECRET")) {
        "Set EDFAPAY_WEBHOOK_SECRET to the webhook secret configured in EdfaPay."
    }
    val databasePath = Path.of(
        System.getenv("EDFAPAY_WEBHOOK_DATABASE")
            ?: "data/edfapay-webhooks.sqlite",
    ).toAbsolutePath()
    Files.createDirectories(databasePath.parent)
    val store = WebhookStore("jdbc:sqlite:$databasePath")
    val host = System.getenv("HOST") ?: "0.0.0.0"
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080

    embeddedServer(Netty, host = host, port = port) {
        edfaPayWebhookModule(secret, store)
    }.start(wait = true)
}
