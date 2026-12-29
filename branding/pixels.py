"""
A tiny renderer for pixel art: it draws 3D shapes at a very low resolution, without any smoothing.
One block is 16 pixels wide, just like in the game. See generate.py for the pictures themselves.
"""
import math

import numpy as np
from PIL import Image

INK = (38, 24, 27)
GOLD = [(84, 48, 26), (125, 77, 35), (170, 113, 48), (208, 151, 73), (235, 190, 108), (253, 226, 158)]
WOOD = [(48, 29, 28), (66, 41, 33), (88, 57, 40), (112, 75, 50)]
STEEL = [(47, 45, 58), (71, 71, 86), (101, 103, 117), (138, 142, 152), (178, 183, 188)]
BRICK = [(88, 41, 46), (117, 55, 52), (143, 72, 60), (166, 92, 71)]
CARPET = [(110, 26, 44), (152, 38, 52), (187, 58, 60)]
STONE = [(83, 80, 98), (104, 101, 117), (124, 121, 134), (146, 144, 153)]
GLASS = (164, 219, 226)
SHINE = (240, 252, 250)
CREAM = (255, 242, 211)
TEAL = [(26, 58, 74), (38, 92, 104), (62, 137, 141), (111, 188, 178)]
RED = [(92, 18, 30), (176, 34, 38), (244, 72, 50), (255, 160, 110)]


