#!/usr/bin/env python3
"""
Builds the step "function" templates from the wiki's step-action tiles (15-step-actions and 19-step-actions-more).

A step tile is a scene: a tool or appliance, motion marks, and a piece of generic food. A template is the
same tile with the food taken out and one or more input slots where it was, so the screen can show the
recipe's own food in it: spread(food = jelly, onto = bread). Each template is two layers, drawn under and
over the slot pictures, so a knife stays in front of the bread and toast pokes out of the toaster:

    files/step-templates/<VERB>-back.svg     frame, well and everything behind the inputs
    files/step-templates/<VERB>-front.svg    everything in front of the inputs, then the well's edge and the label
    files/step-templates/<VERB>-tint-<SLOT>.svg   (some verbs) what comes out of a slot's food, in grey

and StepTemplates.kt, the slot rectangles in the tile's 256 x 256 space.

A tint layer holds what the food in a slot gives off: POUR's stream of milk, SQUEEZE's line of ketchup, the
pieces of a dry pour. `tint` names those objects by slot; they're taken out of the back and front layers and
redrawn in greys (the lightest one white), and the screen multiplies them by the food's colour (FOOD_LOOKS), or
by their own lightest colour when the food has none. It's drawn over the inputs and under the front layer, so a
white highlight left in the front layer still shines on it.

A slot made with `tipped` is turned (`rotate`, degrees clockwise about its centre) and placed so that the food's
opening lands on a point in the tile, where the stream or pieces start. Where a sticker's opening is (its spout,
cap or nozzle) is in FOOD_LOOKS; otherwise OPENING, the top middle, as in a bottle drawn upright.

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
TILE_DIRS = [os.path.join(STICKERS, d) for d in ("15-step-actions", "19-step-actions-more", "23-step-actions-hand",
                                                "26-cookbook-steps")]
OUT = os.path.join(ROOT, "core/ui/src/commonMain/composeResources/files/step-templates")
KT = os.path.join(ROOT, "core/ui/src/commonMain/kotlin/org/hack4impact/risedc/core/ui/components/StepTemplates.kt")

# The white well every tile draws its scene in (the frame's inner rounded rectangle).
WELL = (32, 26, 192, 160)


def slot(name, x, y, size):
    """A square input slot: [x, y] is its top-left corner in the 256 x 256 tile."""
    return {"name": name, "rect": (x, y, size, size), "rotate": 0, "opening": None}


# Where a sticker's opening is when FOOD_LOOKS doesn't say, as fractions of its width and height: the top middle.
OPENING = (0.5, 0.1)


def turned(vx, vy, degrees):
    """[vx, vy] turned [degrees] clockwise on screen (y down)."""
    a = math.radians(degrees)
    return vx * math.cos(a) - vy * math.sin(a), vx * math.sin(a) + vy * math.cos(a)


def tipped_rect(size, rotate, opening_at, opening):
    """The square of side [size] that, turned [rotate] degrees about its centre, puts [opening] (fractions of the
    sticker) on [opening_at]."""
    dx, dy = turned((opening[0] - 0.5) * size, (opening[1] - 0.5) * size, rotate)
    cx, cy = opening_at[0] - dx, opening_at[1] - dy
    return (round(cx - size / 2, 2), round(cy - size / 2, 2), size, size)


def tipped(name, size, rotate, opening_at):
    """A slot whose food is tipped [rotate] degrees clockwise, with its opening on [opening_at]: a jug pouring,
    a squeeze bottle upside down. The screen moves it to match each sticker's own opening (FOOD_LOOKS)."""
    return {"name": name, "rect": tipped_rect(size, rotate, opening_at, OPENING), "rotate": rotate,
            "opening": opening_at}


def arrow(shaft, tip, heading):
    """A motion arrow drawn like the tiles' own (an orange stroke on a dark outline): [shaft] is SVG path data
    ending at [tip], and [heading] the way the arrow points there, in degrees clockwise from pointing right."""
    (ax, ay), (bx, by) = ((tip[0] + 14 * math.cos(a), tip[1] + 14 * math.sin(a))
                          for a in (math.radians(heading + 180 + side) for side in (-34, 34)))
    return f"{shaft} M{ax:.1f},{ay:.1f} L{tip[0]},{tip[1]} L{bx:.1f},{by:.1f}"


