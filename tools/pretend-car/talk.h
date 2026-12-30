// How the car's computers talk on the wire: ISO 15765-4 with short addresses, like nearly every car since 2008.
#pragma once
#include "car.h"

struct Frame {
    uint16_t id;
    uint8_t data[8];
};

class Talk {
public:
    static const uint16_t EVERYBODY = 0x7DF, ENGINE = 0x7E0, GEARBOX = 0x7E1, ANSWER = 8;

    // Some cars take their time. Seconds
    double slow = 0;

    explicit Talk(Car &car) : car(car) {
    }

    // Something came in. Seconds
    void hear(const Frame &in, double now) {
        if (in.id != EVERYBODY && in.id != ENGINE && in.id != GEARBOX) return;
        int length = in.data[0] & 15;
        if (in.id == ENGINE && in.data[0] >> 4 == 3) {
            // "Go on": how many at once, and how much time in between
            if (sent >= total || length > 1) return;
            // 1 means: wait a bit more
            asked = now;
            if (length == 1) return;
            allowed = in.data[1] ? in.data[1] : 1000;
            pause = in.data[2] <= 127 ? in.data[2] / 1000.0 : 0.001;
            next = now;
            return;
        }
        if (in.data[0] >> 4 != 0 || length < 1 || length > 7) return;
        uint8_t all[80];
        ready = now + slow;
        if (in.id != GEARBOX) {
            // A new question ends an answer that nobody has waited for
            sent = total = 0;
            int size = car.engine(in.data + 1, length, all, now);
            if (size > 7) {
                memcpy(rest, all, size);
                total = size;
                sent = 6;
                number = 1;
                allowed = 0;
                asked = now;
                Frame first = {ENGINE + ANSWER, {(uint8_t) (0x10 | size >> 8), (uint8_t) size}};
                memcpy(first.data + 2, all, 6);
                queue(first);
            } else if (size) {
                single(ENGINE + ANSWER, all, size);
            }
        }
        if (in.id != ENGINE) {
            int size = car.gearbox(in.data + 1, length, all);
            if (size) single(GEARBOX + ANSWER, all, size);
        }
    }

    // Whether there's something to send now
    bool say(Frame &out, double now) {
        if (waiting) {
            if (now < ready) return false;
            out = queued[0];
            queued[0] = queued[1];
            waiting--;
            return true;
        }
        if (sent >= total) return false;
        if (!allowed) {
            // The other side has a second to say "go on"
            if (now - asked > 1 + slow) total = 0;
            return false;
        }
        if (now < next) return false;
        out = {ENGINE + ANSWER, {(uint8_t) (0x20 | (number++ & 15))}};
        for (int i = 1; i < 8; i++) out.data[i] = sent < total ? rest[sent++] : 0;
        next = now + pause;
        if (--allowed == 0) asked = now;
        return true;
    }

private:
    Car &car;
    Frame queued[2];
    int waiting = 0;
    // The rest of a long answer
    uint8_t rest[80];
    int total = 0, sent = 0, number = 0, allowed = 0;
    double asked = 0, next = 0, pause = 0, ready = 0;

    void queue(const Frame &frame) {
        if (waiting < 2) queued[waiting++] = frame;
    }

    void single(uint16_t id, const uint8_t *data, int size) {
        Frame frame = {id, {(uint8_t) size}};
        memcpy(frame.data + 1, data, size);
        queue(frame);
    }
};
