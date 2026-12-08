"""Build the roof collector OBJs. All authored dimensions and UV distances are Minecraft pixels."""
from pathlib import Path
import json
import math
import numpy as np
from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/powerdock"
BLOCK = ASSETS / "models/block"
TEXTURES = ASSETS / "textures/block"
# Each swatch has its own four-step pixel ramp. The same swatches serve both collectors.
PALETTE = {
    "casting": ("323c3f", "485658", "536364", "687574"),
    "rim": ("455354", "687776", "798885", "92a09a"),
    "oxide": ("653d35", "945645", "b46950", "c98263"),
    "steel": ("4d595a", "738180", "8c9892", "aeb8a9"),
    "graphite": ("252b30", "353c40", "454d4f", "5a6362"),
    "bronze": ("794b37", "a16a49", "c38b5f", "dfac76"),
    "china": ("858578", "adafa0", "cecfb8", "e5e2c9"),
    "cover": ("303b3d", "4c5959", "586666", "788380"),
}

def atlas():
    image = Image.new("RGB", (64, 32))
    for i, (name, values) in enumerate(PALETTE.items()):
        dark, mid, light, edge = ["#" + v for v in values]
        tile = Image.new("RGB", (16, 16), mid)
        pen = ImageDraw.Draw(tile)
        # Broad planes, directional highlights and a few contiguous clusters survive at item scale.
        pen.rectangle((0, 0, 15, 0), fill=edge)
        pen.rectangle((0, 1, 0, 14), fill=light)
        pen.rectangle((0, 15, 15, 15), fill=dark)
        for x, y, length in [(3, 3, 3), (10, 7, 2), (1, 11, 4), (8, 13, 2)]:
            pen.line((x, y, x+length, y), fill=light)
        if name == "cover":
            pen.rectangle((2, 2, 13, 13), outline=dark)
            for x in (5, 8, 11):
                pen.line((x, 5, x, 10), fill=dark)
                pen.line((x+1, 5, x+1, 10), fill=light)
        if name in ("steel", "graphite", "oxide"):
            pen.line((1, 1, 1, 15), fill=light)
        image.paste(tile, (i%4*16, i//4*16))
    image.save(TEXTURES / "roof_collector.png")


class Mesh:
    def __init__(self):
        self.faces = []

    def box(self, lo, hi, surface, *, top=None, ends=None):
        x,y,z = lo
        X,Y,Z = hi
        assert X>x and Y>y and Z>z
        faces = [
            ([(x,y,z),(x,Y,z),(X,Y,z),(X,y,z)], surface),
            ([(X,y,Z),(X,Y,Z),(x,Y,Z),(x,y,Z)], surface),
            ([(x,y,Z),(x,Y,Z),(x,Y,z),(x,y,z)], ends or surface),
            ([(X,y,z),(X,Y,z),(X,Y,Z),(X,y,Z)], ends or surface),
            ([(x,Y,z),(x,Y,Z),(X,Y,Z),(X,Y,z)], top or surface),
            ([(x,y,Z),(x,y,z),(X,y,z),(X,y,Z)], surface),
        ]
        for face_index, (vertices, material) in enumerate(faces):
            # Place UV corners on texel boundaries, including small end faces.
            pts = np.array(vertices, dtype=float)
            height, width = (int(round(np.linalg.norm(pts[i]-pts[0]))) for i in (1,3))
            assert max(height,width) <= 16
            if material in ("terminal","lamp"):
                u,v,size_x,size_y = (0,0,16,16)
                if material == "terminal":
                    u,v = (6,13) if face_index >= 4 else (5,13)
            else:
                index = list(PALETTE).index(material)
                u,v,size_x,size_y = (index%4*16,index//4*16,64,32)
            coords = [(u,v+height),(u,v),(u+width,v),(u+width,v+height)]
            uv = [(a/size_x, 1-b/size_y) for a,b in coords]
            self.faces.append((pts,uv, material if material in ("terminal","lamp") else "paint"))

    def attach(self, other, origin, basis=None):
        basis = np.eye(3) if basis is None else basis
        self.faces.extend((vs @ basis.T + origin,uv,m) for vs,uv,m in other.faces)

    def save(self, name):
        Mesh.save_groups(name, {"hardware": self})

    @staticmethod
    def save_groups(name, groups):
        verts, texels, faces = {}, {}, []
        for group, mesh in groups.items():
            for pts, uv, material in mesh.faces:
                face = []
                for vertex, texel in zip(pts, uv):
                    key = tuple(np.round(vertex / 16, 7))
                    face.append((verts.setdefault(key, len(verts)+1), texels.setdefault(texel, len(texels)+1)))
                faces.append((group,material,face))
        lines = ["# Dimensions: 16 texels per block", "mtllib roof_collector.mtl"]
        for prefix, values in (("v",verts),("vt",texels)):
            lines.extend(prefix+" "+" ".join(f"{n:.7f}".rstrip("0").rstrip(".") or "0" for n in v) for v in values)
        old = old_group = None
        for group, mat, face in faces:
            if group != old_group:
                lines.append("g "+group)
                old_group, old = group, None
            if mat != old:
                lines.append("usemtl "+mat)
                old = mat
            lines.append("f "+" ".join(f"{v}/{t}" for v,t in face))
        (BLOCK / (name + ".obj")).write_text("\n".join(lines)+"\n", encoding="ascii")


def pedestal(trolley):
    m = Mesh()
    m.box((2,0,2),(14,1,14),"rim")
    m.box((3,1,3),(13,4,13),"casting")
    m.box((2,4,2),(14,5,14),"rim",top="cover")
    for x in (2,13):
        for z in (2,13):
            m.box((x,5,z),(x+1,6,z+1),"steel")
    for x in (3,10):
        m.box((x,5,11),(x+3,7,14),"terminal")
    m.box((7,5,11),(9,6,13),"lamp")
    pivots = [(4,5),(12,5)] if trolley else [(5,9),(11,9)]
    for x,z in pivots:
        m.box((x-1,5,z-1),(x+1,8,z+1),"china")
        m.box((x-2,6,z-2),(x+2,7,z+2),"china")
    if trolley:
        for x,z in pivots:
            m.box((x-2,8,z-2),(x+2,9,z+2),"bronze")
    else:
        m.box((4,8,8),(12,10,10),"casting",ends="bronze")
    return m


def pantograph_parts():
    lower, upper, inner, twin_inner = (Mesh() for _ in range(4))
    # A broad oxide-painted casting forks into two lighter steel arms at the knuckle.
    lower.box((-2,0,-1),(2,1,2),"oxide")
    lower.box((-3,1,-2),(3,3,2),"oxide")
    lower.box((-2,3,-1),(2,11,2),"oxide")
    lower.box((-2,11,-2),(2,13,2),"oxide")
    inner.box((-1,0,0),(1,8,1),"steel")
    upper.box((-2,-1,-1),(2,1,1),"bronze")
    for x in (-5,2):
        upper.box((x,2,-1),(x+3,13,2),"steel")
        upper.box((x-1 if x < 0 else x,-1,-2),(x+3 if x < 0 else x+4,2,2),"rim",ends="bronze")
        twin_inner.box((x+1,0,0),(x+2,8,1),"casting")
    for x in (-7,6):
        upper.box((x,0,-1),(x+1,1,1),"casting")
    split, full = Mesh(), Mesh()
    for m in (split, full):
        # Top surfaces at y=0 are the electrical contact plane. The horns step down outside it.
        m.box((-6,-4,-1),(6,-3,1),"rim",ends="bronze")
        for side in (-1,1):
            def box(a,b,y,Y,z,Z,material):
                x,X = sorted((side*a,side*b))
                m.box((x,y,z),(X,Y,Z),material)
            box(3,6,-3,-2,-1,1,"china")
            box(2,10,-2,-1,-2,2,"bronze")
            box(2,10,-1,0,-2,2,"graphite")
            box(10,12,-2,-1,-1,1,"graphite")
            box(12,13,-3,-2,-1,1,"graphite")
    split.box((-2,-2,-2),(2,-1,2),"china")
    full.box((-2,-2,-2),(2,-1,2),"bronze")
    full.box((-2,-1,-2),(2,0,2),"graphite")
    return dict(panto_lower=lower, panto_lower_slide=inner, panto_upper=upper,
                panto_upper_slide=twin_inner, panto_head=full, panto_head_split=split)


def trolley_parts():
    arm, stem, shoe = Mesh(), Mesh(), Mesh()
    arm.box((-2,-1,-2),(2,2,2),"casting",ends="bronze")
    for x in (-3,2):
        arm.box((x,0,-1),(x+1,1,1),"casting")
    arm.box((-1,2,-1),(1,14,1),"oxide")
    arm.box((-2,14,-1),(1,16,2),"bronze")
    stem.box((-.5,0,-.5),(.5,8,.5),"steel")
    shoe.box((-1,-3,-2),(1,-1,2),"bronze")
    shoe.box((-1,-1,-3),(1,0,3),"graphite")
    return dict(trolley_arm=arm,trolley_slide=stem,trolley_shoe=shoe)


def basis(up):
    y = up/np.linalg.norm(up)
    z = np.cross((1,0,0),y)
    z /= np.linalg.norm(z)
    return np.stack((np.cross(y,z),y,z),axis=1)


def member(assembly, parts, start, end, shaft, sleeve, length):
    delta = end-start
    axes = basis(delta)
    assembly.attach(parts[shaft],start,axes)
    remain = np.linalg.norm(delta)
    while remain > length+1e-6:
        remain -= 8
        assembly.attach(parts[sleeve],start+axes[:,1]*remain,axes)


def assembly(trolley, height=24, split=False):
    # Inventory view. Runtime uses the same pivots with the live wire coordinates.
    parts = pantograph_parts() | trolley_parts()
    result = pedestal(trolley)
    if trolley:
        for x,end_x in ((4,0),(12,16)):
            end = np.array([end_x,height,29.])
            member(result,parts,np.array([x,9,5]),end-[0,2,0],"trolley_arm","trolley_slide",16)
            result.attach(parts["trolley_shoe"],end)
    else:
        start = np.array([8.,9,9])
        end = np.array([8.,height-3,9 if height == 14 else 8])
        delta = end-start
        axes = basis(delta)
        elbow = (start+end)/2 - axes[:,2]*math.sqrt(max(3**2,13**2-np.dot(delta,delta)/4))
        member(result,parts,start,elbow,"panto_lower","panto_lower_slide",13)
        member(result,parts,elbow,end,"panto_upper","panto_upper_slide",13)
        result.attach(parts["panto_head_split" if split else "panto_head"], end+[0,3,0])
    return result


def wrapper(path, mesh, on=False, item=False):
    data = {"parent":"minecraft:block/block","loader":"neoforge:obj","flip_v":True,
            "automatic_culling":False,"model":"powerdock:models/block/"+mesh+".obj",
            "textures":{"particle":"powerdock:block/steel","lamp":"powerdock:block/indicator_"+("on" if on else "off")}}
    if item:
        # Center the complete raised assembly, including the trailing shoes, within an inventory slot.
        trolley = mesh == "trolley_poles_display"
        data["display"]={"gui":{"rotation":[22,125,0] if trolley else [25,150,0],
                                "translation":[-3.58,-2.66,0] if trolley else [0,-1.71,0],
                                "scale":[.44 if trolley else .52]*3}}
    (ASSETS / "models" / (path+".json")).write_text(json.dumps(data,indent=2)+"\n", encoding="utf-8")


if __name__ == "__main__":
    atlas()
    materials = {"paint":"powerdock:block/roof_collector", "terminal":"powergrid:block/device_connector","lamp":"#lamp"}
    (BLOCK/"roof_collector.mtl").write_text("".join(f"newmtl {name}\nKd 1 1 1\nmap_Kd {texture}\n\n"
                                                   for name,texture in materials.items()), encoding="ascii")
    for name,mesh in (pantograph_parts() | trolley_parts()).items():
        mesh.save(name)
        wrapper("block/"+name,name)
    for name,trolley in (("pantograph",False),("trolley_poles",True)):
        pedestal(trolley).save(name+"_base")
        wrapper("block/"+name,name+"_base")
        wrapper("block/"+name+"_connected",name+"_base",on=True)
        assembly(trolley).save(name+"_display")
        wrapper("item/"+name,name+"_display",item=True)
