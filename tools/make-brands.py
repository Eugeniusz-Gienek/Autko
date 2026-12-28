#!/usr/bin/env python3
"""Makes app/src/main/assets/brands.tsv: which brand a vehicle number (VIN) begins with.

    pip download vininfo --no-deps --no-binary :all:   (and unpack it)
    python3 tools/make-brands.py vininfo-2.0.0/src

The list is from https://github.com/idlesign/vininfo (BSD-3-Clause, see brands-license.txt). Only brands of cars that people drive
in Europe are taken, trucks and motorcycles have other sockets anyway.
"""
import re, sys
from pathlib import Path

sys.path.insert(0, sys.argv[1])
from vininfo.dicts.wmi import WMI  # noqa: E402

BRANDS = ['Alfa Romeo', 'Audi', 'BMW', 'BYD', 'Bentley', 'Cadillac', 'Chery', 'Chevrolet', 'Chrysler', 'Citroën', 'Cupra', 'Dacia', 'Daewoo',
          'Daihatsu', 'Dodge', 'Ferrari', 'Fiat', 'Ford', 'Geely', 'Honda', 'Hyundai', 'Infiniti', 'Isuzu', 'Jaguar', 'Jeep', 'Kia', 'Lada',
          'Lancia', 'Land Rover', 'Lexus', 'MG', 'MINI', 'Maserati', 'Mazda', 'Mercedes-Benz', 'Mitsubishi', 'Nissan', 'Opel', 'Peugeot',
          'Polestar', 'Porsche', 'Renault', 'Rover', 'SEAT', 'Saab', 'Smart', 'SsangYong', 'Subaru', 'Suzuki', 'Tesla', 'Toyota', 'Volkswagen',
          'Volvo', 'ZAZ', 'Škoda']
SAME = {'citroen': 'Citroën', 'skoda': 'Škoda', 'mercedes': 'Mercedes-Benz', 'mini': 'MINI', 'seat': 'SEAT', 'vw': 'Volkswagen', 'vauxhall': 'Opel'}
# Not cars, or more than one brand behind the same three characters
NOT = re.compile(r'truck|bus|fuso|motorcycle|motorrad|moto\b|scooter|trailer|tractor|marine|/|&|,| and ', re.I)

# The list has something general or something longer here
FIXED = {'UU1': 'Dacia', 'JF1': 'Subaru', 'SUP': 'Daewoo', 'SUF': 'Fiat', 'ZFA': 'Fiat'}
# Several brands share these, and no brand is better than a wrong one
SHARED = re.compile(r'KLA|KL$|Y6D|[123][ABCDJ].?$|LVS')

rows = {}
for wmi, brand in WMI.items():
    name = str(brand.title if hasattr(brand, 'title') and not isinstance(brand, str) else brand).strip()
    if name == 'Opel/Vauxhall': name = 'Opel'
    if len(wmi) not in (2, 3) or SHARED.match(wmi) or NOT.search(name): continue
    low = name.lower()
    fits = {full for full in BRANDS if low == full.lower() or low.startswith(full.lower() + ' ')}
    fits |= {full for key, full in SAME.items() if low == key or low.startswith(key + ' ')}
    if len(fits) == 1: rows[wmi] = fits.pop()
rows.update(FIXED)
# Three characters win against two, so they are only needed if they say something else
rows = {w: b for w, b in rows.items() if len(w) == 2 or rows.get(w[:2]) != b}

out = Path(__file__).parent.parent / 'app/src/main/assets/brands.tsv'
out.write_text(''.join(f'{wmi}\t{brand}\n' for wmi, brand in sorted(rows.items())), encoding='utf-8')
print(len(rows), 'beginnings,', len(set(rows.values())), 'brands; without any:', sorted(set(BRANDS) - set(rows.values())))
