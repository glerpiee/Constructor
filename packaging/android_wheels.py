"""Assemble the offline wheels used by the project's isolated Android venvs."""
import base64
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import zipfile

from build_pydantic import ROOT, CACHE, DIGEST, VERSION, SDIST

DEST = ROOT / 'app/src/main/assets/wheels'
LOCK = ROOT / 'third_party/termux/python-requirements.lock'


def assemble():
    CACHE.mkdir(exist_ok=True, parents=True)
    DEST.mkdir(exist_ok=True, parents=True)
    subprocess.run([sys.executable, '-m', 'pip', 'download', '--only-binary=:all:', '--no-deps',
                    '--require-hashes', '--platform', 'any', '--python-version', '314', '-d', str(DEST),
                    '-r', str(LOCK)], check=True)
    archive = CACHE / 'pydantic_core.tar.gz'
    if not archive.exists():
        import urllib.request
        urllib.request.urlretrieve(SDIST,archive)
    assert hashlib.sha256(archive.read_bytes()).hexdigest() == DIGEST
    with tarfile.open(archive) as tar:
        tar.extractall(CACHE, filter='data')
    src = CACHE / ('pydantic_core-' + VERSION)
    pkg = src / 'python/pydantic_core'
    entries = {f'pydantic_core/{p.relative_to(pkg)}': p.read_bytes() for p in pkg.rglob('*')
               if p.is_file() and p.suffix in ('.py', '.pyi', '.typed')}
    # The loader is pure Python. All native code stays in the APK's matching JNI directory.
    entries['pydantic_core/_pydantic_core.py'] = b'''import importlib.util
import importlib.machinery
import os
import sys

path = os.environ['CONSTRUCTOR_NATIVE_LIB'] + '/libpydantic_core.so'
loader = importlib.machinery.ExtensionFileLoader(__name__, path)
spec = importlib.util.spec_from_loader(__name__, loader)
module = importlib.util.module_from_spec(spec)
loader.exec_module(module)
sys.modules[__name__] = module
'''
    dist = f'pydantic_core-{VERSION}.dist-info'
    entries[dist+'/WHEEL'] = b'Wheel-Version: 1.0\nGenerator: BotConstructor\nRoot-Is-Purelib: true\nTag: cp314-none-any\n'
    entries[dist+'/METADATA'] = (src/'PKG-INFO').read_bytes()
    entries[dist+'/licenses/LICENSE'] = (src/'LICENSE').read_bytes()
    lines = []
    for path,data in entries.items():
        sha = base64.urlsafe_b64encode(hashlib.sha256(data).digest()).rstrip(b'=').decode()
        lines.append(f'{path},sha256={sha},{len(data)}')
    entries[dist+'/RECORD'] = ('\n'.join(lines) + f'\n{dist}/RECORD,,\n').encode()
    with zipfile.ZipFile(DEST / f'pydantic_core-{VERSION}-cp314-none-any.whl','w') as zf:
        for path, data in sorted(entries.items()):
            zf.writestr(zipfile.ZipInfo(path), data, compress_type=zipfile.ZIP_DEFLATED)
    manifest = ''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in sorted(DEST.glob('*.whl')))
    (DEST.parent/'wheels.sha256').write_text(manifest)


if __name__ == '__main__':
    assemble()
