package com.lora.iot.dto;

import lombok.Data;

@Data
public class GatewayStatusDTO {
    private String id;
    private Integer status;
    private Integer onlineSensors;
    private Integer totalSensors;
}
