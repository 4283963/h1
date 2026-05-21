package com.lora.iot.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class Sensor {
    private String id;
    private String name;
    private String type;
    private String gatewayId;
    private String devEui;
    private Integer status;
    private LocalDateTime lastReport;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
