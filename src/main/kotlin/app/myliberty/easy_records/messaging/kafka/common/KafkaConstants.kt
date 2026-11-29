package app.myliberty.easy_records.messaging.kafka.common

object KafkaConstants {
    // Prepended to every topic and consumer group name in listener annotations. Empty in production; tests set
    // esr.kafka.namespace per worker so workers never share a topic or consumer group.
    const val NAMESPACE_PLACEHOLDER = $$"${esr.kafka.namespace:}"

    object Topics {
        const val CATALOG_EVENTS = "catalog-events"
        const val TRANSACTION_EVENTS = "transaction-events"
        const val NOTIFICATIONS = "notifications"

        fun transactionDlt(consumerGroup: String) = "$TRANSACTION_EVENTS.$consumerGroup.DLT"
    }

    object ConsumerGroups {
        object Catalog {
            const val SYNC = "catalog-sync-group"
        }

        object Transaction {
            const val INVENTORY = "inventory-group"
            const val ACCOUNTING = "accounting-group"

            val all = listOf(INVENTORY, ACCOUNTING)
        }

        object Notification {
            const val ALERTS = "notification-alerts-group"
        }
    }
}
