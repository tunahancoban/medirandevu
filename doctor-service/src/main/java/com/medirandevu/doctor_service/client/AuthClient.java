package com.medirandevu.doctor_service.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange("/internal/users")
public interface AuthClient {

    @GetExchange("/{id}")
    AuthUser getUser(@PathVariable("id") Long id);
}
