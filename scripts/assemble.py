import os,zipfile,hashlib
from pathlib import Path
build=Path('build')
runtime=Path(os.environ.get('PALMA_RUNTIME_ZIP','build/nodejs-mobile-android-lite-24.22.1-0.zip'))
assert hashlib.sha256(runtime.read_bytes()).hexdigest()=='87ac319660b9dbff1c3a878d5dec2e15560a42f04d7660c8ddaf87c24627ac82'
with zipfile.ZipFile(build/'base.apk') as base,zipfile.ZipFile(runtime) as engine,zipfile.ZipFile(build/'unaligned.apk','w',compression=zipfile.ZIP_DEFLATED,compresslevel=5) as apk:
    for f in base.infolist():apk.writestr(f,base.read(f))
    for f in sorted((build/'dex').glob('*.dex')):apk.write(f,f.name)
    for f in sorted((build/'assets').rglob('*')):
        if f.is_file():apk.write(f,f.relative_to(build).as_posix())
    apk.write(build/'bridge/NOTICE','assets/licenses/NDK.txt')
    for abi in ['arm64-v8a','armeabi-v7a','x86_64']:
        apk.writestr('lib/'+abi+'/libnode.so',engine.read('bin/'+abi+'/libnode.so'))
        for name in ('libpalma-runtime.so','libc++_shared.so'):
            apk.write(build/'bridge'/abi/name,'lib/'+abi+'/'+name)
