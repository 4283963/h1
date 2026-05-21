package com.lora.iot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LoraIotApplication {
    public static void main(String[] args) {
        SpringApplication.run(LoraIotApplication.class, args);
    }
}
