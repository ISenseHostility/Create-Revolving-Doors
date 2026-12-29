"""
Draws all pictures of the mod: python3 generate.py (needs Pillow and numpy).
Change something here instead of in the pictures themselves, so that everything keeps the same style.
"""
import math
import os
import sys
from multiprocessing import Pool

import numpy as np
from PIL import Image

from pixels import *

HERE = os.path.dirname(os.path.abspath(__file__))
ICON_IN_JAR = os.path.join(HERE, '..', 'shared', 'all', 'resources', 'create_revolving_doors.png')


# The door. These match the model in the game, but simplified.

def glass(r, y, seed=0):
    """See-through, with a few diagonal glints."""
    stripe = (texel(r) + texel(y) + seed) % 26
    shine = (stripe < 3) | (stripe == 5)
    return pick(shine, SHINE, GLASS), np.where(shine, 0.55, 0.3)


def framed(frame, tone, color, alpha):
    return pick(frame, tone, color), np.where(frame, 1.0, alpha)


def door(scene, x=0, z=0, angle=0.0, layers=2, facing=0.0, y=0.0, glow=0.0):
    """facing 0 has the openings at the front and the back."""
    middle = (x, y, z)
    top = layers - 0.12

    def wall(a, h):
        a = np.abs((a - facing + 180) % 360 - 180)
        side = np.abs(a - 90)
        arc = (a - 90) * math.pi / 180 * 1.42
        # No glints here: they would show through each other.
        color, alpha = np.broadcast_to(np.array(GLASS, float), a.shape + (3,)), 0.26
        post = (side > 36) | (np.abs(side - 13) < 2.4)
        beam = (h < 0.16) | (h > top - 0.1) | (np.abs((h + 0.5) % 1 - 0.5) < 0.055)
        lit = np.where(side > 40, 4, 3)
        tone = np.array(GOLD, float)[lit]
        tone = np.where((side > 46)[..., None], np.array(GOLD[2], float), tone)
        return np.where((post | beam)[..., None], tone, color), np.where(side > 49, 0, np.where(post | beam, 1.0, alpha))

    def panel(shade):
        def paint(r, h):
            color, alpha = glass(r, h, shade * 5)
            frame = (r > 1.2) | (r < 0.2) | (h < 0.2) | (h > top - 0.12) | (np.abs((h + 0.5) % 1 - 0.5) < 0.06)
            edge = (r > 1.28) | (h < 0.09)
            tone = pick(edge, GOLD[max(shade - 1, 0)], GOLD[shade])
            return np.where(frame[..., None], tone, color), np.where(frame, 1.0, alpha)
        return paint

    for i in range(4):
        a = angle + i * 90
        # The light comes from the left, so panels that face it are brighter.
        shade = 2 + int(round(1.4 * abs(math.cos(math.radians(a - 35)))))
        scene.upright(middle, a, panel(shade), 0.08, 1.34, 0.03, top)
    scene.tube(middle, 0.12, 0, top, lambda a, h: pick(a < -20, STEEL[2], STEEL[1]))
    scene.tube(middle, 1.42, 0, top, wall, both=True)

    def lid(px, pz):
        dx, dz = px - x, pz - z
        r = np.hypot(dx, dz)
        return np.where((r > 1.36)[..., None], np.array(GOLD[5], float), pick(r > 0.78, GOLD[4], GOLD[3]))

    scene.slab(y + top, y + layers + 0.06, lambda px, pz: np.hypot(px - x, pz - z) < 1.5, lid,
               lambda px, pz: pick(px - x < -0.6, GOLD[3], GOLD[2]))


def shaft(scene, x, z, y0, y1, turn=0.0):
    def paint(name, way, u, v):
        if name == 'y':
            return pick((np.abs(u - 0.15) < 0.07) & (np.abs(v - 0.15) < 0.07), STEEL[1], STEEL[3])
        light = STEEL[3] if name == 'z' else STEEL[2]
        return pick(np.abs(u - 0.15) < 0.04, STEEL[1], light)
    scene.box((-0.15, y0, -0.15), (0.3, y1 - y0, 0.3), paint, (x, z), turn)


def gear(scene, x, z, y0, y1, radius, teeth, turn, wood=WOOD):
    def inside(px, pz):
        dx, dz = px - x, pz - z
        r = np.hypot(dx, dz)
        a = (np.degrees(np.arctan2(dx, dz)) - turn) * teeth / 360 % 1
        return r < np.where(np.abs(a - 0.5) < 0.26, radius, radius - 0.2)

    def top(px, pz):
        dx, dz = px - x, pz - z
        r = np.hypot(dx, dz)
        a = (np.degrees(np.arctan2(dx, dz)) - turn) % 90
        spoke = np.minimum(a, 90 - a) * math.pi / 180 * r < 0.12
        color = pick(r > radius - 0.2, wood[3], wood[2])
        color = np.where(((np.abs(r - radius + 0.42) < 0.06) | (spoke & (r < radius - 0.4)))[..., None],
                         np.array(wood[3], float) * 1.18, color)
        return np.where((r < 0.27)[..., None], np.array(STEEL[2], float), color)

    scene.slab(y0, y1, inside, top, lambda px, pz: pick(px - x < 0, wood[1], wood[0]))


# People

