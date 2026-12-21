package com.geely.voiceassistant.car;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import com.geely.voiceassistant.store.SettingsStore;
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

    public enum RadioResult { UNAVAILABLE, UNCHANGED, CHANGED, REJECTED }
    private final OneOsRadio radio = new OneOsRadio();

    public void connectRadio() { radio.start(context); }
    public void disconnectRadio() { radio.stop(context); }
    public boolean fmActive() { return radio.fmActive(); }
    public int audioSourceId() { return radio.currentSource(); }
    public String audioSource() { return radio.source(); }
    public RadioResult radioPlayback(boolean play) { return radio.control(play); }

    private final Context context;
    private final SettingsStore settings;
    private Object functions;
    private Object sensors;
    private Method getInt;
    private Method getZonedInt;
    private Method setInt;
    private Method setZonedInt;
    private Method getFloat;
    private Method getZonedFloat;
    private Method setFloat;
    private Method setZonedFloat;
    private Method getSensor;
    private Method getSensorEvent;
    private int monjaroLastAmbienceColor;
    private boolean probed;
    private long nextEmptyProbe;
    private boolean available;
    private final ProbeRetry probeRetry = new ProbeRetry();

    public CarAdapter(Context context) {
        this.context = context.getApplicationContext();
        this.settings = new SettingsStore(this.context);
    }

    public synchronized boolean available() {
        probe();
        return available;
    }

    public synchronized Outcome readStatus() {
        if (!available()) {
            return new Outcome(false, UNAVAILABLE);
        }
        Float cabin = readCabinSensor();
        Float fuel = readFuel();
        Float range = readRange();
        if (cabin == null && fuel == null && range == null) {
            // Retry discovery on the next status request without blocking other car commands.
            long now = SystemClock.elapsedRealtime();
            if (available && now >= nextEmptyProbe) {
                nextEmptyProbe = now + ProbeRetry.DEFAULT_GAP_MS;
                available = false;
            }
            Diagnostics.record(Event.ECARX_UNAVAILABLE);
            return new Outcome(false, UNAVAILABLE);
        }
        nextEmptyProbe = 0;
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
            if (action.adjust != 0) {
                return stepCabinTemp(action.adjust);
            }
            if (!writeOne(action)) {
                Diagnostics.record(Event.ECARX_WRITE_FAILED);
                return new Outcome(false, UNAVAILABLE);
            }
            if (action.then != null) {
                for (CarCatalog.Action step : action.then) {
                    if (!writeOne(step)) {
                        Diagnostics.record(Event.ECARX_WRITE_FAILED);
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
        Integer event = readSensorEvent(CarIds.SENSOR_PASSENGER_SEAT);
        if (event != null && event == CarIds.SENSOR_PASSENGER_OCCUPIED) {
            return true;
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
            try {
                getZonedFloat = function.getMethod("getCustomizeFunctionValue", int.class, int.class);
                setZonedFloat = function.getMethod("setCustomizeFunctionValue", int.class, int.class, float.class);
            } catch (NoSuchMethodException | SecurityException ignored) {
                getZonedFloat = null;
                setZonedFloat = null;
            }
            getSensor = sensor.getMethod("getSensorLatestValue", int.class);
            try {
                getSensorEvent = sensor.getMethod("getSensorEvent", int.class);
            } catch (NoSuchMethodException | SecurityException ignored) {
                getSensorEvent = null;
            }
            available = functions != null;
            if (available) {
                probeRetry.ok();
            } else {
                probeRetry.fail(now);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Diagnostics.record(Event.ECARX_UNAVAILABLE);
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
                CarIds.WINDOW_ROW_1_LEFT, CarIds.WINDOW_ROW_1_RIGHT,
                CarIds.WINDOW_ROW_2_LEFT, CarIds.WINDOW_ROW_2_RIGHT
        };
        String[] names = {"водителя", "пассажира", "заднее левое", "заднее правое"};
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < zones.length; i++) {
            Integer value = readWindow(zones[i]);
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
        String model = settings.effectiveCarModel();
        if (action.property == CarIds.TEMP && action.floatValue) {
            return writeTemperature(action.floatTarget);
        }
        if (action.property == CarIds.FAN_SPEED) {
            return writeFan(model, action.intTarget);
        }
        if (action.property == CarIds.BRIGHTNESS) {
            return writeBrightness(action.floatTarget);
        }
        if (action.property == CarIds.WINDSHIELD_HEAT_ATLAS
                || action.property == CarIds.WINDSHIELD_HEAT_PREFACE
                || action.property == CarIds.WINDSHIELD_HEAT_MONJARO) {
            return writeWindshield(action.property, action.intTarget);
        }
        if (action.property == CarIds.AMBIENCE_MONJARO) {
            return writeMonjaroAmbience(action.intTarget != 0);
        }
        if (action.floatValue) {
            return writeFloat(action.property, action.area, action.floatTarget);
        }
        return writeInt(action.property, action.area, action.intTarget);
    }

    private boolean writeTemperature(float value) {
        if (!writeFloat(CarIds.TEMP, CarIds.ZONE_DRIVER, value)) {
            return false;
        }
        sleepQuiet(80);
        return writeFloat(CarIds.TEMP, CarIds.ZONE_PASSENGER, value);
    }

    private boolean writeFan(String model, int value) {
        if ("monjaro".equals(model)) {
            return writeInt(CarIds.FAN_SPEED, CarIds.ZONE_ROW_1_ALL, value);
        }
        boolean driver = writeInt(CarIds.FAN_SPEED, CarIds.ZONE_DRIVER, value);
        boolean row = writeInt(CarIds.FAN_SPEED, CarIds.ZONE_ROW_1_ALL, value);
        return driver && row;
    }

    private boolean writeBrightness(float value) {
        float clamped = Math.max(0f, Math.min(15f, value));
        boolean display = writeFloat(CarIds.BRIGHTNESS, CarIds.ZONE_ALL, clamped);
        sleepQuiet(500);
        return display && writeFloat(CarIds.BRIGHTNESS_INSTRUMENT, CarIds.ZONE_ALL, clamped);
    }

    private boolean writeWindshield(int property, int value) {
        if (writeInt(property, 0, value)) {
            return true;
        }
        return writeInt(property, CarIds.ZONE_DRIVER, value);
    }

    private boolean writeMonjaroAmbience(boolean on) {
        Integer current = readInt(CarIds.AMBIENCE_MONJARO, 0);
        monjaroLastAmbienceColor = rememberedColor(current, monjaroLastAmbienceColor);
        return writeInt(CarIds.AMBIENCE_MONJARO, 0, on ? monjaroLastAmbienceColor : 0);
    }

    static int rememberedColor(Integer current, int previous) {
        if (current != null && current > 0 && current <= 0xffffff) return current;
        return previous > 0 ? previous : 0xffffff;
    }

    private Integer readWindow(int zone) {
        Integer current = readInt(CarIds.WINDOW_CURRENT, zone);
        if (current != null) {
            return current;
        }
        Float position = readFloat(CarIds.WINDOW_POS, zone);
        return position == null ? null : Math.round(position);
    }

    private Float readCabinSensor() {
        Float cabin = readSensor(CarIds.SENSOR_CABIN_TEMP);
        if (cabin != null && !cabin.isNaN()) {
            return cabin;
        }
        return readSetpoint();
    }

    private Float readFuel() {
        Float primary = readSensor(CarIds.SENSOR_FUEL_PRIMARY);
        if (usablePercent(primary)) {
            return primary;
        }
        return readSensor(CarIds.SENSOR_FUEL);
    }

    private Float readRange() {
        Float range = readSensor(CarIds.SENSOR_RANGE);
        if (range != null && !range.isNaN() && range >= 0f) {
            return range;
        }
        return readSensor(CarIds.SENSOR_RANGE_FALLBACK);
    }

    private static boolean usablePercent(Float value) {
        return value != null && !value.isNaN() && value >= 0.1f && value <= 100f;
    }

    private static void sleepQuiet(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void invalidateDeadService(Throwable failure) {
        // Do not retry writes. A disconnected binder may have applied the command already.
        if (failure instanceof java.lang.reflect.InvocationTargetException) failure = failure.getCause();
        if (failure instanceof android.os.DeadObjectException || failure instanceof IllegalStateException
                || failure instanceof LinkageError) {
            available = false;
            probeRetry.fail(SystemClock.elapsedRealtime());
            Diagnostics.record(Event.ECARX_UNAVAILABLE);
        }
    }

    private Integer readInt(int property, int area) {
        try {
            Object value = area == 0
                    ? getInt.invoke(functions, property)
                    : getZonedInt.invoke(functions, property, area);
            return value instanceof Number ? ((Number) value).intValue() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return null;
        }
    }

    private boolean writeInt(int property, int area, int value) {
        try {
            Object result = area == 0
                    ? setInt.invoke(functions, property, value)
                    : setZonedInt.invoke(functions, property, area, value);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return false;
        }
    }

    private Outcome stepCabinTemp(int adjust) {
        Float current = readSetpoint();
        float base = current == null ? 22f : current;
        float next = Math.max(16f, Math.min(28f, Math.round(base) + adjust));
        if (!writeTemperature(next)) {
            return new Outcome(false, UNAVAILABLE);
        }
        return new Outcome(true, "Ставлю температуру " + Math.round(next));
    }

    private Float readSetpoint() {
        Float zoned = readFloat(CarIds.TEMP, CarIds.ZONE_DRIVER);
        return zoned != null ? zoned : readFloat(CarIds.TEMP, 0);
    }

    private boolean writeFloat(int property, int area, float value) {
        try {
            Object result = area != 0 && setZonedFloat != null
                    ? setZonedFloat.invoke(functions, property, area, value)
                    : setFloat.invoke(functions, property, value);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return false;
        }
    }

    private Float readFloat(int property, int area) {
        try {
            Object value = area != 0 && getZonedFloat != null
                    ? getZonedFloat.invoke(functions, property, area)
                    : getFloat.invoke(functions, property);
            return value instanceof Number ? ((Number) value).floatValue() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return null;
        }
    }

    private Float readSensor(int sensor) {
        try {
            Object value = getSensor.invoke(sensors, sensor);
            return value instanceof Number ? ((Number) value).floatValue() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return null;
        }
    }

    private Integer readSensorEvent(int sensor) {
        if (getSensorEvent == null) {
            return null;
        }
        try {
            Object value = getSensorEvent.invoke(sensors, sensor);
            return value instanceof Number ? ((Number) value).intValue() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            invalidateDeadService(error);
            return null;
        }
    }
}
