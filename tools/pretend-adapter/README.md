# A pretend adapter

A small board that says it's a car adapter, with a car behind it that has all kinds of problems. The phone talks to it over
real Bluetooth LE. No car, no soldering, just USB for the power.

## What you need

A **Raspberry Pi Pico W** or **Pico 2 W** (the one without W has no Bluetooth), or an **ESP32** (also S3, C3, C6), with
[MicroPython](https://micropython.org/download/) on it.

```sh
pipx install mpremote
cd tools/pretend-adapter
mpremote cp car.py main.py : + reset
mpremote            # shows what the phone asks and what the car answers, Ctrl+] ends it
```

Thonny works, too: save both files on the board.

Now open Autko. It finds "OBD Autko" and treats it like any other adapter.

## The button

BOOTSEL on a Pico, BOOT on an ESP32:

| | |
|---|---|
| short press | the next story, and the LED blinks its number |
| one second | turns the key: starts the engine, stops it, or wakes up a sleeping car |

| | Story | What Autko should say |
|---|---|---|
| 1 | healthy | everything looks good |
| 2 | weak battery | the battery is low, and in the starting test very weak |
| 3 | hard start | starts at the fourth try, and it's not the battery |
| 4 | misfire | cylinder 2, have it checked soon |
| 5 | small thing | fuel vapour, no rush |
| 6 | overheating | don't drive on |
| 7 | not charging | the engine runs, but the battery isn't being charged |
| 8 | several things | four at once |
| 9 | ignition off | waits until you turn the key |

After changing the story, tap "Check again" in Autko.

## A real adapter without a car

It wakes up with 12 V alone. There's no engine to talk to then (for that there's the [pretend car](../pretend-car)), but finding it, connecting and the voltage can be tried, and with an
adjustable power supply also a battery that gets weaker.

Hold the adapter so that you look at its pins, the wider row on top:

- the two pins in the middle of the wider row (4 and 5): minus
- the leftmost pin of the narrower row (16): plus 12 V

There's [a picture of the pins](../pretend-car#which-pin-is-where) at the pretend car.

A Vgate iCar Pro S needs about 42 mA, with peaks of 90 mA. After 20 minutes without any app it falls asleep: the power supply
shows zero then, and no phone finds it until it has been unplugged and plugged in again.

One shows 0.9 V less than it gets, from 9 to 14 V always the same, another one 1.1 V. That's most likely the protection diode in it. In Autko there's
"For experts" → "Adjust the voltage" for that, and in a car that tells its own voltage it finds out by itself.

Set a current limit of about 0.3 A if your power supply has one, check with a multimeter before connecting, and keep the plus wire away
from the pins next to it.

## On a computer

`on_computer.py` is the same with [Bumble](https://github.com/google/bumble) instead of a board, for the automatic tests with Android's emulator.
