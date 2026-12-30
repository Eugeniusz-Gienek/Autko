# A pretend car

A small ESP32 board that says it's a car, for a real OBD2 adapter. The phone talks to the real adapter over real Bluetooth, and the
adapter talks to the board over real CAN. With two relays the voltage does what it does in a car when somebody starts the engine.

The board has a web page: nine stories from "healthy" to "several things", the key, fault codes, vehicle number, every value,
and what goes over the wire at the moment.

If you only want to try Autko, you don't need any of this: "Try without a car" in the menu is enough, or the
[pretend adapter](../pretend-adapter), which is just a board without wires.

## What you need

- an **ESP32-C3 "Super Mini"** or another board with an ESP32, C3, C6 or S3. They have a CAN controller inside
- a CAN transceiver for 3.3 V, like Waveshare's **SN65HVD230** board
- the adapter, and a power supply with 12 V for it

## Wires

| ESP32-C3 | CAN board | | CAN board | Adapter |
|---|---|---|---|---|
| 3.3 | 3.3V | | CANH | pin 6 |
| G | GND | | CANL | pin 14 |
| 4 | CAN TX | | | |
| 3 | CAN RX | | | |

TX goes to TX and RX to RX, they aren't crossed. On an ESP32-C6 it's the same, on an S3 TX is 4 and RX is 5, on the first ESP32 TX is 5
and RX is 4.

| Adapter | |
|---|---|
| pin 16 | plus of the power supply |
| pins 4 and 5 | minus of the power supply, **and G of the board** |

The board gets its own power over USB. **Never connect the 12 V to it.**

Look at the adapter's pins, the wider row on top. From left to right:

```
 8   7  [6] [5] [4]  3   2   1
[16] 15 [14] 13  12  11  10  9
```

One end of the cable needs a resistor of 120 Ω between CANH and CANL. Waveshare's board has it.

## The program

Download "pretend-car" from the newest run of ["Pretend car"](https://github.com/Eugeniusz-Gienek/Autko/actions/workflows/pretend-car.yml)
and unpack it. Then, for a C3:

```sh
pipx run esptool --chip esp32c3 write_flash 0x0 pretend-car-esp32c3.bin
```

If it doesn't find the board: hold BOOT, press RST, let go of BOOT.

Later versions go to another place, and then the board remembers its Wi-Fi:

```sh
pipx run esptool --chip esp32c3 write_flash 0x10000 pretend-car-esp32c3-update.bin
```

To build it yourself, open the folder in the Arduino IDE with "esp32 by Espressif" 4.0.0, and switch on "USB CDC On Boot".

## The page

Open a serial monitor, like `screen /dev/ttyACM0`, and press Enter. It says how to get to the page:

- in your network: type `wifi NameOfYourNetwork`, then the password. It stays on the board. After that it's
  **http://pretend-car.local**. It has to be 2.4 GHz
- or in the board's own network "pretend-car", with a password that the board has made up. The page is at http://192.168.4.1

Everything works without the page, too: BOOT pressed shortly is the next story, and the lamp blinks its number. Pressed for a second it
turns the key. A button of your own between **1 and G** is the key as well.

## The voltage

At first the car doesn't tell its own voltage. If it said something else than the adapter gets, Autko would learn a wrong correction for
the adapter. Measure at the adapter's pins 16 and 4, type it on the page, and Autko finds out how wrong the adapter is.

## A real start

The adapter only needs about 40 mA. So a few usual diodes (1N4007) in its plus wire make the voltage lower, about 0.7 V each, and two
relays bridge them. The power supply stays at **14.2 V**.

```
power supply +  ──┬──▶|──▶|──┬──┬──▶|──▶|──▶|──┬──  adapter, pin 16
                  └─ relay A ┘  └── relay B ───┘
```

| | Pin of the C3 | Contact | It switches on | |
|---|---|---|---|---|
| Relay A | 7 | NO and COM | while the alternator charges | |
| Relay B | 10 | NC and COM | while the starter turns | |

| | The adapter gets about |
|---|---|
| Engine off | 12.8 V |
| The starter turns | 10.7 V |
| The engine runs | 14.2 V |

Three more diodes at relay B, and the battery is a very weak one: 8.6 V. Many relay boards switch on with 0 V instead of 3.3 V: that's
a setting on the page. The relays get their 5 V from the board's pin 5V.

On another ESP32: relay A is 18 on a C6, 6 on an S3, 25 on the first ESP32, and relay B is 19, 7 and 26. The key's button is 1, on the first
ESP32 it's 27.

## Not in here

It only answers questions. Whatever would change something in a car, like clearing the codes, it ignores. Autko never asks for that.

## Without a board

`python3 test.py` asks it thousands of questions and compares the answers with the pretend adapter's car. `python3 test.py --page` shows the
page at http://localhost:8080. Both need g++.
