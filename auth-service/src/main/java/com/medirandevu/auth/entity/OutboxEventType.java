package com.medirandevu.auth.entity;

import com.medirandevu.common.event.Topics;

public enum OutboxEventType {
    DOCTOR_ACCOUNT_CREATED(Topics.DOCTOR_ACCOUNT_CREATED);

    private final String topic;

    OutboxEventType(String topic) {this.topic=topic;}

    public String getTopic() {return topic;}

}
