#!/usr/bin/env python3
"""Asks the car on the wire everything that an adapter asks, and compares with ../pretend-adapter/car.py. Needs g++.

With --page nothing gets tested, but the board's page is at http://localhost:8080 with a car behind it, to try changes to it.
"""
import http.server
import json
import pathlib
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse

here = pathlib.Path(__file__).resolve().parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(here.parent / 'pretend-adapter'))
import car as other

clock = 100.0
other._now = lambda: clock
other._since = lambda then: clock - then


class Wire:
    def __init__(self, program):
        self.process = subprocess.Popen([program], stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)

    def tell(self, *words):
        print(*words, file=self.process.stdin)

    def hear(self, sender, data):
        data = data + [0] * (8 - len(data))
        self.tell('hear', sender, *('%02X' % each for each in data), clock)

    def said(self):
        self.tell('say', clock)
        self.process.stdin.flush()
        lines = []
        while (line := self.process.stdout.readline().strip()) != '.':
            assert line, 'it crashed'
            lines.append(line)
        return lines

    def get(self, after=0):
        self.tell('get', after, clock)
        self.process.stdin.flush()
        return json.loads(self.process.stdout.readline())

    def set(self, what, to):
        print('set', what, clock, to, file=self.process.stdin)
        self.process.stdin.flush()
        return self.process.stdout.readline().strip() == '1'

    def ask(self, question, to='7DF', at_once=0):
        """Like an ELM327 with headers and without spaces. at_once: how many frames before it wants to be asked again."""
        global clock
        data = bytes.fromhex(question)
        self.hear(to, [len(data), *data])
        lines = self.said()
        long = [line for line in lines if line[3] == '1']
        if long:
            total, have = int(long[0][4:7], 16), 6
            assert not self.said(), 'has to wait until the other side says "go on"'
            while have < total:
                self.hear('7E0', [0x30, at_once, 5])
                got = []
                for _ in range(200):
                    now = self.said()
                    assert len(now) <= 1, 'too fast'
                    got += now
                    clock += 0.001
                assert got and (not at_once or len(got) <= at_once), got
                lines += got
                have += 7 * len(got)
        # The adapter leaves out what only fills the frame
        return [line[:5 + 2 * int(line[3:5], 16)] if line[3] == '0' else line for line in lines]


