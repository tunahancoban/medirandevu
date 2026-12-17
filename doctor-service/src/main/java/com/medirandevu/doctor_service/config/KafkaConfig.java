package com.medirandevu.doctor_service.config;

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
public class KafkaConfig {
    private final String DLT = Topics.DOCTOR_ACCOUNT_CREATED+".DLT";
    @Bean
    NewTopic doctorAccountCreatedDlt() {
        return TopicBuilder.name(DLT).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic doctorProfileCreatedTopic() {
        return TopicBuilder.name(Topics.DOCTOR_PROFILE_CREATED).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic doctorProfileRejectedTopic() {
        return TopicBuilder.name(Topics.DOCTOR_PROFILE_REJECTED).partitions(1).replicas(1).build();
    }
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate){
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate, (record, ex)
                -> new TopicPartition(DLT,
                record.partition()));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
