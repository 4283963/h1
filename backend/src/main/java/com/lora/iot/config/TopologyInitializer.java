package com.lora.iot.config;

import com.lora.iot.entity.Gateway;
import com.lora.iot.entity.Sensor;
import com.lora.iot.service.TopologyService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class TopologyInitializer {

    private final TopologyService topologyService;

    @PostConstruct
    public void init() {
        log.info("Initializing topology structure...");
        initializeGateways();
        initializeSensors();
        log.info("Topology structure initialization complete");
    }

    private void initializeGateways() {
        String[][] gatewayData = {
                {"gw-001", "主车间网关-A", "RAK7258", "192.168.1.101", "31.2304", "121.4737"},
                {"gw-002", "主车间网关-B", "RAK7258", "192.168.1.102", "31.2305", "121.4738"},
                {"gw-003", "污水处理区网关", "Semtech Basics Station", "192.168.1.103", "31.2303", "121.4736"}
        };

        for (String[] data : gatewayData) {
            Gateway gateway = new Gateway();
            gateway.setId(data[0]);
            gateway.setName(data[1]);
            gateway.setModel(data[2]);
            gateway.setIpAddress(data[3]);
            gateway.setLatitude(Double.parseDouble(data[4]));
            gateway.setLongitude(Double.parseDouble(data[5]));
            gateway.setStatus(1);
            gateway.setLastHeartbeat(LocalDateTime.now());
            gateway.setCreatedAt(LocalDateTime.now());
            gateway.setUpdatedAt(LocalDateTime.now());
            topologyService.registerGateway(gateway);
        }
    }

    private void initializeSensors() {
        String[] types = {"水质PH", "浊度", "温度", "振动X轴", "振动Y轴", "振动Z轴", "溶解氧", "电导率"};
        String[] gateways = {"gw-001", "gw-002", "gw-003"};
        int sensorIndex = 1;

        for (String gatewayId : gateways) {
            for (int i = 1; i <= 5; i++) {
                Sensor sensor = new Sensor();
                String sensorId = "sensor-" + gatewayId + "-" + String.format("%02d", i);
                sensor.setId(sensorId);
                sensor.setName(types[i % types.length] + "-" + sensorIndex);
                sensor.setType(types[i % types.length]);
                sensor.setGatewayId(gatewayId);
                sensor.setDevEui("A81758FFFE" + String.format("%06d", sensorIndex));
                sensor.setStatus(1);
                sensor.setLastReport(LocalDateTime.now());
                sensor.setCreatedAt(LocalDateTime.now());
                sensor.setUpdatedAt(LocalDateTime.now());
                topologyService.registerSensor(sensor);
                sensorIndex++;
            }
        }
    }
}
