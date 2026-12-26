package com.personalfinance.config;

import com.personalfinance.pojo.common.FieldValidationError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;

import java.util.List;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class OpenApiConfig {

    record ApiProblem(String title, int status, String detail, String instance, String code,
                      List<FieldValidationError> errors) {}

    @Bean
    OpenApiCustomizer problemResponses() {
        // Springdoc otherwise infers the successful resource type for documented errors.
        return api -> {
            ModelConverters.getInstance().readAll(ApiProblem.class).forEach(api.getComponents()::addSchemas);
            var problem = new io.swagger.v3.oas.models.media.MediaType()
                    .schema(new Schema<>().$ref("#/components/schemas/ApiProblem"));
            api.getPaths().values().forEach(path -> path.readOperations().forEach(operation ->
                    operation.getResponses().forEach((status, response) -> {
                        if (status.startsWith("4") || status.startsWith("5")) {
                            response.setContent(new Content().addMediaType(MediaType.APPLICATION_PROBLEM_JSON_VALUE, problem));
                        }
                    })));
        };
    }

    @Bean
    OpenAPI finventoryOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Finventory API")
                .description("Personal finance management API")
                .version("v1"));
    }
}
