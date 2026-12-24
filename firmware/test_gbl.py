"""Tests for gbl.py. Run: python3 -m unittest discover firmware"""
import struct
import unittest
import zlib

import gbl


class Build(unittest.TestCase):
    def test_tags_and_crc(self):
        image = gbl.build([(0, b"\x01\x02\x03\x04")], app_info=bytes(28))
        tags = gbl.parse(image)
        self.assertEqual([t for t, _ in tags],
                         [gbl.TAG_HEADER, gbl.TAG_APP_INFO, gbl.TAG_PROG, gbl.TAG_END])
        self.assertEqual(tags[2][1], b"\0\0\0\0\x01\x02\x03\x04")
        crc = struct.unpack("<I", tags[-1][1])[0]
        self.assertEqual(crc, zlib.crc32(image[:-4]))

    def test_app_info_must_be_28_bytes(self):
        with self.assertRaises(ValueError):
            gbl.build([(0, b"\0" * 4)], app_info=bytes(27))

    def test_parse_rejects_bad_crc(self):
        image = bytearray(gbl.build([(0, b"\0" * 4)], app_info=bytes(28)))
        image[-1] ^= 1
        with self.assertRaises(ValueError):
            gbl.parse(bytes(image))

    def test_app_info_from_properties(self):
        # ApplicationProperties_t: magic[16], structVersion, signatureType,
        # signatureLocation, then app {type, version, capabilities, productId[16]}.
        props = gbl.APP_PROPERTIES_MAGIC + struct.pack("<III", 0x0101, 0, 0)
        props += struct.pack("<III", 1, 0x1234, 0) + bytes(range(16))
        flash = bytes(64) + props + bytes(8)
        self.assertEqual(gbl.app_info_from_image(flash),
                         struct.pack("<III", 1, 0x1234, 0) + bytes(range(16)))


class Segments(unittest.TestCase):
    """--wipe-nvm makes the router forget its network: the image also writes
    0xFF over NVM3, so the app finds no network and runs network steering."""

    def test_app_only_by_default(self):
        self.assertEqual(gbl.segments(b"\1\2", 0), [(0, b"\1\2")])

    def test_wipe_nvm_blanks_the_nvm3_area(self):
        segs = gbl.segments(b"\1\2", 0, wipe_nvm=True)
        self.assertEqual(segs[0], (0, b"\1\2"))
        address, data = segs[1]
        self.assertEqual(address, gbl.NVM3_START)
        self.assertEqual(address + len(data), gbl.NVM3_END)
        self.assertEqual(set(data), {0xFF})

    def test_app_reaching_into_nvm3_is_refused(self):
        with self.assertRaises(ValueError):
            gbl.segments(bytes(gbl.NVM3_START + 1), 0, wipe_nvm=True)


if __name__ == "__main__":
    unittest.main()
