package com.ahmed.agyhub.mobile.bridge;

import android.hardware.Sensor;

public final class SensorTypeMapper {

    private SensorTypeMapper() {
    }

    public static int resolveType(String key) {
        switch (key) {
            case "accelerometer": case "accel": return Sensor.TYPE_ACCELEROMETER;
            case "gyroscope": case "gyro": return Sensor.TYPE_GYROSCOPE;
            case "light": return Sensor.TYPE_LIGHT;
            case "proximity": return Sensor.TYPE_PROXIMITY;
            case "magnetic": case "magnetic_field": case "magnetometer": return Sensor.TYPE_MAGNETIC_FIELD;
            case "pressure": case "barometer": return Sensor.TYPE_PRESSURE;
            case "gravity": return Sensor.TYPE_GRAVITY;
            case "rotation_vector": case "rotation": return Sensor.TYPE_ROTATION_VECTOR;
            default: try { return Integer.parseInt(key); } catch (NumberFormatException e) { return -1; }
        }
    }

    public static String alias(int type) {
        switch (type) {
            case Sensor.TYPE_ACCELEROMETER: return "accelerometer";
            case Sensor.TYPE_GYROSCOPE: return "gyroscope";
            case Sensor.TYPE_LIGHT: return "light";
            case Sensor.TYPE_PROXIMITY: return "proximity";
            case Sensor.TYPE_MAGNETIC_FIELD: return "magnetic_field";
            case Sensor.TYPE_PRESSURE: return "pressure";
            case Sensor.TYPE_GRAVITY: return "gravity";
            case Sensor.TYPE_ROTATION_VECTOR: return "rotation_vector";
            default: return "type_" + type;
        }
    }
}
