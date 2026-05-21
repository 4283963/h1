package com.lora.iot.dto;

import com.alibaba.fastjson2.annotation.JSONField;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class TopologyDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<TopologyNode> nodes;
    private List<TopologyEdge> edges;

    @JSONField(format = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime timestamp;

    @Data
    public static class TopologyNode implements Serializable {
        private static final long serialVersionUID = 1L;

        private String id;
        private String label;
        private String type;
        private String status;
        private Integer rssi;
        private Integer snr;
        private Double packetLossRate;
        private String parentId;
        private Integer x;
        private Integer y;

        @JSONField(serialize = false, deserialize = false)
        private transient Object metadata;
    }

    @Data
    public static class TopologyEdge implements Serializable {
        private static final long serialVersionUID = 1L;

        private String id;
        private String source;
        private String target;
        private String label;
        private String status;
    }
}
