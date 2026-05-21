#!/usr/bin/env node
/**
 * 压力测试脚本 - 模拟大量设备同时离线的场景
 *
 * 用法:
 *   node stress-test.js --sensors 100 --interval 100
 *
 * 参数:
 *   --sensors    传感器数量 (默认: 100)
 *   --interval   发送间隔毫秒 (默认: 100)
 *   --host       后端主机 (默认: localhost)
 *   --port       后端端口 (默认: 8080)
 */

import http from 'http'

const args = process.argv.slice(2).reduce((acc, arg, i, arr) => {
  if (arg.startsWith('--')) {
    acc[arg.slice(2)] = arr[i + 1]
  }
  return acc
}, {})

const SENSOR_COUNT = parseInt(args.sensors || '100')
const INTERVAL = parseInt(args.interval || '100')
const HOST = args.host || 'localhost'
const PORT = parseInt(args.port || '8080')

console.log(`🚀 压力测试启动`)
console.log(`📊 传感器数量: ${SENSOR_COUNT}`)
console.log(`⏱️  发送间隔: ${INTERVAL}ms`)
console.log(`🎯 目标地址: ${HOST}:${PORT}`)
console.log('=' .repeat(50))

function sendMetrics(sensorId, gatewayId, offline = false) {
  return new Promise((resolve) => {
    const data = JSON.stringify({
      gatewayId: gatewayId,
      sensorId: sensorId,
      devEui: 'A81758FFFE' + sensorId.padStart(6, '0'),
      rssi: offline ? -120 : -50 - Math.floor(Math.random() * 50),
      snr: offline ? -20 : Math.floor(Math.random() * 20) - 5,
      packetLossRate: offline ? 99.9 : Math.max(0, Math.random() * 15 - 2),
      temperature: 20 + Math.random() * 15,
      humidity: 40 + Math.random() * 40,
      timestamp: new Date().toISOString()
    })

    const options = {
      hostname: HOST,
      port: PORT,
      path: '/api/data/ingest',
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Content-Length': Buffer.byteLength(data)
      }
    }

    const req = http.request(options, (res) => {
      let body = ''
      res.on('data', chunk => body += chunk)
      res.on('end', () => resolve({ status: res.statusCode, body }))
    })

    req.on('error', (e) => {
      resolve({ status: 'error', error: e.message })
    })

    req.write(data)
    req.end()
  })
}

async function runStressTest() {
  console.log('\n📡 开始发送正常数据...')
  const gateways = ['gw-001', 'gw-002', 'gw-003']

  for (let i = 0; i < 10; i++) {
    const promises = []
    for (let s = 0; s < SENSOR_COUNT; s++) {
      const sensorId = `sensor-gw-00${(s % 3) + 1}-${String(s).padStart(2, '0')}`
      const gatewayId = gateways[s % 3]
      promises.push(sendMetrics(sensorId, gatewayId, false))
    }
    await Promise.all(promises)
    console.log(`✅ 第 ${i + 1} 轮: 发送 ${SENSOR_COUNT} 条数据`)
    await new Promise(r => setTimeout(r, INTERVAL))
  }

  console.log('\n⚠️  模拟网关断开 - 所有设备同时离线...')
  const offlinePromises = []
  for (let s = 0; s < SENSOR_COUNT; s++) {
    const sensorId = `sensor-gw-00${(s % 3) + 1}-${String(s).padStart(2, '0')}`
    const gatewayId = gateways[s % 3]
    offlinePromises.push(sendMetrics(sensorId, gatewayId, true))
  }
  await Promise.all(offlinePromises)
  console.log(`✅ 已发送 ${SENSOR_COUNT} 条离线数据`)

  console.log('\n📡 继续发送混合数据...')
  for (let i = 0; i < 5; i++) {
    const promises = []
    for (let s = 0; s < SENSOR_COUNT; s++) {
      const sensorId = `sensor-gw-00${(s % 3) + 1}-${String(s).padStart(2, '0')}`
      const gatewayId = gateways[s % 3]
      const isOffline = s % 4 === 0
      promises.push(sendMetrics(sensorId, gatewayId, isOffline))
    }
    await Promise.all(promises)
    console.log(`✅ 第 ${i + 1} 轮: 发送 ${SENSOR_COUNT} 条数据 (含离线)`)
    await new Promise(r => setTimeout(r, INTERVAL))
  }

  console.log('\n' + '=' .repeat(50))
  console.log('🎉 压力测试完成!')
  console.log(`📊 总计发送: ${SENSOR_COUNT * 16} 条数据`)
  console.log('💡 请检查前端是否正常运行，无白屏无报错')
}

runStressTest().catch(console.error)
