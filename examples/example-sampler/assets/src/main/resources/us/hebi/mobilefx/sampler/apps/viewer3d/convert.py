"""Converts an .obj file and its .mtl file into the .mesh format of the viewer, which
stores the colors and triangles of each material.

Layout, little-endian: b"MESH", u32 version (1), u32 material count. Each material then has a u8 name length and
the UTF-8 name, f32 diffuse rgb, f32 specular rgb, f32 specular power, u32 point count, u32 triangle count,
f32 xyz per point, f32 xyz normal per point, and u16 point indices per triangle. Points keep the frame and the
units of the .obj file (z up, meters).
"""
import pathlib
import struct
import sys


def read_mtl(path):
    materials = {}
    current = None
    for line in path.read_text().splitlines():
        parts = line.split()
        if not parts:
            continue
        if parts[0] == "newmtl":
            current = materials.setdefault(parts[1], {"Kd": (1, 1, 1), "Ks": (0, 0, 0), "Ns": 32})
        elif parts[0] in ("Kd", "Ks"):
            current[parts[0]] = tuple(float(v) for v in parts[1:4])
        elif parts[0] == "Ns":
            current["Ns"] = float(parts[1])
    return materials


def read_obj(path):
    points, normals, groups = [], [], {}
    faces = None
    for line in path.read_text().splitlines():
        parts = line.split()
        if not parts:
            continue
        if parts[0] == "v":
            points.append(tuple(float(v) for v in parts[1:4]))
        elif parts[0] == "vn":
            normals.append(tuple(float(v) for v in parts[1:4]))
        elif parts[0] == "usemtl":
            faces = groups.setdefault(parts[1], [])
        elif parts[0] == "f":
            corners = []
            for corner in parts[1:]:
                fields = corner.split("/")
                if len(fields) < 3 or not fields[2]:
                    sys.exit("every face corner needs a normal: " + line)
                corners.append((int(fields[0]) - 1, int(fields[2]) - 1))
            for i in range(1, len(corners) - 1):
                faces.append((corners[0], corners[i], corners[i + 1]))
    return points, normals, groups


def write_mesh(out, materials, points, normals, groups):
    data = bytearray(b"MESH" + struct.pack("<II", 1, len(groups)))
    triangles = 0
    for name, faces in groups.items():
        material = materials[name]
        index = {}
        for face in faces:
            for corner in face:
                index.setdefault(corner, len(index))
        if len(index) > 0xFFFF:
            sys.exit(name + " has more points than u16 indices reach")
        encoded = name.encode("utf-8")
        data += struct.pack("<B", len(encoded)) + encoded
        data += struct.pack("<7f", *material["Kd"], *material["Ks"], material["Ns"])
        data += struct.pack("<II", len(index), len(faces))
        for p, _ in index:
            data += struct.pack("<3f", *points[p])
        for _, n in index:
            data += struct.pack("<3f", *normals[n])
        for face in faces:
            data += struct.pack("<3H", *(index[corner] for corner in face))
        triangles += len(faces)
        print(f"{name}: {len(index)} points, {len(faces)} triangles")
    out.write_bytes(bytes(data))
    print(f"{out.name}: {len(groups)} materials, {triangles} triangles, {len(data)} bytes")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("usage: convert.py <model.obj> <out.mesh>")
    obj = pathlib.Path(sys.argv[1])
    mtl = obj.with_suffix(".mtl")
    write_mesh(pathlib.Path(sys.argv[2]), read_mtl(mtl), *read_obj(obj))
