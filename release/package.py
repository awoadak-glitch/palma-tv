"""Store only the public APK signing block and the central directory for a tested build."""
import base64
import hashlib
import json
from pathlib import Path
import re
import struct
import sys

root = Path(__file__).resolve().parent.parent
version = json.loads((root / "version.json").read_text(encoding="utf-8"))
receipt = root / "release" / "signature.json"

def require(condition, message):
    if not condition:
        raise ValueError(message)

def sha(data):
    return hashlib.sha256(data).hexdigest()

def offset(data):
    eocd = data.rfind(b'PK\x05\x06')
    require(eocd > 0 and eocd + 22 == len(data), "Invalid APK ZIP directory")
    return struct.unpack_from("<I", data, eocd + 16)[0]

def record(unsigned, signed, run_id, commit):
    prefix = offset(unsigned)
    require(run_id.isdigit() and re.fullmatch("[a-f0-9]{40}", commit), "Invalid workflow reference")
    require(unsigned[:prefix] == signed[:prefix], "Re-sign without v1 signatures or v4 sidecar")
    require(signed[offset(signed)-16:offset(signed)] == b'APK Sig Block 42', "Missing APK signature")
    require(0 < len(signed)-prefix < 131072, "Invalid signing block length")
    data = dict(run_id=run_id, commit=commit, version=version["version"], unsignedSha256=sha(unsigned),
                size=len(signed), sha256=sha(signed), directory=base64.b64encode(signed[prefix:]).decode("ascii"))
    receipt.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print(data["sha256"], "movieverse.apk")

def assemble(folder):
    data = json.loads(receipt.read_text(encoding="utf-8"))
    require(data["version"] == version["version"], "Unexpected release version")
    unsigned = (folder / "PALMA-TV-unsigned.apk").read_bytes()
    require(sha(unsigned) == data["unsignedSha256"], "Wrong unsigned input")
    signed = unsigned[:offset(unsigned)] + base64.b64decode(data["directory"], validate=True)
    require(sha(signed) == data["sha256"] and len(signed) == data["size"], "Release checksum mismatch")
    # Existing 1.0.0 installations and already distributed Downloader URLs use the old filename.
    for name in ("movieverse.apk","PALMA-TV.apk"):
        (folder / name).write_bytes(signed)
        (folder / (name + ".sha256")).write_text(sha(signed) + "  " + name + "\n", encoding="utf-8")
    meta = {key: version[key] for key in ("version", "versionCode", "package", "notes")}
    meta.update(size=len(signed), sha256=sha(signed))
    (folder / "palma-tv.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

if __name__ == "__main__":
    if sys.argv[1:2] == ["record"] and len(sys.argv) == 6:
        record(Path(sys.argv[2]).read_bytes(), Path(sys.argv[3]).read_bytes(), sys.argv[4], sys.argv[5])
    elif sys.argv[1:2] == ["assemble"] and len(sys.argv) == 3:
        assemble(Path(sys.argv[2]))
    else:
        sys.exit("Usage: package.py record UNSIGNED SIGNED RUN_ID COMMIT | assemble DIRECTORY")
