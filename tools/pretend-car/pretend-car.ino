// A car on the desk, for a real OBD2 adapter: see README.md
#include <DNSServer.h>
#include <ESPmDNS.h>
#include <Preferences.h>
#include <WebServer.h>
#include <WiFi.h>
#include <driver/twai.h>

#include "desk.h"
#include "page.h"

// The two for CAN, the board's own button (BOOT) and lamp, a button of your own to G for the key, and the two relays:
// "charge" bridges the first diodes while the alternator works, "starter" stops bridging the others while the starter turns
#if CONFIG_IDF_TARGET_ESP32C3
// On a "Super Mini" the first two are next to 3.3 and G
static const int TX_PIN = 4, RX_PIN = 3, BUTTON = 9, LAMP = 8, LAMP_ON = LOW, KEY = 1, CHARGE = 7, STARTER = 10;
#elif CONFIG_IDF_TARGET_ESP32C6
static const int TX_PIN = 4, RX_PIN = 3, BUTTON = 9, LAMP = 15, LAMP_ON = HIGH, KEY = 1, CHARGE = 18, STARTER = 19;
#elif CONFIG_IDF_TARGET_ESP32S3
static const int TX_PIN = 4, RX_PIN = 5, BUTTON = 0, LAMP = -1, LAMP_ON = HIGH, KEY = 1, CHARGE = 6, STARTER = 7;
#else
static const int TX_PIN = 5, RX_PIN = 4, BUTTON = 0, LAMP = 2, LAMP_ON = HIGH, KEY = 27, CHARGE = 25, STARTER = 26;
#endif

static const char NAME[] = "pretend-car";

static Car car;
static Talk talk(car);
static Desk desk(car, talk);
// The wire has a task of its own, so that a slow browser can't make the car late
static SemaphoreHandle_t lock;
struct Locked {
    Locked() { xSemaphoreTake(lock, portMAX_DELAY); }
    ~Locked() { xSemaphoreGive(lock); }
};

// Whether the CAN controller takes part. A sleeping car doesn't even confirm that something was said
static bool on;
static twai_status_info_t wireInfo;
static Preferences kept;
static WebServer web(80);
static DNSServer names;
static int relayOn = HIGH;
static int blinks;
static uint32_t blinked, joining;
static bool online, own;

static double now() {
    return esp_timer_get_time() / 1e6;
}

// ---- The car

static void tellState() {
    Serial.printf("== %d %s, %s\n", car.story + 1, Car::name(car.story), !car.awake ? "asleep" : car.running(now()) ? "the engine runs" : "the engine is off");
}

static void nextStory() {
    Locked it;
    car.tell((car.story + 1) % Car::STORIES, now());
    blinks = 2 * (car.story + 1);
    tellState();
}

static void key() {
    Locked it;
    car.key(now());
    tellState();
}

static void wire() {
    twai_get_status_info(&wireInfo);
    if (wireInfo.state == TWAI_STATE_BUS_OFF) {
        // Too much went wrong. It takes a moment, and then it's stopped
        twai_initiate_recovery();
        on = false;
        return;
    }
    if (car.awake != on && wireInfo.state != TWAI_STATE_RECOVERING) {
        if (car.awake) on = wireInfo.state == TWAI_STATE_RUNNING || twai_start() == ESP_OK;
        else on = twai_stop() != ESP_OK;
    }
    if (!on) return;
    twai_message_t in;
    while (twai_receive(&in, 0) == ESP_OK) {
        if (in.extd || in.rtr || in.data_length_code < 1) continue;
        Frame frame = {(uint16_t) in.identifier, {}};
        memcpy(frame.data, in.data, in.data_length_code > 8 ? 8 : in.data_length_code);
        desk.note(false, frame, now());
        talk.hear(frame, now());
    }
    Frame frame;
    while (talk.say(frame, now())) {
        twai_message_t out = {};
        out.identifier = frame.id;
        out.data_length_code = 8;
        memcpy(out.data, frame.data, 8);
        // If it's full, nobody listens
        if (twai_transmit(&out, 0) == ESP_OK) desk.note(true, frame, now());
    }
}

static void wireTask(void *) {
    for (;;) {
        {
            Locked it;
            wire();
            digitalWrite(CHARGE, car.charging(now()) ? relayOn : !relayOn);
            digitalWrite(STARTER, car.cranking(now()) ? relayOn : !relayOn);
        }
        vTaskDelay(1);
    }
}

