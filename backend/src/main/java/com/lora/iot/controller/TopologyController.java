package com.lora.iot.controller;

import com.lora.iot.dto.TopologyDTO;
import com.lora.iot.entity.Gateway;
import com.lora.iot.entity.Sensor;
import com.lora.iot.service.TopologyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/topology")
@RequiredArgsConstructor
public class TopologyController {

    private final TopologyService topologyService;

    @GetMapping
    public ResponseEntity<TopologyDTO> getTopology() {
        return ResponseEntity.ok(topologyService.getFullTopology());
    }

    @GetMapping("/gateways")
    public ResponseEntity<List<Gateway>> getGateways() {
        return ResponseEntity.ok(topologyService.getAllGateways());
    }

    @GetMapping("/sensors")
    public ResponseEntity<List<Sensor>> getSensors() {
        return ResponseEntity.ok(topologyService.getAllSensors());
    }

    @GetMapping("/gateway/{gatewayId}/sensors")
    public ResponseEntity<List<Sensor>> getSensorsByGateway(@PathVariable String gatewayId) {
        return ResponseEntity.ok(topologyService.getSensorsByGateway(gatewayId));
    }

    @PostMapping("/flush")
    public ResponseEntity<Map<String, String>> flushTopology() {
        topologyService.flushTopology();
        return ResponseEntity.ok(Map.of("message", "Topology flushed successfully"));
    }
}
