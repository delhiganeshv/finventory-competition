package com.personalfinance.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class OpenApiConfig {

    @Bean
    OpenAPI finventoryOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Finventory API")
                .description("Personal finance management API")
                .version("v1"));
    }
}
