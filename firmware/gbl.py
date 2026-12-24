"""Pack an application image as an unsigned, unencrypted GBL v3 file for the
Echo Plus 2's EFR32 radio (Gecko Bootloader v1.0.0), in the same tag layout
as the stock radio image: header, application info, program data, end with a
CRC32 of everything before the CRC.

    python3 gbl.py APP.bin OUT.gbl [--address 0]
"""
import argparse
import struct
import zlib
from pathlib import Path

TAG_HEADER = 0x03A617EB
TAG_APP_INFO = 0xF40A0AF4
TAG_PROG = 0xFD0303FD
TAG_END = 0xFC0404FC
GBL_VERSION = 0x03000000
APP_PROPERTIES_MAGIC = bytes([0x13, 0xB7, 0x79, 0xFA, 0xC9, 0x25, 0xDD, 0xB7,
                              0xAD, 0xF3, 0xCF, 0xE0, 0xF1, 0xB6, 0x14, 0xB8])


def _tag(tag: int, body: bytes) -> bytes:
    return struct.pack("<II", tag, len(body)) + body


def build(segments, app_info: bytes) -> bytes:
    """segments: [(flash address, data)]; app_info: the 28-byte ApplicationData_t."""
    if len(app_info) != 28:
        raise ValueError("app_info must be 28 bytes")
    out = _tag(TAG_HEADER, struct.pack("<II", GBL_VERSION, 0))
    out += _tag(TAG_APP_INFO, app_info)
    for address, data in segments:
        out += _tag(TAG_PROG, struct.pack("<I", address) + data)
    out += struct.pack("<II", TAG_END, 4)
    return out + struct.pack("<I", zlib.crc32(out))


def parse(image: bytes) -> list:
    """[(tag, body)], checking the end tag's CRC."""
    tags, offset = [], 0
    while offset + 8 <= len(image):
        tag, length = struct.unpack_from("<II", image, offset)
        body = image[offset + 8:offset + 8 + length]
        if len(body) != length:
            raise ValueError("truncated tag")
        tags.append((tag, body))
        if tag == TAG_END:
            if struct.unpack("<I", body)[0] != zlib.crc32(image[:offset + 8]):
                raise ValueError("GBL CRC mismatch")
            if offset + 8 + length != len(image):
                raise ValueError("data after the end tag")
            return tags
        offset += 8 + length
    raise ValueError("no end tag")


def app_info_from_image(flash: bytes) -> bytes:
    """The ApplicationData_t inside the image's ApplicationProperties_t."""
    at = flash.find(APP_PROPERTIES_MAGIC)
    if at < 0 or flash.find(APP_PROPERTIES_MAGIC, at + 1) >= 0:
        raise ValueError("need exactly one application properties struct")
    start = at + 16 + 12  # magic, structVersion, signatureType, signatureLocation
    return flash[start:start + 28]


# NVM3 area of the lidar router build (EFR32MG12, 1 MB flash, 36 KB NVM3).
NVM3_START = 0xF7000
NVM3_END = 0x100000


def segments(flash: bytes, address: int, wipe_nvm: bool = False) -> list:
    """The app at its address, plus 0xFF over NVM3 if wipe_nvm. Wiping NVM3
    clears the stored network (and any NVM data another firmware left), so the
    router joins afresh: the bootloader writes any address the image names."""
    result = [(address, flash)]
    if wipe_nvm:
        if address + len(flash) > NVM3_START:
            raise ValueError("app reaches into the NVM3 area")
        result.append((NVM3_START, b"\xff" * (NVM3_END - NVM3_START)))
    return result


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("app", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--address", type=lambda v: int(v, 0), default=0)
    parser.add_argument("--wipe-nvm", action="store_true",
                        help="also blank NVM3 so the router forgets its network and joins afresh")
    args = parser.parse_args()
    flash = args.app.read_bytes()
    image = build(segments(flash, args.address, args.wipe_nvm),
                  app_info=app_info_from_image(flash))
    parse(image)
    args.output.write_bytes(image)
    print(f"GBL {args.output} bytes={len(image)} app_bytes={len(flash)}")


if __name__ == "__main__":
    main()
