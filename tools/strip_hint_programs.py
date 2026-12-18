"""Copy a TrueType font without its fpgm and prep tables (standard library only).

Makes testpack-plain/assets/slashguard/font/plain.ttf from hint-canary.ttf: the same font, still with
its per-glyph program, but with no font program and no control-value program. SlashGuard neutralises its
glyph program like any other, and must *not* report the pack that ships it (the alert layer names only
fonts carrying fpgm or prep). The smoke run uses it as the false-alarm check.

Usage: python3 -I tools/strip_hint_programs.py <in.ttf> <out.ttf>
"""
import struct
import sys

DROP = {b"fpgm", b"prep"}


def checksum(data):
    data += b"\0" * (-len(data) % 4)
    return sum(struct.unpack(f">{len(data) // 4}I", data)) & 0xFFFFFFFF


def main(src, out):
    font = open(src, "rb").read()
    version, num = struct.unpack(">IH", font[:6])
    tables = []
    for i in range(num):
        tag, _, offset, length = struct.unpack(">4sIII", font[12 + 16 * i:28 + 16 * i])
        if tag not in DROP:
            tables.append((tag, font[offset:offset + length]))
    n = len(tables)
    power = 1 << (n.bit_length() - 1)
    header = struct.pack(">IHHHH", version, n, power * 16, power.bit_length() - 1, n * 16 - power * 16)
    offset = 12 + 16 * n
    directory, body = b"", b""
    for tag, data in sorted(tables):
        if tag == b"head":
            data = data[:8] + b"\0\0\0\0" + data[12:]  # checkSumAdjustment is recomputed below
        directory += struct.pack(">4sIII", tag, checksum(data), offset + len(body), len(data))
        body += data + b"\0" * (-len(data) % 4)
    result = bytearray(header + directory + body)
    head = next(i for i in range(n) if directory[16 * i:16 * i + 4] == b"head")
    head_offset = struct.unpack(">I", directory[16 * head + 8:16 * head + 12])[0]
    struct.pack_into(">I", result, head_offset + 8, (0xB1B0AFBA - checksum(bytes(result))) & 0xFFFFFFFF)
    open(out, "wb").write(bytes(result))
    print(f"wrote {out}: kept {[t.decode() for t, _ in sorted(tables)]}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
