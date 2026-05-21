package com.lora.iot.service;

import com.alibaba.fastjson2.JSON;
import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.dto.TopologyDTO;
import com.lora.iot.entity.Gateway;
import com.lora.iot.entity.Sensor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TopologyService {

    private final StringRedisTemplate redisTemplate;

    @Value("${topology.offline-cluster-id:offline-cluster}")
    private String offlineClusterId;

    @Value("${topology.heartbeat-timeout:60000}")
    private long heartbeatTimeout;

    private static final String TOPOLOGY_KEY = "lora:topology:full";
    private static final String GATEWAY_LIST_KEY = "lora:gateway:list";
    private static final String SENSOR_LIST_KEY = "lora:sensor:list";
    private static final String GATEWAY_SENSORS_KEY = "lora:gateway:sensors:";

    private final Map<String, Gateway> gatewayCache = new ConcurrentHashMap<>();
    private final Map<String, Sensor> sensorCache = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime> gatewayLastHeartbeat = new ConcurrentHashMap<>();

    public TopologyDTO getFullTopology() {
        TopologyDTO topology = new TopologyDTO();
        List<TopologyDTO.TopologyNode> nodes = new ArrayList<>();
        List<TopologyDTO.TopologyEdge> edges = new ArrayList<>();

        TopologyDTO.TopologyNode offlineCluster = createOfflineClusterNode();
        nodes.add(offlineCluster);

        List<String> offlineSensorIds = new ArrayList<>();

        for (Gateway gateway : gatewayCache.values()) {
            boolean isOnline = isGatewayOnline(gateway.getId());
            TopologyDTO.TopologyNode gatewayNode = createGatewayNode(gateway, isOnline);
            nodes.add(gatewayNode);

            List<Sensor> gatewaySensors = getSensorsByGateway(gateway.getId());
            for (Sensor sensor : gatewaySensors) {
                if (isOnline) {
                    TopologyDTO.TopologyNode sensorNode = createSensorNode(sensor, gateway.getId());
                    nodes.add(sensorNode);

                    TopologyDTO.TopologyEdge edge = createEdge(gateway.getId(), sensor.getId());
                    edges.add(edge);
                } else {
                    offlineSensorIds.add(sensor.getId());
                }
            }
        }

        for (String sensorId : offlineSensorIds) {
            Sensor sensor = sensorCache.get(sensorId);
            if (sensor != null) {
                TopologyDTO.TopologyNode sensorNode = createSensorNode(sensor, offlineClusterId);
                nodes.add(sensorNode);

                TopologyDTO.TopologyEdge edge = createEdge(offlineClusterId, sensorId);
                edges.add(edge);
            }
        }

        topology.setNodes(nodes);
        topology.setEdges(edges);
        topology.setTimestamp(LocalDateTime.now());

        return topology;
    }

    public void updateNodeStatus(MqttMessageDTO message) {
        if (message.getGatewayId() != null) {
            gatewayLastHeartbeat.put(message.getGatewayId(), LocalDateTime.now());
        }
    }

    public void registerGateway(Gateway gateway) {
        gatewayCache.put(gateway.getId(), gateway);
        redisTemplate.opsForHash().put(GATEWAY_LIST_KEY, gateway.getId(), JSON.toJSONString(gateway));
    }

    public void registerSensor(Sensor sensor) {
        sensorCache.put(sensor.getId(), sensor);
        redisTemplate.opsForHash().put(SENSOR_LIST_KEY, sensor.getId(), JSON.toJSONString(sensor));
        if (sensor.getGatewayId() != null) {
            redisTemplate.opsForSet().add(GATEWAY_SENSORS_KEY + sensor.getGatewayId(), sensor.getId());
        }
    }

    public List<Gateway> getAllGateways() {
        return new ArrayList<>(gatewayCache.values());
    }

    public List<Sensor> getAllSensors() {
        return new ArrayList<>(sensorCache.values());
    }

    public List<Sensor> getSensorsByGateway(String gatewayId) {
        return sensorCache.values().stream()
                .filter(s -> gatewayId.equals(s.getGatewayId()))
                .collect(Collectors.toList());
    }

    public void flushTopology() {
        TopologyDTO topology = getFullTopology();
        redisTemplate.opsForValue().set(TOPOLOGY_KEY, JSON.toJSONString(topology), Duration.ofMinutes(5));
        log.debug("Topology flushed to Redis, nodes: {}, edges: {}",
                topology.getNodes().size(), topology.getEdges().size());
    }

    public void checkOfflineGateways() {
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<String, LocalDateTime> entry : gatewayLastHeartbeat.entrySet()) {
            long millisSinceHeartbeat = Duration.between(entry.getValue(), now).toMillis();
            if (millisSinceHeartbeat > heartbeatTimeout) {
                log.warn("Gateway {} timeout, moving sensors to offline cluster", entry.getKey());
            }
        }
    }

    private boolean isGatewayOnline(String gatewayId) {
        LocalDateTime lastHeartbeat = gatewayLastHeartbeat.get(gatewayId);
        if (lastHeartbeat == null) {
            return false;
        }
        return Duration.between(lastHeartbeat, LocalDateTime.now()).toMillis() <= heartbeatTimeout;
    }

    private TopologyDTO.TopologyNode createOfflineClusterNode() {
        TopologyDTO.TopologyNode node = new TopologyDTO.TopologyNode();
        node.setId(offlineClusterId);
        node.setLabel("离线设备");
        node.setType("offline-cluster");
        node.setStatus("warning");
        return node;
    }

    private TopologyDTO.TopologyNode createGatewayNode(Gateway gateway, boolean isOnline) {
        TopologyDTO.TopologyNode node = new TopologyDTO.TopologyNode();
        node.setId(gateway.getId());
        node.setLabel(gateway.getName());
        node.setType("gateway");
        node.setStatus(isOnline ? "online" : "offline");
        return node;
    }

    private TopologyDTO.TopologyNode createSensorNode(Sensor sensor, String parentId) {
        TopologyDTO.TopologyNode node = new TopologyDTO.TopologyNode();
        node.setId(sensor.getId());
        node.setLabel(sensor.getName());
        node.setType("sensor");
        node.setStatus(sensor.getStatus() == 1 ? "online" : "offline");
        node.setParentId(parentId);

        Map<Object, Object> statusHash = redisTemplate.opsForHash()
                .entries("lora:sensor:status:" + sensor.getId());
        if (!statusHash.isEmpty()) {
            node.setRssi(parseInt(statusHash.get("rssi")));
            node.setSnr(parseInt(statusHash.get("snr")));
            node.setPacketLossRate(parseDouble(statusHash.get("packetLossRate")));
        }

        return node;
    }

    private TopologyDTO.TopologyEdge createEdge(String source, String target) {
        TopologyDTO.TopologyEdge edge = new TopologyDTO.TopologyEdge();
        edge.setId(source + "-" + target);
        edge.setSource(source);
        edge.setTarget(target);
        edge.setStatus("connected");
        return edge;
    }

    private Integer parseInt(Object obj) {
        if (obj == null) return null;
        try {
            return Integer.parseInt(obj.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parseDouble(Object obj) {
        if (obj == null) return null;
        try {
            return Double.parseDouble(obj.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void updateSensorGateway(String sensorId, String newGatewayId) {
        Sensor sensor = sensorCache.get(sensorId);
        if (sensor != null) {
            String oldGatewayId = sensor.getGatewayId();
            if (oldGatewayId != null && !oldGatewayId.equals(newGatewayId)) {
                redisTemplate.opsForSet().remove(GATEWAY_SENSORS_KEY + oldGatewayId, sensorId);
            }
            sensor.setGatewayId(newGatewayId);
            sensor.setUpdatedAt(LocalDateTime.now());
            redisTemplate.opsForSet().add(GATEWAY_SENSORS_KEY + newGatewayId, sensorId);
            redisTemplate.opsForHash().put(SENSOR_LIST_KEY, sensorId, JSON.toJSONString(sensor));
            log.info("Sensor {} gateway updated from {} to {}", sensorId, oldGatewayId, newGatewayId);
        }
    }
}
