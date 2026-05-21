package com.lora.iot.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class SensorMetrics {
    private String id;
    private String sensorId;
    private String gatewayId;
    private Integer rssi;
    private Integer snr;
    private Double packetLossRate;
    private Double temperature;
    private Double humidity;
    private Double ph;
    private Double turbidity;
    private Double vibrationX;
    private Double vibrationY;
    private Double vibrationZ;
    private LocalDateTime timestamp;
}
