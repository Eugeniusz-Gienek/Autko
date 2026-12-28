package io.github.eugeniusz_gienek.autko;

import io.github.eugeniusz_gienek.autko.car.Trouble;

/** Where the words for each trouble are. */
class TroubleWords {
    /** What it is, in a few words. */
    static int title(Trouble trouble) {
        switch (trouble) {
            case MISFIRE: return R.string.t_misfire;
            case IGNITION: return R.string.t_ignition;
            case LEAN: return R.string.t_lean;
            case RICH: return R.string.t_rich;
            case OXYGEN: return R.string.t_oxygen;
            case CATALYST: return R.string.t_catalyst;
            case EVAPORATION: return R.string.t_evaporation;
            case EGR: return R.string.t_egr;
            case AIR: return R.string.t_air;
            case THROTTLE: return R.string.t_throttle;
            case COOLANT: return R.string.t_coolant;
            case OVERHEATING: return R.string.t_overheating;
            case FAN: return R.string.t_fan;
            case OIL_PRESSURE: return R.string.t_oil_pressure;
            case OIL: return R.string.t_oil;
            case ROTATION: return R.string.t_rotation;
            case TIMING: return R.string.t_timing;
            case KNOCK: return R.string.t_knock;
            case INJECTOR: return R.string.t_injector;
            case FUEL: return R.string.t_fuel;
            case TURBO: return R.string.t_turbo;
            case GLOW: return R.string.t_glow;
            case SOOT: return R.string.t_soot;
            case NITROGEN: return R.string.t_nitrogen;
            case EXHAUST: return R.string.t_exhaust;
            case SECONDARY_AIR: return R.string.t_secondary_air;
            case IDLE: return R.string.t_idle;
            case CHARGING: return R.string.t_charging;
            case STARTER: return R.string.t_starter;
            case SPEED: return R.string.t_speed;
            case BRAKE_SWITCH: return R.string.t_brake_switch;
            case BRAKES: return R.string.t_brakes;
            case STEERING: return R.string.t_steering;
            case TYRES: return R.string.t_tyres;
            case AIRBAG: return R.string.t_airbag;
            case CLIMATE: return R.string.t_climate;
            case COMFORT: return R.string.t_comfort;
            case GEARBOX: return R.string.t_gearbox;
            case GEARBOX_HOT: return R.string.t_gearbox_hot;
            case NETWORK: return R.string.t_network;
            case COMPUTER: return R.string.t_computer;
            case KEY: return R.string.t_key;
            case HIGH_VOLTAGE: return R.string.t_high_voltage;
            case FUEL_LEVEL: return R.string.t_fuel_level;
            case MAKER: return R.string.t_maker;
            case LAMP_ONLY: return R.string.t_lamp_only;
            default: return R.string.t_other;
        }
    }

