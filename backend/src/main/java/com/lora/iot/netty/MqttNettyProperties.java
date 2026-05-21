package com.lora.iot.netty;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mqtt.netty")
public class MqttNettyProperties {
    private int port = 1883;
    private int bossThreads = 2;
    private int workerThreads = 16;
    private int soBacklog = 1024;
    private boolean soKeepalive = true;
    private boolean tcpNoDelay = true;
}
