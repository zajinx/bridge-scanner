const { WebSocketServer } = require('ws');
const os = require('os');
const { typeText } = require('./keyboard');
const config = require('./config.json');

const PORT = config.port || 7778;

// Print local IP addresses so the user knows what to enter on the phone
function printLocalIPs() {
  const interfaces = os.networkInterfaces();
  const ips = [];
  for (const [name, addrs] of Object.entries(interfaces)) {
    for (const addr of addrs) {
      if (addr.family === 'IPv4' && !addr.internal) {
        ips.push({ name, address: addr.address });
      }
    }
  }
  console.log('\n  Local IP addresses:');
  if (ips.length === 0) {
    console.log('    (none found — are you connected to a network?)');
  } else {
    for (const ip of ips) {
      console.log(`    ${ip.address}  (${ip.name})`);
    }
  }
  console.log();
}

function timestamp() {
  return new Date().toLocaleTimeString();
}

const wss = new WebSocketServer({ port: PORT });

wss.on('listening', () => {
  console.log('='.repeat(50));
  console.log('  Barcode Bridge Server');
  console.log('='.repeat(50));
  printLocalIPs();
  console.log(`  WebSocket server listening on port ${PORT}`);
  console.log('  Waiting for scanner to connect...\n');
});

wss.on('connection', (ws, req) => {
  const remote = req.socket.remoteAddress;
  console.log(`[${timestamp()}] Client connected from ${remote}`);

  ws.on('message', (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      console.log(`[${timestamp()}] Invalid JSON received`);
      ws.send(JSON.stringify({ type: 'error', message: 'Invalid JSON' }));
      return;
    }

    if (msg.type === 'scan' && msg.data) {
      const format = msg.format || 'UNKNOWN';
      console.log(`[${timestamp()}] Scan [${format}]: ${msg.data}`);

      try {
        typeText(msg.data, config.suffix);
        ws.send(JSON.stringify({ type: 'ack', status: 'typed' }));
        console.log(`[${timestamp()}] Typed successfully`);
      } catch (err) {
        console.error(`[${timestamp()}] Type error: ${err.message}`);
        ws.send(JSON.stringify({ type: 'error', message: err.message }));
      }
    } else if (msg.type === 'ping') {
      ws.send(JSON.stringify({ type: 'pong' }));
    } else {
      ws.send(JSON.stringify({ type: 'error', message: 'Unknown message type' }));
    }
  });

  ws.on('close', () => {
    console.log(`[${timestamp()}] Client disconnected`);
  });

  ws.on('error', (err) => {
    console.error(`[${timestamp()}] WebSocket error: ${err.message}`);
  });
});

wss.on('error', (err) => {
  if (err.code === 'EADDRINUSE') {
    console.error(`Port ${PORT} is already in use. Change it in config.json or close the other process.`);
  } else {
    console.error('Server error:', err.message);
  }
  process.exit(1);
});
