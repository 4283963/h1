package com.lora.iot.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class Gateway {
    private String id;
    private String name;
    private String model;
    private String ipAddress;
    private Double latitude;
    private Double longitude;
    private Integer status;
    private LocalDateTime lastHeartbeat;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
