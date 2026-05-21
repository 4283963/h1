package com.lora.iot.netty;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.service.DataProcessService;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.mqtt.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class MqttMessageHandler extends SimpleChannelInboundHandler<MqttMessage> {

    private final DataProcessService dataProcessService;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, MqttMessage msg) {
        try {
            if (msg.decoderResult().isFailure()) {
                log.error("MQTT message decode failed: {}", msg.decoderResult().cause());
                return;
            }

            MqttMessageType type = msg.fixedHeader().messageType();
            switch (type) {
                case CONNECT -> handleConnect(ctx, (MqttConnectMessage) msg);
                case PUBLISH -> handlePublish(ctx, (MqttPublishMessage) msg);
                case PUBACK -> handlePubAck(ctx, (MqttPubAckMessage) msg);
                case SUBSCRIBE -> handleSubscribe(ctx, (MqttSubscribeMessage) msg);
                case UNSUBSCRIBE -> handleUnsubscribe(ctx, (MqttUnsubscribeMessage) msg);
                case PINGREQ -> handlePingReq(ctx);
                case DISCONNECT -> handleDisconnect(ctx);
                default -> log.debug("Unhandled MQTT message type: {}", type);
            }
        } catch (Exception e) {
            log.error("Error handling MQTT message", e);
        }
    }

    private void handleConnect(ChannelHandlerContext ctx, MqttConnectMessage msg) {
        String clientId = msg.payload().clientIdentifier();
        log.debug("MQTT client connected: {}", clientId);

        MqttConnAckMessage ackMessage = MqttMessageBuilders.connAck()
                .sessionPresent(true)
                .returnCode(MqttConnectReturnCode.CONNECTION_ACCEPTED)
                .build();
        ctx.writeAndFlush(ackMessage);
    }

    private void handlePublish(ChannelHandlerContext ctx, MqttPublishMessage msg) {
        String topic = msg.variableHeader().topicName();
        byte[] payload = new byte[msg.payload().readableBytes()];
        msg.payload().readBytes(payload);
        String payloadStr = new String(payload, StandardCharsets.UTF_8);

        log.debug("Received MQTT publish - topic: {}, payload: {}", topic, payloadStr);

        try {
            MqttMessageDTO messageDTO = JSON.parseObject(payloadStr, MqttMessageDTO.class);
            messageDTO.setTopic(topic);
            if (messageDTO.getTimestamp() == null) {
                messageDTO.setTimestamp(LocalDateTime.now());
            }
            dataProcessService.processMqttMessage(messageDTO);
        } catch (Exception e) {
            log.error("Failed to parse MQTT payload: {}", payloadStr, e);
        }

        if (msg.fixedHeader().qosLevel() == MqttQoS.AT_LEAST_ONCE) {
            MqttPubAckMessage ackMessage = MqttMessageBuilders.pubAck()
                    .packetId(msg.variableHeader().packetId())
                    .build();
            ctx.writeAndFlush(ackMessage);
        }
    }

    private void handlePubAck(ChannelHandlerContext ctx, MqttPubAckMessage msg) {
        log.debug("Received PUBACK: {}", msg.variableHeader().packetId());
    }

    private void handleSubscribe(ChannelHandlerContext ctx, MqttSubscribeMessage msg) {
        log.debug("Received SUBSCRIBE: {}", msg.payload().topicSubscriptions());
        MqttSubAckMessage subAckMessage = MqttMessageBuilders.subAck()
                .packetId(msg.variableHeader().packetId())
                .addGrantedQos(MqttQoS.AT_MOST_ONCE)
                .build();
        ctx.writeAndFlush(subAckMessage);
    }

    private void handleUnsubscribe(ChannelHandlerContext ctx, MqttUnsubscribeMessage msg) {
        log.debug("Received UNSUBSCRIBE: {}", msg.payload().topics());
        MqttUnsubAckMessage unsubAckMessage = MqttMessageBuilders.unsubAck()
                .packetId(msg.variableHeader().packetId())
                .build();
        ctx.writeAndFlush(unsubAckMessage);
    }

    private void handlePingReq(ChannelHandlerContext ctx) {
        MqttMessage pingResp = MqttMessageBuilders.pingResp().build();
        ctx.writeAndFlush(pingResp);
    }

    private void handleDisconnect(ChannelHandlerContext ctx) {
        log.debug("MQTT client disconnected");
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        log.debug("Channel inactive: {}", ctx.channel().remoteAddress());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("MQTT handler exception", cause);
        ctx.close();
    }
}
