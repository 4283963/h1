<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import TopologyGraph from './components/TopologyGraph.vue'
import StatsPanel from './components/StatsPanel.vue'
import NodeDetailPanel from './components/NodeDetailPanel.vue'
import { useTopologyStore } from './store/topology'
import { topologyApi } from './api'
import type { WebSocketMessage, TopologyData, MetricsUpdate, SelfHealingUpdate } from './types'

const store = useTopologyStore()
const wsConnected = ref(false)
const selectedNodeId = ref<string | null>(null)
let ws: WebSocket | null = null

function connectWebSocket() {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  const wsUrl = `${protocol}//${window.location.host}/ws/topology`
  
  ws = new WebSocket(wsUrl)
  
  ws.onopen = () => {
    wsConnected.value = true
    console.log('WebSocket connected')
  }
  
  ws.onmessage = (event) => {
    try {
      const message: WebSocketMessage = JSON.parse(event.data)

      if (message.type === 'topology_full' || message.type === 'topology_update') {
        const topologyData = message.data as TopologyData
        if (topologyData && Array.isArray(topologyData.nodes)) {
          store.setFullTopology(topologyData)
        } else {
          console.warn('Received invalid topology data:', topologyData)
        }
      } else if (message.type === 'metrics_update') {
        const metrics = message.data as MetricsUpdate
        if (metrics && metrics.sensorId) {
          store.handleMetricsUpdate(metrics)
        }
      } else if (message.type === 'metrics_batch_update') {
        const metricsList = message.data as MetricsUpdate[]
        if (Array.isArray(metricsList)) {
          store.handleBatchMetricsUpdate(metricsList)
        }
      } else if (message.type === 'self_healing_update') {
        const healingUpdate = message.data as SelfHealingUpdate
        store.handleSelfHealingUpdate(healingUpdate)
      }
    } catch (e) {
      console.error('Failed to parse WebSocket message:', e, 'Raw data:', event.data)
    }
  }
  
  ws.onclose = () => {
    wsConnected.value = false
    console.log('WebSocket disconnected, reconnecting in 3s...')
    setTimeout(connectWebSocket, 3000)
  }
  
  ws.onerror = (error) => {
    console.error('WebSocket error:', error)
  }
}

function handleNodeSelect(nodeId: string | null) {
  selectedNodeId.value = nodeId
}

onMounted(async () => {
  try {
    const res = await topologyApi.getTopology()
    store.setFullTopology(res.data)
  } catch (e) {
    console.error('Failed to load initial topology:', e)
  }
  
  connectWebSocket()
})

onUnmounted(() => {
  if (ws) {
    ws.close()
  }
})
</script>

<template>
  <div class="app-container">
    <header class="app-header">
      <div class="header-left">
        <div class="logo">
          <span class="logo-icon">📡</span>
          <h1>LoRaWAN 物联网拓扑监控平台</h1>
        </div>
        <div class="connection-status" :class="{ connected: wsConnected }">
          <span class="status-dot"></span>
          {{ wsConnected ? '实时连接中' : '连接断开' }}
        </div>
      </div>
      <div class="header-right">
        <span class="last-update">
          最后更新: {{ store.lastUpdate ? new Date(store.lastUpdate).toLocaleString() : '-' }}
        </span>
      </div>
    </header>

    <div class="app-content">
      <aside class="sidebar">
        <StatsPanel />
      </aside>

      <main class="main-content">
        <TopologyGraph @node-select="handleNodeSelect" />
      </main>

      <aside class="detail-panel" v-if="selectedNodeId">
        <NodeDetailPanel :node-id="selectedNodeId" @close="selectedNodeId = null" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.app-container {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-primary);
}

.app-header {
  height: 60px;
  padding: 0 24px;
  background: var(--bg-secondary);
  border-bottom: 1px solid var(--border-color);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 24px;
}

.logo {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-icon {
  font-size: 28px;
}

.logo h1 {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.connection-status {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 20px;
  background: rgba(239, 68, 68, 0.15);
  color: var(--accent-red);
  font-size: 13px;
  font-weight: 500;
}

.connection-status.connected {
  background: rgba(16, 185, 129, 0.15);
  color: var(--accent-green);
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: currentColor;
  animation: pulse 2s infinite;
}

@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.5; }
}

.last-update {
  font-size: 13px;
  color: var(--text-secondary);
}

.app-content {
  flex: 1;
  display: flex;
  overflow: hidden;
}

.sidebar {
  width: 280px;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border-color);
  overflow-y: auto;
  flex-shrink: 0;
}

.main-content {
  flex: 1;
  position: relative;
  overflow: hidden;
}

.detail-panel {
  width: 320px;
  background: var(--bg-secondary);
  border-left: 1px solid var(--border-color);
  overflow-y: auto;
  flex-shrink: 0;
}
</style>
