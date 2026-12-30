// A car that doesn't exist: what its computers know. The same stories as in ../pretend-adapter/car.py and in the app.
//
// Nothing in here knows about CAN or about the board, so it runs on a computer, too: see test.py.
#pragma once
#include <math.h>
#include <stdint.h>
#include <string.h>

// A value of the engine's computer: how it gets packed, see SAE J1979. Real = packed * scale + offset
struct Known {
    uint8_t pid, bytes;
    const char *name, *unit;
    double scale, offset;
    uint8_t digits;
};

class Car {
public:
    enum Story { HEALTHY, WEAK_BATTERY, HARD_START, MISFIRE, SMALL_THING, OVERHEATING, NOT_CHARGING, SEVERAL_THINGS, IGNITION_OFF, STORIES };

    static const char *name(int story) {
        static const char *const names[] = {"healthy", "weak battery", "hard start", "misfire", "small thing", "overheating", "not charging", "several things", "ignition off"};
        return names[story];
    }

    static const int VALUES = 20, CODES = 12;
    // Instead of a value: what the story says, or that this car has no such sensor
    static const int32_t STORY = -1, NONE = -2;

    static const Known &known(int i) {
        static const Known all[VALUES] = {
            {0x04, 1, "Engine load", "%", 100 / 255.0, 0, 0},
            {0x05, 1, "Coolant", "°C", 1, -40, 0},
            {0x06, 1, "Fuel trim, right now", "%", 100 / 128.0, -100, 1},
            {0x07, 1, "Fuel trim, long term", "%", 100 / 128.0, -100, 1},
            {0x0B, 1, "Pressure in the intake", "kPa", 1, 0, 0},
            {0x0C, 2, "Engine speed", "rpm", 0.25, 0, 0},
            {0x0D, 1, "Speed", "km/h", 1, 0, 0},
            {0x0E, 1, "Ignition advance", "°", 0.5, -64, 1},
            {0x0F, 1, "Intake air", "°C", 1, -40, 0},
            {0x11, 1, "Throttle", "%", 100 / 255.0, 0, 0},
            {0x14, 2, "Oxygen sensor 1", "V", 0.005 / 256, 0, 2},
            {0x15, 2, "Oxygen sensor 2", "V", 0.005 / 256, 0, 2},
            {0x1F, 2, "Since the engine started", "s", 1, 0, 0},
            {0x21, 2, "Driven with the lamp on", "km", 1, 0, 0},
            {0x2F, 1, "Fuel in the tank", "%", 100 / 255.0, 0, 0},
            {0x30, 1, "Warm-ups since the codes were cleared", "", 1, 0, 0},
            {0x31, 2, "Driven since the codes were cleared", "km", 1, 0, 0},
            {0x33, 1, "Air pressure outside", "kPa", 1, 0, 0},
            {0x3C, 2, "Catalyst", "°C", 0.1, -40, 0},
            {0x46, 1, "Outside", "°C", 1, -40, 0},
        };
        return all[i];
    }

    // What the engine's computer measures, with the engine off and with it on. The real adapter measures the real power supply, and
    // only somebody with a multimeter knows how much that is. Until then the car keeps quiet about it, or Autko would learn something
    // wrong about the adapter
    double volts = NAN, voltsRunning = NAN;
    int story = HEALTHY;
    bool awake = true;
    char vin[18] = "AUTKOTESTCAR00002";
    bool hasGearbox = true;

    // Changes to the story, until there's another one. -1 or 0 is what the story says
    int32_t own[VALUES];
    int count[3];
    uint16_t codes[3][CODES];
    int lamp, alternator, ownTries;
    double ownLasts;

    Car() {
        tell(HEALTHY, 0);
    }

    // Another story, from the beginning. Seconds
    void tell(int next, double now) {
        for (int32_t &each : own) each = STORY;
        for (int &each : count) each = -1;
        lamp = alternator = -1;
        ownTries = 0;
        ownLasts = 0;
        story = next;
        born = now;
        turned = -1;
        runs = story == MISFIRE || story == OVERHEATING || story == NOT_CHARGING;
        awake = story != IGNITION_OFF;
    }

    // Starts the engine, or stops it. A sleeping car wakes up first
    void key(double now) {
        if (!awake) {
            awake = true;
        } else if (running(now)) {
            runs = false;
            turned = -1;
        } else {
            turned = now;
        }
    }

    // How often the starter has to turn, and how long each time
    int tries() const {
        return ownTries ? ownTries : story == WEAK_BATTERY ? 2 : story == HARD_START ? 4 : 1;
    }

    double lasts() const {
        return ownLasts > 0 ? ownLasts : story == WEAK_BATTERY ? 2.2 : story == HARD_START ? 1.6 : 0.9;
    }

    bool running(double now) const {
        return runs || (turned >= 0 && now - turned >= (tries() - 1) * (lasts() + BREAK) + lasts());
    }

    bool cranking(double now) const {
        return turned >= 0 && !running(now) && fmod(now - turned, lasts() + BREAK) < lasts();
    }

    bool charging(double now) const {
        return running(now) && (alternator < 0 ? story != NOT_CHARGING : alternator);
    }

    bool lit() const {
        return lamp < 0 ? code(3, 0) && story != SMALL_THING : lamp;
    }

    // The codes of service 3, 7 or 10. 0 after the last one
    uint16_t code(int service, int number) const {
        int kind = service == 3 ? 0 : service == 7 ? 1 : 2;
        if (count[kind] >= 0) return number < count[kind] ? codes[kind][number] : 0;
        return storyCode(service == 7, number);
    }

    // As it goes over the wire, or NONE
    int32_t packed(int i, double now) const {
        return own[i] == STORY ? value(known(i).pid, now) : own[i];
    }

