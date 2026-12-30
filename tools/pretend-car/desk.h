// What the page on the board shows and what it can change, as text. Knows nothing about Wi-Fi, so it runs on a computer, too.
#pragma once
#include <ctype.h>
#include <stdio.h>
#include <stdlib.h>
#include <string>

#include "talk.h"

class Desk {
public:
    Desk(Car &car, Talk &talk) : car(car), talk(talk) {
    }

    // One thing that happened on the wire. The page asks for those after the last one that it has
    void note(bool said, const Frame &frame, double now) {
        Line &line = lines[seen++ % KEPT];
        line.said = said;
        line.frame = frame;
        line.at = now;
    }

    std::string state(double now, unsigned after) const {
        std::string out = "{\"story\":" + number(car.story) + ",\"stories\":[";
        for (int i = 0; i < Car::STORIES; i++) out += std::string(i ? "," : "") + "\"" + Car::name(i) + "\"";
        out += "],\"awake\":" + yes(car.awake) + ",\"running\":" + yes(car.running(now)) + ",\"cranking\":" + yes(car.cranking(now));
        out += ",\"charging\":" + yes(car.charging(now)) + ",\"alternator\":" + number(car.alternator) + ",\"lit\":" + yes(car.lit()) + ",\"lamp\":" + number(car.lamp);
        out += ",\"vin\":\"" + std::string(car.vin) + "\",\"volts\":" + number(car.volts, 2) + ",\"voltsRunning\":" + number(car.voltsRunning, 2);
        out += ",\"tries\":" + number(car.tries()) + ",\"lasts\":" + number(car.lasts(), 1) + ",\"slow\":" + number(talk.slow * 1000, 0) + ",\"gearbox\":" + yes(car.hasGearbox) + ",\"codes\":[";
        for (int kind = 0; kind < 3; kind++) {
            out += std::string(kind ? "," : "") + "{\"own\":" + yes(car.count[kind] >= 0) + ",\"text\":\"";
            for (int i = 0; car.code(SERVICE[kind], i); i++) {
                char text[8];
                uint16_t code = car.code(SERVICE[kind], i);
                snprintf(text, sizeof text, "%s%c%04X", i ? " " : "", "PCBU"[code >> 14], code & 0x3FFF);
                out += text;
            }
            out += "\"}";
        }
        out += "],\"values\":[";
        for (int i = 0; i < Car::VALUES; i++) {
            const Known &known = Car::known(i);
            int32_t packed = car.packed(i, now);
            char pid[4];
            snprintf(pid, sizeof pid, "%02X", known.pid);
            out += std::string(i ? "," : "") + "{\"pid\":\"" + pid + "\",\"name\":\"" + known.name + "\",\"unit\":\"" + known.unit + "\",\"digits\":" + number(known.digits);
            out += ",\"own\":" + yes(car.own[i] != Car::STORY) + ",\"value\":" + number(packed == Car::NONE ? NAN : packed * known.scale + known.offset, known.digits) + "}";
        }
        out += "],\"seen\":" + number(seen) + ",\"lines\":[";
        if (seen > KEPT && after < seen - KEPT) after = seen - KEPT;
        for (unsigned i = after; i < seen; i++) {
            const Line &line = lines[i % KEPT];
            char text[48];
            int at = snprintf(text, sizeof text, "%s\"%.2f %c %03X", i > after ? "," : "", line.at, line.said ? '>' : '<', line.frame.id);
            for (uint8_t each : line.frame.data) at += snprintf(text + at, sizeof text - at, " %02X", each);
            out += std::string(text) + "\"";
        }
        return out + "]}";
    }

