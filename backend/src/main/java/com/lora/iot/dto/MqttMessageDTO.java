package com.lora.iot.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class MqttMessageDTO {
    private String topic;
    private String gatewayId;
    private String sensorId;
    private String devEui;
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