# verb -> source tile, the food objects to delete, where the front layer starts, the input slots, any arrows of
# the template's own (see arrow), and the objects each slot's food tints (see the top). Slots are drawn in list
# order, so a later slot overlaps an earlier one.
TEMPLATES = {
    "PUT_ON_PLATE": dict(tile="STEP01", delete=["8"], split="9", slots=[slot("food", 82, 26, 92)]),
    "SPREAD": dict(tile="STEP02", delete=["3", "4", "5", "6"], split="7",
                   slots=[slot("onto", 52, 36, 120), slot("food", 142, 100, 80)]),
    # The bottle is upside down, nozzle on the top of the line of sauce (8, 9), which is the food's colour.
    "SQUEEZE": dict(tile="STEP03", delete=["7", "10"], split="8",
                    slots=[slot("onto", 84, 98, 88), tipped("food", 76, rotate=180, opening_at=(128, 110))],
                    tint={"food": ["8", "9"]}),
    # scoop(food, into): the food is a spoonful (InUseStickers.spoonful), which brings its own spoon, going into
    # its container. The tile's tub (3-5), spoon (6) and lift arrow (7, 8) go, and the tub's shadow (2): the
    # into sticker brings its own. An arrow of its own arcs from the spoonful down into the container.
    "SCOOP": dict(tile="STEP04", delete=[str(i) for i in range(2, 9)], split="9",
                  slots=[slot("into", 112, 70, 112), slot("food", 34, 28, 120)],
                  arrows=[arrow("M112,46 Q166,24 168,82", (168, 82), 88)]),
    # 6 is the bowl's ground shadow: the into sticker brings its own. The food lies tipped on its side, its opening
    # at the top of the stream (3, 4) and drops (15, 16), which are the food's colour; the stream's white
    # highlight (5) stays in front.
    "POUR": dict(tile="STEP05", delete=["2", "6", *[str(i) for i in range(7, 15)]], split="3",
                 slots=[slot("into", 86, 76, 110), tipped("food", 92, rotate=105, opening_at=(108, 82))],
                 tint={"food": ["3", "4", "15", "16"]}),
    # The food is tipped over the onto, its opening above the falling bits (8-15), which are the food's colour.
    "SPRINKLE": dict(tile="STEP06", delete=["7", "16"], split="8",
                     slots=[slot("onto", 62, 90, 92), tipped("food", 84, rotate=140, opening_at=(140, 88))],
                     tint={"food": [str(i) for i in range(8, 16)]}),
    "CUT": dict(tile="STEP07", delete=["5", "6", "7", "8"], split="9", slots=[slot("food", 58, 64, 92)]),
    "PEEL": dict(tile="STEP08", delete=["3.0", "3.1", "3.2", "3.3", "3.4"], split="3.5",
                 slots=[slot("food", 56, 56, 100)]),
    "MIX": dict(tile="STEP09", delete=["7"], split="8", slots=[slot("food", 84, 64, 84)]),
    "BLEND": dict(tile="STEP10", delete=["3.1"], split="3.2", slots=[slot("food", 88, 36, 80)]),
    # The door shut: 4 is the glass, so the food is seen through it.
    "MICROWAVE": dict(tile="STEP36", delete=["3"], split="4", slots=[slot("food", 62, 58, 86)]),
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
    # As POUR: the food tipped, its opening at the top of the falling pieces (5), which are the food's colour.
    "POUR_DRY": dict(tile="STEP31", delete=["3", "4"], split="5",
                     slots=[slot("into", 86, 76, 110), tipped("food", 88, rotate=115, opening_at=(108, 86))],
                     tint={"food": ["5"]}),
    # 23-step-actions-hand: peeling by hand. 2 is the fruit's floor shadow (the food sticker brings its own), 3 the
    # half-peeled banana, 4 the pull-down arrow.
    "PEEL_BY_HAND": dict(tile="STEP32", delete=["2", "3"], split="4", slots=[slot("food", 44, 28, 150)]),
    # 26-cookbook-steps (each set's numbers are in that folder's TEMPLATES.md).
    "MICROWAVE_PUT_IN": dict(tile="STEP35", delete=["5"], split="6", slots=[slot("food", 75, 72, 108)]),
    "MICROWAVE_TAKE_OUT": dict(tile="STEP37", delete=["5"], split="6", slots=[slot("food", 85, 57, 88)]),
    # The flat slice (P24) sits high in its own canvas, which leaves the gap above the open sandwich.
    "PUT_TOP_SLICE": dict(tile="STEP38", delete=["3", "4"], split="5",
                          slots=[slot("onto", 57, 44, 142), slot("food", 57, 26, 142)]),
    # The front layer draws the blender's near rim over what falls in, so only P31 to P35 fit the into slot.
    "POUR_INTO_BLENDER": dict(tile="STEP39", delete=["2", "3", "4"], split="5",
                              slots=[slot("into", 72, 74, 112), tipped("food", 96, rotate=106, opening_at=(121, 73))],
                              tint={"food": ["5"]}),
    "DROP_INTO_BLENDER": dict(tile="STEP40", delete=["2", "3", "4"], split="5",
                              slots=[slot("into", 72, 74, 112), tipped("food", 76, rotate=150, opening_at=(132, 94))],
                              tint={"food": ["5"]}),
    "ADD_TO_BLENDER": dict(tile="STEP41", delete=["2", "3", "4"], split="5",
                           slots=[slot("into", 72, 74, 112), slot("food", 88, 26, 80)]),
    "SCOOP_INTO_BLENDER": dict(tile="STEP42", delete=["2", "3", "4"], split="5",
                               slots=[slot("into", 72, 74, 112), slot("food", 93, 26, 84)]),
}