    /** What that means. */
    static int meaning(Trouble trouble) {
        switch (trouble) {
            case MISFIRE: return R.string.t_misfire_means;
            case IGNITION: return R.string.t_ignition_means;
            case LEAN: return R.string.t_lean_means;
            case RICH: return R.string.t_rich_means;
            case OXYGEN: return R.string.t_oxygen_means;
            case CATALYST: return R.string.t_catalyst_means;
            case EVAPORATION: return R.string.t_evaporation_means;
            case EGR: return R.string.t_egr_means;
            case AIR: return R.string.t_air_means;
            case THROTTLE: return R.string.t_throttle_means;
            case COOLANT: return R.string.t_coolant_means;
            case OVERHEATING: return R.string.t_overheating_means;
            case FAN: return R.string.t_fan_means;
            case OIL_PRESSURE: return R.string.t_oil_pressure_means;
            case OIL: return R.string.t_oil_means;
            case ROTATION: return R.string.t_rotation_means;
            case TIMING: return R.string.t_timing_means;
            case KNOCK: return R.string.t_knock_means;
            case INJECTOR: return R.string.t_injector_means;
            case FUEL: return R.string.t_fuel_means;
            case TURBO: return R.string.t_turbo_means;
            case GLOW: return R.string.t_glow_means;
            case SOOT: return R.string.t_soot_means;
            case NITROGEN: return R.string.t_nitrogen_means;
            case EXHAUST: return R.string.t_exhaust_means;
            case SECONDARY_AIR: return R.string.t_secondary_air_means;
            case IDLE: return R.string.t_idle_means;
            case CHARGING: return R.string.t_charging_means;
            case STARTER: return R.string.t_starter_means;
            case SPEED: return R.string.t_speed_means;
            case BRAKE_SWITCH: return R.string.t_brake_switch_means;
            case BRAKES: return R.string.t_brakes_means;
            case STEERING: return R.string.t_steering_means;
            case TYRES: return R.string.t_tyres_means;
            case AIRBAG: return R.string.t_airbag_means;
            case CLIMATE: return R.string.t_climate_means;
            case COMFORT: return R.string.t_comfort_means;
            case GEARBOX: return R.string.t_gearbox_means;
            case GEARBOX_HOT: return R.string.t_gearbox_hot_means;
            case NETWORK: return R.string.t_network_means;
            case COMPUTER: return R.string.t_computer_means;
            case KEY: return R.string.t_key_means;
            case HIGH_VOLTAGE: return R.string.t_high_voltage_means;
            case FUEL_LEVEL: return R.string.t_fuel_level_means;
            case MAKER: return R.string.t_maker_means;
            case LAMP_ONLY: return R.string.t_lamp_only_means;
            default: return R.string.t_other_means;
        }
    }

    /** What to do about it. */
    static int advice(Trouble trouble) {
        switch (trouble) {
            case MISFIRE: return R.string.t_misfire_do;
            case IGNITION: return R.string.t_ignition_do;
            case LEAN: return R.string.t_lean_do;
            case RICH: return R.string.t_rich_do;
            case OXYGEN: return R.string.t_oxygen_do;
            case CATALYST: return R.string.t_catalyst_do;
            case EVAPORATION: return R.string.t_evaporation_do;
            case EGR: return R.string.t_egr_do;
            case AIR: return R.string.t_air_do;
            case THROTTLE: return R.string.t_throttle_do;
            case COOLANT: return R.string.t_coolant_do;
            case OVERHEATING: return R.string.t_overheating_do;
            case FAN: return R.string.t_fan_do;
            case OIL_PRESSURE: return R.string.t_oil_pressure_do;
            case OIL: return R.string.t_oil_do;
            case ROTATION: return R.string.t_rotation_do;
            case TIMING: return R.string.t_timing_do;
            case KNOCK: return R.string.t_knock_do;
            case INJECTOR: return R.string.t_injector_do;
            case FUEL: return R.string.t_fuel_do;
            case TURBO: return R.string.t_turbo_do;
            case GLOW: return R.string.t_glow_do;
            case SOOT: return R.string.t_soot_do;
            case NITROGEN: return R.string.t_nitrogen_do;
            case EXHAUST: return R.string.t_exhaust_do;
            case SECONDARY_AIR: return R.string.t_secondary_air_do;
            case IDLE: return R.string.t_idle_do;
            case CHARGING: return R.string.t_charging_do;
            case STARTER: return R.string.t_starter_do;
            case SPEED: return R.string.t_speed_do;
            case BRAKE_SWITCH: return R.string.t_brake_switch_do;
            case BRAKES: return R.string.t_brakes_do;
            case STEERING: return R.string.t_steering_do;
            case TYRES: return R.string.t_tyres_do;
            case AIRBAG: return R.string.t_airbag_do;
            case CLIMATE: return R.string.t_climate_do;
            case COMFORT: return R.string.t_comfort_do;
            case GEARBOX: return R.string.t_gearbox_do;
            case GEARBOX_HOT: return R.string.t_gearbox_hot_do;
            case NETWORK: return R.string.t_network_do;
            case COMPUTER: return R.string.t_computer_do;
            case KEY: return R.string.t_key_do;
            case HIGH_VOLTAGE: return R.string.t_high_voltage_do;
            case FUEL_LEVEL: return R.string.t_fuel_level_do;
            case MAKER: return R.string.t_maker_do;
            case LAMP_ONLY: return R.string.t_lamp_only_do;
            default: return R.string.t_other_do;
        }
    }
}
