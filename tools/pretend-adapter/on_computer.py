#!/usr/bin/env python3
"""The pretend adapter on a computer, for the automatic tests: Autko on Android's emulator finds it over Bluetooth.

    pip install bumble grpcio protobuf
    on_computer.py android-netsim [story]

Lines on the standard input control it: the name of a story, "key" to turn the key, "error -0.9" for an adapter that measures
that much wrong, "name IOS-Vlink" for another name, "unplug" and "plug", "alternator off" and "alternator on", "code 0455" for one
more code and "code" for none.
"""
import asyncio
import sys

from bumble.core import UUID, AdvertisingData
from bumble.device import Device
from bumble.gatt import Characteristic, CharacteristicValue, Service
from bumble.hci import Address
from bumble.host import Host
from bumble.transport import open_transport

from car import STORIES, Car


async def adapter(car, source, sink):
    """Everything that main.py does on a board."""
    waiting = b''
    device = Device(name='OBD Autko', address=Address('F0:F1:F2:F3:F4:F5'), host=Host(source, sink))
    answers = Characteristic('2AF0', Characteristic.Properties.READ | Characteristic.Properties.NOTIFY, Characteristic.READABLE, b'')
    queue = asyncio.Queue()

    def written(connection, value):
        nonlocal waiting
        waiting += value
        while b'\r' in waiting:
            line, waiting = waiting.split(b'\r', 1)
            if line.strip():
                queue.put_nowait(line.decode().strip())

    commands = Characteristic('2AF1', Characteristic.Properties.WRITE | Characteristic.Properties.WRITE_WITHOUT_RESPONSE,
                              Characteristic.WRITEABLE, CharacteristicValue(write=written))
    device.add_service(Service('18F0', [answers, commands]))
    # A Vgate iCar Pro S says there what it is
    device.add_service(Service('180A', [Characteristic(part, Characteristic.Properties.READ, Characteristic.READABLE, said)
                                        for part, said in (('2A24', b'Pretend adapter\0'), ('2A28', b'V1.0'))]))
    device.on('connection', lambda connection: print('connected', flush=True))
    device.on('disconnection', lambda *_: print('disconnected', flush=True))
    await device.power_on()
    name = bytes(AdvertisingData([(AdvertisingData.COMPLETE_LOCAL_NAME, b'OBD Autko')]))
    flags = bytes(AdvertisingData([(AdvertisingData.FLAGS, bytes([6])),
                                   (AdvertisingData.INCOMPLETE_LIST_OF_16_BIT_SERVICE_CLASS_UUIDS, bytes(UUID('18F0')))]))
    device.advertising_data, device.scan_response_data = flags, name
    await device.start_advertising(auto_restart=True)
    print('ready', flush=True)

    async def talk():
        while True:
            command = await queue.get()
            answer = car.ask(command)
            print(command, '->', answer.replace('\r', ' ').strip(), flush=True)
            for at in range(0, len(answer), 20):
                await device.notify_subscribers(answers, answer[at:at + 20].encode())

    return device, talk()


async def main():
    car = Car(sys.argv[2] if len(sys.argv) > 2 else 'healthy')

    async def listen():
        loop = asyncio.get_running_loop()
        while True:
            line = await loop.run_in_executor(None, sys.stdin.readline)
            if not line:
                return
            line = line.strip()
            if line in STORIES:
                car.tell(line)
            elif line == 'key':
                car.key()
            elif line.startswith('alternator'):
                car.alternator = line.endswith('on')
            elif line.startswith('code'):
                car.more = tuple(line.split()[1:])
            elif line.startswith('error '):
                car.error = float(line[6:])
            elif line.startswith('name '):
                await device.stop_advertising()
                device.scan_response_data = bytes(AdvertisingData([(AdvertisingData.COMPLETE_LOCAL_NAME, line[5:].encode())]))
                await device.start_advertising(auto_restart=True)
            elif line == 'unplug':
                await device.stop_advertising()
                for connection in list(device.connections.values()):
                    await connection.disconnect()
            elif line == 'plug':
                await device.start_advertising(auto_restart=True)

    async with await open_transport(sys.argv[1]) as transport:
        device, talking = await adapter(car, transport.source, transport.sink)
        asyncio.ensure_future(listen())
        await talking


if __name__ == '__main__':
    asyncio.run(main())
