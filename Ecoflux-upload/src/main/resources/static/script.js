let chart;
const $ = id => document.getElementById(id);
const number = value => Number(value).toFixed(1);
let requestInFlight = false;

// These examples appear only until the server receives its first sensor reading.
const sample = {
  solarVoltage: 48, solarCurrent: 10, solarPower: 480,
  dieselPower: 800, dieselStatus: 'Running',
  batterySoc: 65, batteryVoltage: 51, batteryStatus: 'Available',
  totalAvailablePower: 1780, loadDemand: 1500, servedPower: 1500,
  loads: [
    { name: 'Critical', demand: 750, on: true },
    { name: 'Important', demand: 450, on: true },
    { name: 'Non-essential', demand: 300, on: true }
  ],
  alerts: [],
  history: [
    { label: 'Example 1', solarPower: 400, totalAvailablePower: 1700, loadDemand: 1450 },
    { label: 'Example 2', solarPower: 440, totalAvailablePower: 1740, loadDemand: 1480 },
    { label: 'Example 3', solarPower: 480, totalAvailablePower: 1780, loadDemand: 1500 }
  ]
};

// Each poll reads one consistent status snapshot and its recent history.
async function refresh() {
  try {
    const response = await fetch('/api/status', { cache: 'no-store' });
    if (!response.ok) throw new Error('Status request failed');
    const status = await response.json();
    const data = status.hasReading ? status : sample;
    $('mode').textContent = !status.hasReading ? '● SAMPLE VALUES' : status.stale ? '● WAITING FOR UPDATE' : '● LIVE READINGS';
    $('mode').classList.toggle('offline', !status.hasReading || status.stale);
    $('updated').textContent = status.hasReading ? 'Last reading ' + new Date(status.timestamp).toLocaleString() : 'Waiting for ESP32 readings';
    $('chartLabel').textContent = status.hasReading ? 'Received readings · W' : 'Sample values · W';
    $('solarPower').textContent = number(data.solarPower) + ' W';
    $('solarVoltage').textContent = number(data.solarVoltage);
    $('solarCurrent').textContent = number(data.solarCurrent);
    $('dieselPower').textContent = number(data.dieselPower) + ' W';
    $('dieselStatus').textContent = data.dieselStatus;
    $('batterySoc').textContent = number(data.batterySoc) + '%';
    $('batteryVoltage').textContent = number(data.batteryVoltage);
    $('batteryStatus').textContent = data.batteryStatus;
    $('batteryBar').style.width = data.batterySoc + '%';
    $('availablePower').textContent = number(data.totalAvailablePower) + ' W';
    $('loadDemand').textContent = number(data.loadDemand);
    $('servedPower').textContent = number(data.servedPower) + ' W';
    if (!requestInFlight) $('loads').replaceChildren(...data.loads.map((load, index) => {
      const row = document.createElement('div'); row.className = 'load-row';
      const label = document.createElement('div'); label.textContent = load.name;
      const detail = document.createElement('small'); detail.textContent = number(load.demand) + ' W requested'; label.append(detail);
      const key = ['critical', 'important', 'nonEssential'][index];
      const requested = status.loadRequests?.[key];
      const controls = document.createElement('div'); controls.className = 'load-controls';
      const state = document.createElement('span'); state.className = 'state' + (load.on ? '' : ' off'); state.textContent = load.on ? 'SUGGESTED ON' : 'SUGGESTED OFF';
      const switchLabel = document.createElement('label'); switchLabel.className = 'load-switch';
      const input = document.createElement('input'); input.type = 'checkbox'; input.checked = requested === true;
      input.setAttribute('aria-label', 'Request ' + load.name + ' load on or off');
      const slider = document.createElement('span'); slider.className = 'switch-track';
      switchLabel.append(input, slider);
      const requestText = document.createElement('small'); requestText.textContent = requested == null ? 'No request' : requested ? 'Requested on' : 'Requested off';
      input.addEventListener('change', () => setLoadRequest(key, input.checked));
      controls.append(state, switchLabel, requestText);
      row.append(label, controls); return row;
    }));
    const messages = !status.hasReading ? ['Showing sample values while waiting for ESP32 readings.'] : data.alerts.length ? data.alerts : ['No active alerts.'];
    $('alerts').replaceChildren(...messages.map(message => { const p = document.createElement('p'); p.className = 'alert' + (data.alerts.length ? '' : ' ok'); p.textContent = message; return p; }));
    updateChart(data.history);
  } catch (error) {
    $('mode').textContent = '● OFFLINE'; $('mode').classList.add('offline'); $('updated').textContent = 'Connection lost';
  }
}

async function setLoadRequest(load, on) {
  requestInFlight = true;
  $('loadMessage').textContent = 'Sending request…';
  try {
    const response = await fetch('/api/load-requests', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ load, on }) });
    if (!response.ok) throw new Error('Request failed');
    $('loadMessage').textContent = 'Request saved. Actual relay state is not confirmed.';
  } catch (error) {
    $('loadMessage').textContent = 'Could not send the request. Please try again.';
  } finally {
    requestInFlight = false;
    await refresh();
  }
}

function updateChart(history) {
  if (typeof Chart === 'undefined') { $('chartError').hidden = false; return; }
  $('chartError').hidden = true;
  const labels = history.map(item => item.label || new Date(item.timestamp).toLocaleTimeString());
  if (!chart) {
    chart = new Chart($('powerChart'), { type: 'line', data: { labels: [], datasets: [
      { label: 'Available', borderColor: '#238e65', data: [], tension: .3 },
      { label: 'Demand', borderColor: '#e7a950', data: [], tension: .3 },
      { label: 'Solar', borderColor: '#66a8cf', data: [], tension: .3 }
    ] }, options: { responsive: true, maintainAspectRatio: false, animation: false, interaction: { mode: 'index', intersect: false }, scales: { y: { beginAtZero: true } }, elements: { point: { radius: 0 } } } });
  }
  chart.data.labels = labels;
  chart.data.datasets[0].data = history.map(item => item.totalAvailablePower);
  chart.data.datasets[1].data = history.map(item => item.loadDemand);
  chart.data.datasets[2].data = history.map(item => item.solarPower);
  chart.update();
}

refresh();
setInterval(refresh, 2000);
