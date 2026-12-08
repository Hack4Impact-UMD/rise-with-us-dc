#!/usr/bin/env python3
"""
Builds the step "function" templates from the wiki's step-action tiles (15-step-actions and 19-step-actions-more).

A step tile is a scene: a tool or appliance, motion marks, and a piece of generic food. A template is the
same tile with the food taken out and one or more input slots where it was, so the screen can show the
recipe's own food in it: spread(food = jelly, onto = bread). Each template is two layers, drawn under and
over the slot pictures, so a knife stays in front of the bread and toast pokes out of the toaster:

    files/step-templates/<VERB>-back.svg     frame, well and everything behind the inputs
    files/step-templates/<VERB>-front.svg    everything in front of the inputs, then the well's edge and the label

and StepTemplates.kt, the slot rectangles in the tile's 256 x 256 space.

The scene inside a tile is the children of its last clipped group (the well). TEMPLATES names them by
position: "3" is the well's fourth child, "3.6" that child's seventh child. Objects listed in `delete` are
dropped; the rest go to the back layer if they come before `split`, otherwise to the front. A template can
also draw its own motion arrows (`arrows`) on top of the front layer's scene, where the tile's don't fit.
An optional `transform` maps a kept object's path to an SVG transform that replaces the object's own, to
move or resize it to fit the inputs (a lid sized to the container in the slot):
{"4": "translate(112 50) rotate(-12) scale(0.76)"}.

    scripts/step-templates.py                 # write the layers and StepTemplates.kt
    scripts/step-templates.py --check         # exit 1 if what's committed is out of date
    scripts/step-templates.py --preview DIR   # also write DIR/preview.png with sample stickers (needs
                                              #   rsvg-convert and ImageMagick)
    STICKERS_DIR=path/to/stickers scripts/step-templates.py

Rerun after changing TEMPLATES or the wiki tiles, and commit the result.
"""
import copy
import math
import os
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

NS = "http://www.w3.org/2000/svg"
ET.register_namespace("", NS)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STICKERS = os.environ.get("STICKERS_DIR", os.path.join(ROOT, "..", "rise-dc-wiki", "raw", "design", "stickers"))
# Folders holding step tiles: the original set and the tiles added later (each with its own manifest).
TILE_DIRS = [os.path.join(STICKERS, d) for d in ("15-step-actions", "19-step-actions-more", "23-step-actions-hand")]
OUT = os.path.join(ROOT, "core/ui/src/commonMain/composeResources/files/step-templates")
KT = os.path.join(ROOT, "core/ui/src/commonMain/kotlin/org/hack4impact/risedc/core/ui/components/StepTemplates.kt")

# The white well every tile draws its scene in (the frame's inner rounded rectangle).
WELL = (32, 26, 192, 160)


def slot(name, x, y, size):
    """A square input slot: [x, y] is its top-left corner in the 256 x 256 tile."""
    return {"name": name, "rect": (x, y, size, size)}


def arrow(shaft, tip, heading):
    """A motion arrow drawn like the tiles' own (an orange stroke on a dark outline): [shaft] is SVG path data
    ending at [tip], and [heading] the way the arrow points there, in degrees clockwise from pointing right."""
    (ax, ay), (bx, by) = ((tip[0] + 14 * math.cos(a), tip[1] + 14 * math.sin(a))
                          for a in (math.radians(heading + 180 + side) for side in (-34, 34)))
    return f"{shaft} M{ax:.1f},{ay:.1f} L{tip[0]},{tip[1]} L{bx:.1f},{by:.1f}"


