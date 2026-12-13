package com.example.microgrid;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class EnergyService {
    private static final int HISTORY_LIMIT = 30;
    private static final long STALE_SECONDS = 15;
    private final List<Map<String, Object>> history = new ArrayList<>();
    private SensorData sensor;
    private Instant receivedAt;
    // null means no manual request has been made for that load.
    private final Map<String, Boolean> loadRequests = new LinkedHashMap<>();

    public EnergyService() {
        loadRequests.put("critical", null);
        loadRequests.put("important", null);
        loadRequests.put("nonEssential", null);
    }

    public synchronized Map<String, Boolean> getLoadRequests() {
        return new LinkedHashMap<>(loadRequests);
    }

    public synchronized boolean setLoadRequest(String load, Boolean on) {
        if (!loadRequests.containsKey(load) || on == null) return false;
        loadRequests.put(load, on);
        return true;
    }

    public synchronized void acceptSensor(SensorData data) {
        sensor = data;
        receivedAt = Instant.now();
        Map<String, Object> point = new LinkedHashMap<>();
        point.put("timestamp", receivedAt.toString());
        point.put("solarPower", data.solarVoltage * data.solarCurrent);
        point.put("totalAvailablePower", data.solarVoltage * data.solarCurrent
                + (data.dieselRunning ? data.dieselPower : 0)
                + (data.batterySoc > 20 ? data.batteryAvailablePower : 0));
        point.put("loadDemand", data.loadDemand);
        history.add(point);
        if (history.size() > HISTORY_LIMIT) history.remove(0);
    }

    public synchronized Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("hasReading", sensor != null);
        result.put("stale", sensor != null && receivedAt.plusSeconds(STALE_SECONDS).isBefore(Instant.now()));
        result.put("timestamp", receivedAt == null ? null : receivedAt.toString());
        result.put("history", new ArrayList<>(history));
        result.put("loadRequests", getLoadRequests());
        if (sensor == null) return result;
        SensorData data = sensor;
        double solarPower = data.solarVoltage * data.solarCurrent;
        double dieselPower = data.dieselRunning ? data.dieselPower : 0;
        // Reserve the battery at or below 20% SOC in this simple model.
        double batteryPower = data.batterySoc > 20 ? data.batteryAvailablePower : 0;
        double available = solarPower + dieselPower + batteryPower;
        String batteryStatus = data.batterySoc <= 20 ? "Reserved (low SOC)" : batteryPower > 0 ? "Available" : "Unavailable";

        // Fixed load shares add up to the requested demand. Each group is all-or-nothing.
        String[] names = {"Critical", "Important", "Non-essential"};
        double[] shares = {0.5, 0.3, 0.2};
        List<Map<String, Object>> loads = new ArrayList<>();
        double remaining = available;
        double served = 0;
        boolean shedHigherPriority = false;
        for (int i = 0; i < names.length; i++) {
            double demand = data.loadDemand * shares[i];
            boolean on = !shedHigherPriority && remaining + 0.000001 >= demand;
            if (on) { remaining -= demand; served += demand; }
            else { shedHigherPriority = true; }
            Map<String, Object> load = new LinkedHashMap<>();
            load.put("name", names[i]); load.put("demand", demand); load.put("on", on);
            loads.add(load);
        }
        List<String> alerts = new ArrayList<>();
        if (data.batterySoc <= 20) alerts.add("Low battery: SOC is at or below 20%. Battery output is reserved.");
        if (available < data.loadDemand) alerts.add("Power shortage: available power is below requested demand. Lower-priority loads may be shed.");
        if (shedHigherPriority && available >= data.loadDemand) alerts.add("A load group could not be supplied.");

        result.put("solarVoltage", data.solarVoltage); result.put("solarCurrent", data.solarCurrent); result.put("solarPower", solarPower);
        result.put("dieselPower", dieselPower); result.put("dieselStatus", data.dieselRunning ? "Running" : "Stopped");
        result.put("batteryVoltage", data.batteryVoltage); result.put("batterySoc", data.batterySoc); result.put("batteryStatus", batteryStatus);
        result.put("batteryAvailablePower", batteryPower); result.put("totalAvailablePower", available);
        result.put("loadDemand", data.loadDemand); result.put("servedPower", served); result.put("loads", loads);
        result.put("alerts", alerts);
        return result;
    }
}