class Scene:
    """Collects everything that each pixel's ray hits, and then blends it from back to front."""

    def __init__(self, width, height, turn=0.0, tilt=30.0, middle=(0, 0), size=16.0):
        self.w, self.h = width, height
        a, e = math.radians(turn), math.radians(tilt)
        self.right = np.array([math.cos(a), 0, -math.sin(a)])
        self.up = np.array([-math.sin(a) * math.sin(e), math.cos(e), -math.cos(a) * math.sin(e)])
        self.ahead = -np.array([math.sin(a) * math.cos(e), math.sin(e), math.cos(a) * math.cos(e)])
        u = (np.arange(width) + 0.5 - width / 2) / size + middle[0]
        v = (height / 2 - np.arange(height) - 0.5) / size + middle[1]
        u, v = np.meshgrid(u, v)
        self.o = [u * self.right[i] + v * self.up[i] - 60 * self.ahead[i] for i in range(3)]
        self.layers = []

    def add(self, depth, color, alpha, hit):
        """color is (h, w, 3) or one color; alpha is a number or (h, w); hit says where the ray hits something."""
        color = np.broadcast_to(np.asarray(color, float), (self.h, self.w, 3))
        alpha = np.where(hit, np.broadcast_to(np.asarray(alpha, float), (self.h, self.w)), 0)
        self.layers.append((np.where(hit, depth, np.inf), color, alpha))

    def at(self, depth):
        return [self.o[i] + depth * self.ahead[i] for i in range(3)]

    def render(self, background=None):
        depth = np.stack([l[0] for l in self.layers])
        order = np.argsort(-depth, axis=0, kind='stable')
        color = np.stack([l[1] for l in self.layers])
        alpha = np.stack([l[2] for l in self.layers])
        out = np.zeros((self.h, self.w, 3)) if background is None else np.array(background, float)
        covered = np.zeros((self.h, self.w))
        rows, cols = np.mgrid[0:self.h, 0:self.w]
        for i in range(len(self.layers)):
            c, a = color[order[i], rows, cols], alpha[order[i], rows, cols]
            out = out * (1 - a[..., None]) + c * a[..., None]
            covered = np.maximum(covered, (a > 0) * 1.0)
        return out, covered

    # Shapes. A paint function gets positions in blocks and returns a color, or a color and how see-through it is.

    def _paint(self, depth, hit, result):
        color, alpha = result if isinstance(result, tuple) and len(result) == 2 else (result, 1.0)
        self.add(depth, color, alpha, hit)

    def floor(self, y, paint, inside=None):
        t = (y - self.o[1]) / self.ahead[1]
        x, _, z = self.at(t)
        hit = np.ones_like(x, bool) if inside is None else inside(x, z)
        self._paint(t, hit, paint(x, z))

    def slab(self, y0, y1, inside, top, side, step=1 / 24):
        """Anything with the same outline at every height, like a gear or a disc."""
        self.floor(y1, top, inside)
        for y in np.arange(y1 - step, y0, -step):
            self.floor(y, side, inside)

    def upright(self, middle, turn, paint, r0, r1, y0, y1):
        """A flat rectangle that stands up. r is how far along it a point is."""
        a = math.radians(turn)
        dx, dz = math.sin(a), math.cos(a)
        nx, nz = dz, -dx
        speed = self.ahead[0] * nx + self.ahead[2] * nz
        if abs(speed) < 1e-4:
            return
        t = ((middle[0] - self.o[0]) * nx + (middle[2] - self.o[2]) * nz) / speed
        x, y, z = self.at(t)
        r, y = (x - middle[0]) * dx + (z - middle[2]) * dz, y - middle[1]
        self._paint(t, (r >= r0) & (r <= r1) & (y >= y0) & (y <= y1), paint(r, y))

    def tube(self, middle, radius, y0, y1, paint, both=False):
        """A round wall. The paint function gets the angle, where 0 is +Z and 90 is +X, and the height."""
        ox, oz = self.o[0] - middle[0], self.o[2] - middle[2]
        dx, dz = self.ahead[0], self.ahead[2]
        a, b, c = dx * dx + dz * dz, ox * dx + oz * dz, ox * ox + oz * oz - radius * radius
        inner = b * b - a * c
        root = np.sqrt(np.maximum(inner, 0))
        for sign in ((-1, 1) if both else (-1,)):
            t = (-b + sign * root) / a
            x, y, z = self.at(t)
            y = y - middle[1]
            angle = np.degrees(np.arctan2(x - middle[0], z - middle[2]))
            self._paint(t, (inner > 0) & (y >= y0) & (y <= y1), paint(angle, y))

    def box(self, low, size, paint, middle=(0, 0), turn=0.0):
        """paint gets the side ('top', 'x' or 'z', with its direction), and how far along that side a point is."""
        a = math.radians(turn)
        cos, sin = math.cos(a), math.sin(a)
        ox, oz = self.o[0] - middle[0], self.o[2] - middle[1]
        o = [ox * cos - oz * sin, self.o[1], ox * sin + oz * cos]
        d = [self.ahead[0] * cos - self.ahead[2] * sin, self.ahead[1], self.ahead[0] * sin + self.ahead[2] * cos]
        near = np.full((self.h, self.w), -np.inf)
        far = np.full((self.h, self.w), np.inf)
        side = np.zeros((self.h, self.w), int)
        for i in range(3):
            if abs(d[i]) < 1e-9:
                far = np.where((o[i] < low[i]) | (o[i] > low[i] + size[i]), -np.inf, far)
                continue
            t0, t1 = (low[i] - o[i]) / d[i], (low[i] + size[i] - o[i]) / d[i]
            t0, t1 = np.minimum(t0, t1), np.maximum(t0, t1)
            side = np.where(t0 > near, i, side)
            near, far = np.maximum(near, t0), np.minimum(far, t1)
        p = [o[i] + near * d[i] - low[i] for i in range(3)]
        for i, name in enumerate('xyz'):
            hit = (near < far) & (side == i)
            if hit.any():
                u, v = {'x': (p[2], p[1]), 'y': (p[0], p[2]), 'z': (p[0], p[1])}[name]
                self._paint(near, hit, paint(name, 1 if d[i] < 0 else -1, u, v))


# Painting

def pick(condition, yes, no):
    condition = np.asarray(condition)[..., None]
    return np.where(condition, np.asarray(yes, float), np.asarray(no, float))


def texel(v):
    return np.floor(np.nan_to_num(v, nan=0, posinf=0, neginf=0) * 16).astype(int)


def outline(rgb, covered, color=INK):
    """Draws a dark line around everything, and returns the picture with a see-through background."""
    c = np.pad(covered > 0, 1)
    around = (c[:-2, 1:-1] | c[2:, 1:-1] | c[1:-1, :-2] | c[1:-1, 2:]) & ~c[1:-1, 1:-1]
    rgb = np.where(around[..., None], np.array(color, float), rgb)
    alpha = np.where(around | (covered > 0), 255, 0)
    return Image.fromarray(np.dstack([rgb.clip(0, 255), alpha]).astype('uint8'), 'RGBA')


