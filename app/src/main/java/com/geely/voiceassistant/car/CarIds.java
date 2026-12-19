package com.geely.voiceassistant.car;

/**
 * Firmware property numbers used by the adapter. They are not a public contract
 * and must be confirmed on the head unit. Names here are this app's own.
 */
final class CarIds {
    static final int ZONE_DRIVER = 1;
    static final int ZONE_PASSENGER = 4;
    static final int ZONE_REAR_LEFT = 16;
    static final int ZONE_REAR_RIGHT = 64;
    static final int ZONE_SUNROOF = 4;
    static final int ZONE_SUNSHADE = 65544;
    static final int ZONE_SUNSHADE_MONJARO = 8;
    static final int ZONE_TRUNK = 536870912;
    static final int ZONE_ROW_1_ALL = 8;
    static final int ZONE_ALL = Integer.MIN_VALUE;
    static final int WINDOW_ROW_1_LEFT = 16;
    static final int WINDOW_ROW_1_RIGHT = 32;
    static final int WINDOW_ROW_2_LEFT = 256;
    static final int WINDOW_ROW_2_RIGHT = 512;

    static final int POWER = 268501248;
    static final int AUTO = 268501504;
    static final int AC = 268501760;
    static final int AC_MAX = 268502016;
    static final int FAN_SPEED = 268566784;
    static final int FAN_LEVEL_1 = 268566785;
    static final int CIRCULATION = 268632320;
    static final int CIRCULATION_INNER = 268632321;
    static final int CIRCULATION_OUTSIDE = 268632322;
    static final int DEFROST_REAR = 268698368;
    static final int SEAT_VENT = 268763392;
    static final int SEAT_VENT_1 = 268763393;
    static final int ECO = 268960000;
    /** Maximum windshield airflow. This is not the electric windshield heater. */
    static final int DEFROST_FRONT = 268698112;
    static final int WINDSHIELD_HEAT_ATLAS = 269027328;
    static final int WINDSHIELD_HEAT_PREFACE = 269753088;
    static final int WINDSHIELD_HEAT_MONJARO = 268697856;
    static final int SEAT_HEAT = 268763648;
    static final int SEAT_HEAT_1 = 268763649;
    static final int TEMP = 268828928;
    static final int BLOWING = 268894464;
    static final int BLOWING_FACE = 268894465;
    static final int BLOWING_LEG = 268894466;
    static final int BLOWING_FACE_LEG = 268894467;
    static final int BLOWING_WINDOW = 268894468;
    static final int BLOWING_FACE_WINDOW = 268894469;
    static final int BLOWING_LEG_WINDOW = 268894470;
    static final int BLOWING_ALL = 268894471;
    static final int STEERING_HEAT = 269025536;
    static final int STEERING_HEAT_1 = 269025537;
    static final int STEERING_HEAT_2 = 269025538;
    static final int STEERING_HEAT_3 = 269025539;
    static final int SEAT_HEAT_2 = 268763650;
    static final int SEAT_HEAT_3 = 268763651;
    static final int WINDOW_POS = 553845504;
    static final int WINDOW_CURRENT = 553846272;
    static final int SUNROOF_TILT = 553845760;
    static final int DOOR = 553779456;
    static final int READING_LIGHT = 553980672;
    static final int FOLD_MIRROR = 554041600;
    static final int WIPER_SERVICE = 537657600;
    static final int EXTERIOR_LIGHT = 537136640;
    static final int LIGHT_PARK = 537136641;
    static final int LIGHT_LOW = 537136642;
    static final int LIGHT_AUTO = 537136643;
    static final int DRIVE_MODE = 570491136;
    static final int DRIVE_ECO = 570491137;
    static final int DRIVE_COMFORT = 570491138;
    static final int DRIVE_SPORT = 570491139;
    static final int DRIVE_POWER = 570491144;
    static final int DRIVE_SNOW = 570491145;
    static final int DRIVE_MUD = 570491146;
    static final int DRIVE_ROCK = 570491147;
    static final int DRIVE_SAND = 570491149;
    static final int DRIVE_OFFROAD = 570491155;
    static final int DRIVE_SPORT_PLUS = 570491157;
    static final int DRIVE_ADAPTIVE = 570491158;
    static final int AMBIENCE = 553979904;
    static final int AMBIENCE_MONJARO = 704709376;
    static final int BRIGHTNESS = 688063744;
    static final int BRIGHTNESS_INSTRUMENT = 687998208;

    static final int SENSOR_AMBIENT = 1051392;
    static final int SENSOR_IGNITION = 2097408;
    static final int SENSOR_PASSENGER_SEAT = 2110464;
    static final int SENSOR_PASSENGER_OCCUPIED = 2110210;
    static final int SENSOR_FUEL = 4211968;
    static final int SENSOR_FUEL_PRIMARY = 1050112;
    static final int SENSOR_RANGE = 1050624;
    static final int SENSOR_RANGE_FALLBACK = 1054720;
    static final int SENSOR_CABIN_TEMP = 1051648;

    private CarIds() {
    }
}
