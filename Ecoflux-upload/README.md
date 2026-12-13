# Ecoflux

A Spring Boot dashboard for readings sent by an ESP32 for solar, diesel generation, battery storage and load demand.

## Installation and execution

Install Java 21 and Maven, then run `mvn spring-boot:run` in this folder and open http://localhost:8080. The ESP32 must reach the computer on port 8080; use the computer's network IP address on the ESP32, not localhost. Chart.js is loaded from a CDN and requires internet access.

The dashboard displays clearly labeled sample values until the first reading arrives, then automatically replaces them with received values. Sample values are only shown in the browser and are not stored as sensor readings. Data is marked stale 15 seconds after the last accepted reading. Readings and chart history are held in memory and cleared on restart.

## Architecture and working principle

The ESP32 sends JSON to the Spring Boot REST API. The service validates and stores readings, calculates power and load recommendations, and keeps the latest 30 received readings. The HTML, CSS and JavaScript frontend is served by Spring Boot and polls the status endpoint every two seconds. Chart.js plots the received history.

Solar power is voltage multiplied by current. Available power is solar plus reported diesel power when running plus reported battery available power, subject to a 20% SOC reserve. Demand is supplied in the reading. Demand is divided into critical (50%), important (30%) and non-essential (20%) groups. The service recommends serving whole groups in priority order. SOC at or below 20% and available power below demand raise alerts.

Load states and served power are calculations, not reported relay states. The application does not send commands to the ESP32 or control hardware. Battery available power must be provided by the sender. Thresholds and load shares must be adapted to the installation before operational use.

## API

### POST /api/sensor-data

Send all fields as JSON. Power is watts, voltage volts, current amperes and SOC percent. Values must be non-negative; SOC is at most 100, voltage and current at most 10000, and diesel power, battery available power and load demand at most 100000. Missing or invalid fields return HTTP 400. A stopped diesel contributes zero to available power.

```json
{"solarVoltage":48,"solarCurrent":10,"dieselPower":800,"dieselRunning":true,"batteryVoltage":51,"batterySoc":65,"batteryAvailablePower":500,"loadDemand":1500}
```

Send to `http://<computer-ip>:8080/api/sensor-data` with `Content-Type: application/json`. ESP32 firmware must supply these fields and handle Wi-Fi and HTTP transmission.

`esp32_microgrid/esp32_microgrid.ino` provides an Arduino ESP32 Wi-Fi and HTTP template. Set the Wi-Fi credentials and computer IP, then connect `readSensors()` to your existing sensor code and return true only when all fields are valid. It sends no readings until that integration is completed. Select your ESP32 board in Arduino IDE and use the ESP32 board package. Hardware and firmware compilation have not been tested.

### GET /api/status

Returns `hasReading`, `stale`, the server receipt `timestamp`, and `history`. Once a reading exists, it also returns the readings, calculated power, load recommendations and alerts. A status request does not add a history point. Stale means no accepted reading arrived in the last 15 seconds; it does not prove that the device is disconnected.

The API has no authentication. Hardware communication and physical operation have not been tested.


### Manual load requests

The load switches save requested states for `critical`, `important` and `nonEssential`. `POST /api/load-requests` accepts JSON such as `{"load":"critical","on":true}`. `GET /api/load-requests` returns the latest requested state for each load; null means no request has been made. Requests are held in memory and reset on server restart.

The ESP32 template polls these requests every two seconds. Install ArduinoJson 7 and integrate `applyLoadRequest()` with your existing relay and protection logic. The template only prints requests until that integration is completed. Switches display requested states, not confirmed relay feedback, and automatic priority suggestions do not operate relays. Device connectivity and physical switching have not been tested.
