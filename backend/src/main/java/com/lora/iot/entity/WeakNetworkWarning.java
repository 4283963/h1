package com.lora.iot.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class WeakNetworkWarning {
    private String id;
    private String gatewayId;
    private String sensorId;
    private Integer rssi;
    private Integer snr;
    private Integer consecutiveCount;
    private String status;
    private LocalDateTime firstDetected;
    private LocalDateTime lastDetected;
    private LocalDateTime resolvedAt;
}