# What a food sticker gives off in a tint layer, and where it comes out: [color] multiplies the tint layer (the
# liquid, sauce or pieces, not the package), [opening] is the spout or cap as fractions of the sticker's width and
# height (OPENING when left out). Store and in-use ids both, since a step may show either.
FOOD_LOOKS = {
    # Milk: the jug's cap is left of middle (the sticker has a glass beside the jug).
    "308": dict(color="#f7f5ee", opening=(0.395, 0.2)),
    "309": dict(color="#f7f5ee"),
    "310": dict(color="#f3f5f4"),
    "313": dict(color="#f4f1e2"),
    "346": dict(color="#efe6d6"),
    "347": dict(color="#efe4cc"),
    "348": dict(color="#f1ead8"),
    "R38": dict(color="#e8b33c"),  # apple juice
    "P38": dict(color="#e8b33c", opening=(0.5, 0.155)),  # apple juice, opened
    "R39": dict(color="#f59a1c"),  # orange juice
    "K61": dict(color="#cfe8f5", opening=(0.4, 0.28)),  # hot water, from the mug
    "420": dict(color="#e0a020"),  # honey
    "421": dict(color="#b5651d"),  # maple syrup
    "424": dict(color="#f3eedd"),  # corn syrup
    "451": dict(color="#c9b53a"),  # olive oils
    "452": dict(color="#e3cf5a"),
    "453": dict(color="#ecd66a"),  # canola, vegetable oil
    "454": dict(color="#ecd66a"),
    # Squeezed sauces, as the store bottle and as the upright squeeze bottle (18-prepared).
    "476": dict(color="#cf2a1f"),  # ketchup
    "Q01": dict(color="#cf2a1f"),
    "472": dict(color="#c9a227"),  # dijon mustard
    "473": dict(color="#f2c21b"),  # yellow mustard
    "475": dict(color="#f5eed6"),  # mayonnaise
    "Q03": dict(color="#f5eed6"),
    "R30": dict(color="#d9562b"),  # taco sauce
    # Dry foods that pour or sprinkle.
    "R18": dict(color="#e6b04c"),  # breakfast cereal (golden O's)
    "R20": dict(color="#c88f52"),  # granola
    "S19": dict(color="#9a5a2a"),  # ground cinnamon
    "R37": dict(color="#c08a5a"),  # cinnamon sugar
    "111": dict(color="#4a5fb8"),  # blueberries
    "R09": dict(color="#d0283a"),  # frozen strawberries
    "R10": dict(color="#6a3a86"),  # frozen mixed berries
    "345a": dict(color="#f2a044"),  # shredded cheddar
}

