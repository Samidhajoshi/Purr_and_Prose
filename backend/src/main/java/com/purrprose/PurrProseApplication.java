package com.purrprose;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PurrProseApplication {

    public static void main(String[] args) {
        SpringApplication.run(PurrProseApplication.class, args);
    }
}
