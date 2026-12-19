#!/usr/bin/env python3
"""Build offline installers from :desktopApp:stageInstallers on a Mac with the Command Line Tools."""
import argparse, hashlib, os, plistlib, shutil, struct, subprocess as sp, sys, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / 'desktopApp/build'
STAGE = BUILD / 'installers'
TEMP = BUILD / 'distributions'
ASSETS = ROOT / 'desktopApp/src/main/resources'
CACHE = Path(os.environ.get('CONSTRUCTOR_JAVA_CACHE', str(Path.home()/'.gradle/caches/botconstructor-universal')))
OUT = Path(os.environ.get('CONSTRUCTOR_OUTPUT', str(ROOT/'build/release'))).resolve()
VERSION = '1.2.0'
BUNDLE = 'com.bot.telegram.constructor.desktop'
ARCHS = dict(ARM64=['arm64'], x64=['x64'], Universal=['arm64','x64'])
ARCH = {'arm64': 'arm64', 'x64': 'x86_64'}
TEMURIN = {
    ('mac', 'arm64'): ('OpenJDK17U-jdk_aarch64_mac_hotspot_17.0.21.1_2.tar.gz','2a88ccb044a8fb00957be93245da6357c11b55717511509d147cbcc5d93b2109'),
    ('mac', 'x64'): ('OpenJDK17U-jdk_x64_mac_hotspot_17.0.21.1_2.tar.gz','63a1469b52a8063a9f70e539f815093f3a33ef71e6f901b5f43545dbe4e72858'),
    ('windows', 'arm64'): ('OpenJDK21U-jre_aarch64_windows_hotspot_21.0.12.1_1.zip','e82cc17e0bf89a25b0b0ed106d072f2ea420587d0a6870534b71b1dce3ae28c3'),
    ('windows', 'x64'): ('OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip','e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1'),
}

def run(*args, **kwargs):
    sp.run([str(a) for a in args], check=True, **kwargs)

def sha(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f,'sha256').hexdigest()

def reset(path):
    if not path.resolve().is_relative_to(TEMP.resolve()) or path.is_symlink():
        raise ValueError(f'Invalid build path {path}')
    if path.exists(): shutil.rmtree(path)
    path.mkdir(parents=True)
    return path

def jdk(osname, arch):
    name, digest = TEMURIN[osname,arch]
    archive = CACHE/name
    if sha(archive) != digest: raise ValueError(f'Invalid checksum for {name}')
    target = TEMP/'java'/digest[:16]
    marker = target/'verified'
    if not marker.exists() or marker.read_text() != digest:
        reset(target)
        if name.endswith('.zip'):
            with zipfile.ZipFile(archive) as z: z.extractall(target)
        else:
            run('tar','-xzf',archive,'-C',target)
        marker.write_text(digest)
    [src] = target.glob('jdk-*')
    return src/'Contents/Home' if osname=='mac' else src

def copy_libs(target):
    assert (STAGE/'lib/desktopApp.jar').is_file(), 'Run :desktopApp:stageInstallers first'
    target.mkdir(parents=True,exist_ok=True)
    for p in sorted((STAGE/'lib').glob('*.jar')):
        shutil.copyfile(p, target/p.name)
        (target/p.name).chmod(0o644)

def native(target, osname, arch):
    target.mkdir(exist_ok=True,parents=True)
    [jar] = (STAGE/'natives').glob(f'skiko-awt-runtime-{osname}-{arch}-*.jar')
    name = f'libskiko-macos-{arch}.dylib' if osname=='macos' else f'skiko-windows-{arch}.dll'
    with zipfile.ZipFile(jar) as z:
        raw=z.read(name)
        if hashlib.sha256(raw).hexdigest()!=z.read(name+'.sha256').decode().strip(): raise ValueError('Skiko digest mismatch')
        (target/name).write_bytes(raw)
        (target/(name+'.sha256')).write_bytes(z.read(name+'.sha256'))
        if 'icudtl.dat' in z.namelist(): (target/'icudtl.dat').write_bytes(z.read('icudtl.dat'))
    return target/name

