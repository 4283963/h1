<script setup lang="ts">
import { ref, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { Graph } from '@antv/x6'
import { useTopologyStore } from '@/store/topology'
import type { TopologyNode, TopologyEdge } from '@/types'

const emit = defineEmits<{
  (e: 'node-select', nodeId: string | null): void
}>()

const store = useTopologyStore()
const graphContainer = ref<HTMLDivElement | null>(null)
const isLoading = ref(true)
const hasError = ref(false)
const errorMessage = ref('')
const graph = ref<Graph | null>(null)
const renderPending = ref(false)
const lastRenderTime = ref(0)

const MIN_RENDER_INTERVAL = 500

function getNodeColor(node: TopologyNode): string {
  return store.getNodeColor(node)
}

function safeGet<T>(obj: any, key: string, defaultValue: T): T {
  if (obj === null || obj === undefined) return defaultValue
  const value = obj[key]
  return value !== undefined ? value : defaultValue
}

function validateNode(node: TopologyNode): boolean {
  if (!node) return false
  if (!node.id) return false
  if (!node.type) return false
  if (!node.label) {
    console.warn('Node missing label:', node.id)
    node.label = node.id
  }
  return true
}

function createNodeShape(node: TopologyNode) {
  if (!validateNode(node)) {
    console.warn('Invalid node data:', node)
    return {
      shape: 'rect',
      width: 100,
      height: 40,
      label: '无效节点',
      attrs: {
        body: { fill: '#ef4444', stroke: '#ef4444', strokeWidth: 2, rx: 4, ry: 4 },
        label: { fill: '#fff', fontSize: 12 }
      }
    }
  }

  const color = getNodeColor(node)
  const nodeType = safeGet(node, 'type', 'sensor')
  const status = safeGet(node, 'status', 'offline')
  const label = safeGet(node, 'label', node.id)

  if (nodeType === 'offline-cluster') {
    return {
      shape: 'rect',
      width: 160,
      height: 60,
      label: label,
      attrs: {
        body: {
          fill: 'rgba(239, 68, 68, 0.15)',
          stroke: '#ef4444',
          strokeWidth: 2,
          rx: 8,
          ry: 8,
          strokeDasharray: '5,5'
        },
        label: {
          fill: '#ef4444',
          fontSize: 14,
          fontWeight: 'bold'
        }
      }
    }
  }

  if (nodeType === 'gateway') {
    const isOnline = status === 'online'
    return {
      shape: 'rect',
      width: 120,
      height: 50,
      label: label,
      attrs: {
        body: {
          fill: isOnline ? 'rgba(59, 130, 246, 0.2)' : 'rgba(107, 114, 128, 0.2)',
          stroke: isOnline ? '#3b82f6' : '#6b7280',
          strokeWidth: 2,
          rx: 8,
          ry: 8
        },
        label: {
          fill: isOnline ? '#93c5fd' : '#9ca3af',
          fontSize: 13,
          fontWeight: 500
        }
      }
    }
  }

  return {
    shape: 'circle',
    width: 40,
    height: 40,
    label: '',
    attrs: {
      body: {
        fill: color,
        stroke: color,
        strokeWidth: 2,
        filter: status === 'online' ? 'drop-shadow(0 0 4px ' + color + ')' : 'none'
      },
      label: {
        fill: '#fff',
        fontSize: 10
      }
    }
  }
}

function createEdgeShape(edge: TopologyEdge & { edgeType?: 'normal' | 'weak' | 'healing' }) {
  const source = safeGet(edge, 'source', '')
  const status = safeGet(edge, 'status', 'connected')
  const edgeType = safeGet(edge, 'edgeType', 'normal') as string
  const isOfflineEdge = source === 'offline-cluster' || status === 'disconnected'

  if (edgeType === 'weak') {
    return {
      shape: 'edge',
      attrs: {
        line: {
          stroke: '#f59e0b',
          strokeWidth: 2.5,
          targetMarker: null,
          strokeDasharray: '8,4',
          animationName: 'blink',
          animationDuration: '1s',
          animationIterationCount: 'infinite'
        }
      },
      zIndex: 10
    }
  }

  if (edgeType === 'healing') {
    return {
      shape: 'edge',
      attrs: {
        line: {
          stroke: '#3b82f6',
          strokeWidth: 2,
          targetMarker: {
            name: 'classic',
            size: 8,
            fill: '#3b82f6'
          },
          strokeDasharray: '6,3',
          animationName: 'flow',
          animationDuration: '1.5s',
          animationIterationCount: 'infinite'
        }
      },
      zIndex: 15
    }
  }

  return {
    shape: 'edge',
    attrs: {
      line: {
        stroke: isOfflineEdge ? '#6b7280' : '#475569',
        strokeWidth: 1.5,
        targetMarker: null,
        strokeDasharray: isOfflineEdge ? '4,4' : 'none'
      }
    }
  }
}

function initGraph() {
  if (!graphContainer.value) {
    console.error('Graph container not found')
    return
  }

  try {
    graph.value = new Graph({
      container: graphContainer.value,
      background: { color: '#0f172a' },
      grid: {
        visible: true,
        type: 'dot',
        args: { color: '#1e293b', thickness: 1 }
      },
      panning: { enabled: true, modifiers: 'shift' },
      mousewheel: { enabled: true, modifiers: 'ctrl', factor: 1.1, minScale: 0.3, maxScale: 3 },
      selecting: { enabled: true, multiple: false, rubberband: false, movable: true, showNodeSelectionBox: true },
      connecting: { allowBlank: false, allowLoop: false, allowMulti: false, snap: true },
      interacting: function (cellView) {
        const data = cellView.cell.getData()
        if (data?.disableMove) return { nodeMovable: false }
        return true
      }
    })

    graph.value.on('node:click', ({ node }) => {
      try {
        emit('node-select', node.id)
      } catch (e) {
        console.error('Error handling node click:', e)
      }
    })

    graph.value.on('blank:click', () => {
      emit('node-select', null)
    })

    graph.value.on('node:selected', ({ node }) => {
      try {
        node.attr('body/strokeWidth', 3)
        node.attr('body/stroke', '#60a5fa')
      } catch (e) {
        console.error('Error handling node select:', e)
      }
    })

    graph.value.on('node:unselected', ({ node }) => {
      try {
        const data = node.getData() as TopologyNode
        if (!data) return
        const color = getNodeColor(data)
        node.attr('body/strokeWidth', 2)
        node.attr('body/stroke', data.type === 'gateway'
          ? (data.status === 'online' ? '#3b82f6' : '#6b7280')
          : color
        )
      } catch (e) {
        console.error('Error handling node unselect:', e)
      }
    })

    isLoading.value = false
    hasError.value = false

    nextTick(() => {
      renderTopology()
    })
  } catch (error) {
    console.error('Failed to initialize graph:', error)
    hasError.value = true
    errorMessage.value = error instanceof Error ? error.message : '未知错误'
    isLoading.value = false
  }
}

function debouncedRender() {
  const now = Date.now()
  if (now - lastRenderTime.value < MIN_RENDER_INTERVAL) {
    if (!renderPending.value) {
      renderPending.value = true
      setTimeout(() => {
        renderPending.value = false
        renderTopology()
      }, MIN_RENDER_INTERVAL - (now - lastRenderTime.value))
    }
    return
  }
  renderTopology()
}

function renderTopology() {
  if (!graph.value || hasError.value) {
    console.warn('Graph not ready or has error, skipping render')
    return
  }

  try {
    lastRenderTime.value = Date.now()

    const nodes = store.nodesArray
    const edges = store.edgesArray

    if (!nodes || nodes.length === 0) {
      console.warn('No nodes to render')
      graph.value.clearCells()
      return
    }

    const validNodes = nodes.filter(validateNode)
    if (validNodes.length !== nodes.length) {
      console.warn(`Filtered out ${nodes.length - validNodes.length} invalid nodes`)
    }

    const nodeMap = new Map(validNodes.map(n => [n.id, n]))

    const x6Nodes: any[] = []
    const x6Edges: any[] = []

    const containerWidth = graphContainer.value?.clientWidth || 800
    const containerHeight = graphContainer.value?.clientHeight || 600
    const centerX = containerWidth / 2
    const centerY = containerHeight / 2

    const gatewayNodes = validNodes.filter(n => n.type === 'gateway')
    const offlineCluster = validNodes.find(n => n.type === 'offline-cluster')
    const sensorNodes = validNodes.filter(n => n.type === 'sensor')

    const gatewaySpacing = Math.min(250, (containerWidth - 200) / Math.max(gatewayNodes.length, 1))
    const gatewayY = Math.max(100, centerY - 150)

    const nodePositionMap = new Map<string, { x: number; y: number }>()

    gatewayNodes.forEach((gateway, index) => {
      const x = centerX - (gatewayNodes.length - 1) * gatewaySpacing / 2 + index * gatewaySpacing
      const gx = x - 60
      const gy = gatewayY - 25

      nodePositionMap.set(gateway.id, { x: gx + 60, y: gy + 25 })

      x6Nodes.push({
        id: gateway.id,
        x: gx,
        y: gy,
        data: { ...gateway },
        ...createNodeShape(gateway)
      })

      const gatewaySensors = sensorNodes.filter(s => s.parentId === gateway.id)
      const sensorCount = gatewaySensors.length

      if (sensorCount > 0) {
        const sensorAngle = Math.min(sensorCount * 0.25, Math.PI * 1.4)
        const startAngle = Math.PI - sensorAngle / 2
        const radius = Math.min(120, containerHeight / 4)

        gatewaySensors.forEach((sensor, sIndex) => {
          const angle = startAngle + (sensorCount > 1
            ? sIndex * sensorAngle / (sensorCount - 1)
            : Math.PI / 2
          )
          const sx = x + Math.cos(angle) * radius
          const sy = gatewayY + 80 + Math.sin(angle) * radius * 0.6

          nodePositionMap.set(sensor.id, { x: sx, y: sy })

          x6Nodes.push({
            id: sensor.id,
            x: sx - 20,
            y: sy - 20,
            data: { ...sensor },
            ...createNodeShape(sensor)
          })

          const isWeak = store.isSensorWeak(sensor.id)
          const edgeType = isWeak ? 'weak' : 'normal'

          x6Edges.push({
            id: gateway.id + '-' + sensor.id,
            source: gateway.id,
            target: sensor.id,
            data: { status: 'connected', edgeType },
            ...createEdgeShape({
              id: '',
              source: gateway.id,
              target: sensor.id,
              status: 'connected',
              edgeType
            })
          })
        })
      }
    })

    const healingPathEdges: any[] = []
    store.healingPaths.forEach((path, warningId) => {
      if (path.sourceGatewayId && path.targetGatewayId && path.sensorIds) {
        path.sensorIds.forEach(sensorId => {
          const sourcePos = nodePositionMap.get(path.sourceGatewayId!)
          const targetPos = nodePositionMap.get(path.targetGatewayId!)
          const sensorPos = nodePositionMap.get(sensorId)

          if (sourcePos && targetPos && sensorPos) {
            const midX = (sourcePos.x + targetPos.x) / 2
            const midY = (sourcePos.y + targetPos.y) / 2 - 30

            healingPathEdges.push({
              id: 'healing-' + path.sourceGatewayId + '-' + path.targetGatewayId + '-' + sensorId,
              source: path.sourceGatewayId,
              target: path.targetGatewayId,
              data: { status: 'healing', edgeType: 'healing', path },
              vertices: [
                { x: sensorPos.x, y: sensorPos.y },
                { x: midX, y: midY }
              ],
              ...createEdgeShape({
                id: '',
                source: path.sourceGatewayId,
                target: path.targetGatewayId,
                status: 'connected',
                edgeType: 'healing'
              })
            })
          }
        })
      }
    })

    if (offlineCluster && store.offlineSensors.length > 0) {
      const offlineY = Math.min(containerHeight - 150, centerY + 180)
      x6Nodes.push({
        id: offlineCluster.id,
        x: centerX - 80,
        y: offlineY - 30,
        data: { ...offlineCluster },
        ...createNodeShape(offlineCluster)
      })

      const offlineSensors = store.offlineSensors.filter(s => nodeMap.has(s.id))
      offlineSensors.forEach((sensor, index) => {
        const total = offlineSensors.length
        const offsetX = (index - (total - 1) / 2) * 60
        x6Nodes.push({
          id: sensor.id,
          x: centerX + offsetX - 20,
          y: offlineY + 60,
          data: { ...sensor },
          ...createNodeShape(sensor)
        })

        x6Edges.push({
          id: offlineCluster.id + '-' + sensor.id,
          source: offlineCluster.id,
          target: sensor.id,
          data: { status: 'disconnected' },
          ...createEdgeShape({
            id: '',
            source: offlineCluster.id,
            target: sensor.id,
            status: 'disconnected'
          })
        })
      })
    }

    try {
      graph.value.startBatch('render')
      graph.value.clearCells()
      graph.value.addNodes(x6Nodes)
      graph.value.addEdges([...x6Edges, ...healingPathEdges])
      graph.value.endBatch()

      if (x6Nodes.length > 0) {
        try {
          graph.value.zoomToFit({ padding: 80, maxScale: 1.5, minScale: 0.3 })
        } catch (e) {
          console.warn('Failed to zoom to fit:', e)
        }
      }
    } catch (e) {
      console.error('Failed to update graph cells:', e)
      graph.value.endBatch()
    }

  } catch (error) {
    console.error('Error rendering topology:', error)
    hasError.value = true
    errorMessage.value = error instanceof Error ? error.message : '渲染拓扑图时发生错误'
  }
}

function updateNodeStyles() {
  if (!graph.value || hasError.value) return

  try {
    store.nodesArray.forEach(node => {
      try {
        const cell = graph.value!.getCell(node.id)
        if (cell && cell.isNode()) {
          const color = getNodeColor(node)
          if (node.type === 'sensor') {
            cell.attr('body/fill', color)
            cell.attr('body/stroke', color)
            cell.attr('body/filter', node.status === 'online'
              ? 'drop-shadow(0 0 4px ' + color + ')'
              : 'none'
            )
          }
        }
      } catch (e) {
        console.warn('Failed to update node style for:', node.id, e)
      }
    })
  } catch (error) {
    console.error('Error updating node styles:', error)
  }
}

function retryInit() {
  hasError.value = false
  errorMessage.value = ''
  isLoading.value = true
  if (graph.value) {
    try {
      graph.value.dispose()
    } catch (e) {
      console.warn('Error disposing old graph:', e)
    }
    graph.value = null
  }
  nextTick(() => {
    initGraph()
  })
}

watch(() => store.nodesArray.length, () => {
  if (!isLoading.value && !hasError.value) {
    debouncedRender()
  }
}, { flush: 'post' })

watch(() => store.nodesArray.map(n => ({ status: n.status, packetLossRate: n.packetLossRate })),
  () => {
    if (!isLoading.value && !hasError.value) {
      updateNodeStyles()
    }
  },
  { deep: true, flush: 'post' }
)

watch(() => [store.weakSensorIds.size, store.healingPaths.size],
  () => {
    if (!isLoading.value && !hasError.value) {
      console.log('Weak network or healing paths changed, triggering render')
      debouncedRender()
    }
  }
)

function handleResize() {
  if (!isLoading.value && !hasError.value) {
    debouncedRender()
  }
}

onMounted(() => {
  initGraph()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  if (graph.value) {
    try {
      graph.value.dispose()
    } catch (e) {
      console.warn('Error disposing graph on unmount:', e)
    }
    graph.value = null
  }
})
</script>

<template>
  <div class="topology-graph">
    <div v-if="isLoading" class="loading-overlay">
      <div class="loading-spinner"></div>
      <p>正在加载拓扑图...</p>
    </div>

    <div v-else-if="hasError" class="error-overlay">
      <div class="error-icon">⚠️</div>
      <h3>拓扑图加载失败</h3>
      <p>{{ errorMessage }}</p>
      <button class="retry-btn" @click="retryInit">重新加载</button>
    </div>

    <div v-else ref="graphContainer" class="graph-container"></div>

    <div v-if="!isLoading && !hasError" class="graph-controls">
      <button @click="debouncedRender" class="control-btn" title="刷新布局">🔄</button>
      <button @click="graph?.zoom(0.8)" class="control-btn" title="缩小">➖</button>
      <button @click="graph?.zoom(1.25)" class="control-btn" title="放大">➕</button>
      <button @click="graph?.zoomToFit({ padding: 80, maxScale: 1.5, minScale: 0.3 })" class="control-btn" title="适应画布">🎯</button>
    </div>

    <div v-if="!isLoading && !hasError" class="graph-tip">
      <span>💡 按住 Shift + 拖动可平移画布 | Ctrl + 滚轮可缩放</span>
    </div>
  </div>
</template>

<style scoped>
:global(@keyframes blink) {
  0%, 100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}

:global(@keyframes flow) {
  0% {
    stroke-dashoffset: 0;
  }
  100% {
    stroke-dashoffset: -18;
  }
}

.topology-graph {
  width: 100%;
  height: 100%;
  position: relative;
  background: var(--bg-primary);
}

.graph-container {
  width: 100%;
  height: 100%;
}

.loading-overlay,
.error-overlay {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: var(--bg-primary);
  z-index: 100;
}

.loading-spinner {
  width: 48px;
  height: 48px;
  border: 4px solid var(--bg-tertiary);
  border-top-color: var(--accent-blue);
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin-bottom: 16px;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.loading-overlay p,
.error-overlay p {
  color: var(--text-secondary);
  font-size: 14px;
  margin-top: 12px;
}

.error-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.error-overlay h3 {
  color: var(--accent-red);
  font-size: 18px;
  margin: 0 0 8px 0;
}

.retry-btn {
  margin-top: 20px;
  padding: 10px 24px;
  background: var(--accent-blue);
  color: white;
  border: none;
  border-radius: 6px;
  font-size: 14px;
  cursor: pointer;
  transition: background 0.2s;
}

.retry-btn:hover {
  background: #2563eb;
}

.graph-controls {
  position: absolute;
  top: 16px;
  right: 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  z-index: 10;
}

.control-btn {
  width: 40px;
  height: 40px;
  border-radius: 8px;
  background: var(--bg-secondary);
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  font-size: 16px;
  cursor: pointer;
  transition: all 0.2s;
  display: flex;
  align-items: center;
  justify-content: center;
}

.control-btn:hover {
  background: var(--bg-tertiary);
  border-color: var(--accent-blue);
}

.graph-tip {
  position: absolute;
  bottom: 16px;
  left: 50%;
  transform: translateX(-50%);
  padding: 8px 16px;
  background: var(--bg-secondary);
  border: 1px solid var(--border-color);
  border-radius: 20px;
  font-size: 12px;
  color: var(--text-secondary);
  z-index: 10;
  white-space: nowrap;
}
</style>