// What's wrong with the wires, in words
static const char *wireState() {
    if (!car.awake) return "The car is asleep, so the board takes no part in CAN.";
    if (wireInfo.state != TWAI_STATE_RUNNING) return "Too many errors on CAN, it tries again. Are CANH and CANL swapped, or is a wire loose?";
    if (wireInfo.tx_error_counter > 95) return "Nobody confirms what the car says. Is the adapter plugged in, and is a wire loose?";
    if (wireInfo.rx_error_counter > 95) return "It hears something, but can't understand it. Are CANH and CANL swapped, or is the minus missing?";
    return "CAN works, no errors.";
}

// ---- The page

static void answerState() {
    std::string text;
    {
        Locked it;
        text = "{\"car\":" + desk.state(now(), web.arg("after").toInt()) + ",\"board\":{\"relays\":\"" + (relayOn == HIGH ? "high" : "low") + "\",\"wire\":\"" + wireState() + "\"}}";
    }
    web.sendHeader("Cache-Control", "no-store");
    web.send(200, "application/json", text.c_str());
}

static void change() {
    String what = web.arg("what"), to = web.arg("to");
    bool good;
    if (what == "relays") {
        good = to == "high" || to == "low";
        if (good) {
            relayOn = to == "high" ? HIGH : LOW;
            kept.putBool("relaysLow", relayOn == LOW);
        }
    } else {
        Locked it;
        good = desk.set(what.c_str(), to.c_str(), now());
    }
    web.send(good ? 200 : 400, "text/plain", "");
}

// ---- Wi-Fi: yours if the board knows it, and otherwise its own

static void power() {
#if CONFIG_IDF_TARGET_ESP32C3
    // Many "Super Mini" boards can't join with full power, their antenna doesn't fit so well. That's plenty for a desk
    WiFi.setTxPower(WIFI_POWER_8_5dBm);
#endif
}

static void ownNetwork() {
    if (own) return;
    own = true;
    // Made up by the board itself, once
    String password = kept.getString("own", "");
    if (password.length() < 8) {
        password = String(10000000 + esp_random() % 90000000);
        kept.putString("own", password);
    }
    WiFi.softAP(NAME, password.c_str());
    power();
    names.start(53, "*", WiFi.softAPIP());
}

static void tellNetwork() {
    if (online) Serial.printf("== http://%s.local or http://%s\n", NAME, WiFi.localIP().toString().c_str());
    if (own) Serial.printf("== Its own Wi-Fi: \"%s\", password %s, then http://%s\n", NAME, kept.getString("own", "").c_str(), WiFi.softAPIP().toString().c_str());
    if (!online) Serial.println("== To put it into your network, type here: wifi YourNetwork");
}

static void join() {
    WiFi.setHostname(NAME);
    String network = kept.getString("network", "");
    if (network.length()) {
        WiFi.mode(WIFI_STA);
        WiFi.setAutoReconnect(true);
        WiFi.begin(network.c_str(), kept.getString("password", "").c_str());
        power();
        joining = millis() | 1;
        Serial.printf("== Joining \"%s\"\n", network.c_str());
    } else {
        WiFi.mode(WIFI_AP);
        ownNetwork();
        tellNetwork();
    }
    MDNS.begin(NAME);
    MDNS.addService("http", "tcp", 80);
}

static void network() {
    bool there = WiFi.status() == WL_CONNECTED;
    if (there != online) {
        online = there;
        joining = there ? 0 : millis() | 1;
        if (there) tellNetwork();
        else Serial.println("== Wi-Fi is gone, it tries again");
    }
    if (joining && !own && millis() - joining > 20000) {
        // Wrong password, or out of reach. It goes on trying, but somebody may want in now
        Serial.println("== It can't join. Is the password right? It has to be 2.4 GHz, the board can't do 5 GHz");
        WiFi.mode(WIFI_AP_STA);
        ownNetwork();
        tellNetwork();
    }
    if (own) names.processNextRequest();
}

// ---- The buttons, the lamp, and the USB cable

struct Button {
    int pin;
    void (*shortly)();
    void (*longer)();
    uint32_t pressed;
    bool done;

