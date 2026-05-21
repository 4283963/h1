<script setup lang="ts">
import { computed } from 'vue'
import { useTopologyStore } from '@/store/topology'

const props = defineProps<{
  nodeId: string
}>()

const emit = defineEmits<{
  (e: 'close'): void
}>()

const store = useTopologyStore()

const node = computed(() => store.nodes.get(props.nodeId))

const nodeTypeLabel = computed(() => {
  if (!node.value) return ''
  const labels: Record<string, string> = {
    'gateway': '网关',
    'sensor': '传感器',
    'offline-cluster': '离线簇'
  }
  return labels[node.value.type] || node.value.type
})

const statusLabel = computed(() => {
  if (!node.value) return ''
  return node.value.status === 'online' ? '在线' : '离线'
})

const statusColor = computed(() => {
  if (!node.value) return '#6b7280'
  return node.value.status === 'online' ? '#10b981' : '#ef4444'
})

const qualityInfo = computed(() => {
  if (!node.value || node.value.type !== 'sensor') return null
  
  const plr = node.value.packetLossRate
  let quality = '未知'
  let color = '#6b7280'
  let description = ''

  if (plr !== undefined) {
    if (plr <= 2) {
      quality = '优秀'
      color = '#10b981'
      description = '信号质量极佳，数据传输稳定'
    } else if (plr <= 5) {
      quality = '良好'
      color = '#eab308'
      description = '信号质量良好，偶有丢包'
    } else if (plr <= 10) {
      quality = '一般'
      color = '#f59e0b'
      description = '信号质量一般，丢包率偏高'
    } else {
      quality = '较差'
      color = '#ef4444'
      description = '信号质量较差，建议检查网关位置或增加中继'
    }
  }

  return { quality, color, description }
})
</script>

<template>
  <div class="detail-panel" v-if="node">
    <div class="panel-header">
      <h3 class="panel-title">{{ node.label }}</h3>
      <button class="close-btn" @click="emit('close')">✕</button>
    </div>

    <div class="panel-content">
      <div class="info-section">
        <div class="info-row">
          <span class="info-label">类型</span>
          <span class="info-value">{{ nodeTypeLabel }}</span>
        </div>
        <div class="info-row">
          <span class="info-label">ID</span>
          <span class="info-value code">{{ node.id }}</span>
        </div>
        <div class="info-row">
          <span class="info-label">状态</span>
          <span class="info-value" :style="{ color: statusColor }">
            <span class="status-dot" :style="{ background: statusColor }"></span>
            {{ statusLabel }}
          </span>
        </div>
        <div class="info-row" v-if="node.parentId">
          <span class="info-label">父节点</span>
          <span class="info-value code">{{ node.parentId }}</span>
        </div>
      </div>

      <div class="info-section" v-if="node.type === 'sensor'">
        <h4 class="section-subtitle">📡 信号质量</h4>
        <div class="quality-indicator" v-if="qualityInfo">
          <div class="quality-value" :style="{ color: qualityInfo.color }">
            {{ qualityInfo.quality }}
          </div>
          <div class="quality-desc">{{ qualityInfo.description }}</div>
        </div>
        <div class="metrics-grid">
          <div class="metric-item" v-if="node.rssi !== undefined">
            <div class="metric-label">RSSI</div>
            <div class="metric-value">{{ node.rssi }} dBm</div>
          </div>
          <div class="metric-item" v-if="node.snr !== undefined">
            <div class="metric-label">SNR</div>
            <div class="metric-value">{{ node.snr }} dB</div>
          </div>
          <div class="metric-item" v-if="node.packetLossRate !== undefined">
            <div class="metric-label">丢包率</div>
            <div class="metric-value" :class="{
              'excellent': node.packetLossRate <= 2,
              'good': node.packetLossRate > 2 && node.packetLossRate <= 5,
              'warning': node.packetLossRate > 5 && node.packetLossRate <= 10,
              'danger': node.packetLossRate > 10
            }">{{ node.packetLossRate.toFixed(2) }}%</div>
          </div>
        </div>
      </div>

      <div class="info-section" v-if="node.type === 'gateway'">
        <h4 class="section-subtitle">🔗 下属设备</h4>
        <div class="children-count">
          共 {{ store.sensorNodes.filter(s => s.parentId === node.id).length }} 个传感器
        </div>
      </div>

      <div class="info-section" v-if="node.type === 'offline-cluster'">
        <h4 class="section-subtitle">⚠️ 离线设备</h4>
        <div class="offline-warning">
          以下设备因网关断开或信号丢失被自动归类至此
        </div>
        <div class="offline-count">
          当前离线设备: {{ store.offlineSensors.length }} 个
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.detail-panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-secondary);
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-color);
  flex-shrink: 0;
}

.panel-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.close-btn {
  width: 32px;
  height: 32px;
  border-radius: 6px;
  background: transparent;
  border: none;
  color: var(--text-secondary);
  font-size: 16px;
  cursor: pointer;
  transition: all 0.2s;
}

.close-btn:hover {
  background: var(--bg-tertiary);
  color: var(--text-primary);
}

.panel-content {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
}

.info-section {
  margin-bottom: 24px;
}

.section-subtitle {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 12px 0;
}

.info-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-color);
}

.info-label {
  font-size: 13px;
  color: var(--text-secondary);
}

.info-value {
  font-size: 13px;
  color: var(--text-primary);
  display: flex;
  align-items: center;
  gap: 6px;
}

.info-value.code {
  font-family: 'SF Mono', Monaco, monospace;
  font-size: 12px;
  background: var(--bg-tertiary);
  padding: 4px 8px;
  border-radius: 4px;
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.quality-indicator {
  padding: 12px;
  background: var(--bg-tertiary);
  border-radius: 8px;
  margin-bottom: 12px;
}

.quality-value {
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 4px;
}

.quality-desc {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.metrics-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.metric-item {
  padding: 12px;
  background: var(--bg-tertiary);
  border-radius: 6px;
  text-align: center;
}

.metric-label {
  font-size: 11px;
  color: var(--text-secondary);
  margin-bottom: 4px;
}

.metric-value {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.metric-value.excellent { color: #10b981; }
.metric-value.good { color: #eab308; }
.metric-value.warning { color: #f59e0b; }
.metric-value.danger { color: #ef4444; }

.children-count {
  padding: 12px;
  background: var(--bg-tertiary);
  border-radius: 6px;
  font-size: 13px;
  color: var(--text-primary);
  text-align: center;
}

.offline-warning {
  padding: 12px;
  background: rgba(239, 68, 68, 0.1);
  border: 1px solid rgba(239, 68, 68, 0.3);
  border-radius: 6px;
  font-size: 12px;
  color: var(--accent-red);
  line-height: 1.5;
  margin-bottom: 12px;
}

.offline-count {
  padding: 12px;
  background: var(--bg-tertiary);
  border-radius: 6px;
  font-size: 13px;
  color: var(--accent-red);
  text-align: center;
  font-weight: 600;
}
</style>
