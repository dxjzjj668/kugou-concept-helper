"""Build a real .ncm file (matching NetEase's on-disk layout) for decoder tests.

Layout, as consumed by NcmDecryptor.readHeaderAndBuildState:
    "CTENFDAM"          8 bytes magic
    2 bytes             gap
    u32 LE  keyLen      AES(ECB/noPad) blob, xor 0x64, key = "hzHRAmso5kInbaxW"
    u32 LE  metaLen     base64 metadata, xor 0x63, AES key = "#14ljk_!\\]&0U<'("
    ...metaLen bytes
    5 bytes             gap
    u32 LE  coverFrame  total cover frame length
    u32 LE  coverLen    actual image bytes
    coverLen bytes      cover image
    (coverFrame - coverLen) padding
    rest                audio stream xor'd with the RC4-like keybox

The keybox is built from a 17-byte-prefixed key material, exactly like the
reference implementation: AES-decrypt yields [17 arbitrary bytes][real key].
"""
import struct
import sys

from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

CORE_KEY = b"hzHRAmso5kInbaxW"
META_KEY = b"#14ljk_!\\]&0U<'("

# 16-byte MP3 frame header-ish prefix so the decoder reports ".mp3".
MP3_MAGIC = b"ID3\x04\x00\x00\x00\x00\x00\x00"


def aes_encrypt(key: bytes, data: bytes) -> bytes:
    pad = 16 - (len(data) % 16)
    data = data + bytes([pad]) * pad
    encryptor = Cipher(algorithms.AES(key), modes.ECB()).encryptor()
    return encryptor.update(data) + encryptor.finalize()


def aes_decrypt_nopad(key: bytes, data: bytes) -> bytes:
    decryptor = Cipher(algorithms.AES(key), modes.ECB()).decryptor()
    return decryptor.update(data) + decryptor.finalize()


def build_keybox(key: bytes) -> bytearray:
    box = bytearray(range(256))
    last = 0
    offset = 0
    for i in range(256):
        swap = box[i]
        c = (swap + last + key[offset]) & 0xFF
        offset += 1
        if offset >= len(key):
            offset = 0
        box[i] = box[c]
        box[c] = swap
        last = c
    return box


def decrypt_audio(data: bytes, box: bytearray) -> bytes:
    out = bytearray(data)
    for i in range(len(out)):
        j = (i + 1) & 0xFF
        k = box[(box[j] + box[(box[j] + j) & 0xFF]) & 0xFF]
        out[i] ^= k
    return bytes(out)


def build_ncm(audio: bytes, meta_json: str, cover: bytes, rc4_key: bytes) -> bytes:
    # Real key travels inside a 17-byte prefix, then AES-ECB encrypted.
    inner = b"\x00" * 16 + b"\x00" + rc4_key
    key_blob = aes_encrypt(CORE_KEY, inner)
    key_blob = bytes(b ^ 0x64 for b in key_blob)

    # Metadata frame: 22-byte marker, then base64 of AES(json). The decoder
    # strips the 22 bytes, base64-decodes, AES-decrypts, and drops a "music:" prefix.
    import base64

    meta_plain = ("music:" + meta_json).encode("utf-8")
    meta_cipher = aes_encrypt(META_KEY, meta_plain)
    meta_raw = b"163 key(Don't modify):" + base64.b64encode(meta_cipher)
    meta_enc = bytes(b ^ 0x63 for b in meta_raw)

    box = build_keybox(rc4_key)
    encrypted_audio = decrypt_audio(audio, box)

    out = bytearray()
    out += b"CTENFDAM"
    out += b"\x01\x70"
    out += struct.pack("<I", len(key_blob)) + key_blob
    out += struct.pack("<I", len(meta_enc)) + meta_enc
    out += b"\x00" * 5
    out += struct.pack("<I", len(cover) + 5)
    out += struct.pack("<I", len(cover))
    out += cover
    out += b"\x00" * 5
    out += encrypted_audio
    return bytes(out)


def main() -> int:
    out_path = sys.argv[1]
    # 300 KB of deterministic "audio" — content only needs to round-trip.
    audio = MP3_MAGIC + bytes((i * 7 + 11) & 0xFF for i in range(300_000)) + b"TAIL"
    meta_json = (
        '{"musicName":"测试歌曲","artist":[["测试歌手",1]],'
        '"album":"测试专辑","format":"mp3","bitrate":320000}'
    )
    # 1x1 PNG as cover art.
    cover = bytes.fromhex(
        "89504e470d0a1a0a0000000d494844520000000100000001080600000"
        "01f15c4890000000d4944415478da63f8ffff3f0005fe02fea5f6d0a1"
        "0000000049454e44ae426082")
    ncm = build_ncm(audio, meta_json, cover, b"12345678901234567890123456789012")
    with open(out_path, "wb") as handle:
        handle.write(ncm)
    with open(out_path + ".expected", "wb") as handle:
        handle.write(audio)
    print(f"wrote {out_path} ({len(ncm)} bytes)")
    print(f"expected plaintext {len(audio)} bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
