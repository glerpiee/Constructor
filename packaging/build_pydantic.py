"""Rebuild the CPython 3.14 extension for all native APK splits. No system changes."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
JNICALL = ROOT / "app/src/main/jniLibs"
CACHE = Path(os.environ.get('NATIVE_BUILD', ROOT / 'build/native')).resolve()
VERSION = '2.50.5'
SDIST = 'https://files.pythonhosted.org/packages/fb/63/0ceb815a7762576027ce388544c573d440574f95afb1302a2496b96db548/pydantic_core-2.50.5.tar.gz'
DIGEST = '1e740886083ff95530d694e6a3f09ed914bcf92a496d16acd307c6c3484fc36d'
TARGETS = {
    'arm64-v8a': ('aarch64-linux-android',64),
    'x86_64': ('x86_64-linux-android',64),
    'armeabi-v7a': ('armv7-linux-androideabi',32),
    'x86': ('i686-linux-android',32),
}


def build(abi, target, bits):
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    if not sdk and not os.environ.get('ANDROID_NDK_HOME'):
        sys.exit("Set ANDROID_NDK_HOME or ANDROID_HOME before rebuilding native extensions")
    NDK = Path(os.environ.get('ANDROID_NDK_HOME') or Path(sdk) / 'ndk/27.3.13750724')
    LLVM = next((NDK/'toolchains/llvm/prebuilt').glob('*/bin'), None)
    if not LLVM:
        sys.exit(f"Missing NDK toolchain under {NDK}")
    clang = LLVM / (target.replace('armv7-', 'armv7a-') + '29-clang')
    folder = JNICALL / abi
    config = CACHE / ('pyo3-' + abi + '.txt')
    config.write_text(f'implementation=CPython\nversion=3.14\nshared=true\nabi3=false\nlib_name=python3.14\nlib_dir={folder}\npointer_width={bits}\n')
    name = target.replace('-', '_')
    env = dict(os.environ, PYO3_CONFIG_FILE=str(config), PYO3_CROSS='1', PYO3_CROSS_PYTHON_VERSION='3.14')
    env['CARGO_TARGET_' + name.upper() + '_LINKER'] = str(clang)
    env['CARGO_TARGET_' + name.upper() + '_RUSTFLAGS'] = '-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384'
    env['CC_' + name] = str(clang)
    env['AR_' + name] = str(LLVM / 'llvm-ar')
    src = CACHE / ('pydantic_core-' + VERSION)
    env['CARGO_TARGET_DIR'] = str(CACHE/'target')
    print('Compiling', abi, flush=True)
    subprocess.run(['cargo', 'build', '--release','--locked','--lib','--target',target, '-j', '4'], cwd=src, env=env, check=True)
    so = CACHE/'target'/target/'release/lib_pydantic_core.so'
    dest = folder/'libpydantic_core.so'
    subprocess.run([LLVM/'llvm-strip','--strip-unneeded',so, '-o',dest], check=True)
    result = subprocess.check_output([LLVM/'llvm-readelf','--dyn-syms','--wide', dest], text=True)
    assert 'PyInit__pydantic_core' in result
    print(abi, dest.stat().st_size, flush=True)


if __name__ == '__main__':
    CACHE.mkdir(exist_ok=True, parents=True)
    archive = CACHE / 'pydantic_core.tar.gz'
    if not archive.is_file():
        urllib.request.urlretrieve(SDIST,archive)
    if hashlib.sha256(archive.read_bytes()).hexdigest() != DIGEST:
        raise ValueError('pydantic-core SHA-256 mismatch')
    with tarfile.open(archive) as tar:
        tar.extractall(CACHE, filter='data')
    for abi in sys.argv[1:] or TARGETS:
        build(abi, *TARGETS[abi])
