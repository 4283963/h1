package com.lora.iot.controller;

import com.lora.iot.dto.MqttMessageDTO;
import com.lora.iot.service.DataProcessService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/data")
@RequiredArgsConstructor
public class DataController {

    private final DataProcessService dataProcessService;

    @PostMapping("/ingest")
    public ResponseEntity<Map<String, String>> ingestData(@Valid @RequestBody MqttMessageDTO message) {
        if (message.getTimestamp() == null) {
            message.setTimestamp(LocalDateTime.now());
        }
        dataProcessService.processMqttMessage(message);
        return ResponseEntity.ok(Map.of("message", "Data accepted"));
    }
}
