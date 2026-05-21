package com.lora.iot.dto;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SelfHealingDTO {
    private String type;
    private String warningId;
    private String sourceGatewayId;
    private String targetGatewayId;
    private List<String> sensorIds;
    private String status;
    private Integer targetChannel;
    private Double predictedSuccessRate;
    private LocalDateTime timestamp;
    private String message;
}
