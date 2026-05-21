package com.lora.iot.dto;

import lombok.Data;
import java.util.List;

@Data
public class AlgorithmRequest {
    private String gatewayId;
    private List<String> sensorIds;
    private Integer currentRssi;
    private Integer currentSnr;
}
