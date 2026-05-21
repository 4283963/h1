const mqtt = require('mqtt');
const WebSocket = require('ws');

const MQTT_BROKER = 'mqtt://localhost:1883';
const WS_ENDPOINT = 'ws://localhost:8080/api/ws/topology';

const GATEWAY_A = 'gateway-001';
const GATEWAY_B = 'gateway-002';
const SENSOR = 'sensor-001';

console.log('=== 弱网预测与路径自愈 端到端测试 ===\n');

const mqttClient = mqtt.connect(MQTT_BROKER);
const wsClient = new WebSocket(WS_ENDPOINT);

let phase = 0;
let weakWarningReceived = false;
let healingPathReceived = false;

mqttClient.on('connect', () => {
  console.log('[MQTT] 已连接到 broker');
  setTimeout(startTest, 1000);
});

wsClient.on('open', () => {
  console.log('[WebSocket] 已连接');
});

wsClient.on('message', (data) => {
  try {
    const message = JSON.parse(data.toString());
    if (message.type === 'self_healing_update') {
      const update = message.data;
      console.log(`[自愈消息] ${update.type}: ${update.message}`);
      
      if (update.type === 'WEAK_NETWORK_WARNING') {
        console.log(`  - 源网关: ${update.sourceGatewayId}`);
        console.log(`  - 受影响传感器: ${update.sensorIds.join(', ')}`);
        weakWarningReceived = true;
        phase = 2;
      } else if (update.type === 'HEALING_PATH_AVAILABLE') {
        console.log(`  - 目标网关: ${update.targetGatewayId}`);
        console.log(`  - 目标信道: ${update.targetChannel}`);
        console.log(`  - 预测成功率: ${update.predictedSuccessRate}%`);
        healingPathReceived = true;
        phase = 3;
      } else if (update.type === 'HEALING_EXECUTED') {
        console.log(`  - 已下发 0x3F 改信道指令`);
        phase = 4;
        checkCompletion();
      }
    }
  } catch (e) {
    // 忽略非自愈消息
  }
});

function sendSensorData(rssi) {
  const data = {
    sensorId: SENSOR,
    gatewayId: GATEWAY_A,
    rssi: rssi,
    snr: 5,
    packetLossRate: 0,
    temperature: 25,
    timestamp: new Date().toISOString()
  };
  
  const topic = `lora/up/${GATEWAY_A}`;
  mqttClient.publish(topic, JSON.stringify(data));
  console.log(`[MQTT] 发送 RSSI=${rssi}dBm`);
}

function startTest() {
  console.log('\n=== 测试开始 ===');
  console.log('阶段 1: 发送 3 次 RSSI < -110dBm 的数据，触发弱网预警...');
  
  // 连续发送3次弱信号
  let count = 0;
  const interval = setInterval(() => {
    sendSensorData(-115 - count * 2);
    count++;
    if (count >= 3) {
      clearInterval(interval);
      console.log('\n等待后端检测弱网并触发自愈...');
    }
  }, 500);
}

function checkCompletion() {
  if (weakWarningReceived && healingPathReceived) {
    console.log('\n=== 测试通过 ===');
    console.log('✅ 弱网预警检测成功');
    console.log('✅ 自愈路径计算成功');
    console.log('✅ MQTT 下行指令已下发');
    console.log('\n前端拓扑图应显示:');
    console.log('  🟡 网关A - 传感器 之间黄色闪烁虚线');
    console.log('  🔵 网关A - 网关B 之间蓝色流动虚线（自愈路径）');
    
    setTimeout(() => {
      mqttClient.end();
      wsClient.close();
      process.exit(0);
    }, 2000);
  }
}

setTimeout(() => {
  if (!weakWarningReceived || !healingPathReceived) {
    console.log('\n⚠️  测试超时 - 请检查后端服务是否启动');
    console.log('弱网预警收到:', weakWarningReceived);
    console.log('自愈路径收到:', healingPathReceived);
    mqttClient.end();
    wsClient.close();
    process.exit(1);
  }
}, 30000);
