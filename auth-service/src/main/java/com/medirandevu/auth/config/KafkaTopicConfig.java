package com.medirandevu.auth.config;

import com.medirandevu.auth.entity.OutboxEventType;
import com.medirandevu.common.event.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaTopicConfig {

    private static final String DLT_SUFFIX = ".DLT";

    // auth-service writes to this topic (through the outbox), so it creates it
    @Bean
    NewTopic doctorAccountCreatedTopic(){
        return TopicBuilder.name(OutboxEventType.DOCTOR_ACCOUNT_CREATED.getTopic()).partitions(1).replicas(1).build();
    }

    // The reply topics are created by doctor-service; their DLTs are written by us, so we create those
    @Bean
    NewTopic doctorProfileCreatedDlt() {
        return TopicBuilder.name(Topics.DOCTOR_PROFILE_CREATED + DLT_SUFFIX).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic doctorProfileRejectedDlt() {
        return TopicBuilder.name(Topics.DOCTOR_PROFILE_REJECTED + DLT_SUFFIX).partitions(1).replicas(1).build();
    }

    /**
     * A failing reply is retried 3 times, one second apart, then parked in "<topic>.DLT".
     * Broken JSON never gets better, so it goes to the DLT at once.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + DLT_SUFFIX, record.partition()));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
