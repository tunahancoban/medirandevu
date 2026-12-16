package com.medirandevu.doctor_service.config;

import com.medirandevu.doctor_service.client.AuthClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(group = "auth", types = AuthClient.class)
public class HttpClientConfig {
}
