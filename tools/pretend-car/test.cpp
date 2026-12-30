// Lets test.py talk to the car without a board. Every line is something that happens, and the time comes last
#include <stdio.h>

#include "desk.h"

int main() {
    Car car;
    Talk talk(car);
    Desk desk(car, talk);
    char what[8];
    while (scanf("%7s", what) == 1) {
        double now;
        if (!strcmp(what, "tell")) {
            int story;
            if (scanf("%d %lf", &story, &now) != 2) return 1;
            car.tell(story, now);
        } else if (!strcmp(what, "key")) {
            if (scanf("%lf", &now) != 1) return 1;
            car.key(now);
        } else if (!strcmp(what, "get")) {
            unsigned after;
            if (scanf("%u %lf", &after, &now) != 2) return 1;
            printf("%s\n", desk.state(now, after).c_str());
            fflush(stdout);
        } else if (!strcmp(what, "set")) {
            // The new value is the rest of the line, and may be empty
            char name[24], to[200];
            if (scanf("%23s %lf%*1c", name, &now) != 2 || !fgets(to, sizeof to, stdin)) return 1;
            to[strcspn(to, "\n")] = 0;
            printf("%d\n", desk.set(name, to, now));
            fflush(stdout);
        } else if (!strcmp(what, "hear")) {
            Frame in;
            unsigned id, byte;
            if (scanf("%x", &id) != 1) return 1;
            in.id = id;
            for (uint8_t &each : in.data) {
                if (scanf("%x", &byte) != 1) return 1;
                each = byte;
            }
            if (scanf("%lf", &now) != 1) return 1;
            talk.hear(in, now);
            desk.note(false, in, now);
        } else if (!strcmp(what, "say")) {
            if (scanf("%lf", &now) != 1) return 1;
            Frame out;
            while (talk.say(out, now)) {
                desk.note(true, out, now);
                printf("%03X", out.id);
                for (uint8_t each : out.data) printf("%02X", each);
                printf("\n");
            }
            printf(".\n");
            fflush(stdout);
        }
    }
    return 0;
}
