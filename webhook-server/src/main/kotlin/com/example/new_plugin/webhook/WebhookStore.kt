package com.example.new_plugin.webhook

import java.sql.DriverManager

data class EdfaPayEvent(
    val transactionId: String,
    val orderId: String?,
    val amount: String?,
    val currency: String?,
    val status: String,
    val type: String?,
    val eventHash: String,
)

class WebhookStore(private val jdbcUrl: String) {
    init {
        DriverManager.getConnection(jdbcUrl).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA journal_mode=WAL")
                statement.execute("PRAGMA busy_timeout=5000")
                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS edfapay_webhook_events (
                        event_hash TEXT PRIMARY KEY,
                        transaction_id TEXT NOT NULL,
                        received_at TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS edfapay_transactions (
                        transaction_id TEXT PRIMARY KEY,
                        order_id TEXT,
                        amount TEXT,
                        currency TEXT,
                        status TEXT NOT NULL,
                        type TEXT,
                        updated_at TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }

    fun record(event: EdfaPayEvent): Boolean {
        DriverManager.getConnection(jdbcUrl).use { connection ->
            connection.autoCommit = false
            try {
                val inserted = connection.prepareStatement(
                    """
                    INSERT OR IGNORE INTO edfapay_webhook_events(event_hash, transaction_id, received_at)
                    VALUES (?, ?, ?)
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, event.eventHash)
                    statement.setString(2, event.transactionId)
                    statement.setString(3, java.time.Instant.now().toString())
                    statement.executeUpdate() == 1
                }

                if (!inserted) {
                    connection.commit()
                    return false
                }

                connection.prepareStatement(
                    """
                    INSERT INTO edfapay_transactions(
                        transaction_id, order_id, amount, currency, status, type, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(transaction_id) DO UPDATE SET
                        order_id = COALESCE(excluded.order_id, edfapay_transactions.order_id),
                        amount = COALESCE(excluded.amount, edfapay_transactions.amount),
                        currency = COALESCE(excluded.currency, edfapay_transactions.currency),
                        status = excluded.status,
                        type = COALESCE(excluded.type, edfapay_transactions.type),
                        updated_at = excluded.updated_at
                    WHERE UPPER(edfapay_transactions.status) IN ('PENDING', 'REDIRECT', '3DS')
                       OR UPPER(excluded.status) IN (
                           'APPROVED', 'SUCCESS', 'SETTLED', 'DECLINED', 'FAILED', 'FAILURE', 'REFUND'
                       )
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, event.transactionId)
                    statement.setString(2, event.orderId)
                    statement.setString(3, event.amount)
                    statement.setString(4, event.currency)
                    statement.setString(5, event.status)
                    statement.setString(6, event.type)
                    statement.setString(7, java.time.Instant.now().toString())
                    statement.executeUpdate()
                }
                connection.commit()
                return true
            } catch (failure: Exception) {
                connection.rollback()
                throw failure
            } finally {
                connection.autoCommit = true
            }
        }
    }

    fun eventCount(): Long =
        DriverManager.getConnection(jdbcUrl).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT COUNT(*) FROM edfapay_webhook_events").use { result ->
                    check(result.next())
                    result.getLong(1)
                }
            }
        }

    fun transactionStatus(transactionId: String): String? =
        DriverManager.getConnection(jdbcUrl).use { connection ->
            connection.prepareStatement(
                "SELECT status FROM edfapay_transactions WHERE transaction_id = ?",
            ).use { statement ->
                statement.setString(1, transactionId)
                statement.executeQuery().use { result ->
                    if (result.next()) result.getString("status") else null
                }
            }
        }
}