PEOPLE = {
    'courier': dict(skin=(226, 168, 130), hair=(94, 52, 38), hat=(48, 78, 132), shirt=(63, 104, 168), arms=(52, 88, 146),
                    legs=(52, 50, 76), shoes=(38, 30, 42)),
    'lady': dict(skin=(188, 124, 90), hair=(54, 34, 40), hat=None, shirt=(196, 72, 78), arms=(168, 56, 68),
                 legs=(92, 44, 66), shoes=(48, 28, 40)),
    'engineer': dict(skin=(236, 184, 146), hair=(208, 142, 66), hat=(206, 152, 58), shirt=(94, 122, 96),
                     arms=(224, 214, 190), legs=(92, 72, 58), shoes=(52, 38, 36)),
    'gent': dict(skin=(214, 158, 128), hair=(150, 146, 150), hat=(44, 38, 54), shirt=(70, 60, 88), arms=(58, 50, 74),
                 legs=(46, 40, 58), shoes=(30, 24, 34)),
}


def person(scene, x, z, turn, who, y=0.0, stride=0.0, reach=0.0):
    """turn 0 looks to the front. Everything is in pixels of 1/16 block, like in the game."""
    p = PEOPLE[who]
    s = 0.9 / 16

    def plain(color, extra=None):
        def paint(name, way, u, v):
            light = {'y': 1.12, 'z': 1.0, 'x': 0.82}[name]
            base = np.broadcast_to(np.array(color, float), u.shape + (3,)).copy()
            if extra:
                extra(base, name, way, u / s, v / s)
            return (base * light).clip(0, 255)
        return paint

    def face(base, name, way, u, v):
        hair = (v > 5.6) | ((name == 'z') & (way < 0)) | ((name == 'x') & ((u < 5) if True else False) & (v > 2)) | (name == 'y')
        base[hair] = p['hair']
        if name == 'z' and way > 0:
            for left in (1.2, 4.9):
                base[(u > left) & (u < left + 1.9) & (v > 3) & (v < 4.9)] = (46, 32, 44)

    def belt(base, name, way, u, v):
        base[v < 1.2] = np.array(p['legs'], float) * 0.8
        if name == 'z' and way > 0 and who in ('gent', 'engineer'):
            base[(np.abs(u - 4) < 1) & (v > 3)] = CREAM if who == 'gent' else p['legs']

    def shoes(base, name, way, u, v):
        if name != 'y':
            base[v < 2] = p['shoes']

    step = math.sin(stride) * 2.6
    lift = max(0.0, math.cos(stride)) * 0.9
    m = (x, z)
    for side, way in ((-4, 1), (0, -1)):
        scene.box((side * s, y + (lift if way > 0 else 0) * 0, (-2 + step * way) * s), (4 * s, 11 * s, 4 * s),
                  plain(np.array(p['legs']) * (1 if way > 0 else 0.9), shoes), m, turn)
    scene.box((-4 * s, y + 11 * s, -2 * s), (8 * s, 10 * s, 4 * s), plain(p['shirt'], belt), m, turn)
    for side, way in ((-7, -1), (4, 1)):
        if reach:
            scene.box((side * s, y + 17 * s, -2 * s), (3 * s, 3.4 * s, (4 + reach) * s), plain(p['arms']), m, turn)
        else:
            scene.box((side * s, y + 12 * s, (-1.7 + step * way * 0.7) * s), (3 * s, 9 * s, 3.4 * s), plain(p['arms']), m, turn)
    scene.box((-4 * s, y + 21 * s, -4 * s), (8 * s, 8 * s, 8 * s), plain(p['skin'], face), m, turn)
    if p['hat']:
        tall = 5 if who == 'gent' else 2.4
        band = (190, 62, 66) if who == 'gent' else None

        def hat(base, name, way, u, v):
            if band and name != 'y':
                base[v < 2] = band
        scene.box((-5.2 * s, y + 28.8 * s, -5.2 * s), (10.4 * s, 1.1 * s, 10.4 * s), plain(p['hat']), m, turn)
        scene.box((-3.9 * s, y + 29.8 * s, -3.9 * s), (7.8 * s, tall * s, 7.8 * s), plain(np.array(p['hat']) * 1.1, hat), m, turn)


# Pictures

def picture(array):
    return Image.fromarray(np.asarray(array).clip(0, 255).astype('uint8'), 'RGB')


def flat_gear(size, radius, teeth, turn, hole, cx, cy):
    """A gear seen from the front, as a mask."""
    y, x = np.mgrid[0:size[1], 0:size[0]]
    dx, dy = x + 0.5 - cx, y + 0.5 - cy
    r = np.hypot(dx, dy)
    a = (np.degrees(np.arctan2(dx, dy)) - turn) * teeth / 360 % 1
    return (r < np.where(np.abs(a - 0.5) < 0.27, radius, radius * 0.84)) & (r > hole), r


