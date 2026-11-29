package app.myliberty.easy_records.messaging.kafka.notifications

import app.myliberty.easy_records.messaging.kafka.common.KafkaConstants
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Service

@Service
class NotificationEventConsumer {

    @KafkaListener(
        topics = [KafkaConstants.NAMESPACE_PLACEHOLDER + KafkaConstants.Topics.NOTIFICATIONS],
        groupId = KafkaConstants.NAMESPACE_PLACEHOLDER + KafkaConstants.ConsumerGroups.Notification.ALERTS
    )
    fun onNotification(event: ConsumerFailureEvent) {
        // TODO: handle consumer failure notifications (e.g. alert ops, persist to failure log, trigger retry)
    }
}
