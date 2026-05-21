import axios from 'axios'
import type { TopologyData, Gateway, Sensor } from '@/types'

const request = axios.create({
  baseURL: '/api',
  timeout: 10000
})

export const topologyApi = {
  getTopology: () => request.get<TopologyData>('/topology'),
  getGateways: () => request.get<Gateway[]>('/topology/gateways'),
  getSensors: () => request.get<Sensor[]>('/topology/sensors'),
  getSensorsByGateway: (gatewayId: string) =>
    request.get<Sensor[]>(`/topology/gateway/${gatewayId}/sensors`),
  flushTopology: () => request.post('/topology/flush')
}

export const dataApi = {
  ingest: (data: any) => request.post('/data/ingest', data)
}
