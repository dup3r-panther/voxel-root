import os
import shutil
import sys
import zipfile

ZIP = sys.argv[1]
ROOT = sys.argv[2]
FINAL = sys.argv[3]
DEST = '/home/void01x/'

for d in (FINAL, os.path.join(DEST, ROOT)):
    if os.path.lexists(d):
        shutil.rmtree(d, ignore_errors=True)

zf = zipfile.ZipFile(ZIP)
n_sym = 0
n_file = 0
for info in zf.infolist():
    mode = info.external_attr >> 16
    path = os.path.join(DEST, info.filename)
    if info.filename.endswith('/'):
        os.makedirs(path, exist_ok=True)
        continue
    if mode & 0o170000 == 0o120000:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        target = zf.read(info).decode('utf-8')
        if os.path.lexists(path):
            os.remove(path)
        os.symlink(target, path)
        n_sym += 1
    else:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        zf.extract(info, DEST)
        if mode & 0o7777:
            os.chmod(path, mode & 0o7777)
        n_file += 1
print('symlinks', n_sym, 'files', n_file)
os.rename(os.path.join(DEST, ROOT), FINAL)
print('NDK_READY', FINAL)