# verb -> source tile, the food objects to delete, where the front layer starts, the input slots, and any
# arrows of the template's own (see arrow). Slots are drawn in list order, so a later slot overlaps an earlier one.
TEMPLATES = {
    "PUT_ON_PLATE": dict(tile="STEP01", delete=["8"], split="9", slots=[slot("food", 82, 26, 92)]),
    "SPREAD": dict(tile="STEP02", delete=["3", "4", "5", "6"], split="7",
                   slots=[slot("onto", 52, 36, 120), slot("food", 142, 100, 80)]),
    "SQUEEZE": dict(tile="STEP03", delete=["7", "10"], split="8",
                    slots=[slot("onto", 84, 98, 88), slot("food", 90, 26, 76)]),
    # scoop(food, into): the food is a spoonful (InUseStickers.spoonful), which brings its own spoon, going into
    # its container. The tile's tub (3-5), spoon (6) and lift arrow (7, 8) go, and the tub's shadow (2): the
    # into sticker brings its own. An arrow of its own arcs from the spoonful down into the container.
    "SCOOP": dict(tile="STEP04", delete=[str(i) for i in range(2, 9)], split="9",
                  slots=[slot("into", 112, 70, 112), slot("food", 34, 28, 120)],
                  arrows=[arrow("M112,46 Q166,24 168,82", (168, 82), 88)]),
    # 6 is the bowl's ground shadow: the into sticker brings its own.
    "POUR": dict(tile="STEP05", delete=["2", "6", *[str(i) for i in range(7, 15)]], split="3",
                 slots=[slot("into", 86, 76, 110), slot("food", 34, 26, 92)]),
    "SPRINKLE": dict(tile="STEP06", delete=["7", "16"], split="8",
                     slots=[slot("onto", 62, 90, 92), slot("food", 140, 26, 84)]),
    "CUT": dict(tile="STEP07", delete=["5", "6", "7", "8"], split="9", slots=[slot("food", 58, 64, 92)]),
    "PEEL": dict(tile="STEP08", delete=["3.0", "3.1", "3.2", "3.3", "3.4"], split="3.5",
                 slots=[slot("food", 56, 56, 100)]),
    "MIX": dict(tile="STEP09", delete=["7"], split="8", slots=[slot("food", 84, 64, 84)]),
    "BLEND": dict(tile="STEP10", delete=["3.1"], split="3.2", slots=[slot("food", 88, 36, 80)]),
    "MICROWAVE": dict(tile="STEP11", delete=[], split="3.4", slots=[slot("food", 66, 52, 84)]),
    "TOAST": dict(tile="STEP12", delete=["3.0", "3.1", "3.2", "3.3", "3.4", "3.5"], split="3.6",
                  slots=[slot("food", 80, 28, 80)]),
    "OPEN": dict(tile="STEP13", delete=["3"], split="4", slots=[slot("food", 72, 52, 108)]),
    # The food is the open container (InUseStickers: K49 -> P15). Its rim is 204 of the sticker's 256 wide, so
    # the tile's lid (152 wide) is scaled to 0.76 to fit the 140 slot; LID_ON's arrow (5, 6) moves up with it.
    "LID_OFF": dict(tile="STEP14", delete=["3"], split="4", slots=[slot("food", 44, 46, 140)],
                    transform={"4": "translate(112 50) rotate(-12) scale(0.76)"}),
    "LID_ON": dict(tile="STEP15", delete=["3"], split="4", slots=[slot("food", 58, 46, 140)],
                   transform={"4": "translate(128 44) scale(0.76)", "5": "translate(0 -12)", "6": "translate(0 -12)"}),
    "RIP_OPEN": dict(tile="STEP16", delete=["3", "4"], split="5", slots=[slot("food", 66, 40, 124)]),
    "DIP": dict(tile="STEP17", delete=[str(i) for i in range(3, 12)], split="12",
                slots=[slot("into", 44, 70, 112), slot("food", 124, 26, 96)]),
    # The food rests on the onto, so the tile's arrow between them (6, 7) goes: it hid the food. 5 is the
    # motion marks.
    "PUT_ON_TOP": dict(tile="STEP18", delete=["3", "4", "6", "7"], split="5",
                       slots=[slot("onto", 58, 70, 116), slot("food", 72, 26, 92)]),
    "COOK_IN_PAN": dict(tile="STEP19", delete=["16"], split="17", slots=[slot("food", 58, 62, 90)]),
    "BOIL": dict(tile="STEP20", delete=[], split="18", slots=[slot("food", 90, 40, 72)]),
    "BAKE": dict(tile="STEP21", delete=["16"], split="17", slots=[slot("food", 92, 70, 72)]),
    "FLIP": dict(tile="STEP22", delete=["18"], split="19", slots=[slot("food", 76, 26, 84)]),
    "DRAIN": dict(tile="STEP23", delete=["35", "36", "37", "38"], split="39", slots=[slot("food", 84, 56, 76)]),
    # 19-step-actions-more (spec from that folder's TEMPLATES.md).
    "STIR": dict(tile="STEP24", delete=["5"], split="6", slots=[slot("food", 72, 50, 112)]),
    "WASH": dict(tile="STEP25", delete=["14"], split="15", slots=[slot("food", 92, 70, 76)]),
    "WAIT": dict(tile="STEP26", delete=["8"], split="9", slots=[slot("food", 146, 96, 64)]),
    "WRAP": dict(tile="STEP27", delete=["6"], split="7", slots=[slot("food", 78, 62, 92)]),
    "ROLL_UP": dict(tile="STEP28", delete=["6"], split="7", slots=[slot("food", 84, 66, 88)]),
    "MEASURE": dict(tile="STEP29", delete=["7", "8"], split="9", slots=[slot("food", 76, 74, 86)]),
    "PUT_IN": dict(tile="STEP30", delete=["7"], split="8", slots=[slot("food", 88, 26, 80)]),
    "POUR_DRY": dict(tile="STEP31", delete=["3", "4"], split="5",
                     slots=[slot("into", 86, 76, 110), slot("food", 34, 26, 92)]),
    # 23-step-actions-hand: peeling by hand. 2 is the fruit's floor shadow (the food sticker brings its own), 3 the
    # half-peeled banana, 4 the pull-down arrow.
    "PEEL_BY_HAND": dict(tile="STEP32", delete=["2", "3"], split="4", slots=[slot("food", 44, 28, 150)]),
}

