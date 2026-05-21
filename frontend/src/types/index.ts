export interface TopologyNode {
  id: string
  label: string
  type: 'gateway' | 'sensor' | 'offline-cluster'
  status: 'online' | 'offline' | 'warning'
  rssi?: number
  snr?: number
  packetLossRate?: number
  parentId?: string
  x?: number
  y?: number
}

export interface TopologyEdge {
  id: string
  source: string
  target: string
  label?: string
  status: 'connected' | 'disconnected'
}

export interface TopologyData {
  nodes: TopologyNode[]
  edges: TopologyEdge[]
  timestamp: string
}

export interface Gateway {
  id: string
  name: string
  model: string
  ipAddress: string
  latitude: number
  longitude: number
  status: number
  lastHeartbeat: string
}

export interface Sensor {
  id: string
  name: string
  type: string
  gatewayId: string
  devEui: string
  status: number
  lastReport: string
}

export interface MetricsUpdate {
  topic: string
  gatewayId: string
  sensorId: string
  devEui?: string
  rssi?: number
  snr?: number
  packetLossRate?: number
  temperature?: number
  humidity?: number
  ph?: number
  turbidity?: number
  vibrationX?: number
  vibrationY?: number
  vibrationZ?: number
  timestamp: string
}

export interface SelfHealingUpdate {
  type: 'WEAK_NETWORK_WARNING' | 'WARNING_RESOLVED' | 'HEALING_PATH_AVAILABLE' | 'HEALING_EXECUTED'
  warningId: string
  sourceGatewayId: string
  targetGatewayId?: string
  sensorIds: string[]
  status: string
  targetChannel?: number
  predictedSuccessRate?: number
  timestamp: string
  message: string
}

export interface WebSocketMessage {
  type: 'topology_full' | 'topology_update' | 'metrics_update' | 'metrics_batch_update' | 'self_healing_update'
  data: TopologyData | MetricsUpdate | MetricsUpdate[] | SelfHealingUpdate
  batchSize?: number
}
