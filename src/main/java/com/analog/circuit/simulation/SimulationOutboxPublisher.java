package com.analog.circuit.simulation;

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
public class SimulationOutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(SimulationOutboxPublisher.class);
    private final SimulationOutboxMapper outbox;
    private final RabbitTemplate rabbit;

    public SimulationOutboxPublisher(SimulationOutboxMapper outbox, RabbitTemplate rabbit) {
        this.outbox = outbox;
        this.rabbit = rabbit;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:1000}")
    public void publishPending() {
        for (SimulationOutbox event : outbox.selectList(new LambdaQueryWrapper<SimulationOutbox>()
                .isNull(SimulationOutbox::getPublishedAt)
                .orderByAsc(SimulationOutbox::getCreatedAt).last("LIMIT 50"))) {
            try {
                CorrelationData confirmation = new CorrelationData(event.getId().toString());
                rabbit.convertAndSend(MessagingConfig.EXCHANGE, MessagingConfig.SIMULATION_ROUTING_KEY,
                        event.getTaskId().toString(), confirmation);
                CorrelationData.Confirm result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) {
                    throw new IllegalStateException("Broker rejected simulation event " + event.getId());
                }
                event.markPublished();
                outbox.updateById(event);
            } catch (Exception exception) {
                log.warn("Simulation outbox event {} remains pending", event.getId(), exception);
                break;
            }
        }
    }
}
