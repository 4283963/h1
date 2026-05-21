package com.lora.iot.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DataInitializer {

    private final StringRedisTemplate redisTemplate;

    @PostConstruct
    public void init() {
        log.info("Initializing mock data for demonstration...");
        initializeMockData();
        log.info("Mock data initialization complete");
    }

    private void initializeMockData() {
        String gateway1 = "gw-001";
        String gateway2 = "gw-002";
        String gateway3 = "gw-003";

        for (int i = 1; i <= 5; i++) {
            String sensorId = "sensor-" + gateway1 + "-" + String.format("%02d", i);
            String now = LocalDateTime.now().toString();
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "lastReport", now);
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "rssi", String.valueOf(-60 - i * 3));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "snr", String.valueOf(10 - i));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "packetLossRate", String.valueOf(i * 0.5));
        }

        for (int i = 1; i <= 5; i++) {
            String sensorId = "sensor-" + gateway2 + "-" + String.format("%02d", i);
            String now = LocalDateTime.now().toString();
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "lastReport", now);
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "rssi", String.valueOf(-70 - i * 5));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "snr", String.valueOf(5 - i));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "packetLossRate", String.valueOf(i * 1.2));
        }

        for (int i = 1; i <= 5; i++) {
            String sensorId = "sensor-" + gateway3 + "-" + String.format("%02d", i);
            String now = LocalDateTime.now().toString();
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "lastReport", now);
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "rssi", String.valueOf(-50 - i * 2));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "snr", String.valueOf(15 - i));
            redisTemplate.opsForHash().put("lora:sensor:status:" + sensorId, "packetLossRate", String.valueOf(i * 0.3));
        }

        log.info("Initialized 3 gateways and 15 sensors mock data");
    }
}
