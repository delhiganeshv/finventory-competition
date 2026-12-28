package com.personalfinance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
@Profile("prod")
public class SpaConfig implements WebMvcConfigurer {
    // Share the exact public shell routes with security. Never catch API or OAuth paths.
    static final String[] PAGES = {"/", "/index.html", "/sign-in", "/onboarding", "/dashboard",
            "/reports", "/transactions", "/accounts", "/accounts/{id:[0-9]+}", "/categories",
            "/budgets", "/debts", "/investments", "/goals", "/settings"};

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/");
        registry.addResourceHandler("/licenses/**").addResourceLocations("classpath:/static/licenses/");
    }

    @Bean
    RouterFunction<ServerResponse> spaRoutes() {
        var routes = RouterFunctions.route();
        var index = new ClassPathResource("static/index.html");
        for (String page : PAGES) {
            routes.GET(page, request -> ServerResponse.ok().contentType(MediaType.TEXT_HTML).body(index));
            routes.HEAD(page, request -> ServerResponse.ok().contentType(MediaType.TEXT_HTML).build());
        }
        return routes.build();
    }
}
