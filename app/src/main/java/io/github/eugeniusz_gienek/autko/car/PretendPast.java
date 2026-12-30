package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** What the pretend cars have been through, so that one can see the graphs without driving for ten weeks. */
public final class PretendPast {
    private static final int DRIVES = 20;

    private PretendPast() {
    }

    /** Twenty drives until yesterday. Always the same ones, only the dates move along. */
    public static List<Drive> drives(PretendCar car, long today) {
        List<Drive> all = new ArrayList<>();
        // Recordings have no past
        if (car == null) return all;
        for (int i = 0; i < DRIVES; i++) {
            // From 0 to 1, and most of what goes wrong goes wrong in the end
            double way = i / (DRIVES - 1.0), late = way * way, odd = Math.sin(i * 12.9898), other = Math.sin(i * 78.233);
            Drive drive = new Drive();
            drive.vin = "AUTKOTESTCAR00001";
            drive.began = today - 24 * 3600000L - (long) ((DRIVES - 1 - i) * 3.6 * 24 * 3600000) + (long) (other * 5 * 3600000);
            drive.seconds = 1500 + 600 * odd;
            drive.km = drive.seconds / 3600 * (31 + 6 * other);
            drive.outside = 12 - 8 * way + 3 * odd;
            drive.cold = drive.outside + 2;
            drive.hottest = 92 + 2 * odd + (car.story == PretendCar.Story.OVERHEATING ? 21 * late : 0);
            drive.warmAfter = 330 + 40 * other;
            drive.charging = 14.2 + 0.1 * odd - (car.story == PretendCar.Story.NOT_CHARGING ? 2.1 * late : 0);
            drive.least = drive.charging - 0.4;
            drive.most = drive.charging + 0.2;
            drive.trim = 2.5 + 2 * odd + (car.story == PretendCar.Story.SEVERAL ? 21 * late : 0);
            drive.idle = 805 + 12 * odd;
            boolean weak = car.story == PretendCar.Story.WEAK_BATTERY;
            drive.rest = 12.55 + 0.08 * odd - (weak ? 0.6 * late : 0);
            drive.lowest = 10.6 + 0.15 * other - (weak ? 2.6 * late : 0.2 * way);
            drive.deepest = drive.lowest - 2;
            drive.tries = car.story == PretendCar.Story.HARD_START && i > 14 ? 2 + i % 3 : 1;
            drive.longest = 0.9 + 0.1 * odd;
            all.add(drive);
        }
        return all;
    }

    /** Through a town, with traffic lights. */
    public static Sheet sheet(Drive drive) {
        List<Value> columns = Arrays.asList(Value.RPM, Value.SPEED, Value.COOLANT, Value.LOAD, Value.TRIM_SHORT_1, Value.TRIM_LONG_1, Value.INTAKE_AIR, Value.FUEL_LEVEL);
        Sheet sheet = new Sheet(drive.vin, false, drive.began, columns);
        double speed = 0;
        for (int s = 0; s <= drive.seconds; s += 10) {
            double wave = Math.sin(s / 47.0) + 0.6 * Math.sin(s / 19.0 + 1);
            speed += (Math.max(0, 34 + 30 * wave) - speed) * 0.35;
            if (speed < 4 || s < 30) speed = 0;
            double warm = 1 - Math.exp(-s / (drive.warmAfter / 1.6)), revs = speed == 0 ? drive.idle + 250 * Math.exp(-s / 120.0) : 1150 + 17 * speed + 180 * Math.sin(s / 7.0);
            sheet.rows.add(new double[] {s, Math.min(drive.charging, 13.2 + s / 20.0) + 0.06 * Math.sin(s / 13.0), revs, speed, drive.cold + (drive.hottest - drive.cold) * warm,
                    speed == 0 ? 22 : 30 + 18 * Math.max(0, Math.cos(s / 47.0)), 2.2 * Math.sin(s / 23.0), drive.trim, drive.outside + 9 * warm, 58 - 3 * s / 3600.0});
        }
        return sheet;
    }
}
