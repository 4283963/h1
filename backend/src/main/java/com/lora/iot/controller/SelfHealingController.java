package com.lora.iot.controller;

import com.lora.iot.dto.AlgorithmRequest;
import com.lora.iot.dto.AlgorithmResponse;
import com.lora.iot.entity.SelfHealingPath;
import com.lora.iot.entity.WeakNetworkWarning;
import com.lora.iot.service.AlgorithmService;
import com.lora.iot.service.WeakNetworkDetectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/self-healing")
@RequiredArgsConstructor
public class SelfHealingController {

    private final WeakNetworkDetectionService detectionService;
    private final AlgorithmService algorithmService;

    @GetMapping("/warnings")
    public ResponseEntity<List<WeakNetworkWarning>> getActiveWarnings() {
        return ResponseEntity.ok(detectionService.getActiveWarnings());
    }

    @GetMapping("/paths")
    public ResponseEntity<List<SelfHealingPath>> getActiveHealingPaths() {
        return ResponseEntity.ok(detectionService.getActiveHealingPaths());
    }

    @PostMapping("/confirm/{pathId}")
    public ResponseEntity<Map<String, String>> confirmHealing(@PathVariable String pathId) {
        detectionService.confirmHealingSuccess(pathId);
        return ResponseEntity.ok(Map.of("message", "Healing confirmed"));
    }

    @PostMapping("/algorithm/mock")
    public ResponseEntity<AlgorithmResponse> mockAlgorithm(@RequestBody AlgorithmRequest request) {
        return ResponseEntity.ok(algorithmService.calculateOptimalPath(request));
    }
}
