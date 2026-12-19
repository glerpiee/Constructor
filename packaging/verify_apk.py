#!/usr/bin/env python3
"""Validate packaged Android runtime binaries and the signature of each supplied APK."""
import argparse
import os
import struct
import subprocess
import zipfile
from pathlib import Path

MACHINES = {'armeabi-v7a': (1, 40), 'arm64-v8a': (2, 183), 'x86': (1, 3), 'x86_64': (2, 62)}
ROOT = Path(__file__).resolve().parents[1]


def check(apk: Path, signer: str):
    result = subprocess.run([signer, 'verify', '--verbose', str(apk)], capture_output=True, text=True)
    if result.returncode:
        raise ValueError(f'{apk} failed signature verification: {result.stderr}')
    with zipfile.ZipFile(apk) as archive:
        bad = archive.testzip()
        if bad:
            raise ValueError(f'{apk}: damaged entry {bad}')
        abis = {p.split('/')[1] for p in archive.namelist() if p.startswith('lib/') and p.endswith('.so')}
        expected = {a for a in MACHINES if f'-{a}-' in apk.name} or set(MACHINES)
        if abis != expected:
            raise ValueError(f'{apk}: expected {expected}, found {abis}')
        count = 0
        for abi in sorted(abis):
            binaries = {p.name for p in (ROOT / 'app/src/main/jniLibs' / abi).glob('*.so')}
            if not {'libpython3.so', 'libproot.so', 'libbusybox.so'} <= binaries:
                raise ValueError(f'Missing runtime for {abi}')
            for name in sorted(binaries):
                entry = archive.getinfo(f'lib/{abi}/{name}')
                with archive.open(entry) as binary:
                    header = binary.read(20)
                if header[:4] != b'\x7fELF' or header[5] != 1:
                    raise ValueError(f'Invalid ELF file {entry.filename}')
                if (header[4], struct.unpack_from('<H', header, 18)[0]) != MACHINES[abi]:
                    raise ValueError(f'Wrong ELF machine for {entry.filename}')
                if entry.compress_type != zipfile.ZIP_DEFLATED:
                    raise ValueError(f'Expected legacy extraction of {entry.filename}')
                count += 1
    print(f'{apk.name}: signature OK, ZIP OK, {count} ELF files for {", ".join(sorted(abis))}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('apks', nargs='+', type=Path)
    parser.add_argument('--signer', default=os.environ.get('APKSIGNER', 'apksigner'))
    options = parser.parse_args()
    for path in options.apks:
        check(path, options.signer)
