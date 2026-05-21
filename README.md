# LoRaWAN 物联网拓扑监控平台

## 项目概述

这是一个专为工业环境设计的 LoRaWAN 传感器网络监控平台，支持实时监控数十个网关和数百个传感器的拓扑结构。针对车间钢筋结构多、信号断断续续的问题，系统提供了完整的可视化和告警解决方案。

## 技术架构

### 后端
- **Spring Boot 3.2** - 应用主框架
- **Netty 4.1** - 高性能 MQTT 网关，处理高并发数据流
- **Redis** - 实时状态缓存和热点数据存储
- **ClickHouse** - 时序数据存储，支持海量传感器数据分析
- **WebSocket** - 实时数据推送到前端

### 前端
- **Vue 3 + TypeScript** - 前端框架
- **AntV X6** - 图编辑引擎，实现动态拓扑图
- **Element Plus** - UI 组件库
- **Pinia** - 状态管理
- **Vite** - 构建工具

## 核心功能

### 1. 实时拓扑可视化
- 使用 AntV X6 绘制网关-传感器拓扑图
- 支持拖拽、缩放、平移等交互
- 节点根据信号质量（RSSI/SNR/丢包率）实时变色

### 2. 信号质量着色规则
| 丢包率 | 颜色 | 状态 |
|--------|------|------|
| ≤ 2% | 🟢 绿色 | 优秀 |
| 2% ~ 5% | 🟡 黄色 | 良好 |
| 5% ~ 10% | 🟠 橙色 | 一般 |
| > 10% | 🔴 红色 | 较差 |
| 离线 | ⚫ 灰色 | 离线 |

### 3. 离线簇自动归类
- 当网关心跳超时（默认60秒），自动将其下属传感器移动到"离线簇"
- 离线设备使用虚线连接，灰色显示
- 网关恢复后自动重新挂载

### 4. 高并发数据接入
- Netty 实现的 MQTT 服务端，支持数万并发连接
- 异步数据处理管道：MQTT → Redis → ClickHouse → WebSocket
- 定时刷盘机制，确保拓扑关系持久化

## 快速开始

### 环境要求
- JDK 17+
- Node.js 18+
- Docker & Docker Compose (推荐)

### 方式一：Docker Compose 一键启动

```bash
# 1. 复制环境变量文件
cp .env.example .env

# 2. 启动所有服务
docker-compose up -d

# 3. 访问前端
# 前端: http://localhost:3000
# 后端API: http://localhost:8080
# MQTT端口: 1883
```

### 方式二：本地开发

#### 启动后端
```bash
cd backend

# 启动依赖服务（Redis + ClickHouse）
docker-compose up -d redis clickhouse

# 运行 Spring Boot 应用（开发模式，带模拟数据）
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

#### 启动前端
```bash
cd frontend
npm install
npm run dev
```

访问 http://localhost:3000

## API 接口

### 拓扑相关
- `GET /api/topology` - 获取完整拓扑数据
- `GET /api/topology/gateways` - 获取所有网关
- `GET /api/topology/sensors` - 获取所有传感器
- `GET /api/topology/gateway/{gatewayId}/sensors` - 获取指定网关下的传感器
- `POST /api/topology/flush` - 手动触发拓扑刷盘

### 数据接入
- `POST /api/data/ingest` - 手动上报传感器数据

### WebSocket
- `ws://host:port/ws/topology` - 实时拓扑和数据推送

## MQTT 接入

系统内置 Netty MQTT 服务端，监听 1883 端口。

### 消息格式
```json
{
  "gatewayId": "gw-001",
  "sensorId": "sensor-001",
  "devEui": "A81758FFFE000001",
  "rssi": -65,
  "snr": 12,
  "packetLossRate": 1.5,
  "temperature": 25.5,
  "humidity": 60,
  "ph": 7.2,
  "turbidity": 15,
  "vibrationX": 0.5,
  "vibrationY": 0.3,
  "vibrationZ": 0.8,
  "timestamp": "2024-01-01T12:00:00"
}
```

## 配置说明

### 后端配置 (application.yml)
```yaml
topology:
  offline-cluster-id: offline-cluster    # 离线簇节点ID
  heartbeat-timeout: 60000               # 网关心跳超时时间(ms)
  flush-interval: 30000                  # 拓扑刷盘间隔(ms)

mqtt:
  netty:
    port: 1883                           # MQTT服务端口
    worker-threads: 16                   # Netty工作线程数
```

## 项目结构

```
H1/
├── backend/
│   ├── src/main/java/com/lora/iot/
│   │   ├── config/          # 配置类
│   │   ├── controller/      # REST API
│   │   ├── service/         # 业务逻辑
│   │   ├── entity/          # 实体类
│   │   ├── dto/             # 数据传输对象
│   │   ├── netty/           # Netty MQTT 服务
│   │   ├── websocket/       # WebSocket 处理
│   │   └── task/            # 定时任务
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── components/      # Vue组件
│   │   ├── api/             # API封装
│   │   ├── store/           # Pinia状态
│   │   └── types/           # TypeScript类型
│   └── package.json
├── docker-compose.yml
└── README.md
```

## 性能优化建议

1. **Redis 集群**：生产环境建议使用 Redis 集群
2. **ClickHouse 集群**：数据量大时部署 ClickHouse 集群
3. **Netty 参数调优**：根据实际并发调整 worker-threads
4. **前端虚拟渲染**：传感器超过 1000 个时考虑虚拟渲染

## License

MIT
