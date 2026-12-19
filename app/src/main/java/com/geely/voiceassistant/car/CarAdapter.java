package com.geely.voiceassistant.car;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Method;

/**
 * One entry to the head-unit ECarX API. Firmware classes stay on the device.
 * When they are missing, every call reports that the car is unavailable and nothing throws out.
 */
public final class CarAdapter {
    private static final String TAG = "GvaCar";
    public static final String UNAVAILABLE = "Машина сейчас недоступна";

    public static final class Outcome {
        public final boolean ok;
        public final String message;

        public Outcome(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    private final Context context;
    private Object functions;
    private Object sensors;
    private Method getInt;
    private Method getZonedInt;
    private Method setInt;
    private Method setZonedInt;
    private Method getFloat;
    private Method setFloat;
    private Method getSensor;
    private boolean probed;
    private boolean available;
    private final ProbeRetry probeRetry = new ProbeRetry();

    public CarAdapter(Context context) {
        this.context = context.getApplicationContext();
    }

    public synchronized boolean available() {
        probe();
        return available;
    }

    public synchronized Outcome readStatus() {
        if (!available()) {
            return new Outcome(false, UNAVAILABLE);
        }
        Float cabin = readFloat(CarIds.TEMP, CarIds.ZONE_DRIVER);
        Float fuel = readSensor(CarIds.SENSOR_FUEL);
        Float range = readSensor(CarIds.SENSOR_RANGE);
        if (cabin == null && fuel == null && range == null) {
            return new Outcome(false, UNAVAILABLE);
        }
        StringBuilder text = new StringBuilder();
        if (cabin != null) {
            text.append("В салоне ").append(Math.round(cabin)).append("°");
        }
        if (fuel != null) {
            if (text.length() > 0) {
                text.append(". ");
            }
            text.append("Топливо ").append(Math.round(fuel)).append("%");
        }
        if (range != null) {
            if (text.length() > 0) {
                text.append(". ");
            }
            text.append("Запас хода ").append(Math.round(range)).append(" км");
        }
        return new Outcome(true, text.toString());
    }

    public synchronized Outcome apply(CarCatalog.Action action) {
        if (action == null) {
            return new Outcome(false, "Команда автомобиля не распознана");
        }
        if (!available()) {
            return new Outcome(false, UNAVAILABLE);
        }
        try {
            if (action.kind == CarCatalog.Kind.STATUS) {
                return readStatus();
            }
            if (action.kind == CarCatalog.Kind.OUTSIDE) {
                return readOutside();
            }
            if (action.kind == CarCatalog.Kind.WINDOWS) {
                return readWindows();
            }
            if (!writeOne(action)) {
                return new Outcome(false, UNAVAILABLE);
            }
            if (action.then != null) {
                for (CarCatalog.Action step : action.then) {
                    if (!writeOne(step)) {
                        return new Outcome(false, UNAVAILABLE);
                    }
                }
            }
            return new Outcome(true, action.success);
        } catch (RuntimeException error) {
            Log.w(TAG, "car command failed", error);
            available = false;
            probeRetry.fail(SystemClock.elapsedRealtime());
            return new Outcome(false, UNAVAILABLE);
        }
    }

    public synchronized boolean passengerOccupied() {
        if (!available()) {
            return false;
        }
        Float ignition = readSensor(CarIds.SENSOR_IGNITION);
        if (ignition == null || ignition < 1f) {
            return false;
        }
        Float seat = readSensor(CarIds.SENSOR_PASSENGER_SEAT);
        return seat != null && seat >= 1f;
    }

    private void probe() {
        if (available) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (probed && !probeRetry.allow(now)) {
            return;
        }
        probed = true;
        available = false;
        functions = null;
        sensors = null;
        try {
            Class<?> carClass = EcarxDebugClasses.load(context, "com.ecarx.xui.adaptapi.car.Car");
            Class<?> carInterface = EcarxDebugClasses.load(context, "com.ecarx.xui.adaptapi.car.ICar");
            Class<?> function = EcarxDebugClasses.load(context, "com.ecarx.xui.adaptapi.car.base.ICarFunction");
            Class<?> sensor = EcarxDebugClasses.load(context, "com.ecarx.xui.adaptapi.car.sensor.ISensor");
            Object car = carClass.getMethod("create", Context.class).invoke(null, context);
            if (car == null) {
                probeRetry.fail(now);
                return;
            }
            functions = carInterface.getMethod("getICarFunction").invoke(car);
            sensors = carInterface.getMethod("getSensorManager").invoke(car);
            getInt = function.getMethod("getFunctionValue", int.class);
            getZonedInt = function.getMethod("getFunctionValue", int.class, int.class);
            setInt = function.getMethod("setFunctionValue", int.class, int.class);
            setZonedInt = function.getMethod("setFunctionValue", int.class, int.class, int.class);
            getFloat = function.getMethod("getCustomizeFunctionValue", int.class);
            setFloat = function.getMethod("setCustomizeFunctionValue", int.class, float.class);
            getSensor = sensor.getMethod("getSensorLatestValue", int.class);
            available = functions != null;
            if (available) {
                probeRetry.ok();
            } else {
                probeRetry.fail(now);
            }
        } catch (Throwable error) {
            Log.i(TAG, "ECarX API absent");
            available = false;
            probeRetry.fail(now);
        }
    }

    private Outcome readOutside() {
        Float ambient = readSensor(CarIds.SENSOR_AMBIENT);
        if (ambient == null) {
            return new Outcome(false, UNAVAILABLE);
        }
        return new Outcome(true, "За бортом " + Math.round(ambient) + "°");
    }

    private Outcome readWindows() {
        int[] zones = {
                CarIds.ZONE_DRIVER, CarIds.ZONE_PASSENGER, CarIds.ZONE_REAR_LEFT, CarIds.ZONE_REAR_RIGHT
        };
        String[] names = {"водителя", "пассажира", "заднее левое", "заднее правое"};
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < zones.length; i++) {
            Integer value = readInt(CarIds.WINDOW_POS, zones[i]);
            if (value == null) {
                return new Outcome(false, UNAVAILABLE);
            }
            if (text.length() > 0) {
                text.append(". ");
            }
            text.append("Окно ").append(names[i]).append(" открыто на ").append(value).append("%");
        }
        return new Outcome(true, text.toString());
    }

