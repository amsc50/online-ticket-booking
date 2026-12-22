
package com.tickethub.paymentservice.config;

import com.tickethub.paymentservice.security.ServiceJwtGenerator;

import feign.RequestInterceptor;
import lombok.RequiredArgsConstructor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class FeignClientConfig {

    private final ServiceJwtGenerator serviceJwtGenerator;

    @Bean
    public RequestInterceptor requestInterceptor() {

        return requestTemplate -> {

            String token = serviceJwtGenerator.generateToken();

            requestTemplate.header(
                    "Authorization",
                    "Bearer " + token
            );
        };
    }
}