def check_pe(path, arch):
    with path.open('rb') as f:
        assert f.read(2)==b'MZ',path
        f.seek(60); f.seek(struct.unpack('<I',f.read(4))[0]); assert f.read(4)==b'PE\0\0',path
        assert struct.unpack('<H',f.read(2))[0]==dict(x64=0x8664,arm64=0xaa64,x86=0x14c)[arch],path

def stage_windows():
    base = reset(TEMP/'windows')
    src=ROOT/'packaging/windows'
    shutil.copyfile(ASSETS/'app_icon.ico',base/'app_icon.ico')
    copy_libs(base/'lib')
    shutil.copyfile(src/'launcher.rc', base/'launcher.rc')
    run('llvm-rc','/no-preprocess','/FO','launcher.res','launcher.rc',cwd=base)
    for arch in ('x64','arm64'):
        dest=base/arch
        dest.mkdir()
        runtime=jdk('windows',arch)
        shutil.copytree(runtime,dest/'runtime')
        graphics=native(dest/'native','windows',arch)
        cpu={'arm64':'aarch64','x64':'x86_64'}[arch]
        run('clang',f'--target={cpu}-pc-windows-msvc','-Os','-c','-ffreestanding','-fno-stack-protector',src/'launcher.c','-o','launcher.obj',cwd=dest)
        for mod, symbols in dict(kernel32='GetModuleFileNameW SetCurrentDirectoryW CreateProcessW CloseHandle ExitProcess',user32='MessageBoxW').items():
            (dest/(mod+'.def')).write_text('LIBRARY '+mod+'.dll\nEXPORTS\n'+'\n'.join(symbols.split())+'\n')
            run('llvm-dlltool','-m','i386:x86-64' if arch=='x64' else 'arm64','-d',mod+'.def','-l',mod+'.lib',cwd=dest)
        run('lld-link','/nodefaultlib','/entry:launch','/subsystem:windows,10.00','/machine:'+arch,'/out:BotConstructor.exe','/dynamicbase','/nxcompat','launcher.obj','../launcher.res','kernel32.lib','user32.lib',cwd=dest)
        for f in (graphics, dest/'runtime/bin/javaw.exe',dest/'runtime/bin/server/jvm.dll',dest/'BotConstructor.exe'):
            check_pe(f,arch)
        print('PE verified', arch, flush=True)
    return base

def windows(names):
    base=stage_windows()
    for name in names:
        result=OUT/'Windows'/f'BotConstructor-Windows-{name}-Setup.exe'
        result.parent.mkdir(parents=True, exist_ok=True)
        run('makensis','-V2','-DARCH='+name,'-DSTAGE='+str(base),'-DOUTFILE='+str(result),ROOT/'packaging/windows/installer.nsi')
        check_pe(result,'x86') # NSIS bootstrap selects a native ARM64 or x64 launcher and JRE.
        print(result, flush=True)

def mac_runtimes(arches):
    runtimes={}
    modules='java.base,java.desktop,java.instrument,java.logging,java.management,java.naming,java.net.http,java.prefs,java.sql,java.xml,jdk.accessibility,jdk.charsets,jdk.crypto.ec,jdk.localedata,jdk.unsupported,jdk.zipfs'
    for arch in sorted(arches):
        src=jdk('mac',arch)
        target=TEMP/'runtime'/arch
        settings=modules+'-'+TEMURIN['mac',arch][1]
        if not (target/'recipe').exists() or (target/'recipe').read_text()!=settings:
            reset(target)
            run(src/'bin/jlink','--add-modules',modules,'--no-header-files','--no-man-pages','--strip-debug','--compress=2','--output',target/'home')
            (target/'recipe').write_text(settings)
        runtimes[arch]=target/'home'
    return runtimes

