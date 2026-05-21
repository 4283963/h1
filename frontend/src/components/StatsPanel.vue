<script setup lang="ts">
import { computed } from 'vue'
import { useTopologyStore } from '@/store/topology'

const store = useTopologyStore()

const stats = computed(() => [
  { label: '网关总数', value: store.gatewayNodes.length, color: '#3b82f6', icon: '🔗' },
  { label: '在线网关', value: store.onlineGatewayCount, color: '#10b981', icon: '✅' },
  { label: '传感器总数', value: store.sensorNodes.length, color: '#8b5cf6', icon: '📊' },
  { label: '在线传感器', value: store.onlineSensorCount, color: '#10b981', icon: '📡' },
  { label: '离线设备', value: store.offlineSensors.length, color: '#ef4444', icon: '⚠️' }
])

const gatewayList = computed(() => store.gatewayNodes)
const offlineList = computed(() => store.offlineSensors)
</script>

<template>
  <div class="stats-panel">
    <div class="panel-section">
      <h3 class="section-title">📈 实时统计</h3>
      <div class="stats-grid">
        <div v-for="stat in stats" :key="stat.label" class="stat-card">
          <div class="stat-icon">{{ stat.icon }}</div>
          <div class="stat-content">
            <div class="stat-value" :style="{ color: stat.color }">{{ stat.value }}</div>
            <div class="stat-label">{{ stat.label }}</div>
          </div>
        </div>
      </div>
    </div>

    <div class="panel-section">
      <h3 class="section-title">🔗 网关列表</h3>
      <div class="gateway-list">
        <div v-for="gateway in gatewayList" :key="gateway.id" class="gateway-item">
          <div class="gateway-status" :class="gateway.status"></div>
          <div class="gateway-info">
            <div class="gateway-name">{{ gateway.label }}</div>
            <div class="gateway-id">{{ gateway.id }}</div>
          </div>
        </div>
      </div>
    </div>

    <div class="panel-section" v-if="offlineList.length > 0">
      <h3 class="section-title warning">⚠️ 离线设备 ({{ offlineList.length }})</h3>
      <div class="offline-list">
        <div v-for="sensor in offlineList" :key="sensor.id" class="offline-item">
          <span class="offline-icon">📴</span>
          <span>{{ sensor.label }}</span>
        </div>
      </div>
    </div>

    <div class="panel-section">
      <h3 class="section-title">🎨 状态图例</h3>
      <div class="legend-list">
        <div class="legend-item">
          <span class="legend-dot" style="background: #10b981"></span>
          <span>优秀 (丢包率 ≤ 2%)</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot" style="background: #eab308"></span>
          <span>良好 (2% ~ 5%)</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot" style="background: #f59e0b"></span>
          <span>一般 (5% ~ 10%)</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot" style="background: #ef4444"></span>
          <span>较差 (> 10%)</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot" style="background: #6b7280"></span>
          <span>离线</span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.stats-panel {
  padding: 16px;
}

.panel-section {
  margin-bottom: 24px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--border-color);
}

.section-title.warning {
  color: var(--accent-red);
}

.stats-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  background: var(--bg-tertiary);
  border-radius: 8px;
  border: 1px solid var(--border-color);
}

.stat-icon {
  font-size: 20px;
}

.stat-value {
  font-size: 20px;
  font-weight: 700;
  line-height: 1.2;
}

.stat-label {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 2px;
}

.gateway-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gateway-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--bg-tertiary);
  border-radius: 6px;
  border: 1px solid var(--border-color);
}

.gateway-status {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--accent-red);
  flex-shrink: 0;
}

.gateway-status.online {
  background: var(--accent-green);
  box-shadow: 0 0 8px var(--accent-green);
}

.gateway-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
}

.gateway-id {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 2px;
}

.offline-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.offline-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  background: rgba(239, 68, 68, 0.1);
  border: 1px solid rgba(239, 68, 68, 0.3);
  border-radius: 4px;
  font-size: 12px;
  color: var(--accent-red);
}

.offline-icon {
  font-size: 14px;
}

.legend-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  color: var(--text-secondary);
}

.legend-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  flex-shrink: 0;
}
</style>
