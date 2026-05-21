package com.lora.iot.task;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.service.DataProcessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Random;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.mock-data.enabled", havingValue = "true", matchIfMissing = false)
public class MockDataGenerator {

    private final DataProcessService dataProcessService;
    private final Random random = new Random();

    private static final String[] GATEWAYS = {"gw-001", "gw-002", "gw-003"};
    private static final String[] SENSOR_TYPES = {"PH", "Turbidity", "Temperature", "Vibration"};

    @Scheduled(fixedRate = 2000)
    public void generateSensorData() {
        for (String gatewayId : GATEWAYS) {
            for (int i = 1; i <= 5; i++) {
                if (random.nextDouble() > 0.3) {
                    String sensorId = "sensor-" + gatewayId + "-" + String.format("%02d", i);
                    MqttMessageDTO message = generateMockMessage(gatewayId, sensorId);
                    dataProcessService.processMqttMessage(message);
                }
            }
        }
        log.debug("Generated mock sensor data");
    }

    private MqttMessageDTO generateMockMessage(String gatewayId, String sensorId) {
        MqttMessageDTO message = new MqttMessageDTO();
        message.setGatewayId(gatewayId);
        message.setSensorId(sensorId);
        message.setDevEui("A81758FFFE" + sensorId.substring(sensorId.length() - 6));
        message.setTopic("lora/" + gatewayId + "/" + sensorId);
        message.setTimestamp(LocalDateTime.now());

        message.setRssi(-50 - random.nextInt(50));
        message.setSnr(random.nextInt(20) - 5);
        message.setPacketLossRate(Math.max(0, random.nextDouble() * 15 - 2));

        String sensorType = SENSOR_TYPES[random.nextInt(SENSOR_TYPES.length)];
        switch (sensorType) {
            case "PH" -> message.setPh(6.5 + random.nextDouble() * 2);
            case "Turbidity" -> message.setTurbidity(random.nextDouble() * 100);
            case "Temperature" -> message.setTemperature(20 + random.nextDouble() * 15);
            case "Vibration" -> {
                message.setVibrationX(random.nextDouble() * 10 - 5);
                message.setVibrationY(random.nextDouble() * 10 - 5);
                message.setVibrationZ(random.nextDouble() * 10 - 5);
            }
        }
        message.setHumidity(40 + random.nextDouble() * 40);

        return message;
    }
}
