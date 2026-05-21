import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { TopologyNode, TopologyEdge, TopologyData, MetricsUpdate, SelfHealingUpdate } from '@/types'

export const useTopologyStore = defineStore('topology', () => {
  const nodes = ref<Map<string, TopologyNode>>(new Map())
  const edges = ref<Map<string, TopologyEdge>>(new Map())
  const lastUpdate = ref<string>('')
  const connectedClients = ref<number>(0)
  const isInitialized = ref<boolean>(false)

  const weakWarnings = ref<Map<string, SelfHealingUpdate>>(new Map())
  const healingPaths = ref<Map<string, SelfHealingUpdate>>(new Map())
  const weakSensorIds = ref<Set<string>>(new Set())

  const nodesArray = computed(() => Array.from(nodes.value.values()))
  const edgesArray = computed(() => Array.from(edges.value.values()))

  const gatewayNodes = computed(() =>
    nodesArray.value.filter(n => n.type === 'gateway')
  )

  const sensorNodes = computed(() =>
    nodesArray.value.filter(n => n.type === 'sensor')
  )

  const offlineCluster = computed(() =>
    nodesArray.value.find(n => n.type === 'offline-cluster')
  )

  const offlineSensors = computed(() =>
    sensorNodes.value.filter(n => n.parentId === 'offline-cluster')
  )

  const onlineGatewayCount = computed(() =>
    gatewayNodes.value.filter(g => g.status === 'online').length
  )

  const onlineSensorCount = computed(() =>
    sensorNodes.value.filter(s => s.status === 'online').length
  )

  function validateTopologyData(data: TopologyData): boolean {
    if (!data) {
      console.warn('Topology data is null or undefined')
      return false
    }
    if (!Array.isArray(data.nodes)) {
      console.warn('Topology nodes is not an array:', data.nodes)
      return false
    }
    if (!Array.isArray(data.edges)) {
      console.warn('Topology edges is not an array:', data.edges)
      return false
    }
    return true
  }

  function validateNode(node: TopologyNode): boolean {
    if (!node) return false
    if (!node.id) {
      console.warn('Node missing id:', node)
      return false
    }
    if (!node.type) {
      console.warn('Node missing type, defaulting to sensor:', node.id)
      node.type = 'sensor'
    }
    if (!node.label) {
      node.label = node.id
    }
    if (!node.status) {
      node.status = 'offline'
    }
    return true
  }

  function validateEdge(edge: TopologyEdge): boolean {
    if (!edge) return false
    if (!edge.id || !edge.source || !edge.target) {
      console.warn('Invalid edge:', edge)
      return false
    }
    return true
  }

  function setFullTopology(data: TopologyData) {
    if (!validateTopologyData(data)) {
      console.warn('Skipping invalid topology data')
      return
    }

    nodes.value.clear()
    edges.value.clear()

    let validNodeCount = 0
    data.nodes.forEach(node => {
      if (validateNode(node)) {
        nodes.value.set(node.id, { ...node })
        validNodeCount++
      }
    })

    let validEdgeCount = 0
    data.edges.forEach(edge => {
      if (validateEdge(edge)) {
        edges.value.set(edge.id, { ...edge })
        validEdgeCount++
      }
    })

    if (validNodeCount !== data.nodes.length) {
      console.warn(`Filtered out ${data.nodes.length - validNodeCount} invalid nodes`)
    }
    if (validEdgeCount !== data.edges.length) {
      console.warn(`Filtered out ${data.edges.length - validEdgeCount} invalid edges`)
    }

    lastUpdate.value = data.timestamp || new Date().toISOString()
    isInitialized.value = true
  }

  function updateNodeStatus(nodeId: string, updates: Partial<TopologyNode>) {
    if (!nodeId) return

    const node = nodes.value.get(nodeId)
    if (node) {
      nodes.value.set(nodeId, { ...node, ...updates })
    } else {
      console.debug('Node not found for update:', nodeId)
    }
  }

  function handleMetricsUpdate(metrics: MetricsUpdate) {
    if (!metrics || !metrics.sensorId) {
      console.warn('Invalid metrics update, skipping')
      return
    }

    const sensorNode = nodes.value.get(metrics.sensorId)
    if (sensorNode) {
      const updates: Partial<TopologyNode> = {}

      if (metrics.rssi !== undefined && !isNaN(metrics.rssi)) {
        updates.rssi = metrics.rssi
      }
      if (metrics.snr !== undefined && !isNaN(metrics.snr)) {
        updates.snr = metrics.snr
      }
      if (metrics.packetLossRate !== undefined && !isNaN(metrics.packetLossRate)) {
        updates.packetLossRate = metrics.packetLossRate
      }

      updates.status = 'online'
      updateNodeStatus(metrics.sensorId, updates)
    } else {
      console.debug('Sensor not found for metrics update:', metrics.sensorId)
    }
  }

  function handleBatchMetricsUpdate(metricsList: MetricsUpdate[]) {
    if (!Array.isArray(metricsList)) return

    let updatedCount = 0
    metricsList.forEach(metrics => {
      if (metrics && metrics.sensorId) {
        const sensorNode = nodes.value.get(metrics.sensorId)
        if (sensorNode) {
          const updates: Partial<TopologyNode> = {}
          if (metrics.rssi !== undefined && !isNaN(metrics.rssi)) updates.rssi = metrics.rssi
          if (metrics.snr !== undefined && !isNaN(metrics.snr)) updates.snr = metrics.snr
          if (metrics.packetLossRate !== undefined && !isNaN(metrics.packetLossRate)) {
            updates.packetLossRate = metrics.packetLossRate
          }
          updates.status = 'online'
          nodes.value.set(metrics.sensorId, { ...sensorNode, ...updates })
          updatedCount++
        }
      }
    })

    if (updatedCount > 0) {
      console.debug(`Batch updated ${updatedCount} sensors`)
    }
  }

  function handleSelfHealingUpdate(update: SelfHealingUpdate) {
    if (!update || !update.warningId) return

    console.log('Self-healing update received:', update.type, update.message)

    if (update.type === 'WEAK_NETWORK_WARNING') {
      weakWarnings.value.set(update.warningId, update)
      update.sensorIds.forEach(id => weakSensorIds.value.add(id))
    } else if (update.type === 'WARNING_RESOLVED') {
      weakWarnings.value.delete(update.warningId)
      update.sensorIds.forEach(id => weakSensorIds.value.delete(id))
      healingPaths.value.forEach((path, key) => {
        if (path.warningId === update.warningId) {
          healingPaths.value.delete(key)
        }
      })
    } else if (update.type === 'HEALING_PATH_AVAILABLE' || update.type === 'HEALING_EXECUTED') {
      healingPaths.value.set(update.warningId, update)
    }
  }

  function isSensorWeak(sensorId: string): boolean {
    return weakSensorIds.value.has(sensorId)
  }

  function getHealingPathForSensor(sensorId: string): SelfHealingUpdate | undefined {
    for (const path of healingPaths.value.values()) {
      if (path.sensorIds.includes(sensorId)) {
        return path
      }
    }
    return undefined
  }

  function moveSensorToOfflineCluster(sensorId: string) {
    if (!sensorId) return

    const sensor = nodes.value.get(sensorId)
    if (sensor) {
      const oldParentId = sensor.parentId
      sensor.parentId = 'offline-cluster'
      sensor.status = 'offline'

      if (oldParentId) {
        const oldEdgeId = oldParentId + '-' + sensorId
        edges.value.delete(oldEdgeId)
      }

      const newEdgeId = 'offline-cluster-' + sensorId
      edges.value.set(newEdgeId, {
        id: newEdgeId,
        source: 'offline-cluster',
        target: sensorId,
        status: 'disconnected'
      })

      console.debug(`Moved sensor ${sensorId} to offline cluster`)
    }
  }

  function getNodeColor(node: TopologyNode): string {
    if (!node) return '#6b7280'

    if (node.type === 'offline-cluster') {
      return '#ff6b6b'
    }
    if (node.type === 'gateway') {
      return node.status === 'online' ? '#10b981' : '#6b7280'
    }
    if (node.type === 'sensor') {
      if (node.status === 'offline') return '#6b7280'
      if (node.packetLossRate !== undefined && !isNaN(node.packetLossRate)) {
        if (node.packetLossRate > 10) return '#ef4444'
        if (node.packetLossRate > 5) return '#f59e0b'
        if (node.packetLossRate > 2) return '#eab308'
        return '#10b981'
      }
      return '#10b981'
    }
    return '#6b7280'
  }

  return {
    nodes,
    edges,
    lastUpdate,
    connectedClients,
    isInitialized,
    weakWarnings,
    healingPaths,
    weakSensorIds,
    nodesArray,
    edgesArray,
    gatewayNodes,
    sensorNodes,
    offlineCluster,
    offlineSensors,
    onlineGatewayCount,
    onlineSensorCount,
    setFullTopology,
    updateNodeStatus,
    handleMetricsUpdate,
    handleBatchMetricsUpdate,
    handleSelfHealingUpdate,
    isSensorWeak,
    getHealingPathForSensor,
    moveSensorToOfflineCluster,
    getNodeColor
  }
})
