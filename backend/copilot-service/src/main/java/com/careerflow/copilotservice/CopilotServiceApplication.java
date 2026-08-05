package com.careerflow.copilotservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class CopilotServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CopilotServiceApplication.class, args);
    }
}