def page(wire):
    """What pretend-car.ino does, without a board."""
    html = re.search(r'R"page\((.*)\)page"', (here / 'page.h').read_text(), re.S)[1].encode()

    class Handler(http.server.BaseHTTPRequestHandler):
        def answer(self, code, kind, data):
            self.send_response(code)
            self.send_header('Content-Type', kind)
            self.send_header('Content-Length', str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            global clock
            clock = time.monotonic()
            url = urllib.parse.urlsplit(self.path)
            if url.path != '/state':
                return self.answer(200, 'text/html', html)
            wire.said()
            state = wire.get(int(urllib.parse.parse_qs(url.query).get('after', ['0'])[0]))
            self.answer(200, 'application/json', json.dumps({'car': state}).encode())

        def do_POST(self):
            global clock
            clock = time.monotonic()
            form = urllib.parse.parse_qs(self.rfile.read(int(self.headers['Content-Length'])).decode(), keep_blank_values=True)
            self.answer(200 if wire.set(form['what'][0], form['to'][0]) else 400, 'text/plain', b'')

        def log_message(self, *_):
            pass

    print('http://localhost:8080')
    http.server.HTTPServer(('localhost', 8080), Handler).serve_forever()


def changes(wire):
    """Everything that the page can change."""
    global clock
    assert wire.set('story', 0) and wire.set('volts', '') and wire.set('voltsRunning', '')
    state = wire.get()
    assert state['volts'] is None and state['vin'] == 'AUTKOTESTCAR00002' and not state['lit'] and len(state['values']) == 20
    # Values, as somebody reads them and as they go over the wire
    for pid, value, packed in ('05', 90, '82'), ('0C', 3000.25, '2EE1'), ('07', -11.7, '71'), ('46', -40, '00'), ('14', 0.45, '5AFF'), ('05', 9999, 'FF'), ('05', -99, '00'):
        assert wire.set('value' + pid, value)
        assert wire.ask('01' + pid)[0][9:] == packed, (pid, wire.ask('01' + pid))
    assert [each['value'] for each in wire.get()['values'] if each['pid'] == '07'] == [-11.7]
    assert wire.set('value05', 'none') and not wire.ask('0105')
    assert int(wire.ask('0100')[0][9:17], 16) & 1 << 27 == 0
    assert wire.set('value05', '') and wire.ask('0105') == ['7E803410531']
    # Codes
    assert wire.set('codes3', 'p0302, U0100  B1234 C0035') and wire.set('codes7', 'P0171')
    assert ''.join(line[5:] for line in wire.ask('03') if line.startswith('7E8'))[2:].startswith('43040302C1009234'), wire.ask('03')
    assert wire.get()['codes'][0] == {'own': True, 'text': 'P0302 U0100 B1234 C0035'}
    assert wire.ask('07')[0] == '7E80447010171'
    assert wire.ask('0101')[0][9:11] == '84' and wire.set('lamp', '0') and wire.ask('0101')[0][9:11] == '04'
    assert wire.set('codes3', 'story') and wire.ask('03')[0] == '7E8024300' and wire.set('codes3', '')
    # The car
    assert wire.set('vin', 'tmbzzz1z000000007') and bytes.fromhex(''.join(line[-14:] for line in wire.ask('0902')))[-17:] == b'TMBZZZ1Z000000007'
    assert wire.set('gearbox', '0') and not wire.ask('0100', '7E1') and wire.set('gearbox', '1')
    assert wire.set('volts', 11.97) and wire.ask('0142') == ['7E80441422EC2']
    assert wire.set('voltsRunning', 14.2) and wire.ask('0142') == ['7E80441422EC2']
    # Three tries of a second, and how the starter's relay would see them
    assert wire.set('tries', 3) and wire.set('lasts', 1) and wire.set('key', '')
    seen = ''
    for _ in range(100):
        state = wire.get()
        seen += 'c' if state['cranking'] else 'r' if state['running'] else '.'
        clock += 0.1
    assert re.fullmatch(r'c{9,11}\.{24,26}c{9,11}\.{24,26}c{9,11}r+', seen), seen
    assert wire.get()['charging'] and wire.set('alternator', '0') and not wire.get()['charging']
    assert wire.ask('0142') == ['7E8044142' + '%04X' % 14200]
    # Slow, but it gets there
    assert wire.set('slow', 300)
    wire.hear('7DF', [2, 1, 5])
    assert not wire.said()
    clock += 0.31
    assert len(wire.said()) == 1
    assert wire.set('slow', 0)
    # Nonsense changes nothing
    before = wire.get()
    for what, to in (('story', 9), ('story', ''), ('story', '-1'), ('vin', 'SHORT'), ('vin', '"' * 17), ('volts', 3), ('volts', 'nan'), ('volts', '12x'), ('tries', 0), ('lasts', 'inf'),
                     ('codes3', 'P03'), ('codes3', 'X0302'), ('codes3', 'P0302P0303'), ('codes3', 'P9999'), ('codes3', ' '.join(['P0302'] * 13)), ('value05', 'hot'), ('value42', 1), ('value', 1),
                     ('lamp', 2), ('slow', 9000), ('relays', 'low'), ('', '')):
        assert what == '' or not wire.set(what, to), (what, to)
    after = wire.get()
    assert {**before, 'lines': 0, 'values': 0} == {**after, 'lines': 0, 'values': 0}
    # Only the last lines are kept, and nobody gets them twice
    for _ in range(100):
        wire.ask('0105')
    state = wire.get(0)
    assert len(state['lines']) == 60 and '7DF 02 01 05' in state['lines'][-2]
    assert not wire.get(state['seen'])['lines'] and len(wire.get(state['seen'] - 5)['lines']) == 5
    # Another story takes the changes back, and the car stays the same one
    assert wire.set('story', 3)
    state = wire.get()
    assert state['vin'] == 'TMBZZZ1Z000000007' and state['volts'] == 11.97 and state['codes'][0] == {'own': False, 'text': 'P0302'} and state['tries'] == 1 and state['lamp'] == -1


def main():
    global clock
    with tempfile.TemporaryDirectory() as folder:
        program = folder + '/car'
        subprocess.run(['g++', '-std=c++11', '-Wall', '-Wextra', '-Werror', '-fsanitize=address,undefined', '-o', program, str(here / 'test.cpp')], check=True)
        wire = Wire(program)
        if '--page' in sys.argv:
            page(wire)
        questions = 0
        for story, name in enumerate(other.STORIES):
            wire.tell('tell', story, clock)
            wire.set('volts', 12.5)
            model = other.Car(name)
            model.headers, model.spaces, model.echo = True, False, False
            if name == 'ignition off':
                model.key()
                wire.tell('key', clock)
            for turned in range(3):
                for question in ['01%02X' % pid for pid in range(256)] + ['02%02X00' % pid for pid in range(256)] + ['03', '07', '0A', '0900', '0902', '0904', '04', '14FFFF', '2E1234']:
                    before = clock
                    mine = wire.ask(question)
                    after, clock = clock, before
                    theirs = [line for line in model.ask(question[:4] if question[:2] == '02' else question).split('\r') if line and line not in ('>', 'NO DATA', 'SEARCHING...')]
                    clock = after
                    questions += 1
                    if question == '0142':
                        assert mine == ['7E804414230D4'], mine
                        continue
                    if question == '0902':
                        # The two cars are two cars
                        theirs = [line[:-1] + '2' if line.startswith('7E822') else line for line in theirs]
                    if question in ('04', '14FFFF', '2E1234'):
                        assert not mine, 'it must not do anything'
                        continue
                    if question[:2] == '02' and question[2:4] == '42' and mine:
                        continue
                    # On the wire the gearbox answers while the engine still waits
                    assert sorted(mine) == sorted(theirs), (name, question, mine, theirs)
                # The key: it starts, and then it stops again
                model.key()
                wire.tell('key', clock)
                clock += 30

        # Nobody has measured: then the car doesn't know the voltage
        wire.tell('tell', 0, clock)
        wire.set('volts', '')
        assert not wire.ask('0142')
        assert int(wire.ask('0140')[0][9:17], 16) == 1 << 26
        wire.set('volts', 12.5)
        assert int(wire.ask('0140')[0][9:17], 16) == 1 << 26 | 1 << 30
        # One computer alone, and frames one by one
        assert wire.ask('0100', '7E1') == ['7E906410088180001']
        assert wire.ask('0100', '7E0')[0].startswith('7E8064100')
        assert len(wire.ask('0100', '7E0')) == 1
        assert wire.ask('0902', at_once=1) == wire.ask('0902')
        # Several values at once, short and long
        assert wire.ask('01050F') == ['7E8054105310F33']
        assert len(wire.ask('01050C0F1146')) == 2
        # Nobody says "go on": it gives up, and the next question works
        wire.hear('7DF', [2, 9, 2])
        assert len(wire.said()) == 1
        clock += 2
        assert not wire.said()
        wire.hear('7E0', [0x30, 0, 0])
        assert not wire.said()
        assert wire.ask('0105') == ['7E803410531']
        # Something else on the wire is none of its business
        wire.hear('123', [2, 1, 5])
        assert not wire.said()
        changes(wire)
        wire.process.stdin.close()
        assert wire.process.wait() == 0
        print(questions, 'questions, all answered like the other car')


if __name__ == '__main__':
    main()
