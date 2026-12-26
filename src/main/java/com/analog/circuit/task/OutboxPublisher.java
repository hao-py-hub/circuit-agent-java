package com.analog.circuit.task;

import com.analog.circuit.config.MessagingConfig;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final OutboxEventMapper outbox;
    private final RabbitTemplate rabbitTemplate;

    public OutboxPublisher(OutboxEventMapper outbox, RabbitTemplate rabbitTemplate) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:1000}")
    public void publishPending() {
        for (OutboxEvent event : outbox.selectList(new LambdaQueryWrapper<OutboxEvent>()
                .isNull(OutboxEvent::getPublishedAt)
                .orderByAsc(OutboxEvent::getCreatedAt)
                .last("LIMIT 50"))) {
            try {
                CorrelationData confirmation = new CorrelationData(event.getId().toString());
                rabbitTemplate.convertAndSend(MessagingConfig.EXCHANGE, MessagingConfig.ROUTING_KEY,
                        event.getTaskId().toString(), confirmation);
                CorrelationData.Confirm result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) {
                    throw new IllegalStateException("Broker rejected event " + event.getId());
                }
                event.markPublished();
                outbox.updateById(event);
            } catch (Exception exception) {
                log.warn("Outbox event {} remains pending", event.getId(), exception);
                break;
            }
        }
    }
}
