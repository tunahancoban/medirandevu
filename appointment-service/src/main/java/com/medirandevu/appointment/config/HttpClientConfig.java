package com.medirandevu.appointment.config;

import com.medirandevu.appointment.client.DoctorClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(group ="doctor", types = DoctorClient.class)
public class HttpClientConfig {
}
