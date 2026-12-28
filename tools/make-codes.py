#!/usr/bin/env python3
"""Makes app/src/main/assets/codes.tsv out of OBDex, the open list of all generic fault codes.

    git clone --depth 1 https://github.com/foerbsnavi/OBDex
    tools/make-codes.py OBDex

For each code: the code, what it's about (one of the troubles in Trouble.java) and its official English name.
What it's about is found by the words in that name. The first line that fits wins, so the order matters.
"""
import collections
import glob
import os
import re
import sys

import yaml

RULES = [
    # What can't wait
    ('OVERHEATING', r'^P.*(Engine (Coolant )?Over ?Temperature|Engine Overheat|Coolant Over ?Temperature|Cylinder Head Over ?Temperature)'),
    ('GEARBOX_HOT', r'^P.*Transmission.*Over ?Temperature'),
    ('OIL_PRESSURE', r'^P.*Engine Oil Pressure (Too )?Low|^P0524'),
    # Electric cars and hybrids, before everything that has a battery or a motor
    ('HIGH_VOLTAGE', r'Hybrid|\bEV\b|High Voltage|Drive Motor|Inverter|Traction|Generator (Phase|Torque|Position|Rotor|Speed)|Charging System|Charger|Charge Port|'
                     r'Fuel Cell|Anode|Cathode|Hydrogen|Contactor|Isolation|On-?Board Charg|DC/DC|DC-DC|Motor Electronics|Battery Pack|Battery Module|Battery Cell|Stack|Electric Vehicle'),
    ('AIRBAG', r'^B00|Restraint|Air ?[Bb]ag|Seat ?[Bb]elt|Pretensioner|Occupant|Deployment|Crash'),
    ('BRAKE_SWITCH', r'^P.*Brake (Pedal )?(Position )?(Switch|Light|Pedal)|^P.*Stop Lamp'),
    ('STEERING', r'Steering'),
    ('TYRES', r'Tire|Tyre|Suspension|Ride Height|Damper|Shock|Leveling|Level(ling)? Control'),
    ('BRAKES', r'Brake|ABS|Anti-?Lock|Wheel Speed|Yaw|Stability|Traction Control|Lateral Accel|Longitudinal Accel|^C0'),
    ('NETWORK', r'^U|Communication|Lost Comm|Serial (Data|Comm)|CAN Bus'),
    ('KEY', r'Immobili[sz]er|\bKey\b|Theft|Security|Transponder'),
    # The exhaust, from the special to the general
    ('NITROGEN', r'NH3|Reductant|NOx|Ammonia|Diesel Exhaust Fluid|\bDEF\b|SCR|Urea'),
    ('SOOT', r'Particulate|Soot|\bDPF\b|\bGPF\b|Regeneration'),
    ('EVAPORATION', r'EVAP|Evaporative|Purge|Fuel Vapor|Vapor|Fuel Tank Pressure|Fuel (Filler )?Cap|Refuel|Leak Detection|Filler'),
    ('SECONDARY_AIR', r'Secondary Air|Air Injection|\bAIR\b'),
    ('OXYGEN', r'O2|Oxygen|HO2S|Air-?Fuel Ratio Sensor|A/F Sensor|Lambda'),
    ('EGR', r'\bEGR\b|Exhaust Gas Recirculation'),
    ('CATALYST', r'Catalyst|Catalytic'),
    ('EXHAUST', r'Exhaust(?!.*Cam)'),
    # The gearbox, before the words that engines have, too
    ('GEARBOX', r'^P.*(Transmission|Gear|Clutch|Shift|Torque Converter|Transfer Case|4WD|AWD|Differential|TCM|\bTCC\b|Range Sensor|Input Shaft|Output Shaft|Input/Turbine|'
                r'Upshift|Downshift|Gate Select|Hydraulic Accumulator|Park Lock|Driveline|Shaft Speed|Pressure Control Solenoid|Solenoid [A-Z]\b(?!.*Cam)|Line Pressure|Pulley|Variator|Belt Slip|Forward/|Reverse|Neutral|Hydraulic (Pump|Pressure|Power))'),
    ('KNOCK', r'Knock'),
    ('MISFIRE', r'Misfire|Contribution|Cylinder Balance|Compression|Combustion'),
    ('GLOW', r'Glow|Intake Air Heater|Intake Heater'),
    ('IGNITION', r'Ion Current|Ignition Coil|Ignition (?!Switch)|Spark'),
    ('INJECTOR', r'Injector|Injection (?!Pump|Timing)|Injector'),
    ('LEAN', r'Too Lean|\bLean\b'),
    ('RICH', r'Too Rich|\bRich\b'),
    ('FUEL_LEVEL', r'Fuel Level|Fuel Gauge'),
    ('TURBO', r'Turbo|Supercharger|Boost|Wastegate|Charge Air|Compressor (?!.*A/C)(Bypass|Surge)'),
    ('TIMING', r'Camshaft (Position )?(?!Position Sensor)(.*)(Timing|Actuator|Over-?Advanced|Over-?Retarded|Profile|Phaser|Actuation)|Correlation.*Camshaft|Camshaft.*Correlation|'
               r'Crankshaft.*Camshaft|Valve (Timing|Lift|Train)|Rocker|Timing (Chain|Belt|Reference)|Cylinder Deactivation|Deactivation|Intake Valve Control|Exhaust Valve Control'),
    ('ROTATION', r'Crankshaft|Camshaft|Engine Speed|Engine Position|RPM Input'),
    ('OIL', r'Oil'),
    ('FAN', r'\bFan\b'),
    ('COOLANT', r'Coolant|Thermostat|Cooling|Radiator|Cylinder Head Temperature|Water Pump|Block Heater|Engine Temperature'),
    ('IDLE', r'Idle'),
    ('THROTTLE', r'Throttle|Accelerator|Pedal Position|Forced (Engine|Limited)'),
    ('AIR', r'\bPCV\b|Crankcase|Air ?[Ff]low|Manifold|Barometric|Intake Air|Intake|Air Temperature|Air Filter|Air Intake|Runner|Swirl|Tumble|Air Cleaner|Volume Air|Vacuum|Ambient|Humidity'),
    ('FUEL', r'Fuel|Injection|Rail|Gasoline|Ethanol|Methanol|Natural Gas|\bLPG\b|\bCNG\b'),
    ('STARTER', r'Failed to Start|Starter|Starting|Crank(ing)?\b|Restart|Start(/| )Stop|Ignition Switch'),
    ('CHARGING', r'Battery|Generator|Alternator|System Voltage|Charging|Voltage Regulator|Power Supply|Ultracapacitor'),
    ('SPEED', r'Vehicle Speed|Speed Sensor'),
    ('CLIMATE', r'A/C|Air Condition|HVAC|Refrigerant|Heater Core|Cabin|Evaporator|Climate|Blower|Defrost|Temperature Control|Mode Door|Air Quality|Sun ?[Ll]oad|Solar'),
    ('COMPUTER', r'Actuator Supply|Control Module|Processor|Memory|\bROM\b|\bRAM\b|\bECM\b|\bPCM\b|Module|Programming|Checksum|Reference Voltage|VIN|Software|MIL|Malfunction Indicator|Relay|Calibration|Computer|Data Record'),
    ('COMFORT', r'^B|Cruise|Lamp|Hood|Horn|Seat|Window|Door|Mirror|Wiper|Trailer'),
]
RULES = [(name, re.compile(rule)) for name, rule in RULES]


def trouble(code, title):
    for name, rule in RULES:
        # Most rules look at the words only, some at the kind of code before them
        if rule.search(f'{code} {title}') if '^' in rule.pattern else rule.search(title):
            return name
    return 'OTHER'


def main():
    loader = getattr(yaml, 'CSafeLoader', yaml.SafeLoader)
    codes = {}
    for file in glob.glob(os.path.join(sys.argv[1], 'data/generic/*.yaml')):
        with open(file, encoding='utf-8') as f:
            for entry in yaml.load(f, Loader=loader):
                codes[entry['code']] = ' '.join(entry['title']['en'].split())
    count = collections.Counter()
    here = os.path.dirname(os.path.abspath(__file__))
    out = os.path.join(here, '../app/src/main/assets/codes.tsv')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, 'w', encoding='utf-8') as f:
        for code in sorted(codes):
            name = trouble(code, codes[code])
            count[name] += 1
            f.write(f'{code}\t{name}\t{codes[code]}\n')
    print(len(codes), 'codes')
    for name, n in count.most_common():
        print(f'{n:5} {name}')


if __name__ == '__main__':
    main()
