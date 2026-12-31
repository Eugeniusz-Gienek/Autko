# A pretend car

A small ESP32 board that says it's a car, for a real OBD2 adapter. The phone talks to the real adapter over real Bluetooth, and the
adapter talks to the board over real CAN. With two relays the voltage does what it does in a car when somebody starts the engine.

![A finished one: the board, the plug for 12 V, and an adapter in the printed socket](built.jpg)

*A finished one: on the orange board the ESP32-C3 and its 5 V, in blue the CAN board, in the middle the plug for the 12 V, and on the right an adapter
in the [printed socket](#the-socket).*

The board has a web page: nine stories from "healthy" to "several things", the key, fault codes, vehicle number, every value,
and what goes over the wire at the moment.

If you only want to try Autko, you don't need any of this: "Try without a car" in the menu is enough, or the
[pretend adapter](../pretend-adapter), which is just a board without wires.

## What you need

- an **ESP32-C3 "Super Mini"** or another board with an ESP32, C3, C6 or S3. They have a CAN controller inside
- a CAN transceiver for 3.3 V, like Waveshare's **SN65HVD230** board
- the adapter, and a power supply with 12 V for it. It can power the board as well, see below
- a socket that the adapter fits into, [printed](#the-socket) or from an extension cable

## Wires

With an ESP32-C3 "Super Mini" as the example. You look at the side with the chip, USB on top, and all the wires are on the right. The names
of the pins are printed on the other side, there they are on the left. There are two ways to power it.

### The board on USB, 12 V only for the adapter

![Wiring diagram: the board gets its power over USB, the 12 V power supply only goes to the adapter](wires-usb.svg)

The quickest way, good for trying it on the desk. **Never connect the 12 V to the ESP32 or the CAN board.**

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

### One 12 V input for everything

![Wiring diagram: 12 V goes to the adapter and to an LM338T, which makes 5 V for the board](wires-12v.svg)

An LM338T makes 5 V for the board out of the 12 V. The wires to the CAN board and from there to the socket stay the same.

| | | |
|---|---|---|
| | LM338T | legs down, the writing towards you, from left to right: ADJ, OUT, IN |
| R1 | 120 Ω | between OUT and ADJ |
| R2 | 360 Ω | between ADJ and minus |
| C1, C2 | 470 µF, 25 V | the stripe is minus |
| D1 | SB560E | the stripe on the side of the ESP32 |

- **Measure before you connect the ESP32**: about 5 V between OUT and minus. If it's below 2 V, R1 and R2 are swapped, or
  R1 isn't connected. If it's about 10 V, R2 isn't connected
- the metal back of the LM338T is connected to OUT. It must not touch minus or the 12 V, not even through a heat sink. It gets warm, a small
  heat sink is a good idea
- D1 lets you plug in USB at the same time, for a new program
- the power supply can have 9 to 14.5 V. With less the ESP32 may start again and again
- at 12 V, all of it together with a Vgate iCar Pro S takes 85 to 130 mA, and up to 160 mA for a moment when it's switched on. So a power supply with 12 V and 0.5 A
  has plenty in reserve

Not every drawer has the same parts in it. These work as well:

| Instead of | You can take |
|---|---|
| R1 120 Ω and R2 360 Ω | 220 Ω and 680 Ω, that makes 5.1 V. Any pair where R2 is three times R1, with R1 from 120 to 240 Ω |
| SB560E | another Schottky diode for 1 A or more, like 1N5819, or a usual one like 1N4002 or 1N4007. The ESP32 gets a bit less with a usual one, still enough |
| LM338T | LM317T or LM350T, they have the same legs |
| LM338T, R1 and R2 | an L7805, but its legs are IN, minus, OUT, and its metal back is minus. The small 78L05 is too weak |
| C1 and C2 470 µF | anything from 100 µF. C1 for 25 V or more, C2 for 10 V or more |
| all of it | a small ready-made step-down module set to 5 V. It stays cooler. Set it before you connect the ESP32, and keep D1 |

### Which pin is where

![The pins of the socket from the front, and of the adapter, where everything is the other way round](pins.svg)

The wider row is on top. Only the coloured ones are needed. The others are for older cars (J1850, K-line and L-line), or each car maker
uses them for something of its own.

### The socket

You can print it: **[OBD male female connector](https://www.thingiverse.com/thing:6350647)** by TA1GI, CC BY-SA. PLA is good enough. You need the
part with the 16 holes and both halves of the cover, and four M2×20 screws with nuts. One half of the cover has six-sided pockets for them.

No metal contacts are needed, the bare wire is the contact. That's how TA1GI does it, there are photos on that page:

![From behind through the square hole, back through the small slot, pull it tight and twist it at the back](contact.svg)

Only five pins need a wire: 4, 5, 6, 14 and 16. Before you connect the power supply, check with a multimeter that no strand touches the wire next to it,
above all that 16 has no short circuit with any of the others.

Without a printer, an OBD2 extension cable does it, with its plug cut off. Check with a multimeter which wire belongs to which pin, the colours
are different everywhere.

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

With one 12 V input for everything, the LM338T gets its 12 V before the diodes, straight from the power supply. Only pin 16 comes after them.

On another ESP32: relay A is 18 on a C6, 6 on an S3, 25 on the first ESP32, and relay B is 19, 7 and 26. The key's button is 1, on the first
ESP32 it's 27.

## Not in here

It only answers questions. Whatever would change something in a car, like clearing the codes, it ignores. Autko never asks for that.

## Without a board

`python3 test.py` asks it thousands of questions and compares the answers with the pretend adapter's car. `python3 test.py --page` shows the
page at http://localhost:8080. Both need g++.
