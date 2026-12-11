#!/usr/bin/env python3
"""Inject classes.dex into an APK produced by aapt2 link (idempotently).

Rewrites the APK instead of appending: a plain append would duplicate the
classes.dex entry if run twice. All entries except classes.dex are copied to a
temporary file, a single classes.dex is appended, then the original is replaced.
"""
import os
import sys
import tempfile
import zipfile

apk, dex = sys.argv[1], sys.argv[2]
fd, tmp = tempfile.mkstemp(dir=os.path.dirname(os.path.abspath(apk)),
                           suffix=".apk.tmp")
os.close(fd)
try:
    with zipfile.ZipFile(apk) as src, \
            zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as dst:
        for info in src.infolist():
            if info.filename == "classes.dex":
                continue
            dst.writestr(info, src.read(info.filename))
        dst.write(dex, "classes.dex")
    os.replace(tmp, apk)
finally:
    if os.path.exists(tmp):
        os.remove(tmp)
print("injected", dex, "->", apk)