# Sample inputs for --preview, by verb then slot: sticker ids from the manifests. A toast slice (P02) otherwise.
PREVIEW = {
    "SPREAD": {"food": "J01", "onto": "P01"},
    "SQUEEZE": {"food": "Q01", "onto": "P01"},
    "SCOOP": {"food": "P05", "into": "P14"},
    "POUR": {"food": "308", "into": "K42"},
    "SPRINKLE": {"food": "111", "onto": "322"},
    "CUT": {"food": "10"},
    "PEEL": {"food": "10"},
    "MIX": {"food": "R20"},
    "BLEND": {"food": "111"},
    "OPEN": {"food": "J01"},
    "LID_ON": {"food": "P15"},
    "RIP_OPEN": {"food": "R20"},
    "DIP": {"food": "R25", "into": "322"},
    "PUT_ON_TOP": {"food": "P11", "onto": "D05"},
    "BOIL": {"food": "370"},
    "DRAIN": {"food": "P06"},
    "STIR": {"food": "P07"},
    "WASH": {"food": "104"},
    "WRAP": {"food": "P01"},
    "MEASURE": {"food": "R20"},
    "PUT_IN": {"food": "P04"},
    "POUR_DRY": {"food": "R18", "into": "K42"},
    "PEEL_BY_HAND": {"food": "P16"},
    "LID_OFF": {"food": "P15"},
}


def preview_id(verb, name):
    return PREVIEW.get(verb, {}).get(name, "P02")


def key(path):
    """A well path such as "3.6" as indices; a negative one would silently count from the end, so it stops."""
    parts = tuple(int(p) for p in path.split("."))
    if any(p < 0 for p in parts):
        sys.exit(f"{path}: a well path's indices can't be negative")
    return parts


def tile_file(tile_id):
    for d in TILE_DIRS:
        for f in sorted(os.listdir(d)):
            if f.startswith(tile_id + "-") and f.endswith(".svg"):
                return os.path.join(d, f)
    sys.exit(f"No tile {tile_id} in {TILE_DIRS}")


def well_index(root):
    clipped = [i for i, c in enumerate(root) if c.tag == f"{{{NS}}}g" and "clip-path" in c.attrib]
    if not clipped:
        sys.exit("A tile has no clipped well group")
    return clipped[-1]


