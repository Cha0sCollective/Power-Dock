"""Check the exported hanger assets in the same units used by the PG posts and overhead wire."""
import json

import numpy as np
from PIL import Image

from make_roof_collectors import ASSETS


def read_obj(name):
    vertices, texels, faces = [], [], []
    for line in (ASSETS / "models/block" / (name + ".obj")).read_text().splitlines():
        fields = line.split()
        if not fields:
            continue
        if fields[0] == "g":
            group = fields[1]
        elif fields[0] == "usemtl":
            material = fields[1]
        elif fields[0] == "v":
            vertices.append(np.array(fields[1:], dtype=float) * 16)
        elif fields[0] == "vt":
            texels.append(np.array(fields[1:], dtype=float))
        elif fields[0] == "f":
            assert len(fields) == 5
            indices = [tuple(map(int, pair.split("/"))) for pair in fields[1:]]
            faces.append((group, material, np.array([vertices[v-1] for v,t in indices]),
                          np.array([texels[t-1] for v,t in indices])))
    return faces


def check(single):
    name = "single_wire_hanger" if single else "catenary_hanger"
    model = ("single" if single else "twin") + "_wire_hardware"
    faces = read_obj(model)
    assert faces
    atlas = Image.open(ASSETS / "textures/block/roof_collector.png").size
    for group, material, vertices, uv in faces:
        assert material in ("paint", "terminal", "lamp")
        pixels = uv * (atlas if material == "paint" else (16,16))
        assert np.allclose(pixels, np.round(pixels), atol=1e-5)
        assert np.all((uv >= 0) & (uv <= 1))
        model_edges = np.linalg.norm(vertices - np.roll(vertices, 1, axis=0), axis=1)
        uv_edges = np.linalg.norm(pixels - np.roll(pixels, 1, axis=0), axis=1)
        assert np.allclose(model_edges, uv_edges, atol=1e-4), (model, group, material)

    groups = {g for g,_,_,_ in faces}
    use = {"item/" + name:groups, "block/" + name:{"shoe"}}
    if single:
        use.update({"block/single_wire_arm":{"arm","channel"}, "block/single_wire_arm_legacy":{"arm"}})
    else:
        use["block/twin_wire_drop"] = {"drop_left"}
    for path, wanted in use.items():
        data = json.loads((ASSETS / "models" / (path + ".json")).read_text())
        assert data["model"].endswith("/" + model + ".obj") and data["flip_v"]
        assert {g for g in groups if data["visibility"].get(g, True)} == wanted

    # PG terminal boxes in the default north-facing housing span Y10..12 and Z11..14.
    posts = np.vstack([verts for g,m,verts,_ in faces if g == "shoe" and m == "terminal"])
    expected_posts = (3,) if single else (3,10)
    assert set(posts[:,0]) == {x+dx for x in expected_posts for dx in (0,3)}
    for x in expected_posts:
        post = posts[(posts[:,0] == x) | (posts[:,0] == x+3)]
        assert np.allclose(post.min(axis=0), [x,10,11])
        assert np.allclose(post.max(axis=0), [x+3,12,14])

    # Bottoms of the copper cheeks hug the wire, with a clear one-pixel groove between them.
    contacts = [(8,"arm")] if single else [(0,"drop_left"),(16,"drop_right")]
    for x,part in contacts:
        jaws = [verts for group,_,verts,_ in faces if group == part and np.allclose(verts[:,1],5)]
        assert len(jaws) == 2
        ranges = sorted((face[:,0].min(), face[:,0].max()) for face in jaws)
        assert np.allclose(ranges, [[x-1.5,x-.5],[x+.5,x+1.5]])
        assert all(np.allclose([f[:,2].min(), f[:,2].max()], [6,10]) for f in jaws)
    print(f"{name}: {len(faces)} quads, {len(expected_posts)} PG post(s), {len(contacts)} wire groove(s)")


if __name__ == "__main__":
    check(True)
    check(False)
