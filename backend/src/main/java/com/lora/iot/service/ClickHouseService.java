package com.lora.iot.service;

import com.lora.iot.entity.SensorMetrics;
import com.lora.iot.entity.SelfHealingPath;
import com.lora.iot.entity.WeakNetworkWarning;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClickHouseService {

    private final JdbcTemplate jdbcTemplate;

    public void createTablesIfNotExist() {
        String createMetricsTable = """
            CREATE TABLE IF NOT EXISTS sensor_metrics (
                id String,
                sensor_id String,
                gateway_id String,
                rssi Int32,
                snr Int32,
                packet_loss_rate Float64,
                temperature Float64,
                humidity Float64,
                ph Float64,
                turbidity Float64,
                vibration_x Float64,
                vibration_y Float64,
                vibration_z Float64,
                timestamp DateTime
            ) ENGINE = MergeTree()
            PARTITION BY toYYYYMM(timestamp)
            ORDER BY (sensor_id, timestamp)
            TTL timestamp + INTERVAL 30 DAY
            """;

        String createWarningTable = """
            CREATE TABLE IF NOT EXISTS weak_network_warnings (
                id String,
                gateway_id String,
                sensor_id String,
                rssi Int32,
                snr Int32,
                consecutive_count Int32,
                status String,
                first_detected DateTime,
                last_detected DateTime,
                resolved_at DateTime
            ) ENGINE = MergeTree()
            PARTITION BY toYYYYMM(first_detected)
            ORDER BY (gateway_id, sensor_id, first_detected)
            TTL first_detected + INTERVAL 90 DAY
            """;

        String createHealingPathTable = """
            CREATE TABLE IF NOT EXISTS self_healing_paths (
                id String,
                warning_id String,
                source_gateway_id String,
                target_gateway_id String,
                sensor_id String,
                status String,
                original_channel Int32,
                target_channel Int32,
                predicted_success_rate Float64,
                created_at DateTime,
                executed_at DateTime,
                confirmed_at DateTime
            ) ENGINE = MergeTree()
            PARTITION BY toYYYYMM(created_at)
            ORDER BY (source_gateway_id, target_gateway_id, created_at)
            TTL created_at + INTERVAL 90 DAY
            """;

        jdbcTemplate.execute(createMetricsTable);
        jdbcTemplate.execute(createWarningTable);
        jdbcTemplate.execute(createHealingPathTable);
        log.info("ClickHouse tables initialized");
    }

    public void saveSensorMetrics(SensorMetrics metrics) {
        String sql = """
            INSERT INTO sensor_metrics (
                id, sensor_id, gateway_id, rssi, snr, packet_loss_rate,
                temperature, humidity, ph, turbidity,
                vibration_x, vibration_y, vibration_z, timestamp
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        jdbcTemplate.update(sql,
                metrics.getId(),
                metrics.getSensorId(),
                metrics.getGatewayId(),
                metrics.getRssi(),
                metrics.getSnr(),
                metrics.getPacketLossRate(),
                metrics.getTemperature(),
                metrics.getHumidity(),
                metrics.getPh(),
                metrics.getTurbidity(),
                metrics.getVibrationX(),
                metrics.getVibrationY(),
                metrics.getVibrationZ(),
                metrics.getTimestamp()
        );
    }

    public void batchSaveSensorMetrics(List<SensorMetrics> metricsList) {
        String sql = """
            INSERT INTO sensor_metrics (
                id, sensor_id, gateway_id, rssi, snr, packet_loss_rate,
                temperature, humidity, ph, turbidity,
                vibration_x, vibration_y, vibration_z, timestamp
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        jdbcTemplate.batchUpdate(sql, metricsList, metricsList.size(), (ps, metrics) -> {
            ps.setString(1, metrics.getId());
            ps.setString(2, metrics.getSensorId());
            ps.setString(3, metrics.getGatewayId());
            ps.setInt(4, metrics.getRssi());
            ps.setInt(5, metrics.getSnr());
            ps.setDouble(6, metrics.getPacketLossRate());
            ps.setDouble(7, metrics.getTemperature());
            ps.setDouble(8, metrics.getHumidity());
            ps.setDouble(9, metrics.getPh());
            ps.setDouble(10, metrics.getTurbidity());
            ps.setDouble(11, metrics.getVibrationX());
            ps.setDouble(12, metrics.getVibrationY());
            ps.setDouble(13, metrics.getVibrationZ());
            ps.setObject(14, metrics.getTimestamp());
        });
    }

    public void saveWeakNetworkWarning(WeakNetworkWarning warning) {
        String sql = """
            INSERT INTO weak_network_warnings (
                id, gateway_id, sensor_id, rssi, snr,
                consecutive_count, status,
                first_detected, last_detected, resolved_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        jdbcTemplate.update(sql,
                warning.getId(),
                warning.getGatewayId(),
                warning.getSensorId(),
                warning.getRssi(),
                warning.getSnr(),
                warning.getConsecutiveCount(),
                warning.getStatus(),
                warning.getFirstDetected(),
                warning.getLastDetected(),
                warning.getResolvedAt()
        );
    }

    public void saveSelfHealingPath(SelfHealingPath path) {
        String sql = """
            INSERT INTO self_healing_paths (
                id, warning_id, source_gateway_id, target_gateway_id,
                sensor_id, status, original_channel, target_channel,
                predicted_success_rate, created_at, executed_at, confirmed_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        jdbcTemplate.update(sql,
                path.getId(),
                path.getWarningId(),
                path.getSourceGatewayId(),
                path.getTargetGatewayId(),
                path.getSensorId(),
                path.getStatus(),
                path.getOriginalChannel(),
                path.getTargetChannel(),
                path.getPredictedSuccessRate(),
                path.getCreatedAt(),
                path.getExecutedAt(),
                path.getConfirmedAt()
        );
    }
}