    // The engine's computer. Gives back the length of the answer, 0 if there's none
    int engine(const uint8_t *ask, int length, uint8_t *out, double now) const {
        uint8_t service = ask[0], pid = length > 1 ? ask[1] : 0;
        int at = 0;
        out[at++] = service + 0x40;
        switch (service) {
            case 1:
                // Up to six at once
                for (int i = 1; i < length; i++) at = read(ask[i], false, out, at, now);
                return at > 1 ? at : 0;
            case 2: {
                uint16_t first = code(3, 0);
                if (!first) return 0;
                if (pid != 2) {
                    at = read(pid, true, out, at, now);
                    return at > 1 ? at : 0;
                }
                out[at++] = pid;
                out[at++] = 0;
                return two(out, at, first);
            }
            case 3: case 7: case 10: {
                int many = 0;
                while (code(service, many)) many++;
                out[at++] = many;
                for (int i = 0; i < many; i++) at = two(out, at, code(service, i));
                return at;
            }
            case 9:
                out[at++] = pid;
                if (pid == 0) return four(out, at, 0x54400000);
                if (pid != 2) return 0;
                out[at++] = 1;
                memcpy(out + at, vin, 17);
                return at + 17;
            default:
                // Whatever would change something in a real car isn't in here. Autko doesn't ask for it, either
                return 0;
        }
    }

    // The gearbox has a computer, too
    int gearbox(const uint8_t *ask, int length, uint8_t *out) const {
        if (!hasGearbox) return 0;
        out[0] = ask[0] + 0x40;
        out[1] = 0;
        if (ask[0] == 1 && length > 1 && ask[1] == 0) return four(out, 2, 0x88180001);
        return ask[0] == 3 || ask[0] == 7 ? 2 : 0;
    }

private:
    // Between two tries
    static constexpr double BREAK = 2.5;

    double born = 0, turned = -1;
    bool runs = false;

    static int two(uint8_t *out, int at, uint16_t value) {
        out[at++] = value >> 8;
        out[at++] = value;
        return at;
    }

    static int four(uint8_t *out, int at, uint32_t value) {
        return two(out, two(out, at, value >> 16), value);
    }

    uint16_t storyCode(bool pending, int number) const {
        static const uint16_t several[] = {0x0301, 0x0171, 0x0420, 0xC100, 0};
        if (story == SEVERAL_THINGS) return several[number];
        if (pending && story == MISFIRE && number == 1) return 0x0300;
        if (number > 0) return 0;
        switch (story) {
            case MISFIRE: return 0x0302;
            case HARD_START: return pending ? 0x0335 : 0;
            case SMALL_THING: return 0x0455;
            case OVERHEATING: return 0x0217;
            case NOT_CHARGING: return 0x0562;
            default: return 0;
        }
    }

    // How many bytes it has, 0 if this car doesn't know it
    int size(uint8_t pid) const {
        if (pid == 0x42) return isnan(volts) ? 0 : 2;
        int i = find(pid);
        return i < 0 || own[i] == NONE ? 0 : known(i).bytes;
    }

    static int find(uint8_t pid) {
        for (int i = 0; i < VALUES; i++) if (known(i).pid == pid) return i;
        return -1;
    }

    int read(uint8_t pid, bool frozen, uint8_t *out, int at, double now) const {
        int before = at;
        out[at++] = pid;
        if (frozen) out[at++] = 0;
        if (!frozen && pid % 0x20 == 0) {
            // Which ones it knows, and in the last bit if there are more after these
            uint32_t bits = pid == 0 ? 1u << 31 : 0;
            for (int each = pid + 1; each < 0x100; each++) {
                if (!size(each)) continue;
                if (each - pid <= 32) bits |= 1u << (32 - (each - pid));
                else bits |= 1;
            }
            return bits ? four(out, at, bits) : before;
        }
        if (!frozen && pid == 1) {
            int many = 0;
            while (code(3, many)) many++;
            return four(out, at, (uint32_t) ((lit() ? 0x80 : 0) | many) << 24 | 0x07E500);
        }
        int bytes = size(pid);
        if (!bytes) return before;
        uint16_t value = pid == 0x42 ? 1000 * (running(now) && !isnan(voltsRunning) ? voltsRunning : volts) + 0.5 : packed(find(pid), now);
        if (bytes == 2) return two(out, at, value);
        out[at++] = value;
        return at;
    }

    uint16_t value(uint8_t pid, double now) const {
        bool run = running(now);
        double t = now - born;
        switch (pid) {
            case 0x04: return run ? 56 : 0;
            case 0x05: return 40 + (story == OVERHEATING ? 121 : run ? 84 : 9);
            case 0x06: return 128 + (int) (3 * sin(t * 2));
            case 0x07: return story == SEVERAL_THINGS ? 159 : 131;
            case 0x0B: return run ? 34 : 99;
            case 0x0C: return run ? (int) (4 * (story == MISFIRE ? 780 + 90 * sin(t * 9) : 820 + 8 * sin(t * 3))) : 0;
            case 0x0E: return run ? 142 : 128;
            case 0x0F: return 51;
            case 0x11: return 38;
            case 0x14: case 0x15: return (run ? 60 + (int) (55 * sin(t * 5)) : 90) << 8 | 0xFF;
            case 0x1F: return run ? (int) t + 240 : 0;
            case 0x21: return code(3, 0) ? 63 : 0;
            case 0x2F: return 148;
            case 0x30: return 34;
            case 0x31: return 2418;
            case 0x33: return 100;
            case 0x3C: return run ? (int) (10 * (420 + 60 * fmin(1, t / 60))) : 510;
            case 0x46: return 44;
            default: return 0;
        }
    }
};
