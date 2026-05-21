package com.lora.iot.service;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttDownlinkCommand;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.handler.codec.mqtt.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class MqttDownlinkService {

    private final StringRedisTemplate redisTemplate;

    @Value("${mqtt.downlink.topic-prefix:downlink/}")
    private String downlinkTopicPrefix;

    private static final String DOWNLINK_QUEUE_KEY = "lora:mqtt:downlink:queue";

    private final Map<String, Channel> deviceChannels = new ConcurrentHashMap<>();

    public void sendDownlinkCommand(MqttDownlinkCommand command) {
        log.info("Preparing MQTT downlink command: devEui={}, commandType=0x{}, channel={}",
                command.getDevEui(),
                Integer.toHexString(command.getCommandType()).toUpperCase(),
                command.getChannel());

        try {
            byte[] payload = buildCommandPayload(command);

            String topic = downlinkTopicPrefix + command.getDevEui();

            queueForDelivery(topic, payload, command);

            Channel channel = deviceChannels.get(command.getDevEui());
            if (channel != null && channel.isActive()) {
                sendViaNetty(channel, topic, payload);
            } else {
                log.warn("Device {} not connected via Netty, message queued", command.getDevEui());
            }

            saveToRedis(command);

        } catch (Exception e) {
            log.error("Failed to send downlink command to device: {}", command.getDevEui(), e);
        }
    }

    private byte[] buildCommandPayload(MqttDownlinkCommand command) {
        Map<String, Object> payload = Map.of(
                "cmd", "0x" + Integer.toHexString(command.getCommandType()).toUpperCase(),
                "channel", command.getChannel() != null ? command.getChannel() : 0,
                "dr", command.getDataRate() != null ? command.getDataRate() : 5,
                "txPwr", command.getTxPower() != null ? command.getTxPower() : 14,
                "timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );
        return JSON.toJSONBytes(payload);
    }

    private void sendViaNetty(Channel channel, String topic, byte[] payload) {
        try {
            MqttFixedHeader fixedHeader = new MqttFixedHeader(
                    MqttMessageType.PUBLISH,
                    false,
                    MqttQoS.AT_LEAST_ONCE,
                    false,
                    payload.length
            );

            MqttPublishVariableHeader variableHeader = new MqttPublishVariableHeader(
                    topic,
                    Math.abs(channel.id().asShortText().hashCode()) % 65535
            );

            MqttPublishMessage message = new MqttPublishMessage(
                    fixedHeader,
                    variableHeader,
                    Unpooled.wrappedBuffer(payload)
            );

            channel.writeAndFlush(message);

            log.debug("Downlink command sent via Netty to topic: {}", topic);
        } catch (Exception e) {
            log.error("Failed to send MQTT message via Netty", e);
        }
    }

    private void queueForDelivery(String topic, byte[] payload, MqttDownlinkCommand command) {
        Map<String, Object> message = Map.of(
                "topic", topic,
                "payload", new String(payload),
                "devEui", command.getDevEui(),
                "commandType", command.getCommandType(),
                "timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );

        redisTemplate.opsForList().rightPush(DOWNLINK_QUEUE_KEY, JSON.toJSONString(message));
    }

    private void saveToRedis(MqttDownlinkCommand command) {
        String key = "lora:mqtt:downlink:history:" + command.getDevEui();
        Map<String, String> record = Map.of(
                "commandType", String.valueOf(command.getCommandType()),
                "channel", String.valueOf(command.getChannel()),
                "gatewayId", command.getGatewayId(),
                "timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );
        redisTemplate.opsForHash().putAll(key, record);
    }

    public void registerDeviceChannel(String devEui, Channel channel) {
        deviceChannels.put(devEui, channel);
        log.info("Device channel registered: {}", devEui);
    }

    public void unregisterDeviceChannel(String devEui) {
        deviceChannels.remove(devEui);
        log.info("Device channel unregistered: {}", devEui);
    }
}
