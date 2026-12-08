"""Export the hanger heads and inventory assemblies with the roof collectors' pixel atlas."""
import json
import math

import numpy as np

from make_roof_collectors import ASSETS, Mesh


def jaw():
    # The one-pixel running wire passes between the cheeks, under the cap.
    clip = Mesh()
    clip.box((6.5, 5, 6), (7.5, 7, 10), "bronze")
    clip.box((8.5, 5, 6), (9.5, 7, 10), "bronze")
    clip.box((7.5, 5.5, 6), (8.5, 7.5, 10), "bronze")
    return clip


def single_wire():
    channel, arm, shoe, strap = (Mesh() for _ in range(4))
    # Match the targetable two-pixel box section, including its top attachment face.
    channel.box((5, 14, 7), (21, 16, 9), "casting", top="steel")
    channel.box((21, 14, 7), (23, 16, 9), "casting", top="steel")
    arm.attach(jaw(), (0, 0, 0))

    # A rigid steady arm at 22.5 degrees. Rotate the finished part to retain square texels.
    link = Mesh()
    link.box((0, -.5, -.5), (3, .5, .5), "bronze")
    link.box((3, -1, -1), (8, 1, 1), "oxide")
    link.box((8, -.5, -.5), (14, .5, .5), "graphite")
    for x in (8, 10, 12):
        link.box((x, -1.5, -1.5), (x + 1, 1.5, 1.5), "china")
    link.box((14, -1, -1), (15, 1, 1), "steel")
    angle = math.pi / 8
    c, s = math.cos(angle), math.sin(angle)
    arm.attach(link, (8, 5.75, 8), np.array([[c,-s,0],[s,c,0],[0,0,1]]))
    for z in (6, 9):
        arm.box((21, 11, z), (23, 14, z + 1), "oxide")
    arm.box((21, 11, 7), (23, 12, 9), "bronze")
    arm.box((21.5, 11, 5), (22.5, 12, 6), "steel")
    arm.box((21.5, 11, 10), (22.5, 12, 11), "steel")

    # The shoe is in the block's placement frame. Its post is independent of the arm yaw.
    shoe.box((2, 7, 11), (10, 8, 14), "casting", top="steel")
    shoe.box((3, 8, 11), (6, 10, 14), "china")
    shoe.box((3, 10, 11), (6, 12, 14), "terminal")
    strap.box((7, 8, 11.5), (9, 14, 13.5), "casting")
    strap.box((7, 14, 9), (9, 16, 13), "steel")
    return {"channel":channel, "arm":arm, "shoe":shoe, "strap":strap}


def twin_wire():
    channel, shoe, strap = (Mesh() for _ in range(3))
    # The installed spreader and shoe strap are fitted to the actual track by HangerFrame.
    channel.box((-1, 14, 7), (15, 16, 9), "steel")
    channel.box((15, 14, 7), (17, 16, 9), "steel")
    drop = jaw()
    drop.box((7, 7, 7), (9, 13, 9), "china")
    for y in (8, 10):
        drop.box((6, y, 6), (10, y + 1, 10), "china")
    drop.box((6.5, 12, 6.5), (9.5, 13, 9.5), "china")
    drop.box((6.5, 13, 6.5), (9.5, 14, 9.5), "oxide")
    drop.box((7, 14, 7), (9, 15, 9), "casting")
    left, right = Mesh(), Mesh()
    left.attach(drop, (-8, 0, 0))
    right.attach(drop, (8, 0, 0))

    shoe.box((2, 5, 2), (14, 6, 14), "rim")
    shoe.box((3, 6, 3), (13, 9, 13), "casting")
    for z in (2, 13):
        shoe.box((6, 7, z), (10, 8, z + 1), "steel")
        for x in (4, 11):
            shoe.box((x, 7, z), (x + 1, 8, z + 1), "bronze")
    shoe.box((2, 9, 2), (14, 10, 14), "rim", top="cover")
    for x in (3, 10):
        shoe.box((x, 10, 11), (x + 3, 12, 14), "terminal")
    shoe.box((7, 10, 10), (9, 11, 12), "lamp")
    strap.box((6.5, 10, 6.5), (9.5, 11, 9.5), "steel")
    strap.box((7, 11, 7), (9, 14, 9), "casting")
    return {"channel":channel, "drop_left":left, "drop_right":right, "shoe":shoe, "strap":strap}


def export(mesh_name, groups, descriptors):
    Mesh.save_groups(mesh_name, groups)
    for path, visible in descriptors.items():
        descriptor = {
            "parent":"minecraft:block/block", "loader":"neoforge:obj",
            "model":"powerdock:models/block/" + mesh_name + ".obj",
            "flip_v":True, "automatic_culling":False,
            "textures":{"particle":"powerdock:block/steel", "lamp":"powerdock:block/indicator_off"},
            "visibility":{group:False for group in groups if group not in visible},
        }
        if path.startswith("item/"):
            # Center the offset steady arm inside the GUI slot.
            single = "single_wire" in path
            descriptor["display"] = {"gui":{"rotation":[22, 145, 0], "translation":[1.75 if single else 0, -2.4 if single else -1.45, 0],
                                            "scale":[.67 if single else .78] * 3}}
        (ASSETS / "models" / (path + ".json")).write_text(json.dumps(descriptor, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    single = single_wire()
    export("single_wire_hardware", single, {
        "block/single_wire_hanger":("shoe",), "block/single_wire_arm":("channel","arm"),
        "block/single_wire_arm_legacy":("arm",), "item/single_wire_hanger":single,
    })
    twin = twin_wire()
    export("twin_wire_hardware", twin, {
        "block/catenary_hanger":("shoe",), "block/twin_wire_drop":("drop_left",), "item/catenary_hanger":twin,
    })