    void look() {
        bool down = digitalRead(pin) == LOW;
        if (down && !pressed) {
            pressed = millis() | 1;
            done = false;
        } else if (down && !done && longer && millis() - pressed > 800) {
            done = true;
            longer();
        } else if (!down && pressed) {
            // Shorter than that is only the button's spring
            if (!done && millis() - pressed > 30) shortly();
            pressed = 0;
        }
    }
};

static Button buttons[] = {{BUTTON, nextStory, key, 0, false}, {KEY, key, nullptr, 0, false}};

static void lamp() {
    if (LAMP < 0 || !blinks || millis() - blinked < 200) return;
    blinked = millis();
    blinks--;
    digitalWrite(LAMP, blinks % 2 ? LAMP_ON : !LAMP_ON);
}

// Waiting for the password of this network
static String asked;

static void command(const String &said) {
    if (asked.length()) {
        // This line is the password. It stays on the board
        kept.putString("network", asked);
        kept.putString("password", said);
        Serial.println("== Saved. It starts again now");
        delay(500);
        ESP.restart();
    } else if (said.startsWith("wifi ")) {
        asked = said.substring(5);
        asked.trim();
        if (asked.length()) Serial.printf("== And now the password of \"%s\" (it isn't shown)\n", asked.c_str());
    } else if (said == "forget wifi") {
        kept.remove("network");
        kept.remove("password");
        ESP.restart();
    } else if (said == "key") {
        key();
    } else if (said == "next") {
        nextStory();
    } else {
        Serial.println("next           another story\nkey            starts the engine, stops it, or wakes the car up\nwifi NAME      joins your network\nforget wifi    its own network again");
        tellState();
        tellNetwork();
        Serial.printf("== %s\n", wireState());
    }
}

static void typed() {
    static String line;
    static char before;
    while (Serial.available()) {
        char c = Serial.read();
        // Some terminals send both at the end of a line
        bool twice = c == '\n' && before == '\r';
        before = c;
        if (twice) continue;
        if (c == '\n' || c == '\r') {
            Serial.println();
            String said = line;
            line = "";
            command(said);
        } else if (c == 8 || c == 127) {
            if (line.length() && !asked.length()) Serial.print("\b \b");
            line.remove(line.length() ? line.length() - 1 : 0);
        } else if (line.length() < 80) {
            line += c;
            // Most terminals don't show what's typed
            if (!asked.length()) Serial.write(c);
        }
    }
}

void setup() {
    // Enough for the whole help, because the next setting would cut it off
    Serial.setTxBufferSize(2048);
    Serial.begin(115200);
#if ARDUINO_USB_CDC_ON_BOOT
    // The car has no time to wait for a computer that doesn't listen
    Serial.setTxTimeoutMs(0);
#endif
    lock = xSemaphoreCreateMutex();
    kept.begin("car");
    relayOn = kept.getBool("relaysLow", false) ? LOW : HIGH;
    for (int relay : {CHARGE, STARTER}) {
        // Off already before it's an output, so that nothing clicks
        gpio_set_level((gpio_num_t) relay, !relayOn);
        pinMode(relay, OUTPUT);
        digitalWrite(relay, !relayOn);
    }
    for (Button &each : buttons) pinMode(each.pin, INPUT_PULLUP);
    if (LAMP >= 0) {
        pinMode(LAMP, OUTPUT);
        digitalWrite(LAMP, !LAMP_ON);
    }
    car.tell(Car::HEALTHY, now());

    twai_general_config_t general = TWAI_GENERAL_CONFIG_DEFAULT((gpio_num_t) TX_PIN, (gpio_num_t) RX_PIN, TWAI_MODE_NORMAL);
    general.rx_queue_len = 32;
    general.tx_queue_len = 16;
    twai_timing_config_t timing = TWAI_TIMING_CONFIG_500KBITS();
    twai_filter_config_t filter = TWAI_FILTER_CONFIG_ACCEPT_ALL();
    ESP_ERROR_CHECK(twai_driver_install(&general, &timing, &filter));
    xTaskCreate(wireTask, "wire", 6144, nullptr, 5, nullptr);

    join();
    web.on("/state", HTTP_GET, answerState);
    web.on("/set", HTTP_POST, change);
    // Everything else is the page, so that a phone in the board's own network opens it by itself
    web.onNotFound([] { web.send_P(200, "text/html", PAGE); });
    web.begin();
}

void loop() {
    web.handleClient();
    network();
    for (Button &each : buttons) each.look();
    lamp();
    typed();
    delay(1);
}
