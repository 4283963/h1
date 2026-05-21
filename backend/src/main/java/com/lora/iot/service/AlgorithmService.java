package com.lora.iot.service;

import com.lora.iot.dto.AlgorithmRequest;
import com.lora.iot.dto.AlgorithmResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Random;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlgorithmService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final Random random = new Random();

    @Value("${algorithm.service.url:http://localhost:8080/api/algorithm/mock}")
    private String algorithmServiceUrl;

    @Value("${algorithm.service.use-mock:true}")
    private boolean useMock;

    public AlgorithmResponse calculateOptimalPath(AlgorithmRequest request) {
        if (useMock) {
            return mockCalculateOptimalPath(request);
        }

        try {
            ResponseEntity<AlgorithmResponse> response = restTemplate.postForEntity(
                    algorithmServiceUrl,
                    request,
                    AlgorithmResponse.class
            );
            return response.getBody();
        } catch (Exception e) {
            log.error("Failed to call algorithm service, falling back to mock", e);
            return mockCalculateOptimalPath(request);
        }
    }

    private AlgorithmResponse mockCalculateOptimalPath(AlgorithmRequest request) {
        log.debug("Mock algorithm calculating optimal path for gateway: {}", request.getGatewayId());

        AlgorithmResponse response = new AlgorithmResponse();

        String[] alternativeGateways = {"gw-001", "gw-002", "gw-003"};
        String recommendedGateway = null;

        for (String gw : alternativeGateways) {
            if (!gw.equals(request.getGatewayId())) {
                recommendedGateway = gw;
                break;
            }
        }

        if (recommendedGateway == null) {
            recommendedGateway = "gw-001";
        }

        int[] channels = {868100000, 868300000, 868500000, 867100000, 867300000};
        int recommendedChannel = channels[random.nextInt(channels.length)];

        double baseSuccessRate = 0.85;
        if (request.getCurrentRssi() != null) {
            double rssiFactor = Math.min(1.0, Math.abs(request.getCurrentRssi() + 100) / 50.0);
            baseSuccessRate = 0.7 + rssiFactor * 0.25;
        }
        double predictedSuccessRate = Math.min(0.99, baseSuccessRate + random.nextDouble() * 0.1);

        response.setRecommendedGatewayId(recommendedGateway);
        response.setRecommendedChannel(recommendedChannel);
        response.setPredictedSuccessRate(predictedSuccessRate);
        response.setAlgorithmVersion("mock-v1.0");
        response.setReasoning(String.format(
                "基于历史数据分析，网关 %s 对该传感器覆盖率更佳，预计可提升信号质量 15-25dBm",
                recommendedGateway
        ));

        log.debug("Mock algorithm result: gateway={}, channel={}, successRate={}",
                recommendedGateway, recommendedChannel, predictedSuccessRate);

        return response;
    }
}
