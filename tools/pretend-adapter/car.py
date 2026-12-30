"""A car that doesn't exist, with an ELM327 in its socket. Runs in MicroPython on a board and in Python on a computer.

It's the same as PretendCar.java in the app, but it stays until somebody turns the key: see Car.key().
"""
import math
import time

STORIES = ('healthy', 'weak battery', 'hard start', 'misfire', 'small thing', 'overheating', 'not charging', 'several things', 'ignition off')

if hasattr(time, 'ticks_ms'):
    def _since(then):
        return time.ticks_diff(time.ticks_ms(), then) / 1000

    _now = time.ticks_ms
else:
    def _since(then):
        return time.monotonic() - then

    _now = time.monotonic

# PID: how many bytes it has
VALUES = {0x04: 1, 0x05: 1, 0x06: 1, 0x07: 1, 0x0B: 1, 0x0C: 2, 0x0D: 1, 0x0E: 1, 0x0F: 1, 0x11: 1, 0x14: 2, 0x15: 2, 0x1F: 2,
          0x21: 2, 0x2F: 1, 0x30: 1, 0x31: 2, 0x33: 1, 0x3C: 2, 0x42: 2, 0x46: 1}


class Car:
    def __init__(self, story='healthy'):
        # How much the adapter measures wrong. Many real ones say 0.5 to 0.9 V too little
        self.error = 0
        self.tell(story)

    def tell(self, story):
        """Another story, from the beginning."""
        self.story = story
        self.born = _now()
        self.turned = None
        self.runs = story in ('misfire', 'overheating', 'not charging')
        # What may happen on the way: the alternator gives up, and more codes
        self.alternator = True
        self.more = ()
        self.awake = story != 'ignition off'
        self.echo = self.spaces = True
        self.headers = False

    def next(self):
        self.tell(STORIES[(STORIES.index(self.story) + 1) % len(STORIES)])

    def key(self):
        """Starts the engine, or stops it. A sleeping car wakes up first."""
        if not self.awake:
            self.awake = True
        elif self.running():
            self.runs, self.turned = False, None
        else:
            self.turned = _now()

    # ---- The battery and the starter

    def _tries(self):
        """How often the starter has to turn, how long each time, and how low the voltage goes."""
        return {'weak battery': (2, 2.2, 7.3), 'hard start': (4, 1.6, 10.4)}.get(self.story, (1, 0.9, 10.4))

    def _cranking(self):
        if self.turned is None:
            return None
        tries, lasts, lowest = self._tries()
        t = _since(self.turned)
        for i in range(tries):
            begin = i * (lasts + 2.5)
            if begin <= t < begin + 0.12:  # Before it turns, it takes the most
                return lowest - 2.2
            if begin <= t < begin + lasts:
                return lowest + 0.5 * (t - begin) / lasts + 0.15 * math.sin(t * 40)
        return None

    def _started(self):
        """Seconds since the engine caught, None if it didn't yet."""
        if self.turned is None:
            return None
        tries, lasts, _ = self._tries()
        t = _since(self.turned) - ((tries - 1) * (lasts + 2.5) + lasts)
        return t if t >= 0 else None

    def running(self):
        return self.runs or self._started() is not None

    def volts(self):
        low = self._cranking()
        if low is not None:
            return low
        if (self.story == 'not charging' or not self.alternator) and self.running():
            return 11.9
        started = self._started()
        if started is not None:
            return min(14.3, 13.2 + started)
        if self.runs:
            return 14.2
        return 11.9 if self.story == 'weak battery' else 12.6

    # ---- What it knows

    def _codes(self, pending=False):
        if pending and self.story == 'misfire':
            return ('0302', '0300')
        if pending and self.story == 'hard start':
            return ('0335',)
        return {'misfire': ('0302',), 'small thing': ('0455',), 'overheating': ('0217',), 'not charging': ('0562',),
                'several things': ('0301', '0171', '0420', 'C100')}.get(self.story, ()) + self.more

    def _value(self, pid):
        run, t = self.running(), _since(self.born)
        if pid == 0x04: return 56 if run else 0
        if pid == 0x05: return 40 + (121 if self.story == 'overheating' else 84 if run else 9)
        if pid == 0x06: return 128 + int(3 * math.sin(t * 2))
        if pid == 0x07: return 159 if self.story == 'several things' else 131
        if pid == 0x0B: return 34 if run else 99
        if pid == 0x0C: return int(4 * (780 + 90 * math.sin(t * 9) if self.story == 'misfire' else 820 + 8 * math.sin(t * 3))) if run else 0
        if pid == 0x0E: return 142 if run else 128
        if pid == 0x0F: return 51
        if pid == 0x11: return 38
        if pid in (0x14, 0x15): return (60 + int(55 * math.sin(t * 5)) if run else 90) << 8 | 0xFF
        if pid == 0x1F: return int(t) + 240 if run else 0
        if pid == 0x21: return 63 if self._codes() else 0
        if pid == 0x2F: return 148
        if pid == 0x30: return 34
        if pid == 0x31: return 2418
        if pid == 0x33: return 100
        if pid == 0x3C: return int(10 * (420 + 60 * min(1, t / 60))) if run else 510
        if pid == 0x42: return int(1000 * (self.volts() - 0.1))
        if pid == 0x46: return 44
        return 0

    def _read(self, head, pid):
        if pid not in VALUES:
            return ''
        return head + ('%02X' if VALUES[pid] == 1 else '%04X') % self._value(pid)

    def _engine(self, service, pid):
        head = '%02X%02X' % (service + 0x40, pid)
        if service == 1:
            if pid % 0x20 == 0:
                bits = 1 << 31 if pid == 0 else 0
                for value in VALUES:
                    bit = value - pid
                    if 0 < bit <= 32:
                        bits |= 1 << (32 - bit)
                    elif bit > 32:
                        bits |= 1
                return head + '%08X' % bits if bits else ''
            if pid == 1:
                count = len(self._codes())
                return head + '%02X' % ((0x80 if count and self.story != 'small thing' else 0) | count) + '07E500'
            return self._read(head, pid)
        if service == 2:
            if not self._codes():
                return ''
            return head + '00' + self._codes()[0] if pid == 2 else self._read(head + '00', pid)
        if service in (3, 7, 10):
            codes = self._codes(service == 7)
            return '%02X%02X' % (service + 0x40, len(codes)) + ''.join(codes)
        if service == 9:
            if pid == 0:
                return head + '54400000'
            if pid == 2:
                return head + '01' + ''.join('%02X' % ord(c) for c in 'AUTKOTESTCAR00001')
        return ''

    # ---- The adapter

    def _line(self, sender, data):
        if self.spaces:
            data = ' '.join(data[i:i + 2] for i in range(0, len(data), 2))
            return sender + ' ' + data if self.headers else data
        return sender + data if self.headers else data

    def _frames(self, sender, data):
        length = len(data) // 2
        if length <= 7:
            return self._line(sender, '%02X' % length + data)
        lines = [self._line(sender, '1%03X' % length + data[:12])]
        number = 1
        for at in range(12, len(data), 14):
            piece = data[at:at + 14]
            lines.append(self._line(sender, '2%X' % (number & 15) + piece + '0' * (14 - len(piece))))
            number += 1
        return '\r'.join(lines)

    def _answer(self, command):
        if command.startswith('AT'):
            if command == 'ATZ':
                self.echo = self.spaces = True
                self.headers = False
                return '\r\rELM327 v2.3'
            if command == 'ATI': return 'ELM327 v2.3'
            if command == 'ATE0': self.echo = False
            elif command == 'ATS0': self.spaces = False
            elif command == 'ATH1': self.headers = True
            elif command == 'ATRV': return '%.1fV' % (self.volts() + self.error)
            elif command == 'ATDPN': return 'A6'
            return 'OK'
        try:
            service = int(command[:2], 16)
            pid = int(command[2:4], 16) if len(command) > 2 else 0
        except ValueError:
            return '?'
        if not self.awake:
            return 'SEARCHING...\rUNABLE TO CONNECT'
        engine = self._engine(service, pid)
        if not engine:
            return 'NO DATA'
        lines = ['SEARCHING...'] if command == '0100' else []
        lines.append(self._frames('7E8', engine))
        # The gearbox has a computer, too
        if command == '0100':
            lines.append(self._frames('7E9', '410088180001'))
        if service in (3, 7):
            lines.append(self._frames('7E9', '%02X00' % (service + 0x40)))
        return '\r'.join(lines)

    def ask(self, command):
        """One command without the return at its end. Gives back everything up to the prompt."""
        echo = command + '\r' if self.echo else ''
        return echo + self._answer(command.upper().replace(' ', '')) + '\r\r>'
