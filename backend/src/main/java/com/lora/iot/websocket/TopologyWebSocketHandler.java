package com.lora.iot.websocket;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.dto.SelfHealingDTO;
import com.lora.iot.dto.TopologyDTO;
import com.lora.iot.service.TopologyService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
@RequiredArgsConstructor
public class TopologyWebSocketHandler extends TextWebSocketHandler {

    private final TopologyService topologyService;

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final BlockingQueue<WebSocketMessage> messageQueue = new LinkedBlockingQueue<>(10000);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService senderExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean(true);

    private static final int BATCH_SIZE = 50;
    private static final long BATCH_TIMEOUT_MS = 100;

    @PostConstruct
    public void init() {
        senderExecutor.submit(this::messageSenderLoop);
        scheduler.scheduleAtFixedRate(
                this::sendPeriodicTopologyUpdate,
                5000,
                5000,
                TimeUnit.MILLISECONDS
        );
        log.info("WebSocket message queue processor started");
    }

    @PreDestroy
    public void destroy() {
        running.set(false);
        scheduler.shutdownNow();
        senderExecutor.shutdownNow();
        log.info("WebSocket message queue processor stopped");
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String sessionId = session.getId();
        sessions.put(sessionId, session);
        log.info("WebSocket connection established: {}, total clients: {}", sessionId, sessions.size());

        try {
            TopologyDTO topology = topologyService.getFullTopology();
            String message = JSON.toJSONString(Map.of(
                    "type", "topology_full",
                    "data", topology
            ));
            safeSendMessage(session, message);
        } catch (Exception e) {
            log.error("Failed to send initial topology to session: {}", sessionId, e);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        log.debug("Received WebSocket message from {}: {}", session.getId(), message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
        log.info("WebSocket connection closed: {}, total clients: {}", session.getId(), sessions.size());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.error("WebSocket transport error for session: {}", session.getId(), exception);
        sessions.remove(session.getId());
    }

    public void broadcastTopologyUpdate(TopologyDTO topology) {
        enqueueMessage(new WebSocketMessage(
                "topology_update",
                JSON.toJSONString(topology),
                System.currentTimeMillis()
        ));
    }

    public void broadcastMetricsUpdate(MqttMessageDTO metrics) {
        enqueueMessage(new WebSocketMessage(
                "metrics_update",
                JSON.toJSONString(metrics),
                System.currentTimeMillis()
        ));
    }

    public void broadcastBatchMetricsUpdate(List<MqttMessageDTO> metricsList) {
        enqueueMessage(new WebSocketMessage(
                "metrics_batch_update",
                JSON.toJSONString(metricsList),
                System.currentTimeMillis()
        ));
    }

    public void broadcastSelfHealingUpdate(SelfHealingDTO selfHealingDTO) {
        enqueueMessage(new WebSocketMessage(
                "self_healing_update",
                JSON.toJSONString(selfHealingDTO),
                System.currentTimeMillis()
        ));
    }

    private void enqueueMessage(WebSocketMessage message) {
        if (!running.get()) return;

        boolean offered = messageQueue.offer(message);
        if (!offered) {
            log.warn("Message queue is full, dropping message type: {}", message.type);
        }
    }

    private void messageSenderLoop() {
        List<WebSocketMessage> batch = new ArrayList<>(BATCH_SIZE);
        long lastFlushTime = System.currentTimeMillis();

        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                WebSocketMessage message = messageQueue.poll(50, TimeUnit.MILLISECONDS);

                if (message != null) {
                    batch.add(message);
                }

                long now = System.currentTimeMillis();
                boolean shouldFlush = batch.size() >= BATCH_SIZE
                        || (now - lastFlushTime) >= BATCH_TIMEOUT_MS
                        || (message == null && !batch.isEmpty());

                if (shouldFlush) {
                    if (!batch.isEmpty()) {
                        flushBatch(batch);
                        batch.clear();
                    }
                    lastFlushTime = now;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.info("Message sender loop interrupted");
                break;
            } catch (Exception e) {
                log.error("Error in message sender loop", e);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            flushBatch(batch);
        }
    }

    private void flushBatch(List<WebSocketMessage> batch) {
        if (batch.isEmpty() || sessions.isEmpty()) {
            return;
        }

        Map<String, List<WebSocketMessage>> mergedMessages = mergeMessages(batch);

        for (Map.Entry<String, List<WebSocketMessage>> entry : mergedMessages.entrySet()) {
            String type = entry.getKey();
            List<WebSocketMessage> messages = entry.getValue();

            String payload;
            if (messages.size() == 1) {
                payload = messages.get(0).payload;
            } else {
                List<Object> dataList = new ArrayList<>();
                for (WebSocketMessage msg : messages) {
                    try {
                        Object data = JSON.parse(msg.payload);
                        dataList.add(data);
                    } catch (Exception e) {
                        log.warn("Failed to parse message payload for batching", e);
                    }
                }
                payload = JSON.toJSONString(dataList);
            }

            String fullMessage = JSON.toJSONString(Map.of(
                    "type", type,
                    "data", payload,
                    "batchSize", messages.size()
            ));

            broadcastToAllSessions(fullMessage);
        }

        log.debug("Flushed batch of {} messages to {} clients", batch.size(), sessions.size());
    }

    private Map<String, List<WebSocketMessage>> mergeMessages(List<WebSocketMessage> batch) {
        Map<String, List<WebSocketMessage>> grouped = new LinkedHashMap<>();
        Set<String> seenTopologyUpdates = new HashSet<>();

        for (WebSocketMessage msg : batch) {
            if ("topology_update".equals(msg.type)) {
                if (seenTopologyUpdates.isEmpty()) {
                    grouped.computeIfAbsent(msg.type, k -> new ArrayList<>()).add(msg);
                    seenTopologyUpdates.add("full");
                }
            } else {
                grouped.computeIfAbsent(msg.type, k -> new ArrayList<>()).add(msg);
            }
        }

        return grouped;
    }

    private void broadcastToAllSessions(String message) {
        TextMessage textMessage = new TextMessage(message);

        for (Map.Entry<String, WebSocketSession> entry : sessions.entrySet()) {
            WebSocketSession session = entry.getValue();
            safeSendMessage(session, textMessage);
        }
    }

    private void safeSendMessage(WebSocketSession session, String message) {
        safeSendMessage(session, new TextMessage(message));
    }

    private void safeSendMessage(WebSocketSession session, TextMessage message) {
        if (!session.isOpen()) {
            return;
        }

        try {
            session.sendMessage(message);
        } catch (IllegalStateException e) {
            log.warn("Session {} is in invalid state, removing: {}", session.getId(), e.getMessage());
            sessions.remove(session.getId());
        } catch (Exception e) {
            log.error("Failed to send message to session: {}", session.getId(), e);
        }
    }

    private void sendPeriodicTopologyUpdate() {
        try {
            if (sessions.isEmpty()) {
                return;
            }
            TopologyDTO topology = topologyService.getFullTopology();
            broadcastTopologyUpdate(topology);
        } catch (Exception e) {
            log.error("Failed to send periodic topology update", e);
        }
    }

    public int getConnectedClients() {
        return sessions.size();
    }

    public int getQueueSize() {
        return messageQueue.size();
    }

    private static class WebSocketMessage {
        String type;
        String payload;
        long timestamp;

        WebSocketMessage(String type, String payload, long timestamp) {
            this.type = type;
            this.payload = payload;
            this.timestamp = timestamp;
        }
    }
}