def check_paths(verb, root, spec):
    """Exit if a delete or split path doesn't name an object in the tile's well, such as after the tile changed."""
    well = root[well_index(root)]
    for path in spec["delete"] + [spec["split"]]:
        p = key(path)
        if len(p) > 2:
            sys.exit(f"{verb}: {path} is nested too deep; only a well child or its child can be named")
        # The split may point one past the last child (nothing in front of the inputs).
        is_split = path == spec["split"]
        if p[0] > len(well) - (0 if is_split and len(p) == 1 else 1):
            sys.exit(f"{verb}: {path} isn't in {spec['tile']}'s well ({len(well)} children)")
        if len(p) == 2 and p[1] > len(well[p[0]]) - (0 if is_split else 1):
            sys.exit(f"{verb}: {path} isn't in {spec['tile']}'s well child {p[0]} ({len(well[p[0]])} children)")
    for path in spec.get("transform", {}):
        p = key(path)
        if len(p) > 2 or p[0] >= len(well) or (len(p) == 2 and p[1] >= len(well[p[0]])):
            sys.exit(f"{verb}: transform {path} isn't a well child or its child in {spec['tile']}")
        if any(p[: len(key(d))] == key(d) for d in spec["delete"]):
            sys.exit(f"{verb}: transform {path} names a deleted object")


def prune_defs(root):
    """Drop <defs> entries nothing in the layer uses any more (the removed food's gradients and clips)."""
    defs = root.find(f"{{{NS}}}defs")
    if defs is None:
        return
    while True:
        text = ET.tostring(root, encoding="unicode")
        unused = [d for d in defs if d.get("id") and text.count(f"#{d.get('id')}") == 0]
        if not unused:
            return
        for d in unused:
            defs.remove(d)


def layer(root, spec, front):
    """A copy of [root] holding only the back or front layer of the scene."""
    t = copy.deepcopy(root)
    wi = well_index(t)
    well = t[wi]
    # Set transforms before anything is removed, while the paths still name the tile's objects.
    for path, transform in spec.get("transform", {}).items():
        p = key(path)
        (well[p[0]] if len(p) == 1 else well[p[0]][p[1]]).set("transform", transform)
    deleted = [key(p) for p in spec["delete"]]
    split = key(spec["split"])

    def keep(path):
        if any(path[: len(d)] == d for d in deleted):
            return False
        return (path >= split) == front

    for i, child in reversed(list(enumerate(well))):
        # A child the split or a deletion reaches into is filtered by its own children.
        inner = any(len(p) > 1 and p[0] == i for p in deleted + [split])
        if inner:
            for j, grand in reversed(list(enumerate(child))):
                if not keep((i, j)):
                    child.remove(grand)
            if len(child) == 0:
                well.remove(child)
        elif not keep((i,)):
            well.remove(child)
    # Elements before the well (shadow, outlines, frame) are back; those after it (well edge, label) front.
    if front:
        for d in spec.get("arrows", []):
            for color, width in (("#854a0e", 13), ("#f2861a", 9)):
                ET.SubElement(well, f"{{{NS}}}path", d=d, fill="none", stroke=color, **{
                    "stroke-width": str(width), "stroke-linecap": "round", "stroke-linejoin": "round"})
    for i, child in reversed(list(enumerate(t))):
        if child.tag == f"{{{NS}}}defs" or i == wi:
            continue
        if (i > wi) != front:
            t.remove(child)
    prune_defs(t)
    return t


def svg_bytes(root):
    return ET.tostring(root, encoding="unicode").encode()


def kotlin():
    lines = [
        "// GENERATED by scripts/step-templates.py. Do not edit.",
        "package org.hack4impact.risedc.core.ui.components",
        "",
        "/**",
        " * The step templates bundled in files/step-templates (<verb>-back.svg and <verb>-front.svg), by verb, with",
        " * their input slots in the tile's 256 x 256 space. See [StepTemplateImage].",
        " */",
        "object StepTemplates {",
        "    /** The tile's white well, where the slots are clipped to. */",
        f"    val well: SlotRect = SlotRect({WELL[0]}f, {WELL[1]}f, {WELL[2]}f, {WELL[3]}f)",
        "",
        "    /** Each verb's slots, in drawing order. */",
        "    val slots: Map<String, List<TemplateSlot>> = mapOf(",
    ]
    for verb, spec in TEMPLATES.items():
        lines.append(f'        "{verb}" to listOf(')
        for s in spec["slots"]:
            x, y, w, h = s["rect"]
            lines.append(f'            TemplateSlot("{s["name"]}", SlotRect({x}f, {y}f, {w}f, {h}f)),')
        lines.append("        ),")
    lines += [
        "    )",
        "}",
        "",
        "/** An input slot of a step template: its parameter [name] and where it's drawn. */",
        "data class TemplateSlot(val name: String, val rect: SlotRect)",
        "",
        "/** A rectangle in a tile's 256 x 256 space. */",
        "data class SlotRect(val x: Float, val y: Float, val width: Float, val height: Float)",
        "",
    ]
    return "\n".join(lines).encode()


