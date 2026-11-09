package com.sentinel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SentinelCtiDashboardApplication {

    public static void main(String[] args) {
        SpringApplication.run(SentinelCtiDashboardApplication.class, args);
    }
}