# Sample inputs for --preview, by verb then slot: sticker ids from the manifests. A toast slice (P02) otherwise.
PREVIEW = {
    "SPREAD": {"food": "J01", "onto": "P01"},
    "SQUEEZE": {"food": "Q01", "onto": "P01"},
    "SPRINKLE": {"food": "R37", "onto": "P02"},
    "SCOOP": {"food": "P05", "into": "P14"},
    "POUR": {"food": "308", "into": "K42"},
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
    "MICROWAVE": {"food": "P23"},
    "MICROWAVE_PUT_IN": {"food": "P22"},
    "MICROWAVE_TAKE_OUT": {"food": "D16"},
    "PUT_TOP_SLICE": {"food": "P24", "onto": "P25"},
    "POUR_INTO_BLENDER": {"food": "P38", "into": "P35"},
    "DROP_INTO_BLENDER": {"food": "R09", "into": "P31"},
    "ADD_TO_BLENDER": {"food": "P39", "into": "P32"},
    "SCOOP_INTO_BLENDER": {"food": "P05", "into": "P33"},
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
    slot_names = {s["name"] for s in spec["slots"]}
    for name, paths in spec.get("tint", {}).items():
        if name not in slot_names:
            sys.exit(f"{verb}: tint names {name}, which isn't one of its slots")
        for path in paths:
            p = key(path)
            if len(p) > 2 or p[0] >= len(well) or (len(p) == 2 and p[1] >= len(well[p[0]])):
                sys.exit(f"{verb}: tint {path} isn't a well child or its child in {spec['tile']}")
            if any(p[: len(key(d))] == key(d) for d in spec["delete"]):
                sys.exit(f"{verb}: tint {path} names a deleted object")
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


def tinted_paths(spec):
    return [key(p) for paths in spec.get("tint", {}).values() for p in paths]


def layer(root, spec, front):
    """A copy of [root] holding only the back or front layer of the scene."""
    t = copy.deepcopy(root)
    wi = well_index(t)
    well = t[wi]
    # Set transforms before anything is removed, while the paths still name the tile's objects.
    for path, transform in spec.get("transform", {}).items():
        p = key(path)
        (well[p[0]] if len(p) == 1 else well[p[0]][p[1]]).set("transform", transform)
    # Tinted objects are drawn in their own layer (tint_layer), so they're left out of this one.
    deleted = [key(p) for p in spec["delete"]] + tinted_paths(spec)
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


def hex_rgb(color):
    c = color.lstrip("#")
    if len(c) == 3:
        c = "".join(ch * 2 for ch in c)
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def lightness(color):
    r, g, b = hex_rgb(color)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


COLOR_ATTRS = ("fill", "stroke", "stop-color")


def colors_in(root):
    return [el.get(a) for el in root.iter() for a in COLOR_ATTRS if (el.get(a) or "").startswith("#")]


def tint_layer(root, spec, name):
    """A copy of [root] holding only the well's objects [name]'s food tints, in greys: each colour as its lightness
    over the lightest one's, so the lightest is white and comes out as the food's colour when multiplied. Returns
    the layer and the lightest colour, which stands in for a food with no colour of its own."""
    t = copy.deepcopy(root)
    wi = well_index(t)
    well = t[wi]
    kept = [key(p) for p in spec["tint"][name]]

    def keep(path):
        return any(path[: len(k)] == k for k in kept)

    for i, child in reversed(list(enumerate(well))):
        if any(len(k) > 1 and k[0] == i for k in kept) and not keep((i,)):
            for j, grand in reversed(list(enumerate(child))):
                if not keep((i, j)):
                    child.remove(grand)
        elif not keep((i,)):
            well.remove(child)
    for i, child in reversed(list(enumerate(t))):
        if child.tag != f"{{{NS}}}defs" and i != wi:
            t.remove(child)
    prune_defs(t)
    colors = colors_in(t)
    if not colors:
        sys.exit(f"{spec['tile']}: the {name} tint has nothing coloured in it")
    lightest = max(colors, key=lightness)
    top = lightness(lightest)
    for el in t.iter():
        for a in COLOR_ATTRS:
            c = el.get(a) or ""
            if c.startswith("#"):
                g = round(255 * min(1.0, lightness(c) / top))
                el.set(a, f"#{g:02x}{g:02x}{g:02x}")
    return t, "#" + "".join(f"{v:02x}" for v in hex_rgb(lightest))


def svg_bytes(root):
    return ET.tostring(root, encoding="unicode").encode()


def kt_float(v):
    return f"{float(v):g}f"


def kt_color(c):
    return f"0xFF{c.lstrip('#').upper()}"


def kotlin(tint_defaults):
    lines = [
        "// GENERATED by scripts/step-templates.py. Do not edit.",
        "package org.hack4impact.risedc.core.ui.components",
        "",
        "/**",
        " * The step templates bundled in files/step-templates (<verb>-back.svg, <verb>-front.svg and, for a slot",
        " * whose food tints part of the picture, <verb>-tint-<slot>.svg), by verb, with their input slots in the",
        " * tile's 256 x 256 space. See [StepTemplateImage].",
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
            args = [f'"{s["name"]}"', f"SlotRect({kt_float(x)}, {kt_float(y)}, {kt_float(w)}, {kt_float(h)})"]
            if s["rotate"]:
                args.append(f"rotation = {kt_float(s['rotate'])}")
            if s["opening"]:
                args.append(f"openingAt = SlotPoint({kt_float(s['opening'][0])}, {kt_float(s['opening'][1])})")
            if (verb, s["name"]) in tint_defaults:
                args.append(f"tint = {kt_color(tint_defaults[(verb, s['name'])])}")
            one_line = f"            TemplateSlot({', '.join(args)}),"
            if len(one_line) <= 120:
                lines.append(one_line)
            else:
                lines += ["            TemplateSlot(", *[f"                {a}," for a in args], "            ),"]
        lines.append("        ),")
    lines += [
        "    )",
        "",
        "    /** Where a sticker's opening is when [stickerOpenings] doesn't say: the top middle. */",
        f"    val defaultOpening: SlotPoint = SlotPoint({kt_float(OPENING[0])}, {kt_float(OPENING[1])})",
        "",
        "    /** The colour (ARGB) of what a food sticker gives off in a tint layer: milk, ketchup, cereal. */",
        "    val stickerColors: Map<String, Long> = mapOf(",
        *[f'        "{i}" to {kt_color(v["color"])},' for i, v in FOOD_LOOKS.items() if "color" in v],
        "    )",
        "",
        "    /** Where a sticker's opening (spout, cap) is, as fractions of its size, where it isn't the default. */",
        "    val stickerOpenings: Map<String, SlotPoint> = mapOf(",
        *[f'        "{i}" to SlotPoint({kt_float(v["opening"][0])}, {kt_float(v["opening"][1])}),'
          for i, v in FOOD_LOOKS.items() if "opening" in v],
        "    )",
        "}",
        "",
        "/**",
        " * An input slot of a step template: its parameter [name] and where it's drawn ([rect], for a sticker with the",
        " * default opening). A tipped slot is turned [rotation] degrees clockwise about its centre and moved so the",
        " * sticker's opening lands on [openingAt]. A slot with a [tint] has a tint layer, multiplied by its food's",
        " * colour, or by [tint] (ARGB) for a food with none.",
        " */",
        "data class TemplateSlot(",
        "    val name: String,",
        "    val rect: SlotRect,",
        "    val rotation: Float = 0f,",
        "    val openingAt: SlotPoint? = null,",
        "    val tint: Long? = null,",
        ")",
        "",
        "/** A rectangle in a tile's 256 x 256 space. */",
        "data class SlotRect(val x: Float, val y: Float, val width: Float, val height: Float)",
        "",
        "/** A point: in a tile's 256 x 256 space, or as fractions of a sticker's size. */",
        "data class SlotPoint(val x: Float, val y: Float)",
        "",
    ]
    return "\n".join(lines).encode()


def build():
    """The layer files by name, and each tinted slot's stand-in colour by (verb, slot)."""
    files = {}
    tint_defaults = {}
    for verb, spec in TEMPLATES.items():
        root = ET.parse(tile_file(spec["tile"])).getroot()
        check_paths(verb, root, spec)
        files[f"{verb}-back.svg"] = svg_bytes(layer(root, spec, front=False))
        files[f"{verb}-front.svg"] = svg_bytes(layer(root, spec, front=True))
        for name in spec.get("tint", {}):
            tinted, lightest = tint_layer(root, spec, name)
            files[f"{verb}-tint-{name}.svg"] = svg_bytes(tinted)
            tint_defaults[(verb, name)] = lightest
        for s in spec["slots"]:
            x, y, w, h = s["rect"]
            wx, wy, ww, wh = WELL
            if s["rotate"]:
                # A tipped slot's corners may leave the well (it's clipped there); its middle mustn't.
                cx, cy = x + w / 2, y + h / 2
                if not (wx <= cx <= wx + ww and wy <= cy <= wy + wh):
                    sys.exit(f"{verb} slot {s['name']}'s middle is outside the well")
            elif x < wx or y < wy or x + w > wx + ww or y + h > wy + wh:
                sys.exit(f"{verb} slot {s['name']} is outside the well")
    return files, tint_defaults


def manifest_file(sticker_id):
    # The folders' own first, as in copy-stickers.sh: a redrawn sticker replaces the one it corrects.
    manifests = sorted(
        os.path.join(STICKERS, d, "manifest.csv") for d in os.listdir(STICKERS)
        if os.path.isfile(os.path.join(STICKERS, d, "manifest.csv"))
    ) + [os.path.join(STICKERS, "manifest.csv")]
    for path in manifests:
        with open(path) as m:
            for line in m:
                parts = line.split(",", 2)
                if len(parts) > 1 and parts[1] == sticker_id:
                    return os.path.join(STICKERS, parts[0])
    sys.exit(f"No sticker {sticker_id} in the manifests")


def preview(files, tint_defaults, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        render_preview(files, tint_defaults, out_dir, tmp)


def render_preview(files, tint_defaults, out_dir, tmp):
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
            sticker = preview_id(verb, s["name"])
            x, y, w, h = s["rect"]
            if s["opening"]:
                x, y, w, h = tipped_rect(w, s["rotate"], s["opening"], FOOD_LOOKS.get(sticker, {}).get("opening", OPENING))
            png = os.path.join(tmp, f"{verb}-{s['name']}.png")
            subprocess.run(["rsvg-convert", "-w", str(round(w * scale)), manifest_file(sticker), "-o", png], check=True)
            if s["rotate"]:
                # -rotate grows the canvas to fit; keep the sticker's middle where it was.
                subprocess.run(["magick", png, "-background", "none", "-rotate", str(s["rotate"]), png], check=True)
                size = int(subprocess.run(["magick", "identify", "-format", "%w", png], check=True,
                                          capture_output=True, text=True).stdout)
                x, y = (x + w / 2) * scale - size / 2, (y + h / 2) * scale - size / 2
            else:
                x, y = x * scale, y * scale
            cmd += ["(", png, ")", "-geometry", f"{round(x):+d}{round(y):+d}", "-composite"]
        for name in spec.get("tint", {}):
            svg = os.path.join(tmp, f"{verb}-tint-{name}.svg")
            with open(svg, "wb") as f:
                f.write(files[f"{verb}-tint-{name}.svg"])
            subprocess.run(["rsvg-convert", "-w", str(256 * scale), svg, "-o", svg + ".png"], check=True)
            color = FOOD_LOOKS.get(preview_id(verb, name), {}).get("color") or tint_defaults[(verb, name)]
            # Multiply the greys by the colour, keeping the layer's own transparency.
            subprocess.run(["magick", svg + ".png", "(", "+clone", "-fill", color, "-colorize", "100", ")",
                            "-compose", "Multiply", "-composite", "(", svg + ".png", "-alpha", "extract", ")",
                            "-compose", "CopyOpacity", "-composite", svg + ".png"], check=True)
            cmd += ["(", svg + ".png", ")", "-compose", "Over", "-composite"]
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
    files, tint_defaults = build()
    kt = kotlin(tint_defaults)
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
        preview(files, tint_defaults, preview_dir)


if __name__ == "__main__":
    main()
