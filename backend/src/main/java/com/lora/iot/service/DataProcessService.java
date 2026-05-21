package com.lora.iot.service;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.entity.SensorMetrics;
import com.lora.iot.websocket.TopologyWebSocketHandler;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataProcessService {

    private final StringRedisTemplate redisTemplate;
    private final ClickHouseService clickHouseService;
    private final TopologyService topologyService;
    private final TopologyWebSocketHandler webSocketHandler;
    private final WeakNetworkDetectionService weakNetworkDetectionService;

    private static final String SENSOR_STATUS_KEY = "lora:sensor:status:";
    private static final String GATEWAY_STATUS_KEY = "lora:gateway:status:";
    private static final String METRICS_LATEST_KEY = "lora:metrics:latest:";

    private final BlockingQueue<MqttMessageDTO> processQueue = new LinkedBlockingQueue<>(10000);
    private final BlockingQueue<MqttMessageDTO> metricsBatchQueue = new LinkedBlockingQueue<>(10000);
    private final ExecutorService processExecutor = Executors.newFixedThreadPool(4);
    private final ScheduledExecutorService batchScheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean running = new AtomicBoolean(true);

    private static final int BATCH_SIZE = 100;
    private static final long BATCH_INTERVAL_MS = 500;

    @PostConstruct
    public void init() {
        for (int i = 0; i < 4; i++) {
            processExecutor.submit(this::processQueueLoop);
        }
        batchScheduler.scheduleAtFixedRate(
                this::flushMetricsBatch,
                BATCH_INTERVAL_MS,
                BATCH_INTERVAL_MS,
                TimeUnit.MILLISECONDS
        );
        log.info("Data process service initialized with 4 workers");
    }

    @PreDestroy
    public void destroy() {
        running.set(false);
        processExecutor.shutdownNow();
        batchScheduler.shutdownNow();
        log.info("Data process service stopped");
    }

    public void processMqttMessage(MqttMessageDTO message) {
        if (message == null || message.getSensorId() == null) {
            log.warn("Received invalid MQTT message, skipping");
            return;
        }

        boolean offered = processQueue.offer(message);
        if (!offered) {
            log.warn("Process queue is full, dropping message for sensor: {}", message.getSensorId());
        }
    }

    private void processQueueLoop() {
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                MqttMessageDTO message = processQueue.poll(100, TimeUnit.MILLISECONDS);
                if (message == null) continue;

                processSingleMessage(message);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.info("Process worker interrupted");
                break;
            } catch (Exception e) {
                log.error("Error processing message in worker", e);
            }
        }
    }

    private void processSingleMessage(MqttMessageDTO message) {
        try {
            updateRedisCache(message);
            updateTopology(message);
            queueForWebSocket(message);
            saveToClickHouseAsync(message);

            if (message.getGatewayId() != null && message.getRssi() != null) {
                weakNetworkDetectionService.analyzeSignal(
                        message.getGatewayId(),
                        message.getSensorId(),
                        message.getRssi(),
                        message.getSnr()
                );
            }
        } catch (Exception e) {
            log.error("Error processing MQTT message for sensor: {}", message.getSensorId(), e);
        }
    }

    private void updateRedisCache(MqttMessageDTO message) {
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

            if (message.getGatewayId() != null) {
                redisTemplate.opsForHash().put(GATEWAY_STATUS_KEY + message.getGatewayId(),
                        "lastHeartbeat", timestamp);
                redisTemplate.expire(GATEWAY_STATUS_KEY + message.getGatewayId(), Duration.ofHours(24));
            }

            if (message.getSensorId() != null) {
                redisTemplate.opsForHash().put(SENSOR_STATUS_KEY + message.getSensorId(),
                        "lastReport", timestamp);
                if (message.getRssi() != null) {
                    redisTemplate.opsForHash().put(SENSOR_STATUS_KEY + message.getSensorId(),
                            "rssi", String.valueOf(message.getRssi()));
                }
                if (message.getSnr() != null) {
                    redisTemplate.opsForHash().put(SENSOR_STATUS_KEY + message.getSensorId(),
                            "snr", String.valueOf(message.getSnr()));
                }
                if (message.getPacketLossRate() != null) {
                    redisTemplate.opsForHash().put(SENSOR_STATUS_KEY + message.getSensorId(),
                            "packetLossRate", String.valueOf(message.getPacketLossRate()));
                }
                redisTemplate.expire(SENSOR_STATUS_KEY + message.getSensorId(), Duration.ofHours(24));

                redisTemplate.opsForValue().set(METRICS_LATEST_KEY + message.getSensorId(),
                        JSON.toJSONString(message), Duration.ofHours(24));
            }
        } catch (Exception e) {
            log.error("Error updating Redis cache", e);
        }
    }

    private void saveToClickHouseAsync(MqttMessageDTO message) {
        CompletableFuture.runAsync(() -> {
            try {
                SensorMetrics metrics = new SensorMetrics();
                BeanUtils.copyProperties(message, metrics);
                if (metrics.getTimestamp() == null) {
                    metrics.setTimestamp(LocalDateTime.now());
                }
                if (metrics.getId() == null) {
                    metrics.setId(UUID.randomUUID().toString());
                }
                clickHouseService.saveSensorMetrics(metrics);
            } catch (Exception e) {
                log.error("Error saving to ClickHouse", e);
            }
        }, processExecutor);
    }

    private void updateTopology(MqttMessageDTO message) {
        try {
            topologyService.updateNodeStatus(message);
        } catch (Exception e) {
            log.error("Error updating topology", e);
        }
    }

    private void queueForWebSocket(MqttMessageDTO message) {
        boolean offered = metricsBatchQueue.offer(message);
        if (!offered) {
            log.debug("Metrics batch queue full, immediate send for: {}", message.getSensorId());
            webSocketHandler.broadcastMetricsUpdate(message);
        }
    }

    private void flushMetricsBatch() {
        if (metricsBatchQueue.isEmpty()) {
            return;
        }

        List<MqttMessageDTO> batch = new ArrayList<>(Math.min(BATCH_SIZE, metricsBatchQueue.size()));
        metricsBatchQueue.drainTo(batch, BATCH_SIZE);

        if (batch.size() == 1) {
            webSocketHandler.broadcastMetricsUpdate(batch.get(0));
        } else if (batch.size() > 1) {
            webSocketHandler.broadcastBatchMetricsUpdate(batch);
        }

        log.debug("Flushed metrics batch of size: {}", batch.size());
    }

    public int getQueueSize() {
        return processQueue.size();
    }

    public int getMetricsBatchQueueSize() {
        return metricsBatchQueue.size();
    }
}
