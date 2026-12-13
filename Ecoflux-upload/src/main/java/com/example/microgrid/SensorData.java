package com.example.microgrid;

// JSON fields sent by a sensor source. Power and voltage values use W and V.
// Battery available power is an input estimate; SOC alone cannot determine it.
public class SensorData {
    // Wrapper types allow the controller to detect missing JSON fields.
    public Double solarVoltage;
    public Double solarCurrent;
    public Double dieselPower;
    public Boolean dieselRunning;
    public Double batteryVoltage;
    public Double batterySoc;
    public Double batteryAvailablePower;
    public Double loadDemand;

    public SensorData() { }
}