def icon(frame=0, frames=48):
    """The first frame is the still. In the others the door turns around once, with someone who walks along."""
    n = 64
    turned = frame * 360 / frames
    base = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    y, x = np.mgrid[0:n, 0:n]
    corner = np.maximum(np.abs(x - 31.5) - 25.5, 0) ** 2 + np.maximum(np.abs(y - 31.5) - 25.5, 0) ** 2
    card = corner < 6.2 ** 2
    inner = np.maximum(np.abs(x - 31.5) - 24, 0) ** 2 + np.maximum(np.abs(y - 31.5) - 24, 0) ** 2 < 5.2 ** 2
    sky = np.zeros((n, n, 3))
    bands = [(40, 36, 74), (56, 44, 90), (82, 54, 102), (118, 66, 104), (164, 84, 96), (212, 116, 84), (240, 160, 92)]
    for i, band in enumerate(bands):
        sky[y >= i * 8 - 1 + ((x + y) % 2) * 1] = band
    mask, r = flat_gear((n, n), 29.5, 12, 15 - frame * 60 / frames, 0, 32, 30)
    sky = np.where((mask & inner)[..., None], sky * 0.72 + np.array((255, 190, 120)) * 0.16, sky)
    sky = np.where((mask & (np.abs(r - 20.5) < 1.2))[..., None], sky * 0.86, sky)
    ground = y > 49
    sky = np.where(ground[..., None], pick((x // 8 + (y - 50) // 5) % 2 == 0, STONE[0], STONE[1]), sky)
    rug = ground & (np.abs(x - 31.5) < 9 + (y - 49) * 0.5)
    sky = np.where(rug[..., None], np.array(CARPET[1], float), sky)
    rim = pick(y < 3, GOLD[5], pick((y > 60), GOLD[2], GOLD[3]))
    art = np.where(inner[..., None], sky, rim)

    scene = Scene(n, n, tilt=24, middle=(0, 0.93), size=15.2)
    shaft(scene, 0, 0, 2.0, 2.75)
    gear(scene, 0, 0, 2.42, 2.66, 0.86, 10, 8 + turned)
    door(scene, angle=66 + turned)
    # She looks where she goes, but at the front she turns around to look outside.
    a = math.radians(turned)
    look = 28 + turned + 90 * min(1, min(frame, frames - frame) / 7)
    person(scene, 0.42 * math.cos(a) + 0.78 * math.sin(a), 0.78 * math.cos(a) - 0.42 * math.sin(a), look, 'lady',
           stride=1.2 + 5 * 2 * math.pi * frame / frames)
    rgb, covered = scene.render(art)
    sprite = outline(rgb, covered)
    out = Image.fromarray(np.dstack([art.clip(0, 255), np.where(card, 255, 0)]).astype('uint8'), 'RGBA')
    shadow = np.zeros((n, n, 4), 'uint8')
    shadow[(np.hypot((x - 32) / 25, (y - 52.5) / 7) < 1) & ground] = (*INK, 110)
    out.alpha_composite(Image.fromarray(shadow, 'RGBA'))
    out.alpha_composite(sprite)
    # The frame goes over everything again.
    ring = np.asarray(out).copy()
    ring[~inner & card, :3] = rim[~inner & card]
    border = card & ~(corner < 5.2 ** 2)
    ring[border, :3] = INK
    return Image.fromarray(ring, 'RGBA')


def dusk(w, h, horizon):
    """The evening sky, with a skyline and stars."""
    y, x = np.mgrid[0:h, 0:w]
    bands = [(30, 27, 62), (40, 34, 76), (56, 43, 90), (80, 53, 102), (114, 65, 106), (158, 82, 100), (206, 112, 88),
             (238, 156, 92)]
    level = (y + ((x + y) % 2) * 1.5) / horizon * len(bands)
    sky = np.array(bands, float)[np.clip(level.astype(int), 0, len(bands) - 1)]
    rng = np.random.default_rng(4)
    for _ in range(w // 7):
        sx, sy = rng.integers(0, w), rng.integers(0, horizon // 2)
        sky[sy, sx] = (232, 214, 220) if rng.random() < 0.4 else (150, 128, 168)
    at = -4
    while at < w:
        width, height = rng.integers(9, 20), rng.integers(horizon // 5, horizon // 2)
        house = (y >= horizon - height) & (x >= at) & (x < at + width)
        sky[house] = (62, 40, 78)
        for wy in range(horizon - height + 3, horizon - 2, 5):
            for wx in range(at + 2, at + width - 2, 4):
                if rng.random() < 0.42 and 0 <= wx < w - 1:
                    sky[wy:wy + 2, wx:wx + 2] = (244, 176, 96)
        at += width + rng.integers(0, 3)
    return sky


def tiles(x, z):
    a = (np.floor(x / 1.0) + np.floor(z / 1.0)).astype(int) % 2
    seam = (np.abs(x % 1 - 0.5) > 0.47) | (np.abs(z % 1 - 0.5) > 0.45)
    return np.where(seam[..., None], np.array(STONE[0], float), pick(a, STONE[1], STONE[2]))


def bricks(u, v):
    row = np.floor(v * 4).astype(int)
    col = u * 2 + (row % 2) * 0.5
    seam = (v * 4 % 1 < 0.24) | (col % 1 < 0.1)
    kind = (np.floor(col).astype(int) * 7 + row * 13) % 5
    color = np.where((kind == 0)[..., None], np.array(BRICK[2], float), np.array(BRICK[1], float))
    return np.where(seam[..., None], np.array(BRICK[0], float), color)


WINDOW = [(255, 214, 130), (248, 184, 98), (226, 146, 78)]


def facade(scene, left, right, height, windows, gap=1.62):
    """A brick wall at z = 0, with an opening in the middle for the door."""
    def wall(name, way, u, v):
        x = u + left
        color = bricks(u, v)
        for wx in windows:
            inside = (np.abs(x - wx) < 0.95) & (v > 0.75) & (v < 2.95)
            frame = (np.abs(x - wx) > 0.83) | (v < 0.88) | (v > 2.82) | (np.abs(x - wx) < 0.05) | (np.abs(v - 1.85) < 0.05)
            glow = pick(v > 2.2, WINDOW[0], pick(v > 1.5, WINDOW[1], WINDOW[2]))
            shelf = (np.abs(x - wx + 0.4) < 0.3) & (v < 1.5) & (v > 0.9)
            glow = np.where(shelf[..., None], np.array(WINDOW[2], float) * 0.72, glow)
            color = np.where(inside[..., None], np.where(frame[..., None], np.array(WOOD[1], float), glow), color)
        base = v < 0.35
        color = np.where(base[..., None], pick(v > 0.28, STONE[2], STONE[1]), color)
        light = 1.0 if name == 'z' else 0.75
        return color * light if name != 'y' else np.broadcast_to(np.array(WOOD[2], float), color.shape)

    scene.box((left, 0, -0.5), (-gap - left, height, 0.5), wall)
    scene.box((gap, 0, -0.5), (right - gap, height, 0.5), lambda n, w, u, v: wall(n, w, u + gap - left, v))
    beam = lambda n, w, u, v: pick(v > 0.3, WOOD[3], WOOD[2]) if n == 'z' else np.broadcast_to(np.array(WOOD[3], float), u.shape + (3,))
    scene.box((left, height - 0.1, -0.6), (right - left, 0.4, 0.8), beam)
    post = lambda n, w, u, v: pick(np.abs(u - 0.15) < 0.05, WOOD[1], WOOD[2]) if n != 'y' else np.broadcast_to(np.array(WOOD[3], float), u.shape + (3,))
    for x in (-gap - 0.3, gap):
        scene.box((x, 0, -0.3), (0.3, height, 0.4), post)
    # The dark room behind the door.
    room = lambda n, w, u, v: pick(v < 1.4, (92, 52, 52), (70, 40, 48)) if n == 'z' else np.broadcast_to(np.array((58, 34, 44), float), u.shape + (3,))
    scene.box((-gap, 0, -3.2), (2 * gap, height - 1, 0.2), room)


def lamp(scene, x, z, y):
    scene.box((x - 0.06, y + 0.45, -0.1), (0.12, 0.1, z + 0.1), lambda n, w, u, v: np.broadcast_to(np.array(STEEL[0], float), u.shape + (3,)))
    def light(n, w, u, v):
        return pick((v < 0.08) | (v > 0.36), STEEL[1], pick(np.abs(u - 0.15) < 0.09, (255, 244, 190), (255, 198, 96)))
    scene.box((x - 0.15, y, z - 0.15), (0.3, 0.45, 0.3), light)


CARRY = 0.85
RIDE = 150


def walk_through(progress, side, turns):
    """
    Where someone is who walks through a powered door, for a progress from 0 to 1 in which the door turns a number of
    quarters. They start in front of the door if side is 1, and behind it if side is -1.
    Returns x, z, which way they look, and how far they have walked.
    """
    ride = math.radians(RIDE) * CARRY
    total = math.radians(turns * 90) * CARRY
    walk = (total - ride) / 2
    d = progress % 1 * total
    a = 0 if side > 0 else math.pi
    look = 180 if side > 0 else 0
    if d < walk:
        return 0.0, side * (CARRY + walk - d), look, d
    if d < walk + ride:
        a += (d - walk) / CARRY
        return math.sin(a) * CARRY, math.cos(a) * CARRY, math.degrees(a) + 90, d
    a += math.radians(RIDE)
    return math.sin(a) * CARRY, math.cos(a) * CARRY - side * (d - walk - ride), look, d


def door_angle(progress, turns):
    """The angle at which people from walk_through end up exactly between two panels."""
    return progress * turns * 90 + 45 - (turns * 90 - RIDE) / 2


def walkers(scene, progress, turns, people):
    """people is a list of who, side, and how much earlier they started. That has to be a multiple of 1 / turns."""
    for who, side, earlier in people:
        x, z, look, d = walk_through(progress + earlier, side, turns)
        person(scene, x, z, look, who, stride=d * 5.2)


def banner(frame, frames):
    w, h = 320, 112
    turns = 8
    turn = frame / frames * turns
    ground = 66
    art = dusk(w, h, ground)
    # Some see-through gears in the sky.
    for cx, cy, r, teeth, way in ((20, 16, 25, 12, 1), (59, -7, 24, 12, -1), (142, 8, 17, 9, 1)):
        mask, dist = flat_gear((w, h), r, teeth, way * turn * 360 / teeth + 7, r * 0.3, cx, cy)
        art = np.where(mask[..., None], art * 0.8 + np.array((255, 180, 130)) * 0.13, art)
    scene = Scene(w, h, tilt=22, middle=(-4.95, 1.0), size=17.5)
    scene.floor(0, lambda x, z: np.where((np.abs(x) < 0.95)[..., None],
                pick(np.abs(x) > 0.8, GOLD[2], CARPET[1]), tiles(x, z)), lambda x, z: z > -3.4)
    facade(scene, -4.35, 9, 3.15, (-3.05, 3.15))
    lamp(scene, -1.95, 0.45, 1.75)
    lamp(scene, 1.95, 0.45, 1.75)
    shaft(scene, 0, 0, 2.0, 4.6, turn * 90)
    gear(scene, 0, 0, 2.55, 2.78, 1.0, 12, turn * 90)
    door(scene, angle=door_angle(frame / frames, turns))
    person(scene, -2.75, 1.5, 38, 'engineer')
    walkers(scene, frame / frames, turns, [('courier', 1, 0), ('lady', -1, 0)])
    rgb, _ = scene.render(art)
    out = picture(rgb).convert('RGBA')

    # The sign
    px, py, pw, ph = 9, 18, 168, 69
    sign = np.asarray(out).copy()
    y, x = np.mgrid[0:h, 0:w]
    outer = (x >= px) & (x < px + pw) & (y >= py) & (y < py + ph)
    cut = lambda k: (np.minimum(x - px, px + pw - 1 - x) + np.minimum(y - py, py + ph - 1 - y)) < k
    outer &= ~cut(3)
    deep = (x >= px + 3) & (x < px + pw - 3) & (y >= py + 3) & (y < py + ph - 3)
    shade = np.roll(np.roll(outer, 3, 0), 2, 1) & ~outer
    sign[shade, :3] = sign[shade, :3] * 0.55
    sign[outer, :3] = np.where((y < py + 1)[..., None], GOLD[5], np.where((y > py + ph - 2)[..., None], GOLD[1], GOLD[3]))[outer]
    board = np.where((((y - py) // 8) % 2 == 0)[..., None], np.array(WOOD[1]), np.array((58, 36, 31)))
    board = np.where((((y - py) % 8) == 0)[..., None], np.array(WOOD[0]), board)
    sign[deep, :3] = board[deep]
    edge = deep & ~((x >= px + 4) & (x < px + pw - 4) & (y >= py + 4) & (y < py + ph - 4))
    sign[edge, :3] = GOLD[0]
    for bx, by in ((px + 6, py + 6), (px + pw - 8, py + 6), (px + 6, py + ph - 8), (px + pw - 8, py + ph - 8)):
        sign[by:by + 2, bx:bx + 2, :3] = GOLD[3]
        sign[by, bx, :3] = GOLD[5]
    out = Image.fromarray(sign, 'RGBA').copy()
    ramp = [GOLD[5]] * 4 + [GOLD[4]] * 7 + [GOLD[3]] * 5 + [GOLD[2]] * 4
    write(out, 'CREATE:', px + 14, py + 9, CREAM, edge=INK)
    write(out, 'REVOLVING', px + 13, py + 19, ramp, font=BIG, times=2, edge=INK)
    write(out, 'DOORS', px + 13, py + 42, ramp, font=BIG, times=2, edge=INK)
    write(out, 'PUSH IT.', px + 105, py + 43, TEAL[3], edge=INK)
    write(out, 'POWER IT.', px + 105, py + 54, TEAL[3], edge=INK)
    return out


# The feature cards

CARD = (120, 84)


def card(draw, background=(0, 0)):
    """An evening street with something on it, in a golden frame."""
    w, h = CARD
    art = dusk(w, h, 44)
    scene = Scene(w, h, tilt=22, middle=background, size=13.5)
    scene.floor(0, tiles, lambda x, z: z > -2.6)
    draw(scene)
    rgb, _ = scene.render(art)
    y, x = np.mgrid[0:h, 0:w]
    edge = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    corner = np.minimum(x, w - 1 - x) + np.minimum(y, h - 1 - y)
    rgb = np.where((edge < 2)[..., None], np.where((y < 2)[..., None], GOLD[4], np.where((y > h - 3)[..., None], GOLD[2], GOLD[3])), rgb)
    rgb = np.where((edge == 2)[..., None], np.array(INK, float), rgb)
    rgb = np.where((corner < 6)[..., None], np.array(GOLD[3], float), rgb)
    rgb = np.where((corner == 6)[..., None] & (edge >= 2)[..., None], np.array(INK, float), rgb)
    return picture(rgb)


def solid(top, front, side):
    return lambda n, w, u, v: np.broadcast_to(np.array({'y': top, 'z': front, 'x': side}[n], float), u.shape + (3,))


def card_stack(frame, frames=56):
    phase, part = divmod(frame / frames * 4, 1)
    # Each quarter of the animation, another layer drops onto the door. At the end it starts over.
    layers = int(phase) + 1
    fall = (1 - min(1, part * 3)) ** 2 * 3.2

    def draw(scene):
        angle = frame / frames * 360
        if layers > 1:
            door(scene, angle=angle, layers=layers - 1)
        door(scene, angle=angle, layers=1, y=layers - 1 + fall)
        person(scene, -2.7, 0.6, 40, 'engineer')
        person(scene, 2.75, 0.2, -40, 'gent')
    return card(draw, (0, 1.75))


def machine(scene, x, z, y, turn):
    """A millstone."""
    scene.slab(y, y + 0.35, lambda a, b: np.hypot(a - x, b - z) < 0.5, lambda a, b: pick(np.hypot(a - x, b - z) < 0.2, STEEL[0], STONE[2]),
               lambda a, b: pick(a - x < 0, STONE[1], STONE[0]))
    gear(scene, x, z, y + 0.35, y + 0.55, 0.62, 8, turn)
    scene.slab(y + 0.55, y + 0.95, lambda a, b: np.hypot(a - x, b - z) < 0.45, lambda a, b: pick(np.hypot(a - x, b - z) < 0.25, INK, WOOD[3]),
               lambda a, b: pick(a - x < 0, STONE[3], STONE[2]))


def card_push(frame, frames=48):
    turn = frame / frames * 360

    def draw(scene):
        door(scene, angle=turn + 45)
        shaft(scene, 0, 0, 2, 2.5, turn)
        gear(scene, 0, 0, 2.45, 2.65, 0.95, 16, turn)
        scene.box((1.15, 0, -0.45), (0.9, 2.1, 0.9), lambda n, w, u, v: solid(WOOD[3], WOOD[2], WOOD[1])(n, w, u, v)
                  * np.where((np.abs(u - 0.45) > 0.36) | (v > 1.95) | (v < 0.1), 1.25, 1.0)[..., None])
        machine(scene, 1.6, 0, 2.1, -turn * 2 + 11)
        a = math.radians(turn - 4)
        person(scene, math.sin(a) * 0.8, math.cos(a) * 0.8, turn - 4 + 90, 'courier', stride=turn / 22.5 * 2, reach=3)
        flour = frame % 12
        scene.box((1.55 + math.sin(frame) * 0.2, 3.05 + flour * 0.05, 0), (0.12, 0.12, 0.12), solid(CREAM, CREAM, CREAM))
        scene.box((1.4 + math.cos(frame * 2) * 0.2, 3.05 + (flour + 6) % 12 * 0.05, 0.2), (0.1, 0.1, 0.1), solid(CREAM, CREAM, CREAM))
    return card(draw, (0.25, 1.55))


def card_power(frame, frames=64):
    turns = 8

    def draw(scene):
        shaft(scene, 0, 0, 2, 3.0, frame / frames * 720)
        scene.box((-0.45, 2.75, -0.45), (0.9, 0.75, 0.9), lambda n, w, u, v: solid((168, 92, 168), (128, 62, 142), (96, 46, 116))(n, w, u, v)
                  * np.where((np.abs(u - 0.45) > 0.34) | (np.abs(v - 0.37) > 0.28), 0.6, 1.0)[..., None])
        door(scene, angle=door_angle(frame / frames, turns))
        walkers(scene, frame / frames, turns, [('lady', 1, 0), ('gent', -1, 0)])
    return card(draw, (0, 1.55))


def card_redstone(frame, frames=48):
    # Three quarter turns with a blink each, and then someone pulls the lever.
    moving = 33
    locked = frame >= moving
    quarters = min(frame, moving) / moving * 3
    lit = not locked and quarters % 1 < 0.36

    def draw(scene):
        door(scene, angle=quarters * 90 + 45)
        shaft(scene, 0, 0, 2, 5)
        dust = RED[2] if lit else RED[0]
        scene.box((1.55, 0, -0.45), (0.9, 0.12, 0.9), solid(STONE[3], STONE[2], STONE[1]))
        for x, z in ((1.75, -0.2), (1.75, 0.2), (2.2, 0)):
            scene.box((x - 0.06, 0.12, z - 0.06), (0.12, 0.3, 0.12), solid(*(RED[2:3] * 3 if lit or x > 2 and lit else [RED[1]] * 3)))
        scene.box((2.5, 0, -0.45), (0.9, 0.9, 0.9), lambda n, w, u, v: solid(*([(255, 226, 150), (255, 200, 104), (232, 160, 76)] if lit else [(128, 78, 48), (104, 60, 42), (82, 46, 38)]))(n, w, u, v)
                  * np.where((np.abs(u - 0.45) > 0.36) | (np.abs(v - 0.45) > 0.36) | ((np.abs(u - 0.45) < 0.05) | (np.abs(v - 0.45) < 0.05)), 0.68, 1.0)[..., None])
        scene.box((-2.35, 0, -0.1), (0.5, 0.14, 0.7), solid(STONE[3], STONE[2], STONE[1]))
        scene.box((-2.15, 0.14, 0.4 if locked else 0.0), (0.12, 0.5, 0.12), solid(WOOD[3], WOOD[3], WOOD[2]))
        glow = solid(*([RED[3], RED[2], RED[1]] if locked else [RED[0]] * 3))
        scene.box((-1.83, 0, 0.17), (0.32, 0.05, 0.16), glow)
        person(scene, -2.85, 0.75, 60, 'engineer', reach=2.5 if frame > moving - 3 and frame < moving + 4 else 0)
        # Trapped
        a = math.radians(quarters * 90 - 180)
        person(scene, math.sin(a) * 0.85, math.cos(a) * 0.85, math.degrees(a) + 90 + (math.sin((frame - moving) * 1.1) * 30 if locked else 0),
               'gent', stride=0 if locked else frame * 0.7)
    return card(draw, (0.15, 1.55))


def recipe(frame=0, frames=48):
    """The items hop one by one, while the door turns."""
    time = frame / frames
    n = 22
    w, h = 3 * n + 62, 3 * n + 12
    out = Image.new('RGBA', (w, h), (*WOOD[1], 255))
    y, x = np.mgrid[0:h, 0:w]
    rgb = np.where((y // 8 % 2 == 0)[..., None], np.array(WOOD[1]), np.array((58, 36, 31)))
    edge = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    rgb = np.where((edge < 2)[..., None], np.array(GOLD[3]), np.where((edge == 2)[..., None], np.array(GOLD[0]), rgb))
    out = Image.fromarray(np.dstack([rgb, np.full((h, w), 255)]).astype('uint8'), 'RGBA').copy()

    def slot(px, py, size, draw, tilt=30, turn=45.0, middle=(0, 0.45), zoom=15.0, up=0):
        cell = np.zeros((size, size, 3)) + np.array((84, 60, 52))
        cell[0], cell[:, 0], cell[-1], cell[:, -1] = INK, INK, WOOD[3], WOOD[3]
        scene = Scene(size, size, turn=turn, tilt=tilt, middle=middle, size=zoom)
        draw(scene)
        art, covered = scene.render(cell)
        out.paste(Image.fromarray(np.dstack([cell, np.full((size, size), 255)]).astype('uint8'), 'RGBA'), (px, py))
        out.alpha_composite(outline(art, covered), (px, py - up))

    def ingot(scene):
        def paint(n, w, u, v):
            return solid(GOLD[5], GOLD[4], GOLD[2])(n, w, u, v)
        scene.box((-0.5, 0.15, -0.2), (1.0, 0.3, 0.4), paint)

    def pane(scene):
        def paint(r, h):
            frame = (np.abs(r) > 0.42) | (h < 0.08) | (h > 0.92)
            color, _ = glass(r, h, 6)
            return pick(frame, SHINE, color), np.where(frame, 1.0, 0.75)
        scene.upright((0, 0, 0), 90, paint, -0.5, 0.5, 0, 1)

    items = [ingot] * 3 + [pane, lambda s: shaft(s, 0, 0, 0, 1), pane] * 2
    for i, item in enumerate(items):
        slot(6 + i % 3 * n, 6 + i // 3 * n, n - 1, item, turn=0 if item is pane else 35.0, up=int(0 <= time * 16 - 1 - i < 1))
    arrow = np.zeros((9, 13), bool)
    arrow[3:6, :8] = True
    for i in range(5):
        arrow[i:9 - i, 7 + i] = True
    stamp(out, arrow, 3 * n + 9 + round(1.4 * math.sin(4 * math.pi * time)), h // 2 - 4, CREAM)
    slot(3 * n + 26, h // 2 - 15, 30, lambda s: door(s, angle=30 + 180 * time, layers=1), tilt=28, turn=0.0, middle=(0, 0.42), zoom=8.6)
    write(out, '2', 3 * n + 48, h // 2 + 5, CREAM, edge=INK)
    return out


# Badges

INKS = {'k': INK, 'w': CREAM, 'g': GOLD[4], 'G': GOLD[2], 'y': GOLD[5], 's': STEEL[3], 'S': STEEL[1], 'm': STEEL[2],
        'o': (240, 134, 58), 'O': (190, 88, 44), 't': TEAL[3], 'T': TEAL[1], 'r': RED[2], 'R': RED[1],
        'c': (222, 204, 168), 'C': (170, 146, 112), 'b': WOOD[3], 'B': WOOD[2], 'l': (132, 204, 116), 'L': (72, 140, 84)}
ICONS = {
    'anvil': """
..............
..............
ssssssssssss..
sssssssssssss.
.mmmmmmmmmmm..
...mmmmmmm....
.....SSS......
.....SSS......
.....SSS......
....mmmmm.....
...sssssss....
..mmmmmmmmm...
..SSSSSSSSS...
..............""",
    'fox': """
..............
.o..........o.
.oo........oo.
.oOo......oOo.
.oOoooooooOoo.
.oooooooooooo.
.oookooookooo.
.oookooookooo.
.wwooooooooww.
..wwwoooowww..
...wwwkkwww...
....wwwwww....
......ww......
..............""",
    'cloth': """
..............
........cc....
.......cccc...
......cccCcc..
.....cccCcCcc.
....cccCcCccc.
...cccCcCccC..
..cccCcCccC...
.cccCcCccC....
.ccCcCccC.....
..cccccC......
...cccC.......
....CC........
..............""",
    'cog': """
..............
.....bbb......
.bb..bbb..bb..
.bbbbbbbbbbb..
..bbbBBBbbb...
..bbBsssBbb...
bbbBssSssBbbb.
bbbBsSSSsBbbb.
bbbBssSssBbbb.
..bbBsssBbb...
..bbbBBBbbb...
.bbbbbbbbbbb..
.bb..bbb..bb..
.....bbb......""",
    'shield': """
..............
.tttttttttttt.
.tTTTTTTTTTTt.
.tTTTTTTTTwTt.
.tTTTTTTTwwTt.
.tTwTTTTwwTTt.
.tTwwTTwwTTTt.
.tTTwwwwTTTTt.
..tTTwwTTTTt..
..tTTTTTTTTt..
...tTTTTTTt...
....tTTTTt....
.....tttt.....
..............""",
    'scroll': """
..............
..yyyyyyyyyy..
.ywwwwwwwwwwy.
.yywwwwwwwwyy.
...wCCCCCCw...
...wwwwwwww...
...wCCCCCCw...
...wwwwwwww...
...wCCCCwww...
...wwwwwRRw...
...wwwwwRRw...
.yywwwwwwwwyy.
..yyyyyyyyyy..
..............""",
    'download': """
..............
.....oooo.....
.....oooo.....
.....oooo.....
.....oooo.....
..oooooooooo..
...oooooooo...
....oooooo....
.....oooo.....
......oo......
.yy........yy.
.yy........yy.
.yyyyyyyyyyyy.
..............""",
    'code': """
..............
..............
........ww....
...ww...ww....
..ww....ww....
.ww....ww..ww.
ww.....ww...ww
ww.....ww...ww
.ww....ww..ww.
..ww..ww..ww..
...ww.ww.ww...
......ww......
..............
..............""",
    'bug': """
..............
...k......k...
....k....k....
....kkkkkk....
...kkwkkwkk...
.k..rrkkrr..k.
..krrrkkrrrk..
...rkrkkrkr...
.kkrrrkkrrrkk.
...rrkkkkrr...
..krrrkkrrrk..
.k.rkrkkrkr.k.
....rrkkrr....
..............""",
}


def badge(icon, small, big, tint, light):
    """Two lines of text next to an icon."""
    a, b = text_mask(small), text_mask(big)
    w, h = 26 + max(a.shape[1], b.shape[1]) + 6, 24
    y, x = np.mgrid[0:h, 0:w]
    tint = np.array(tint, float)
    rgb = np.where((x < 22)[..., None], tint * 0.72, np.where((y < h / 2)[..., None], tint * 1.1, tint))
    edge = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    rgb = np.where((edge == 1)[..., None], np.where((y == 1)[..., None], GOLD[5], np.where((y == h - 2)[..., None], GOLD[2], GOLD[3])), rgb)
    rgb = np.where((edge == 0)[..., None], np.array(INK, float), rgb)
    corner = np.minimum(x, w - 1 - x) + np.minimum(y, h - 1 - y)
    rgb = np.where((corner == 1)[..., None], np.array(INK, float), rgb)
    alpha = np.where(corner == 0, 0, 255)
    out = Image.fromarray(np.dstack([rgb.clip(0, 255), alpha]).astype('uint8'), 'RGBA').copy()
    rows = ICONS[icon].strip().split('\n')
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != '.':
                out.putpixel((5 + i, 5 + j), INKS[ch])
    write(out, small, 26, 4, light, shadow=INK)
    write(out, big, 26, 13, CREAM, shadow=INK)
    return out


BADGES = {
    'forge': ('anvil', 'AVAILABLE FOR', 'FORGE', (52, 60, 88), (158, 172, 208)),
    'neoforge': ('fox', 'AVAILABLE FOR', 'NEOFORGE', (112, 58, 44), (246, 184, 130)),
    'fabric': ('cloth', 'AVAILABLE FOR', 'FABRIC', (96, 80, 66), (224, 206, 170)),
    'create': ('cog', 'REQUIRES', 'CREATE', (106, 74, 40), (242, 208, 140)),
    'lts-1.20.1': ('shield', 'LTS VERSION', '1.20.1', (32, 74, 84), (138, 214, 202)),
    'lts-1.21.1': ('shield', 'LTS VERSION', '1.21.1', (32, 74, 84), (138, 214, 202)),
    'lts-26': ('shield', 'LTS VERSION', '26.X', (32, 74, 84), (138, 214, 202)),
    'license': ('scroll', 'LICENSE', 'MIT', (98, 50, 62), (240, 184, 176)),
    'curseforge': ('download', 'DOWNLOAD ON', 'CURSEFORGE', (92, 44, 38), (250, 178, 120)),
    'github': ('code', 'SOURCE ON', 'GITHUB', (56, 50, 78), (190, 180, 220)),
    'issues': ('bug', 'FOUND A BUG?', 'TELL ME', (62, 92, 66), (180, 222, 164)),
}


def _draw(job):
    name, frame = job
    return globals()[name](*frame)


ANIMATIONS = {
    # File name: the function, how many frames, how much larger, how long each frame takes, and which one is the still
    'banner': ('banner', 96, 3, 70, 34),
    'stack': ('card_stack', 56, 4, 80, 40),
    'push': ('card_push', 48, 4, 70, 6),
    'power': ('card_power', 64, 4, 70, 30),
    'redstone': ('card_redstone', 48, 4, 80, 3),
}

if __name__ == '__main__':
    what = sys.argv[1:] or ['icon', 'recipe', 'badges', *ANIMATIONS]
    if 'icon' in what:
        small = icon()
        scale(small, 8).save(os.path.join(HERE, 'icon.png'), optimize=True)
        scale(small, 4).save(ICON_IN_JAR, optimize=True)
        with Pool() as pool:
            save_icon_gif(pool.map(_draw, [('icon', (i, 48)) for i in range(48)]), os.path.join(HERE, 'icon.gif'), 8, 80)
    if 'recipe' in what:
        with Pool() as pool:
            frames = pool.map(_draw, [('recipe', (i, 48)) for i in range(48)])
        scale(frames[0], 4).save(os.path.join(HERE, 'recipe.png'), optimize=True)
        save_icon_gif(frames, os.path.join(HERE, 'recipe.gif'), 4, 80)
    if 'badges' in what:
        os.makedirs(os.path.join(HERE, 'badges'), exist_ok=True)
        for file, content in BADGES.items():
            scale(badge(*content), 4).save(os.path.join(HERE, 'badges', file + '.png'), optimize=True)
    with Pool() as pool:
        for file, (name, count, times, ms, still) in ANIMATIONS.items():
            if file not in what:
                continue
            frames = pool.map(_draw, [(name, (i, count)) for i in range(count)])
            save_gif(frames, os.path.join(HERE, file + '.gif'), times, ms)
            if file == 'banner':
                scale(frames[still], 4).convert('RGB').save(os.path.join(HERE, 'banner.png'), optimize=True)
