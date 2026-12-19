package com.geely.voiceassistant.car;

/**
 * Firmware property numbers used by the adapter. They are not a public contract
 * and must be confirmed on the head unit. Names here are this app's own.
 */
final class CarIds {
    static final int ZONE_DRIVER = 1;
    static final int ZONE_PASSENGER = 4;

    static final int POWER = 268501248;
    static final int AC = 268501760;
    static final int FAN_SPEED = 268566784;
    static final int FAN_LEVEL_1 = 268566785;
    static final int DEFROST_FRONT = 268698112;
    static final int SEAT_HEAT = 268763648;
    static final int SEAT_HEAT_1 = 268763649;
    static final int TEMP = 268828928;
    static final int BLOWING = 268894464;
    static final int BLOWING_FACE = 268894465;
    static final int BLOWING_WINDOW = 268894468;
    static final int STEERING_HEAT = 269025536;
    static final int STEERING_HEAT_1 = 269025537;
    static final int WINDOW_POS = 553845504;
    static final int FOLD_MIRROR = 554041600;
    static final int WIPER_SERVICE = 537657600;
    static final int EXTERIOR_LIGHT = 537136640;
    static final int LIGHT_LOW = 537136642;
    static final int DRIVE_MODE = 570425344;
    static final int AMBIENCE = 704643072;

    static final int SENSOR_IGNITION = 2097408;
    static final int SENSOR_PASSENGER_SEAT = 2110464;
    static final int SENSOR_FUEL = 4211968;
    static final int SENSOR_RANGE = 1054720;
    static final int SENSOR_CABIN_TEMP = 1051648;

    private CarIds() {
    }
}
