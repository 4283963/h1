package com.lora.iot.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class SelfHealingPath {
    private String id;
    private String warningId;
    private String sourceGatewayId;
    private String targetGatewayId;
    private String sensorId;
    private String status;
    private Integer originalChannel;
    private Integer targetChannel;
    private Double predictedSuccessRate;
    private LocalDateTime createdAt;
    private LocalDateTime executedAt;
    private LocalDateTime confirmedAt;
}
