package com.lora.iot.service;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.*;
import com.lora.iot.entity.SelfHealingPath;
import com.lora.iot.entity.WeakNetworkWarning;
import com.lora.iot.websocket.TopologyWebSocketHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeakNetworkDetectionService {

    private final StringRedisTemplate redisTemplate;
    private final AlgorithmService algorithmService;
    private final MqttDownlinkService mqttDownlinkService;
    private final ClickHouseService clickHouseService;
    private final TopologyWebSocketHandler webSocketHandler;
    private final TopologyService topologyService;

    @Value("${weak-network.rssi-threshold:-110}")
    private int rssiThreshold;

    @Value("${weak-network.consecutive-count:3}")
    private int consecutiveCount;

    private static final String RSSI_HISTORY_KEY = "lora:rssi:history:";
    private static final String WARNING_KEY = "lora:warning:active:";
    private static final String HEALING_PATH_KEY = "lora:healing:path:";

    private final Map<String, List<Integer>> rssiHistoryCache = new ConcurrentHashMap<>();
    private final Map<String, WeakNetworkWarning> activeWarnings = new ConcurrentHashMap<>();
    private final Map<String, SelfHealingPath> activeHealingPaths = new ConcurrentHashMap<>();

    public void analyzeSignal(String gatewayId, String sensorId, Integer rssi, Integer snr) {
        if (rssi == null || sensorId == null) {
            return;
        }

        String key = gatewayId + ":" + sensorId;
        List<Integer> history = rssiHistoryCache.computeIfAbsent(key, k -> new ArrayList<>());

        history.add(rssi);
        if (history.size() > consecutiveCount + 2) {
            history.remove(0);
        }

        redisTemplate.opsForList().rightPush(RSSI_HISTORY_KEY + key, String.valueOf(rssi));
        redisTemplate.opsForList().trim(RSSI_HISTORY_KEY + key, -1 * (consecutiveCount + 2), -1);

        boolean isWeak = checkConsecutiveWeak(history);

        if (isWeak) {
            handleWeakNetwork(gatewayId, sensorId, rssi, snr, history);
        } else {
            checkAndResolveWarning(gatewayId, sensorId, rssi);
        }
    }

    private boolean checkConsecutiveWeak(List<Integer> history) {
        if (history.size() < consecutiveCount) {
            return false;
        }

        int count = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i) < rssiThreshold) {
                count++;
                if (count >= consecutiveCount) {
                    return true;
                }
            } else {
                break;
            }
        }
        return false;
    }

    private void handleWeakNetwork(String gatewayId, String sensorId, Integer rssi, Integer snr, List<Integer> history) {
        String warningKey = gatewayId + ":" + sensorId;

        if (activeWarnings.containsKey(warningKey)) {
            WeakNetworkWarning warning = activeWarnings.get(warningKey);
            warning.setLastDetected(LocalDateTime.now());
            warning.setRssi(rssi);
            warning.setSnr(snr);
            warning.setConsecutiveCount(warning.getConsecutiveCount() + 1);
            return;
        }

        WeakNetworkWarning warning = createWarning(gatewayId, sensorId, rssi, snr, history);
        activeWarnings.put(warningKey, warning);

        clickHouseService.saveWeakNetworkWarning(warning);

        notifyFrontendWarning(warning);

        triggerSelfHealing(warning);
    }

    private WeakNetworkWarning createWarning(String gatewayId, String sensorId, Integer rssi, Integer snr, List<Integer> history) {
        WeakNetworkWarning warning = new WeakNetworkWarning();
        warning.setId(UUID.randomUUID().toString());
        warning.setGatewayId(gatewayId);
        warning.setSensorId(sensorId);
        warning.setRssi(rssi);
        warning.setSnr(snr);
        warning.setConsecutiveCount(history.size());
        warning.setStatus("ACTIVE");
        warning.setFirstDetected(LocalDateTime.now());
        warning.setLastDetected(LocalDateTime.now());

        redisTemplate.opsForValue().set(WARNING_KEY + warning.getId(), JSON.toJSONString(warning));

        return warning;
    }

    private void checkAndResolveWarning(String gatewayId, String sensorId, Integer rssi) {
        String warningKey = gatewayId + ":" + sensorId;
        WeakNetworkWarning warning = activeWarnings.get(warningKey);

        if (warning != null && rssi > rssiThreshold + 10) {
            warning.setStatus("RESOLVED");
            warning.setResolvedAt(LocalDateTime.now());
            activeWarnings.remove(warningKey);

            SelfHealingPath path = activeHealingPaths.remove(warning.getId());
            if (path != null) {
                path.setStatus("CANCELLED");
                clickHouseService.saveSelfHealingPath(path);
            }

            clickHouseService.saveWeakNetworkWarning(warning);

            notifyFrontendWarningResolved(warning);

            log.info("Weak network warning resolved for sensor: {}", sensorId);
        }
    }

    private void triggerSelfHealing(WeakNetworkWarning warning) {
        log.info("Triggering self-healing for weak network: gateway={}, sensor={}, rssi={}",
                warning.getGatewayId(), warning.getSensorId(), warning.getRssi());

        try {
            AlgorithmRequest request = new AlgorithmRequest();
            request.setGatewayId(warning.getGatewayId());
            request.setSensorIds(Collections.singletonList(warning.getSensorId()));
            request.setCurrentRssi(warning.getRssi());
            request.setCurrentSnr(warning.getSnr());

            AlgorithmResponse response = algorithmService.calculateOptimalPath(request);

            if (response != null && response.getRecommendedGatewayId() != null
                    && !response.getRecommendedGatewayId().equals(warning.getGatewayId())) {

                SelfHealingPath healingPath = createHealingPath(warning, response);
                activeHealingPaths.put(warning.getId(), healingPath);

                clickHouseService.saveSelfHealingPath(healingPath);

                notifyFrontendHealingPath(healingPath);

                executeHealingCommand(healingPath);
            }
        } catch (Exception e) {
            log.error("Failed to trigger self-healing for warning: {}", warning.getId(), e);
        }
    }

    private SelfHealingPath createHealingPath(WeakNetworkWarning warning, AlgorithmResponse response) {
        SelfHealingPath path = new SelfHealingPath();
        path.setId(UUID.randomUUID().toString());
        path.setWarningId(warning.getId());
        path.setSourceGatewayId(warning.getGatewayId());
        path.setTargetGatewayId(response.getRecommendedGatewayId());
        path.setSensorId(warning.getSensorId());
        path.setStatus("PENDING");
        path.setTargetChannel(response.getRecommendedChannel());
        path.setPredictedSuccessRate(response.getPredictedSuccessRate());
        path.setCreatedAt(LocalDateTime.now());

        redisTemplate.opsForValue().set(HEALING_PATH_KEY + path.getId(), JSON.toJSONString(path));

        return path;
    }

    private void executeHealingCommand(SelfHealingPath path) {
        try {
            path.setStatus("EXECUTING");

            MqttDownlinkCommand command = new MqttDownlinkCommand();
            command.setDevEui(getDevEuiBySensorId(path.getSensorId()));
            command.setGatewayId(path.getTargetGatewayId());
            command.setCommandType(0x3F);
            command.setChannel(path.getTargetChannel());
            command.setTimestamp(LocalDateTime.now());

            mqttDownlinkService.sendDownlinkCommand(command);

            path.setExecutedAt(LocalDateTime.now());
            path.setStatus("EXECUTED");

            clickHouseService.saveSelfHealingPath(path);

            notifyFrontendHealingExecuted(path);

            log.info("Self-healing command executed successfully for sensor: {}", path.getSensorId());

        } catch (Exception e) {
            log.error("Failed to execute self-healing command: {}", path.getId(), e);
            path.setStatus("FAILED");
            clickHouseService.saveSelfHealingPath(path);
        }
    }

    private String getDevEuiBySensorId(String sensorId) {
        return sensorId.replace("sensor-", "A81758FFFE").replace("-", "").toUpperCase();
    }

    private void notifyFrontendWarning(WeakNetworkWarning warning) {
        SelfHealingDTO dto = new SelfHealingDTO();
        dto.setType("WEAK_NETWORK_WARNING");
        dto.setWarningId(warning.getId());
        dto.setSourceGatewayId(warning.getGatewayId());
        dto.setSensorIds(Collections.singletonList(warning.getSensorId()));
        dto.setStatus(warning.getStatus());
        dto.setTimestamp(warning.getFirstDetected());
        dto.setMessage(String.format("传感器信号弱 RSSI:%ddBm", warning.getRssi()));

        webSocketHandler.broadcastSelfHealingUpdate(dto);
    }

    private void notifyFrontendWarningResolved(WeakNetworkWarning warning) {
        SelfHealingDTO dto = new SelfHealingDTO();
        dto.setType("WARNING_RESOLVED");
        dto.setWarningId(warning.getId());
        dto.setSourceGatewayId(warning.getGatewayId());
        dto.setSensorIds(Collections.singletonList(warning.getSensorId()));
        dto.setStatus(warning.getStatus());
        dto.setTimestamp(LocalDateTime.now());
        dto.setMessage("信号恢复正常");

        webSocketHandler.broadcastSelfHealingUpdate(dto);
    }

    private void notifyFrontendHealingPath(SelfHealingPath path) {
        SelfHealingDTO dto = new SelfHealingDTO();
        dto.setType("HEALING_PATH_AVAILABLE");
        dto.setWarningId(path.getWarningId());
        dto.setSourceGatewayId(path.getSourceGatewayId());
        dto.setTargetGatewayId(path.getTargetGatewayId());
        dto.setSensorIds(Collections.singletonList(path.getSensorId()));
        dto.setStatus(path.getStatus());
        dto.setTargetChannel(path.getTargetChannel());
        dto.setPredictedSuccessRate(path.getPredictedSuccessRate());
        dto.setTimestamp(path.getCreatedAt());
        dto.setMessage(String.format("发现备用网关，预测成功率: %.1f%%", path.getPredictedSuccessRate() * 100));

        webSocketHandler.broadcastSelfHealingUpdate(dto);
    }

    private void notifyFrontendHealingExecuted(SelfHealingPath path) {
        SelfHealingDTO dto = new SelfHealingDTO();
        dto.setType("HEALING_EXECUTED");
        dto.setWarningId(path.getWarningId());
        dto.setSourceGatewayId(path.getSourceGatewayId());
        dto.setTargetGatewayId(path.getTargetGatewayId());
        dto.setSensorIds(Collections.singletonList(path.getSensorId()));
        dto.setStatus(path.getStatus());
        dto.setTargetChannel(path.getTargetChannel());
        dto.setTimestamp(path.getExecutedAt());
        dto.setMessage("已下发信道切换指令");

        webSocketHandler.broadcastSelfHealingUpdate(dto);
    }

    public List<WeakNetworkWarning> getActiveWarnings() {
        return new ArrayList<>(activeWarnings.values());
    }

    public List<SelfHealingPath> getActiveHealingPaths() {
        return new ArrayList<>(activeHealingPaths.values());
    }

    public void confirmHealingSuccess(String pathId) {
        SelfHealingPath path = activeHealingPaths.values().stream()
                .filter(p -> p.getId().equals(pathId))
                .findFirst()
                .orElse(null);

        if (path != null) {
            path.setStatus("CONFIRMED");
            path.setConfirmedAt(LocalDateTime.now());
            clickHouseService.saveSelfHealingPath(path);

            topologyService.updateSensorGateway(path.getSensorId(), path.getTargetGatewayId());
        }
    }
}