    // False if it makes no sense
    bool set(const std::string &what, const std::string &to, double now) {
        const char *text = to.c_str();
        char *end;
        double value = strtod(text, &end);
        bool is = end != text && !*end && isfinite(value);
        if (what == "story") {
            if (!is || value < 0 || value >= (int) Car::STORIES) return false;
            car.tell(value, now);
        } else if (what == "key") {
            car.key(now);
        } else if (what == "vin") {
            if (to.size() != 17) return false;
            for (int i = 0; i < 17; i++) if (!isalnum((unsigned char) text[i])) return false;
            for (int i = 0; i < 17; i++) car.vin[i] = toupper((unsigned char) text[i]);
        } else if (what == "volts" || what == "voltsRunning") {
            if (!to.empty() && !(is && value >= 5 && value <= 30)) return false;
            (what == "volts" ? car.volts : car.voltsRunning) = to.empty() ? NAN : value;
        } else if (what == "lamp" || what == "alternator") {
            if (!to.empty() && to != "0" && to != "1") return false;
            (what == "lamp" ? car.lamp : car.alternator) = to.empty() ? -1 : value;
        } else if (what == "gearbox") {
            car.hasGearbox = to == "1";
        } else if (what == "tries") {
            if (!to.empty() && !(is && value >= 1 && value <= 20)) return false;
            car.ownTries = to.empty() ? 0 : value;
        } else if (what == "lasts") {
            if (!to.empty() && !(is && value >= 0.1 && value <= 20)) return false;
            car.ownLasts = to.empty() ? 0 : value;
        } else if (what == "slow") {
            if (!is || value < 0 || value > 5000) return false;
            talk.slow = value / 1000;
        } else if (what == "codes3" || what == "codes7" || what == "codes10") {
            return codes(what == "codes3" ? 0 : what == "codes7" ? 1 : 2, to);
        } else if (what.size() == 7 && what.compare(0, 5, "value") == 0) {
            int pid = strtol(what.c_str() + 5, 0, 16);
            for (int i = 0; i < Car::VALUES; i++) {
                const Known &known = Car::known(i);
                if (known.pid != pid) continue;
                if (to.empty()) {
                    car.own[i] = Car::STORY;
                    return true;
                }
                if (to == "none") {
                    car.own[i] = Car::NONE;
                    return true;
                }
                if (!is) return false;
                double packed = floor((value - known.offset) / known.scale + 0.5), most = known.bytes == 1 ? 255 : 65535;
                car.own[i] = packed < 0 ? 0 : packed > most ? most : packed;
                // The second byte says that this one isn't used for the fuel trim
                if (pid == 0x14 || pid == 0x15) car.own[i] |= 0xFF;
                return true;
            }
            return false;
        } else {
            return false;
        }
        return true;
    }

private:
    static const unsigned KEPT = 60;

    struct Line {
        Frame frame;
        double at;
        bool said;
    };

    Car &car;
    Talk &talk;
    Line lines[KEPT];
    unsigned seen = 0;
    const int SERVICE[3] = {3, 7, 10};

    static std::string yes(bool is) {
        return is ? "true" : "false";
    }

    static std::string number(double value, int digits = 0) {
        if (isnan(value)) return "null";
        char text[24];
        snprintf(text, sizeof text, "%.*f", digits, value);
        return text;
    }

    // "P0302 U0100", or "story"
    bool codes(int kind, const std::string &text) {
        if (text == "story") {
            car.count[kind] = -1;
            return true;
        }
        uint16_t found[Car::CODES];
        int count = 0;
        for (size_t at = 0; at < text.size();) {
            if (isspace((unsigned char) text[at]) || text[at] == ',') {
                at++;
                continue;
            }
            size_t letter = std::string("PCBU").find(toupper((unsigned char) text[at]));
            if (letter == std::string::npos || text.size() - at < 5 || count == Car::CODES) return false;
            unsigned digits = 0;
            for (size_t i = at + 1; i < at + 5; i++) {
                if (!isxdigit((unsigned char) text[i])) return false;
                digits = digits << 4 | (isdigit((unsigned char) text[i]) ? text[i] - '0' : toupper((unsigned char) text[i]) - 'A' + 10);
            }
            if (digits > 0x3FFF || (at + 5 < text.size() && isalnum((unsigned char) text[at + 5]))) return false;
            uint16_t code = letter << 14 | digits;
            // P0000 means "none"
            if (code) found[count++] = code;
            at += 5;
        }
        memcpy(car.codes[kind], found, sizeof(uint16_t) * count);
        car.count[kind] = count;
        return true;
    }
};
