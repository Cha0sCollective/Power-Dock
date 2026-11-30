"""Build the shared item and installed hanger meshes. Dimensions below are in sixteenths of a block."""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/powerdock"
MODELS = ASSETS / "models/block"
TILE = 64
MATERIALS = {
    "zinc": (140, 152, 149), "edge": (177, 183, 171), "steel": (91, 106, 105),
    "recess": (53, 66, 68), "nickel": (164, 171, 163), "phosphate": (75, 80, 77),
    "rubber": (76, 85, 87), "skirt": (95, 104, 104), "rubber_under": (52, 59, 61),
    "bronze": (150, 103, 62), "burnished": (197, 145, 85), "copper": (178, 105, 72),
    "washer": (115, 125, 120), "phenolic": (76, 67, 58), "oxide": (108, 70, 47),
}
UP = np.array([0., 1., 0.])
Z = np.array([0., 0., 1.])
X = np.array([1., 0., 0.])


def unit(vector):
    return vector / np.linalg.norm(vector)


def texture():
    atlas = Image.new("RGB", (4*TILE, 4*TILE))
    for index, (name, base) in enumerate(MATERIALS.items()):
        rng = np.random.default_rng(19011 + index)
        def grain(size, contrast):
            values = np.uint8(np.clip(rng.normal(128, 38, size), 0, 255))
            return (np.asarray(Image.fromarray(values).resize((TILE,TILE), Image.Resampling.BILINEAR)).astype(float)-128) * contrast / 38
        rubber = name in ("rubber", "skirt", "rubber_under", "phenolic")
        level = grain((8, 12), 4.5) + grain((TILE, TILE), 1.8 if rubber else 3.0)
        # Galvanizing has patches of zinc crystal, drawn at a few texels each.
        if name in ("zinc", "edge", "steel", "washer"):
            flakes = Image.new("L", (TILE,TILE), 128)
            draw = ImageDraw.Draw(flakes)
            for _ in range(100):
                x,y = rng.integers(-3, TILE, 2)
                n = rng.integers(2,6)
                draw.polygon([(x,y),(x+n,y-1),(x+n-1,y+1),(x+1,y+2)], fill=int(rng.integers(112,147)))
            level += np.asarray(flakes).astype(float)-128
        if name in ("bronze","copper","burnished","nickel"):
            level += grain((36, 6), 5)
        pixels = np.clip(np.array(base)[None,None,:]+level[:,:,None], 0, 255).astype("uint8")
        atlas.paste(Image.fromarray(pixels), (index%4*TILE, index//4*TILE))
    atlas.save(ASSETS / "textures/block/single_wire_hardware.png")


class Mesh:
    def __init__(self):
        self.faces = []
        self.group = "arm"

    def face(self, vertices, outward, material):
        pts = np.asarray(vertices)
        normal = unit(np.cross(pts[1]-pts[0], pts[2]-pts[0]))
        if normal @ outward < 0:
            pts = pts[::-1]
        self.faces.append((self.group, material, pts))

    def ring(self, center, along, radial, sections, sides=8, aspect=1., closed=False):
        """Revolve a shoulder, a skirt, or a nut. A closed profile makes an actual through bore."""
        center, along, radial = np.array(center), unit(along), unit(radial)
        tangent = np.cross(along, radial)
        angles = 2*math.pi*np.arange(sides)/sides + math.pi/sides
        normals = np.outer(np.cos(angles), radial) + np.outer(np.sin(angles)*aspect, tangent)
        rings = [center+along*d+normals*r for d,r,_ in sections]
        count = len(sections) if closed else len(sections)-1
        for k in range(count):
            j = (k+1) % len(sections)
            d,r,mat = sections[k]
            nd,nr,_ = sections[j]
            for i in range(sides):
                nxt = (i+1)%sides
                outward = (nd-d)*(normals[i]+normals[nxt])/2 - (nr-r)*along
                self.face([rings[k][i], rings[k][nxt], rings[j][nxt], rings[j][i]], outward, mat)

    def plate(self, profile, axis, near, far, face, side=None):
        """Extrude a convex polygon. Use broad quads wherever the profile allows."""
        profile = np.asarray(profile, dtype=float)
        u,v = (X,UP) if abs(axis@Z)>.9 else (X,Z)
        loops = [d*axis+np.outer(profile[:,0],u)+np.outer(profile[:,1],v) for d in (near,far)]
        for ring,normal in zip(loops,(-axis,axis)):
            i = 1
            while i+1 < len(ring):
                stop = min(i+3,len(ring))
                self.face([ring[0],*ring[i:stop]], normal, face)
                i = stop-1
        for i in range(len(profile)):
            j=(i+1)%len(profile)
            a,b,c,d = loops[0][i],loops[0][j],loops[1][j],loops[1][i]
            self.face([a,b,c,d],(a+b)/2-loops[0].mean(axis=0),side or face)

    def box(self, lo, hi, material):
        x,y,z=lo; X2,Y2,Z2=hi
        self.plate([(x,y),(X2,y),(X2,Y2),(x,Y2)], Z,z,Z2,material)

    def tube(self):
        # A roll-formed beam with clipped corners and a visible hollow end.
        outer=[(-.8,-1),(.8,-1),(1,-.8),(1,.8),(.8,1),(-.8,1),(-1,.8),(-1,-.8)]
        rings=[np.array([[x,15+y*s,8+z*s] for y,z in outer]) for x,s in ((5,1),(23,1),(23,.67),(5,.67))]
        for j,mat in enumerate(("zinc","edge","recess","edge")):
            k=(j+1)%4
            for i in range(8):
                n=(i+1)%8
                a,b,c,d=rings[j][i],rings[j][n],rings[k][n],rings[k][i]
                radial=(a+b)*.5-rings[j].mean(axis=0)
                normal=(radial,X,-radial,-X)[j]
                self.face([a,b,c,d],normal,"edge" if j==0 and i%2 else mat)

    def save(self):
        lookup_v, lookup_t = {}, {}
        groups=[]
        for idx,(group,mat,pts) in enumerate(self.faces):
            axis=unit(pts[1]-pts[0])
            normal=unit(np.cross(pts[1]-pts[0],pts[-1]-pts[0]))
            cross=np.cross(normal,axis)
            local=np.column_stack(((pts-pts[0])@axis,(pts-pts[0])@cross))*2
            local -= local.min(axis=0)
            material=list(MATERIALS).index(mat)
            # Two texels per model pixel throughout the assembly, with room around every UV island for mipmaps.
            room=TILE-6-np.ceil(local.max(axis=0)).astype(int)
            assert np.all(room>0)
            offset=np.array([material%4,material//4])*TILE + 3 + np.array([idx*11%room[0],idx*7%room[1]])
            tex=(local+offset)/(TILE*4)
            pairs=[]
            for pt,uv in zip(pts,tex):
                v=tuple(np.round(pt/16,6)); t=tuple(np.round(uv,6))
                pairs.append((lookup_v.setdefault(v,len(lookup_v)+1),lookup_t.setdefault(t,len(lookup_t)+1)))
            groups.append((group,pairs))
        def numbers(row):
            return " ".join(format(x,".6f").rstrip("0").rstrip(".") or "0" for x in row)
        lines=["# Generated by tools/make_single_wire_hardware.py", "mtllib single_wire_hardware.mtl"]
        lines += ["v "+numbers(v) for v in lookup_v]
        lines += ["vt "+numbers(t) for t in lookup_t]
        previous=None
        for group,pairs in groups:
            if group!=previous:
                lines+=["g "+group,"usemtl hardware"]
                previous=group
            lines.append("f "+" ".join(f"{v}/{t}" for v,t in pairs))
        (MODELS/"single_wire_hardware.obj").write_text("\n".join(lines)+"\n",encoding="ascii")


def build():
    model=Mesh()
    model.group="channel"
    model.tube()
    model.group="arm"
    toe=np.array([8.,5.75,8.]); direction=np.array([math.cos(math.pi/8),math.sin(math.pi/8),0.])
    pin=toe+direction*(14/direction[0])
    # An inclined aluminum registration rod with a bronze thimble and a swaged ferrule.
    model.ring(toe,direction,Z,[(.2,.62,"bronze"),(1.2,.73,"burnished"),(1.55,.63,"nickel"),
              (1.85,.56,"zinc"),(7.0,.66,"nickel"),(7.18,.83,"nickel"),(7.9,.83,"steel"),(8.1,.72,"steel")])
    # Alternating conical sheds keep a long surface path along the molded insulator.
    profile=[(7.92,.65,"rubber")]
    for at,radius in [(8.65,1.41),(9.98,1.72),(11.42,1.46),(12.76,1.72)]:
        profile += [(at-.51,.73,"rubber"),(at+.04,radius,"skirt"),(at+.26,radius-.10,"rubber_under"),
                    (at+.31,.72,"rubber")]
    profile += [(13.55,.71,"rubber")]
    model.ring(toe,direction,Z,profile)
    model.ring(toe,direction,Z,[(13.46,.68,"nickel"),(13.60,.93,"nickel"),(14.24,.93,"steel"),(14.85,.64,"steel")])
    # Two cheek plates, open between them so the pivot can swing.
    for z in (6.64,8.66):
        model.plate([(20.85,14.67),(20.9,12.03),(21.4,10.76),(22.57,10.72),
                     (23.03,11.27),(22.95,14.67)],Z,z,z+.66,"steel","edge")
    model.box((20.67,14.18,6.55),(23.08,14.65,9.46),"zinc")
    model.ring(pin,Z,X,[(-1.61,.68,"nickel"),(-1.38,.76,"washer"),(-1.30,.50,"steel"),
               (1.32,.50,"washer"),(1.34,.88,"washer"),(1.55,.88,"edge")],8)
    model.ring(pin,Z,X,[(1.50,.78,"nickel"),(1.87,.78,"edge"),(2.00,.64,"nickel"),
                         (2.00,.30,"recess"),(1.52,.30,"steel")],6,closed=True)
    model.ring(pin,-Z,X,[(1.52,.84,"washer"),(1.68,.84,"nickel"),(1.82,.65,"nickel"),
                         (1.82,.26,"phosphate"),(1.52,.26,"steel")],8,closed=True)
    # Cast side-entry contact clip. The underside has a continuous groove for the running wire.
    jaws=[(6.98,5.27),(7.36,5.02),(7.64,5.06),(7.66,5.54),(8.02,5.75),
          (8.01,6.62),(7.29,6.43),(6.94,6.09)]
    model.plate(jaws,Z,5.93,10.07,"bronze","burnished")
    model.plate([(16-x,y) for x,y in jaws],Z,6.03,9.97,"bronze","bronze")
    model.box((7.34,6.28,6.22),(8.78,6.64,9.75),"bronze")
    for z in (6.74,9.25):
        model.ring(np.array([7.76,6.57,z]),UP,X,[(0,.45,"oxide"),(.12,.47,"burnished"),(.39,.41,"burnished"),
                   (.39,.18,"phosphate"),(.02,.18,"oxide")],6,closed=True)

    model.group="shoe"
    model.plate([(2,11.46),(2.48,10.85),(9.52,10.85),(10,11.46),(10,13.55),
                 (9.42,14.12),(2.58,14.12),(2,13.55)],UP,7.30,7.90,"zinc","edge")
    model.box((2.65,7,13.53),(9.35,7.32,14.10),"steel")
    x=4.5
    pin=np.array([x,0,12.5])
    model.ring(pin,UP,X,[(7.88,1.72,"washer"),(8.12,1.72,"phenolic"),(8.38,1.62,"phenolic"),
               (8.58,1.30,"rubber_under"),(8.83,1.29,"phenolic"),(9.02,1.54,"phenolic"),
               (9.32,1.54,"rubber_under"),(9.45,1.22,"copper"),(9.88,1.2,"oxide")],8)
    model.ring(pin,UP,X,[(9.77,1.28,"copper"),(9.97,1.62,"bronze"),(10.46,1.62,"burnished"),
               (10.6,1.38,"oxide"),(10.60,.91,"oxide"),(9.78,.91,"oxide")],6,closed=True)
    # The split in the terminal head is actual open geometry between two copper jaws.
    for sign in (-1,1):
        z1,z2=sorted([12.5+sign*.23,12.5+sign*1.12])
        model.plate([(x-1.24,10.40),(x+1.24,10.40),(x+1.24,11.63),(x+.91,12.),
                     (x-.91,12.),(x-1.24,11.63)],Z,z1,z2,"copper","burnished")
    model.box((x-1.10,10.42,12.25),(x+1.10,10.68,12.75),"oxide")
    model.group="strap"
    # Straight floating configuration for the inventory. Installed straps fit the track offset.
    model.box((7.,8,11.75),(9.,15.,13.25),"steel")
    model.box((7.,14.25,8.),(9.,15.75,12.5),"zinc")
    model.save()
    return model


def descriptors():
    (MODELS/"single_wire_hardware.mtl").write_text("newmtl hardware\nKd 1 1 1\nmap_Kd powerdock:block/single_wire_hardware\n", encoding="ascii")
    groups=("arm","channel","shoe","strap")
    for name,parts in [("block/single_wire_hanger",("shoe",)),("block/single_wire_arm",("arm","channel")),
                       ("block/single_wire_arm_legacy",("arm",)),("item/single_wire_hanger",groups)]:
        data={"parent":"minecraft:block/block","loader":"neoforge:obj","model":"powerdock:models/block/single_wire_hardware.obj",
              "automatic_culling":False,"textures":{"particle":"powerdock:block/steel"},
              "visibility":{g:False for g in groups if g not in parts}}
        if name.startswith("item/"):
            data["display"]={"gui":{"rotation":[25,147,0],"translation":[1.4,-1.4,0],"scale":[.84,.84,.84]}}
        (ASSETS/("models/"+name+".json")).write_text(json.dumps(data,indent=2)+"\n",encoding="utf-8")


if __name__=="__main__":
    texture()
    hardware=build()
    descriptors()
    print(f"{len(hardware.faces)} faces across the head, terminals and inventory straps")