def build():
    files = {}
    for verb, spec in TEMPLATES.items():
        root = ET.parse(tile_file(spec["tile"])).getroot()
        check_paths(verb, root, spec)
        files[f"{verb}-back.svg"] = svg_bytes(layer(root, spec, front=False))
        files[f"{verb}-front.svg"] = svg_bytes(layer(root, spec, front=True))
        for s in spec["slots"]:
            x, y, w, h = s["rect"]
            wx, wy, ww, wh = WELL
            if x < wx or y < wy or x + w > wx + ww or y + h > wy + wh:
                sys.exit(f"{verb} slot {s['name']} is outside the well")
    return files


def manifest_file(sticker_id):
    manifests = [os.path.join(STICKERS, "manifest.csv")] + sorted(
        os.path.join(STICKERS, d, "manifest.csv") for d in os.listdir(STICKERS)
        if os.path.isfile(os.path.join(STICKERS, d, "manifest.csv"))
    )
    for path in manifests:
        with open(path) as m:
            for line in m:
                parts = line.split(",", 2)
                if len(parts) > 1 and parts[1] == sticker_id:
                    return os.path.join(STICKERS, parts[0])
    sys.exit(f"No sticker {sticker_id} in the manifests")


def preview(files, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        render_preview(files, out_dir, tmp)


def render_preview(files, out_dir, tmp):
    scale = 2  # render at 512px
    tiles = []
    for verb, spec in TEMPLATES.items():
        layers = []
        for part in ("back", "front"):
            svg = os.path.join(tmp, f"{verb}-{part}.svg")
            with open(svg, "wb") as f:
                f.write(files[f"{verb}-{part}.svg"])
            subprocess.run(["rsvg-convert", "-w", str(256 * scale), svg, "-o", svg + ".png"], check=True)
            layers.append(svg + ".png")
        cmd = ["magick", layers[0]]
        for s in spec["slots"]:
            x, y, w, h = (v * scale for v in s["rect"])
            png = os.path.join(tmp, f"{verb}-{s['name']}.png")
            subprocess.run(["rsvg-convert", "-w", str(w), manifest_file(preview_id(verb, s["name"])), "-o", png], check=True)
            cmd += ["(", png, ")", "-geometry", f"+{x}+{y}", "-composite"]
        out = os.path.join(tmp, f"{verb}.png")
        cmd += [layers[1], "-composite", out]
        subprocess.run(cmd, check=True)
        tiles.append(out)
    sheet = os.path.join(out_dir, "preview.png")
    subprocess.run(["magick", "montage", *tiles, "-tile", "6x", "-geometry", "256x256+4+4", sheet], check=True)
    print(f"Wrote {sheet}")


def main():
    args = sys.argv[1:]
    if args not in ([], ["--check"]) and not (len(args) == 2 and args[0] == "--preview"):
        sys.exit("Usage: step-templates.py [--check | --preview DIR]")
    check = args == ["--check"]
    preview_dir = args[1] if args[:1] == ["--preview"] else None
    files = build()
    kt = kotlin()
    if check:
        stale = [n for n, b in files.items() if not os.path.exists(os.path.join(OUT, n))
                 or open(os.path.join(OUT, n), "rb").read() != b]
        extra = set(os.listdir(OUT)) - set(files) if os.path.isdir(OUT) else set()
        kt_stale = not os.path.exists(KT) or open(KT, "rb").read() != kt
        if stale or extra or kt_stale:
            sys.exit("Step templates are out of date; run scripts/step-templates.py")
        print("Step templates are up to date.")
        return
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        os.remove(os.path.join(OUT, f))
    for name, data in files.items():
        with open(os.path.join(OUT, name), "wb") as f:
            f.write(data)
    with open(KT, "wb") as f:
        f.write(kt)
    print(f"Wrote {len(files)} layers for {len(TEMPLATES)} verbs to {os.path.relpath(OUT, ROOT)}")
    if preview_dir:
        preview(files, preview_dir)


if __name__ == "__main__":
    main()
