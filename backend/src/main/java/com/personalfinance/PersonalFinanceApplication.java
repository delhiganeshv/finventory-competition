package com.personalfinance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class PersonalFinanceApplication {

    public static void main(String[] args) {
        // Use UTC for system timestamps and PostgreSQL JDBC sessions on every host.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(PersonalFinanceApplication.class, args);
    }
}
