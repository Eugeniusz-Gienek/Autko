"""A pretend car adapter on a Raspberry Pi Pico W (or Pico 2 W) or an ESP32, with real Bluetooth LE. No soldering.

Copy this file and car.py to a board with MicroPython. Then open Autko: it finds "OBD Autko" and thinks it's in a car.

BOOTSEL (Pico) or BOOT (ESP32):  short press   the next story, and the LED blinks its number
                                 one second    turns the key: starts the engine, stops it, or wakes up a sleeping car
"""
import sys
import time

import bluetooth
from machine import Pin

from car import Car, STORIES

# The same places as in a Vgate iCar Pro
SERVICE = bluetooth.UUID(0x18F0)
ANSWERS = (bluetooth.UUID(0x2AF0), bluetooth.FLAG_READ | bluetooth.FLAG_NOTIFY)
COMMANDS = (bluetooth.UUID(0x2AF1), bluetooth.FLAG_WRITE | bluetooth.FLAG_WRITE_NO_RESPONSE)
NAME = b'OBD Autko'

if sys.platform == 'rp2':
    import rp2
    LED, ON = Pin('LED', Pin.OUT), 1
    pressed = rp2.bootsel_button
else:
    # Most ESP32 boards have a LED on pin 2 (a C3 mostly on 8, on when it's low). If yours doesn't, everything works anyway
    small = any(kind in getattr(sys.implementation, '_machine', '') for kind in ('C3', 'C6'))
    LED, ON = (Pin(8, Pin.OUT, value=1), 0) if small else (Pin(2, Pin.OUT), 1)
    _boot = Pin(9 if small else 0, Pin.IN, Pin.PULL_UP)

    def pressed():
        return not _boot.value()


class Adapter:
    def __init__(self, car):
        self.car = car
        self.phone = None
        self.waiting = b''
        self.ble = bluetooth.BLE()
        self.ble.active(True)
        self.ble.irq(self._event)
        ((self.answers, self.commands),) = self.ble.gatts_register_services(((SERVICE, (ANSWERS, COMMANDS)),))
        self.ble.gatts_set_buffer(self.commands, 200, True)
        self.advertise()

    def advertise(self):
        flags = b'\x02\x01\x06'
        service = b'\x03\x03\xf0\x18'
        name = bytes((len(NAME) + 1, 9)) + NAME
        self.ble.gap_advertise(100000, adv_data=flags + service, resp_data=name)

    def _event(self, event, data):
        if event == 1:  # connected
            self.phone = data[0]
            self.waiting = b''
            print('A phone is connected')
        elif event == 2:  # disconnected
            self.phone = None
            print('The phone has left')
            self.advertise()
        elif event == 3 and data[1] == self.commands:  # a write
            self.waiting += self.ble.gatts_read(self.commands)

    def work(self):
        """Answers what has come in."""
        while b'\r' in self.waiting:
            line, self.waiting = self.waiting.split(b'\r', 1)
            command = line.decode().strip()
            if not command:
                continue
            answer = self.car.ask(command)
            print(command, '->', answer.replace('\r', ' ').strip())
            for at in range(0, len(answer), 20):
                for _ in range(50):
                    if self.phone is None:
                        return
                    try:
                        self.ble.gatts_notify(self.phone, self.answers, answer[at:at + 20].encode())
                        break
                    except OSError:
                        # Too many on the way already
                        time.sleep_ms(5)


def blink(times):
    for _ in range(times):
        LED.value(ON)
        time.sleep_ms(140)
        LED.value(not ON)
        time.sleep_ms(180)


def main():
    car = Car()
    adapter = Adapter(car)
    print('Story:', car.story)
    blink(1)
    since, done = None, False
    while True:
        adapter.work()
        if pressed():
            if since is None:
                since, done = time.ticks_ms(), False
            elif not done and time.ticks_diff(time.ticks_ms(), since) > 1000:
                car.key()
                done = True
                print('The key was turned')
                LED.value(ON)
                time.sleep_ms(400)
                LED.value(not ON)
        elif since is not None:
            if not done:
                car.next()
                print('Story:', car.story)
                blink(STORIES.index(car.story) + 1)
            since = None
        time.sleep_ms(10)


main()
