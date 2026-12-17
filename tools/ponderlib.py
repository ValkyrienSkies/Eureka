"""Ponder helpers: writes structure .nbt files for scenes.

Scene texts live only in the lang file (en_us.json), as <mod>.ponder.<scene>.header and .text_1, .text_2, ...
(Ponder numbers the .text("") calls of a scene in order). The scene code names each key in a comment.
"""
import gzip
import json
import os
import struct

DATA_VERSION = 3465  # 1.20.1

FLOOR_A = "minecraft:white_concrete"
FLOOR_B = "minecraft:light_gray_concrete"


# region NBT writer
TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


class Int(int):
    pass


def _name(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _tag_id(v):
    if isinstance(v, dict):
        return TAG_COMPOUND
    if isinstance(v, list):
        return TAG_LIST
    if isinstance(v, str):
        return TAG_STRING
    if isinstance(v, int):
        return TAG_INT
    raise TypeError(type(v))


def _payload(v):
    t = _tag_id(v)
    if t == TAG_INT:
        return struct.pack(">i", v)
    if t == TAG_STRING:
        return _name(v)
    if t == TAG_LIST:
        inner = _tag_id(v[0]) if v else TAG_END
        return struct.pack(">bi", inner, len(v)) + b"".join(_payload(x) for x in v)
    out = b""
    for k, x in v.items():
        out += struct.pack(">b", _tag_id(x)) + _name(k) + _payload(x)
    return out + struct.pack(">b", TAG_END)


def write_nbt(path, root):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = struct.pack(">b", TAG_COMPOUND) + _name("") + _payload(root)
    with open(path, "wb") as f:
        # mtime=0 so regenerating doesn't change the file
        with gzip.GzipFile(fileobj=f, mode="wb", mtime=0) as g:
            g.write(data)
# endregion


class Structure:
    """A Ponder scene structure. y=0 is the base plate (a checkerboard floor), build from y=1."""

    def __init__(self, size_x=5, size_y=4, size_z=5, floor=True):
        self.size = (size_x, size_y, size_z)
        self.blocks = {}
        self.block_entities = {}
        if floor:
            for x in range(size_x):
                for z in range(size_z):
                    self.set(x, 0, z, FLOOR_A if (x + z) % 2 == 0 else FLOOR_B)

    def set(self, x, y, z, block, nbt=None, **props):
        """nbt: block entity data (a dict of str / int / list / dict), or None"""
        self.blocks[(x, y, z)] = (block, tuple(sorted((k, str(v).lower()) for k, v in props.items())))
        if nbt is None:
            self.block_entities.pop((x, y, z), None)
        else:
            self.block_entities[(x, y, z)] = nbt
        return self

    def fill(self, x1, y1, z1, x2, y2, z2, block, **props):
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.set(x, y, z, block, **props)
        return self

    def save(self, path):
        palette = []
        index = {}
        blocks = []
        for pos, state in sorted(self.blocks.items(), key=lambda e: (e[0][1], e[0][2], e[0][0])):
            if state not in index:
                index[state] = len(palette)
                name, props = state
                entry = {"Name": name}
                if props:
                    entry["Properties"] = dict(props)
                palette.append(entry)
            block = {"pos": list(pos), "state": index[state]}
            if pos in self.block_entities:
                block["nbt"] = self.block_entities[pos]
            blocks.append(block)
        write_nbt(path, {
            "DataVersion": DATA_VERSION,
            "size": list(self.size),
            "palette": palette,
            "blocks": blocks,
            "entities": [],
        })


def ponder_lang(mod_id, lang_path):
    """The Ponder entries already in the lang file: they are written by hand there, the scene code only has keys."""
    if not os.path.exists(lang_path):
        return {}
    with open(lang_path, encoding="utf-8") as f:
        lang = json.load(f)
    return {k: v for k, v in lang.items() if k.startswith(f"{mod_id}.ponder.")}
