package com.lora.iot.task;

import com.lora.iot.service.TopologyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TopologyFlushTask {

    private final TopologyService topologyService;

    @Value("${topology.flush-interval:30000}")
    private long flushInterval;

    @Scheduled(fixedRateString = "${topology.flush-interval:30000}")
    public void flushTopology() {
        log.debug("Starting topology flush task...");
        try {
            topologyService.flushTopology();
            log.debug("Topology flush completed successfully");
        } catch (Exception e) {
            log.error("Topology flush task failed", e);
        }
    }

    @Scheduled(fixedRate = 10000)
    public void checkGatewayHeartbeat() {
        log.debug("Checking gateway heartbeats...");
        try {
            topologyService.checkOfflineGateways();
        } catch (Exception e) {
            log.error("Gateway heartbeat check failed", e);
        }
    }
}
