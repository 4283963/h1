package com.lora.iot.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class MqttDownlinkCommand {
    private String devEui;
    private String gatewayId;
    private Integer commandType;
    private Integer channel;
    private Integer dataRate;
    private Integer txPower;
    private LocalDateTime timestamp;
}
