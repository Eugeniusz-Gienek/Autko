package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Value;

/** Where the names of the values and of the car's own tests are. */
final class ValueWords {
    private ValueWords() {
    }

    static String name(Context c, Value value) {
        switch (value) {
            case LOAD: return c.getString(R.string.v_load);
            case COOLANT: return c.getString(R.string.v_coolant);
            case TRIM_SHORT_1: return c.getString(R.string.v_trim_short_1);
            case TRIM_LONG_1: return c.getString(R.string.v_trim_long_1);
            case TRIM_SHORT_2: return c.getString(R.string.v_trim_short_2);
            case TRIM_LONG_2: return c.getString(R.string.v_trim_long_2);
            case FUEL_PRESSURE: return c.getString(R.string.v_fuel_pressure);
            case MANIFOLD: return c.getString(R.string.v_manifold);
            case RPM: return c.getString(R.string.v_rpm);
            case SPEED: return c.getString(R.string.v_speed);
            case TIMING: return c.getString(R.string.v_timing);
            case INTAKE_AIR: return c.getString(R.string.v_intake_air);
            case AIR_FLOW: return c.getString(R.string.v_air_flow);
            case THROTTLE: return c.getString(R.string.v_throttle);
            case O2_1: return c.getString(R.string.v_o2, "B1S1");
            case O2_2: return c.getString(R.string.v_o2, "B1S2");
            case O2_3: return c.getString(R.string.v_o2, "B1S3");
            case O2_4: return c.getString(R.string.v_o2, "B1S4");
            case O2_5: return c.getString(R.string.v_o2, "B2S1");
            case O2_6: return c.getString(R.string.v_o2, "B2S2");
            case O2_7: return c.getString(R.string.v_o2, "B2S3");
            case O2_8: return c.getString(R.string.v_o2, "B2S4");
            case RUNNING: return c.getString(R.string.v_running);
            case KM_WITH_LAMP: return c.getString(R.string.v_km_with_lamp);
            case RAIL_RELATIVE: return c.getString(R.string.v_rail_relative);
            case RAIL: return c.getString(R.string.v_rail);
            case LAMBDA_1: return c.getString(R.string.v_lambda, "B1S1");
            case LAMBDA_2: return c.getString(R.string.v_lambda, "B1S2");
            case LAMBDA_5: return c.getString(R.string.v_lambda, "B2S1");
            case LAMBDA_6: return c.getString(R.string.v_lambda, "B2S2");
            case EGR: return c.getString(R.string.v_egr);
            case EGR_ERROR: return c.getString(R.string.v_egr_error);
            case PURGE: return c.getString(R.string.v_purge);
            case FUEL_LEVEL: return c.getString(R.string.v_fuel_level);
            case WARM_UPS: return c.getString(R.string.v_warm_ups);
            case KM_SINCE_CLEARED: return c.getString(R.string.v_km_since_cleared);
            case BAROMETER: return c.getString(R.string.v_barometer);
            case LAMBDA_1_CURRENT: return c.getString(R.string.v_lambda, "B1S1");
            case LAMBDA_2_CURRENT: return c.getString(R.string.v_lambda, "B1S2");
            case LAMBDA_5_CURRENT: return c.getString(R.string.v_lambda, "B2S1");
            case LAMBDA_6_CURRENT: return c.getString(R.string.v_lambda, "B2S2");
            case CATALYST_1: return c.getString(R.string.v_catalyst, "B1S1");
            case CATALYST_2: return c.getString(R.string.v_catalyst, "B2S1");
            case CATALYST_3: return c.getString(R.string.v_catalyst, "B1S2");
            case CATALYST_4: return c.getString(R.string.v_catalyst, "B2S2");
            case VOLTAGE: return c.getString(R.string.v_voltage);
            case LOAD_ABSOLUTE: return c.getString(R.string.v_load_absolute);
            case LAMBDA_WANTED: return c.getString(R.string.v_lambda_wanted);
            case THROTTLE_RELATIVE: return c.getString(R.string.v_throttle_relative);
            case OUTSIDE: return c.getString(R.string.v_outside);
            case THROTTLE_B: return c.getString(R.string.v_throttle_b);
            case PEDAL_D: return c.getString(R.string.v_pedal_d);
            case PEDAL_E: return c.getString(R.string.v_pedal_e);
            case THROTTLE_WANTED: return c.getString(R.string.v_throttle_wanted);
            case MINUTES_WITH_LAMP: return c.getString(R.string.v_minutes_with_lamp);
            case MINUTES_SINCE_CLEARED: return c.getString(R.string.v_minutes_since_cleared);
            case ETHANOL: return c.getString(R.string.v_ethanol);
            case RAIL_ABSOLUTE: return c.getString(R.string.v_rail_absolute);
            case PEDAL: return c.getString(R.string.v_pedal);
            case HYBRID_BATTERY: return c.getString(R.string.v_hybrid_battery);
            case OIL: return c.getString(R.string.v_oil);
            case INJECTION: return c.getString(R.string.v_injection);
            case FUEL_RATE: return c.getString(R.string.v_fuel_rate);
            case TORQUE_WANTED: return c.getString(R.string.v_torque_wanted);
            case TORQUE: return c.getString(R.string.v_torque);
            case TORQUE_REFERENCE: return c.getString(R.string.v_torque_reference);
            case ODOMETER: return c.getString(R.string.v_odometer);
            default: return value.name();
        }
    }

    static int name(Check.Monitor monitor) {
        switch (monitor) {
            case MISFIRE: return R.string.m_misfire;
            case FUEL: return R.string.m_fuel;
            case COMPONENTS: return R.string.m_components;
            case CATALYST: return R.string.m_catalyst;
            case HEATED_CATALYST: return R.string.m_heated_catalyst;
            case EVAPORATION: return R.string.m_evaporation;
            case SECONDARY_AIR: return R.string.m_secondary_air;
            case PETROL_FILTER: return R.string.m_petrol_filter;
            case OXYGEN: return R.string.m_oxygen;
            case OXYGEN_HEATER: return R.string.m_oxygen_heater;
            case EGR: return R.string.m_egr;
            case HYDROCARBON_CATALYST: return R.string.m_hydrocarbon_catalyst;
            case NITROGEN: return R.string.m_nitrogen;
            case BOOST: return R.string.m_boost;
            case EXHAUST_SENSOR: return R.string.m_exhaust_sensor;
            default: return R.string.m_soot_filter;
        }
    }
}
