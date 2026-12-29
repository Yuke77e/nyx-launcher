"""The unit's own volume popup, invisible: same code and resource table as the vendor's QF_Framework, only what it draws is empty.
It stays where it is and still takes the touches; Nyx draws the bar under it (OverVolume.java).
Usage: python3 -I clear.py <QF_Framework.apk> <compiled res apk (aapt2 link of res/)> <out.apk, to be aligned>"""
import io, struct, sys, zipfile
from PIL import Image
src, comp, out = sys.argv[1:4]
zi, zc = zipfile.ZipFile(src), zipfile.ZipFile(comp)
def empty(name):
    im = Image.open(io.BytesIO(zi.read(name))); b = io.BytesIO(); Image.new("RGBA", im.size, (0, 0, 0, 0)).save(b, "PNG"); return b.getvalue()
new = {"res/drawable/" + n: zc.read("res/drawable/" + n) for n in ("volume_bg.xml", "volume_seekbar.xml", "volume_thumb.xml")}
for n in ("ic_volume_media", "ic_volume_media_mute", "icon_bluetooth"): new["res/drawable-mdpi-v4/%s.png" % n] = empty("res/drawable-mdpi-v4/%s.png" % n)
lay = zi.read("res/layout/volume_layout.xml"); white, none = struct.pack("<I", 0x0106000b), struct.pack("<I", 0x0106000d)
assert lay.count(white) == 1
new["res/layout/volume_layout.xml"] = lay.replace(white, none)      # the figure: @android:color/white -> transparent
zo = zipfile.ZipFile(out, "w"); done = set()
for info in zi.infolist():
    if info.filename.startswith("META-INF/"): continue
    data = new.get(info.filename)
    if data is None: data = zi.read(info.filename)
    else: done.add(info.filename)
    ni = zipfile.ZipInfo(info.filename, date_time=(2000, 1, 1, 0, 0, 0)); ni.compress_type = info.compress_type; ni.external_attr = info.external_attr
    zo.writestr(ni, data)
zo.close(); assert done == set(new), set(new) - done; print("ok", len(new))
