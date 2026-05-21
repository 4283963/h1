package com.lora.iot.dto;

import lombok.Data;

@Data
public class AlgorithmResponse {
    private String recommendedGatewayId;
    private Integer recommendedChannel;
    private Double predictedSuccessRate;
    private String algorithmVersion;
    private String reasoning;
}
