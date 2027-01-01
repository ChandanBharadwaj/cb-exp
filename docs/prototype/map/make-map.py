"""Makes city.json and streets.json from Overture Maps files already saved as parquet.

Usage: python make-map.py <folder with roads, water, landuse, divisions and infra .parquet>
Each record is one line. Points are whole steps of 1e-5 degrees: first x, y from the corner, then the change to each next point.
"""
import json, sys, collections, pathlib
import pyarrow.parquet as pq, shapely
from shapely import wkb
from shapely.geometry import box
from shapely.ops import linemerge, unary_union

src, here = pathlib.Path(sys.argv[1]), pathlib.Path(__file__).parent
WEST, SOUTH, EAST, NORTH = 77.42, 12.80, 77.76, 13.13
FRAME, INNER = box(WEST, SOUTH, EAST, NORTH), box(77.50, 12.89, 77.68, 13.05)
rows = lambda n: pq.read_table(src / f"{n}.parquet").to_pylist()
def name(r):
    n = r["names"]
    if not n: return ""
    p = dict(n["common"] or []).get("en") or n["primary"] or ""
    return p if p.isascii() else ""
def steps(pts):
    out, px, py = [], 0, 0
    for x, y in pts:
        x, y = round((x - WEST) * 1e5), round((y - SOUTH) * 1e5)
        if out and x == px and y == py: continue
        out += [x - px, y - py]; px, py = x, y
    return out
parts = lambda g: [] if g.is_empty else list(getattr(g, "geoms", [g]))
city = []

big, small = collections.defaultdict(list), []
KIND = {"motorway": "a", "trunk": "a", "primary": "b", "secondary": "c", "tertiary": "d", "subway": "m", "standard_gauge": "t"}
for r in rows("roads"):
    g = wkb.loads(r["geometry"])
    if r["class"] in KIND: big[KIND[r["class"]], name(r)].append(g)
    elif r["class"] in ("residential", "living_street", "unclassified", "pedestrian"): small.append(g)
for (k, n), gs in sorted(big.items()):
    u = unary_union(gs); u = linemerge(u) if u.geom_type == "MultiLineString" else u
    for l in parts(u.intersection(FRAME)):
        if l.geom_type == "LineString" and l.length > 0.00025: city.append([k, n, steps(l.simplify(0.00004).coords)])

def areas(kind, geoms, least, tol):
    for r, g in geoms:
        for p in parts(g.intersection(FRAME)):
            if p.geom_type == "Polygon" and p.area > least:
                p = p.simplify(tol)
                if p.is_empty or p.geom_type != "Polygon": continue
                c = p.representative_point()
                city.append([kind, name(r), steps(p.exterior.coords), *([steps([(c.x, c.y)])] if name(r) else [])])
shape = lambda n, ok: [(r, wkb.loads(r["geometry"]).buffer(0)) for r in rows(n) if ok(r) and wkb.loads(r["geometry"]).geom_type.endswith("Polygon")]
areas("w", shape("water", lambda r: r["class"] in ("lake", "water", "pond", "reservoir", "river")), 2.5e-7, 0.00004)
areas("g", shape("landuse", lambda r: r["class"] in ("park", "garden", "cemetery", "recreation_ground", "golf_course", "forest", "nature_reserve")), 3e-7, 0.00004)
for r in rows("infra"):
    if r["class"] in ("subway_station", "railway_station") and name(r):
        c = wkb.loads(r["geometry"]).centroid; city.append(["s", name(r), steps([(c.x, c.y)])])
for r in rows("divisions"):
    if name(r) and r["subtype"] in ("macrohood", "neighborhood"):
        c = wkb.loads(r["geometry"]); city.append(["p" if r["subtype"] == "macrohood" else "n", name(r), steps([(c.x, c.y)])])
save = lambda f, a: (here / f).write_text("[\n" + ",\n".join(json.dumps(x, separators=(",", ":"), ensure_ascii=False) for x in a) + "\n]\n")
save("city.json", city)

# Small streets, kept in squares of 0.01 degrees so only the squares on screen are drawn.
CELL, cells = 0.01, collections.defaultdict(list)
for g in small:
    if g.intersects(INNER): c = g.centroid; cells[int((c.x - WEST) / CELL), int((c.y - SOUTH) / CELL)].append(g)
out = []
for (i, j), gs in sorted(cells.items()):
    u = unary_union(gs); u = linemerge(u) if u.geom_type == "MultiLineString" else u
    ls = [steps(l.simplify(0.00005).coords) for l in parts(u) if l.length > 0.0002]
    out.append([i, j, [l for l in ls if len(l) > 2]])
save("streets.json", out)
print(collections.Counter(x[0] for x in city), len(out))
