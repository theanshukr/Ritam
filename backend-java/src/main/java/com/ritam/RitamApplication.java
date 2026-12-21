package com.ritam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@SpringBootApplication
public class RitamApplication {

    public static void main(String[] args) {
        SpringApplication.run(RitamApplication.class, args);
    }
}
