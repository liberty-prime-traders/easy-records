package app.myliberty.easy_records.messaging.kafka.common

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

// Runtime topic and consumer-group names. Listener annotations get the same prefix from KafkaConstants.NAMESPACE_PLACEHOLDER.
@Component
class KafkaNames(
    @Value($$"${esr.kafka.namespace:}")
    private val namespace: String
) {

    fun topic(baseTopic: String): String = namespace + baseTopic

    fun group(baseGroup: String): String = namespace + baseGroup
}