def make_app(name,runtimes):
    folder=reset(TEMP/'macos'/name)
    bundle=folder/'BotConstructor.app'
    contents=bundle/'Contents'
    resources=contents/'Resources'
    exe=contents/'MacOS/BotConstructor'
    exe.parent.mkdir(parents=True)
    copy_libs(resources/'lib')
    shutil.copyfile(ASSETS/'AppIcon.icns',resources/'AppIcon.icns')
    plist=dict(CFBundleExecutable='BotConstructor', CFBundleIdentifier=BUNDLE, CFBundleIconFile='AppIcon.icns',CFBundleDisplayName='BotConstructor',CFBundleName='BotConstructor', CFBundlePackageType='APPL',CFBundleVersion=VERSION, CFBundleShortVersionString=VERSION, CFBundleInfoDictionaryVersion='6.0', LSMinimumSystemVersion='11.0',NSHighResolutionCapable=True, NSPrincipalClass='NSApplication',NSHumanReadableCopyright='BotConstructor Contributors')
    (contents/'Info.plist').write_bytes(plistlib.dumps(plist))
    slices=[]
    for target in ARCHS[name]:
        cpu=ARCH[target]
        slices.extend(['-arch',cpu])
        runtime=resources/('runtime-'+target)
        shutil.copytree(runtimes[target],runtime,symlinks=True)
        skia=native(resources/'native','macos',target)
        for f in [runtime/'bin/java', runtime/'lib/server/libjvm.dylib', skia]: run('lipo',f,'-verify_arch',cpu)
        for f in sorted(runtime.rglob('*'))+[skia]:
            if f.is_symlink() or not f.is_file(): continue
            if f.suffix=='.dylib' or (f.stat().st_mode & 0o111):
                with f.open('rb') as data: magic=data.read(4)
                if magic in [b'\xcf\xfa\xed\xfe',b'\xca\xfe\xba\xbe',b'\xca\xfe\xba\xbf']:
                    run('codesign','-f','-s','-','--timestamp=none', f,stderr=sp.DEVNULL)
        skia.with_name(skia.name+'.sha256').write_text(sha(skia))
    run('/usr/bin/clang','-Os','-mmacosx-version-min=11.0',*slices, ROOT/'packaging/macos/launcher.c','-framework','CoreFoundation','-o',exe)
    run('lipo',exe,'-verify_arch',*[ARCH[t] for t in ARCHS[name]])
    run('codesign','-f','-s','-','--timestamp=none',bundle)
    run('codesign','--verify','--deep','--strict',bundle)
    print(bundle,flush=True)
    return bundle

def macos(names,apps_only):
    runtimes=mac_runtimes({a for n in names for a in ARCHS[n]})
    for name in names:
        app=make_app(name,runtimes)
        if apps_only: continue
        prefix=OUT/'macOS'/('BotConstructor-macOS-'+name)
        prefix.parent.mkdir(exist_ok=True,parents=True)
        if name=='Universal':
            result=prefix.with_suffix('.dmg')
            (app.parent/'Applications').symlink_to('/Applications')
            run('hdiutil','create','-ov','-format','UDZO','-fs','HFS+','-volname','BotConstructor 1.2','-srcfolder',app.parent,result)
            run('hdiutil','verify',result,stdout=sp.DEVNULL)
            (app.parent/'Applications').unlink()
        result=prefix.with_suffix('.pkg')
        # Replace a previous app as a whole. Merging would keep obsolete versioned dependency jars.
        comp=TEMP/'macos'/f'{name}.plist'
        comp.write_bytes(plistlib.dumps([dict(RootRelativeBundlePath='BotConstructor.app',BundleIsRelocatable=False,BundleHasStrictIdentifier=True,BundleIsVersionChecked=True,BundleOverwriteAction='upgrade')]))
        payload=TEMP/'macos'/f'payload-{name}.pkg'
        run('pkgbuild','--root',app.parent,'--install-location','/Applications','--component-plist',comp,'--identifier',BUNDLE,'--version',VERSION,'--ownership','recommended',payload)
        requirements=TEMP/'macos'/f'{name}-requirements.plist'
        requirements.write_bytes(plistlib.dumps(dict(arch=[ARCH[t] for t in ARCHS[name]],os=['11.0'])))
        run('productbuild','--product',requirements,'--package',payload,result)
        print(result,flush=True)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('platform', choices=['macos','windows','all'])
    parser.add_argument('--arch',choices=ARCHS)
    parser.add_argument('--apps-only',action='store_true')
    args=parser.parse_args()
    names=[args.arch] if args.arch else list(ARCHS)
    if args.platform in ['windows','all']: windows(names)
    if args.platform in ['macos','all']: macos(names,args.apps_only)
