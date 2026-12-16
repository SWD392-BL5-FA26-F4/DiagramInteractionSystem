package com.dics;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DicsApplication {

    public static void main(String[] args) {
        SpringApplication.run(DicsApplication.class, args);
    }
}
