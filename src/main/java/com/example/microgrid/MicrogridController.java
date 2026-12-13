package com.example.microgrid;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MicrogridController {
    private final EnergyService energyService;
    public MicrogridController(EnergyService energyService) { this.energyService = energyService; }

    @GetMapping("/status")
    public Map<String, Object> status() { return energyService.status(); }

    public static class LoadRequest {
        public String load;
        public Boolean on;
    }

    @GetMapping("/load-requests")
    public Map<String, Boolean> loadRequests() { return energyService.getLoadRequests(); }

    @PostMapping("/load-requests")
    public ResponseEntity<String> requestLoad(@RequestBody LoadRequest request) {
        if (!energyService.setLoadRequest(request.load, request.on)) {
            return ResponseEntity.badRequest().body("Provide load: critical, important or nonEssential, and on: true or false.");
        }
        return ResponseEntity.ok("Request saved. Actual load state is not confirmed.");
    }

    @PostMapping("/sensor-data")
    public ResponseEntity<String> sensorData(@RequestBody SensorData data) {
        if (data.dieselRunning == null || !inRange(data.solarVoltage, 0, 10000) || !inRange(data.solarCurrent, 0, 10000)
                || !inRange(data.dieselPower, 0, 100000) || !inRange(data.batteryVoltage, 0, 10000)
                || !inRange(data.batterySoc, 0, 100) || !inRange(data.batteryAvailablePower, 0, 100000)
                || !inRange(data.loadDemand, 0, 100000)) {
            return ResponseEntity.badRequest().body("Provide all sensor fields with values in the allowed ranges.");
        }
        energyService.acceptSensor(data);
        return ResponseEntity.ok("Sensor reading accepted.");
    }

    private boolean inRange(Double value, double min, double max) {
        return value != null && Double.isFinite(value) && value >= min && value <= max;
    }
}
