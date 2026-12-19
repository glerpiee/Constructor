"""Portable preflight for a clean checkout. Run with Python 3.11+."""
import ast
import hashlib
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
seen = set()
for p in ROOT.rglob('*'):
    if not p.is_file() or {'.git', 'build', '.gradle', '.kotlin'} & set(p.relative_to(ROOT).parts):
        continue
    name = p.relative_to(ROOT).as_posix().casefold()
    if name in seen:
        raise ValueError(f'Case collision: {name}')
    seen.add(name)
    if p.suffix == '.xml':
        ET.parse(p)
    if p.parent == ROOT / 'packaging' and p.suffix == '.py':
        ast.parse(p.read_text(encoding='utf-8'))
    if p.suffix == '.sh' or p.name == 'gradlew':
        if b'\r' in p.read_bytes():
            raise ValueError(f'Non-Unix line endings: {p}')
        if os.name == 'posix':
            subprocess.run(['sh' if p.name == 'gradlew' else 'bash', '-n', str(p)], check=True)
if os.name == 'posix' and not os.access(ROOT / 'gradlew', os.X_OK):
    raise PermissionError('Run chmod +x gradlew')
assets = ROOT / 'app/src/main/assets'
for line in (assets / 'wheels.sha256').read_text().splitlines():
    digest, filename = line.split()
    if hashlib.sha256((assets / 'wheels' / filename).read_bytes()).hexdigest() != digest:
        raise ValueError(f'Wheel checksum mismatch: {filename}')
print(f'{len(seen)} source files checked. Wheel checksums OK.')