    private boolean writeOne(CarCatalog.Action action) {
        if (action.floatValue) {
            return writeFloat(action.property, action.area, action.floatTarget);
        }
        return writeInt(action.property, action.area, action.intTarget);
    }

    private Integer readInt(int property, int area) {
        try {
            Object value = area == 0
                    ? getInt.invoke(functions, property)
                    : getZonedInt.invoke(functions, property, area);
            return value instanceof Number ? ((Number) value).intValue() : null;
        } catch (Throwable error) {
            return null;
        }
    }

    private boolean writeInt(int property, int area, int value) {
        try {
            Object result = area == 0
                    ? setInt.invoke(functions, property, value)
                    : setZonedInt.invoke(functions, property, area, value);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (Throwable error) {
            return false;
        }
    }

    private boolean writeFloat(int property, int area, float value) {
        try {
            Object result = setFloat.invoke(functions, property, value);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (Throwable error) {
            return false;
        }
    }

    private Float readFloat(int property, int area) {
        try {
            Object value = getFloat.invoke(functions, property);
            return value instanceof Number ? ((Number) value).floatValue() : null;
        } catch (Throwable error) {
            return null;
        }
    }

    private Float readSensor(int sensor) {
        try {
            Object value = getSensor.invoke(sensors, sensor);
            return value instanceof Number ? ((Number) value).floatValue() : null;
        } catch (Throwable error) {
            return null;
        }
    }
}