def scale(image, times):
    return image.resize((image.width * times, image.height * times), Image.NEAREST)


def save_gif(frames, path, times, ms):
    """All frames share one palette, so that nothing flickers."""
    strip = Image.new('RGB', (frames[0].width, frames[0].height * len(frames)))
    for i, frame in enumerate(frames):
        strip.paste(frame.convert('RGB'), (0, i * frame.height))
    palette = strip.quantize(96, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    out = [scale(f.convert('RGB').quantize(palette=palette, dither=Image.Dither.NONE), times) for f in frames]
    out[0].save(path, save_all=True, append_images=out[1:], duration=ms, loop=0, optimize=True, disposal=1)


def save_icon_gif(frames, path, times, ms):
    """
    Keeps the exact colors of the frames, and the see-through corners. Only when there are too many colors, the rarest
    ones that the first frame does without become the closest other one.
    """
    pixels = np.stack([np.asarray(f) for f in frames]).astype(int)
    solid = pixels[..., 3] > 0
    code = np.where(solid, pixels[..., 0] << 16 | pixels[..., 1] << 8 | pixels[..., 2], -1)
    codes, count = np.unique(code[solid], return_counts=True)
    first = np.isin(codes, code[0])
    keep = codes[np.lexsort((-count, ~first))][:255]
    rgb = np.stack([keep >> 16, keep >> 8 & 255, keep & 255], 1)
    index = {-1: 0}
    for c in codes:
        index[c] = 1 + int(((rgb - (c >> 16, c >> 8 & 255, c & 255)) ** 2).sum(1).argmin())
    values, where = np.unique(code, return_inverse=True)
    indexed = np.array([index[v] for v in values], 'uint8')[where].reshape(code.shape)
    # What stays the same is see-through in the next frame. That makes the file a lot smaller.
    indexed[1:][indexed[1:] == indexed[:-1].copy()] = 0
    out = []
    for frame in indexed:
        image = Image.fromarray(frame, 'P')
        image.putpalette([0, 0, 0, *rgb.ravel().tolist()])
        out.append(scale(image, times))
    out[0].save(path, save_all=True, append_images=out[1:], duration=ms, loop=0, transparency=0, disposal=1,
                optimize=False)


# Letters

SMALL = {}
_rows = """
A .###. #...# #...# ##### #...# #...# #...#|B ####. #...# #...# ####. #...# #...# ####.|C .#### #.... #.... #.... #.... #.... .####
D ####. #...# #...# #...# #...# #...# ####.|E ##### #.... #.... ####. #.... #.... #####|F ##### #.... #.... ####. #.... #.... #....
G .#### #.... #.... #.### #...# #...# .####|H #...# #...# #...# ##### #...# #...# #...#|I ### .#. .#. .#. .#. .#. ###
J ..### ....# ....# ....# ....# #...# .###.|K #...# #..#. #.#.. ##... #.#.. #..#. #...#|L #.... #.... #.... #.... #.... #.... #####
M #...# ##.## #.#.# #.#.# #...# #...# #...#|N #...# ##..# ##..# #.#.# #..## #..## #...#|O .###. #...# #...# #...# #...# #...# .###.
P ####. #...# #...# ####. #.... #.... #....|Q .###. #...# #...# #...# #.#.# #..#. .##.#|R ####. #...# #...# ####. #.#.. #..#. #...#
S .#### #.... #.... .###. ....# ....# ####.|T ##### ..#.. ..#.. ..#.. ..#.. ..#.. ..#..|U #...# #...# #...# #...# #...# #...# .###.
V #...# #...# #...# #...# #...# .#.#. ..#..|W #...# #...# #...# #.#.# #.#.# ##.## #...#|X #...# #...# .#.#. ..#.. .#.#. #...# #...#
Y #...# #...# .#.#. ..#.. ..#.. ..#.. ..#..|Z ##### ....# ...#. ..#.. .#... #.... #####|0 .###. #...# #..## #.#.# ##..# #...# .###.
1 .#. ##. .#. .#. .#. .#. ###|2 .###. #...# ....# ..##. .#... #.... #####|3 .###. #...# ....# ..##. ....# #...# .###.
4 ...#. ..##. .#.#. #..#. ##### ...#. ...#.|5 ##### #.... ####. ....# ....# #...# .###.|6 .###. #.... #.... ####. #...# #...# .###.
7 ##### ....# ...#. ..#.. .#... .#... .#...|8 .###. #...# #...# .###. #...# #...# .###.|9 .###. #...# #...# .#### ....# ....# .###.
. . . . . . . #|, .. .. .. .. .. .# #.|: . # . . . # .|+ ... ... .#. ### .#. ... ...|- ... ... ... ### ... ... ...|/ ..# ..# .#. .#. .#. #.. #..|! # # # # # . #
' # # . . . . .|? .###. #...# ....# ..##. ..#.. ..... ..#..
"""
for _part in _rows.strip().replace('\n', '|').split('|'):
    _glyph = _part.split(' ')
    SMALL[_glyph[0]] = [[c == '#' for c in row] for row in _glyph[1:]]

BIG = {}
_big = """
R ######. ####### ##..### ##...## ##..### ######. #####.. ##.###. ##..### ##...##
E ####### ####### ##..... ##..... ######. ######. ##..... ##..... ####### #######
V ##...## ##...## ##...## ##...## ##...## ##...## ###.### .#####. ..###.. ...#...
O .#####. ####### ###.### ##...## ##...## ##...## ##...## ###.### ####### .#####.
L ##..... ##..... ##..... ##..... ##..... ##..... ##..... ##..... ####### #######
I #### #### .##. .##. .##. .##. .##. .##. #### ####
N ##...## ###..## ###..## ####.## ##.#.## ##.#.## ##.#### ##..### ##..### ##...##
G .#####. ####### ###..## ##..... ##..... ##.#### ##.#### ###..## ####### .#####.
D #####.. ######. ##.#### ##..### ##...## ##...## ##..### ##.#### ######. #####..
S .#####. ####### ##...## ###.... ######. .###### ....### ##...## ####### .#####.
"""
for _line in _big.strip().split('\n'):
    _glyph = _line.split(' ')
    BIG[_glyph[0]] = [[c == '#' for c in row] for row in _glyph[1:]]


# Letters that would look too far apart otherwise.
CLOSER = {'LV': 3}


def text_mask(text, font=SMALL, gap=1, space=3):
    height = len(next(iter(font.values())))
    out = np.zeros((height, 0), bool)
    for i, ch in enumerate(text):
        letter = np.zeros((height, space), bool) if ch == ' ' else np.array(font[ch])
        letter = np.pad(letter, ((0, 0), (0, gap)))
        back = CLOSER.get(text[max(i - 1, 0):i + 1], 0) if font is BIG and i else 0
        if back:
            out[:, -back:] |= letter[:, :back]
            letter = letter[:, back:]
        out = np.concatenate([out, letter], axis=1)
    return out[:, :-gap]


def stamp(image, mask, x, y, color):
    """Colors the pixels of a mask. The color can also be a list with one color for each row."""
    px = image.load()
    for j, row in enumerate(mask):
        for i, on in enumerate(row):
            if on and 0 <= x + i < image.width and 0 <= y + j < image.height:
                px[x + i, y + j] = color[min(j, len(color) - 1)] if isinstance(color, list) else color


def grow(mask):
    m = np.pad(mask, 1)
    out = m.copy()
    out[1:] |= m[:-1]
    out[:-1] |= m[1:]
    wide = out.copy()
    wide[:, 1:] |= out[:, :-1]
    wide[:, :-1] |= out[:, 1:]
    return wide


def write(image, text, x, y, color, font=SMALL, times=1, shadow=None, edge=None, gap=1, space=3):
    mask = np.kron(text_mask(text, font, gap, space), np.ones((times, times), bool)).astype(bool)
    if edge:
        big = grow(mask)
        stamp(image, big, x - 1, y, edge)
        stamp(image, big, x - 1, y - 1, edge)
    elif shadow:
        stamp(image, mask, x, y + 1, shadow)
    stamp(image, mask, x, y, color)
    return mask.shape[1]
