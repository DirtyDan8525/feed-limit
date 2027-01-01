"""Turn the stand-in attribute in res/xml/feed_service.xml into android:canTakeScreenshot."""
import shutil, struct, sys, zipfile
apk, name = sys.argv[1], 'res/xml/feed_service.xml'
old_id, new_id = 0x010103d8, 0x0101060f
src = zipfile.ZipFile(apk)
data = bytearray(src.read(name))
pool = struct.unpack_from('<I', data, 12)[0]          # string pool chunk follows the 8-byte file header
at = 8 + pool
kind, head, size = struct.unpack_from('<HHI', data, at)
assert kind == 0x0180, 'resource map not found'
ids = list(struct.unpack_from('<%dI' % ((size - head) // 4), data, at + head))
assert ids.count(old_id) == 1 and max(ids) == old_id, ids  # Android expects IDs in order, so it must be last
struct.pack_into('<I', data, at + head + 4 * ids.index(old_id), new_id)
with zipfile.ZipFile(apk + '.tmp', 'w') as dst:
    for i in src.infolist():
        dst.writestr(i, bytes(data) if i.filename == name else src.read(i.filename), i.compress_type)
shutil.move(apk + '.tmp', apk)
