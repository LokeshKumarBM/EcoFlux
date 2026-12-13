#include <WiFi.h>
#include <HTTPClient.h>
#include <ArduinoJson.h> // Install ArduinoJson 7 in Arduino IDE Library Manager.
#include <math.h>

// Replace these values with your Wi-Fi credentials and the computer's LAN IP.
const char* WIFI_SSID = "YOUR_WIFI_NAME";
const char* WIFI_PASSWORD = "YOUR_WIFI_PASSWORD";
const char* SERVER_URL = "http://192.168.1.100:8080/api/sensor-data";
// Use the same server address as SERVER_URL.
const char* LOAD_REQUESTS_URL = "http://192.168.1.100:8080/api/load-requests";
const unsigned long SEND_INTERVAL_MS = 2000;
unsigned long lastSend = 0;

struct SensorReading {
  float solarVoltage, solarCurrent, dieselPower;
  bool dieselRunning;
  float batteryVoltage, batterySoc, batteryAvailablePower, loadDemand;
};

// Connect this function to your existing sensor and state acquisition code.
// Return true only when every field contains a valid, correctly scaled reading.
// batteryAvailablePower is the available capability in watts, not battery SOC.
bool readSensors(SensorReading &reading) {
  // Example: reading.solarVoltage = yourSolarVoltageFunction();
  // Fill solarCurrent, dieselPower, dieselRunning, batteryVoltage, batterySoc,
  // batteryAvailablePower and loadDemand from your own hardware as well.
  return false; // No fabricated readings are sent while integration is incomplete.
}

// Integrate your existing relay code here. The server sends requests, not feedback.
// Do not assume the relay switched unless your hardware reports its actual state.
void applyLoadRequest(const char* load, bool requestedOn) {
  Serial.printf("Request for %s: %s (relay integration required)\n", load, requestedOn ? "ON" : "OFF");
  // Add your relay operation and any installation-specific interlocks here.
}

void pollLoadRequests() {
  HTTPClient http;
  http.begin(LOAD_REQUESTS_URL);
  int response = http.GET();
  if (response == HTTP_CODE_OK) {
    JsonDocument document;
    DeserializationError error = deserializeJson(document, http.getStream());
    if (!error) {
      const char* loads[] = {"critical", "important", "nonEssential"};
      for (const char* load : loads) {
        if (document[load].is<bool>()) applyLoadRequest(load, document[load].as<bool>());
      }
    } else Serial.println("Could not read load requests.");
  } else Serial.printf("Load request poll failed: %d\n", response);
  http.end();
}

void setup() {
  Serial.begin(115200);
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
}

void loop() {
  if (WiFi.status() != WL_CONNECTED) {
    static unsigned long lastReconnect = 0;
    if (millis() - lastReconnect >= 10000) {
      lastReconnect = millis();
      Serial.println("Connecting to Wi-Fi...");
      WiFi.disconnect();
      WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
    }
    return;
  }
  if (millis() - lastSend < SEND_INTERVAL_MS) return;
  lastSend = millis();

  // Poll independently of sensor acquisition so requests can still be received.
  pollLoadRequests();

  SensorReading reading;
  if (!readSensors(reading)) {
    Serial.println("Sensor readings unavailable; nothing sent.");
    return;
  }
  String json = "{\"solarVoltage\":" + String(reading.solarVoltage, 2)
    + ",\"solarCurrent\":" + String(reading.solarCurrent, 2)
    + ",\"dieselPower\":" + String(reading.dieselPower, 2)
    + ",\"dieselRunning\":" + String(reading.dieselRunning ? "true" : "false")
    + ",\"batteryVoltage\":" + String(reading.batteryVoltage, 2)
    + ",\"batterySoc\":" + String(reading.batterySoc, 2)
    + ",\"batteryAvailablePower\":" + String(reading.batteryAvailablePower, 2)
    + ",\"loadDemand\":" + String(reading.loadDemand, 2) + "}";

  HTTPClient http;
  http.begin(SERVER_URL);
  http.addHeader("Content-Type", "application/json");
  int response = http.POST(json);
  Serial.printf("Sensor POST result: %d\n", response);
  if (response > 0) Serial.println(http.getString());
  else Serial.println(http.errorToString(response));
  http.end();
}
