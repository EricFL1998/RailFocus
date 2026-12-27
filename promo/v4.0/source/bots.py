"""Animated 小机宝 trio from the Rail Focus welcome screen, in local character space."""
from math import sin, cos
from functools import lru_cache

import skia as sk

# HsrPixelSpirit.kt • AMBER, TEAL and COBALT
# Shell lowlight, shadow, midtone, highlight, suit shadow, midtone, light, trim, cheeks, LEDs.
PALETTES = {
    "captain": (0x603F06, 0x966209, 0xDAA034, 0xF3C25C,
                0x18263A, 0x304A70, 0x456594, 0xF2C14E, 0xFF8566, 0xFFF3B0),
    "bow": (0x084843, 0x0C7069, 0x0F8F86, 0x4CD0C0,
            0x0B5953, 0x0E756D, 0x18968C, 0x3EC2B5, 0xEC6F9A, 0x9EF7EB),
    "blue": (0x003269, 0x0063D1, 0x4693E8, 0x8CC3FF,
             0x1E293B, 0x3B5073, 0x526D99, 0x60A5FA, 0xFF8FA3, 0x7EE8FF),
}


@lru_cache(None)
def _ink(rgb):
    return sk.Paint(AntiAlias=True, Color=0xFF000000 | rgb)


def bot(c, x, y, height, kind, t, wave=False, *, hat=None, paint=None):
    """Render at feet (x, y). Override hat or paint independently for the dressing scene."""
    if height <= 0:
        return
    outfit = paint or kind
    hat = hat or kind
    dark, deep, mid, light, navy, suit, cloth, trim, blush, led = PALETTES[outfit]
    phase = {"captain": 0, "bow": 2.1, "blue": 4.3}[kind]
    cycle = t * (3.1 + .095 * phase) + phase
    bounce = 2.4 * sin(cycle)
    swing = sin(cycle * .53)
    lift = {"captain": 258, "bow": 245, "blue": 235, "none": 227}[hat]
    scale = height / lift
    c.save()
    c.translate(x, y)
    c.scale(scale, scale)
    c.translate(0, -258)

    def box(x, y, w, h, col, r=0):
        rect = sk.Rect.MakeXYWH(x, y, w, h)
        if r:
            c.drawRoundRect(rect, r, r, _ink(col))
        else:
            c.drawRect(rect, _ink(col))

    # Fixed feet and independently flexing knee joints.
    for side in (-1, 1):
        a = side * 19
        box(a-10, 204, 20, 39, dark, 3)
        box(a-5, 207, 10, 37, suit, 2)
        box(a-13, 233, 26, 25, 0x111E30, 8)
        box(a-9, 246, 11, 6, trim if outfit != "bow" else blush)

    c.translate(1.8 * swing, bounce)

    def arm(side):
        c.save()
        c.translate(side * 50, 155)
        if wave and side > 0:
            c.rotate(-128 + 23*sin(8.5*t+phase) + 6*cos(4.25*t))
        else:
            c.rotate(side * (-3 + 3.8*sin(cycle+.6*side)))
        box(-10, -8, 20, 45, dark, 8)
        box(-9, -6, 16, 39, cloth, 6)
        box(-9, 2, 16, 12, suit)
        box(-9, 15, 15, 7, navy)
        box(-9, 26, 16, 5, trim if outfit != "bow" else blush)
        box(-6, 32, 13, 13, trim, 7)
        c.restore()

    arm(-1)
    if not wave:
        arm(1)

    # Jacket, belt and lit badge.
    box(-42, 136, 88, 77, dark, 17)
    box(-40, 136, 80, 74, navy, 16)
    box(-38, 138, 74, 66, suit, 14)
    box(-36, 140, 70, 36, cloth, 9)
    box(-30, 141, 10, 13, suit)
    box(8, 141, 24, 5, suit)
    box(-37, 153, 7, 11, suit)
    box(-37, 167, 74, 9, blush if outfit == "bow" else trim)
    box(-37, 176, 7, 13, navy)
    box(-30, 184, 10, 9, cloth)
    box(26, 184, 10, 13, navy)
    box(-28, 198, 15, 5, navy)
    box(-13, 185, 25, 12, 0x8197AD, 5)
    box(-8, 187, 16, 8, led, 3)
    box(-26, 129, 52, 17, navy, 5)

    # Independent head tilt, eye timing and sway.
    c.save()
    c.translate(0, 133 + .9 * sin(cycle-.9))
    c.rotate(2.4 * swing + (.8 * cos(cycle) if wave else 0))
    c.translate(0, -133)
    if hat != "blue":
        box(-71, 79, 14, 27, dark, 5)
        box(-69, 85, 9, 15, mid)
    box(-57, 32, 129, 101, dark, 20)
    box(-64, 38, 128, 101, deep, 20)
    box(-64, 39, 128, 93, mid, 20)
    box(-54, 39, 117, 82, light, 18)
    box(-58, 45, 14, 14, mid)
    box(-50, 42, 12, 6, light)
    box(-39, 44, 46, 5, 0xFFE4A4 if outfit == "captain" else 0xA9E4EC)
    for k in range(7):
        box(-48+k*15, 127, 8, 11, deep if k % 2 else dark)
    box(-62, 97, 10, 21, deep)
    box(-56, 116, 12, 9, deep)
    box(51, 91, 12, 12, mid)
    box(54, 109, 8, 7, mid)
    box(48, 118, 10, 11, mid)

    box(-57, 56, 108, 69, dark, 18)
    box(-54, 59, 103, 62, 0x12191F, 16)
    box(-46, 64, 14, 4, 0x434951)
    box(-48, 70, 7, 4, 0x31363D)
    blink = abs((t+phase*.72) % 3.23 - 1.615) < .074
    wink = kind == "captain" and wave and (t % 3.4) < .62
    for i, ex in enumerate((-29, 10)):
        if blink:
            box(ex, 86, 14, 4, led)
        elif wink and i:
            box(ex, 78, 7, 6, led)
            box(ex+6, 84, 7, 6, led)
            box(ex, 90, 7, 5, led)
        else:
            box(ex, 77, 15, 18, led)
            box(ex, 77, 6, 6, 0xFFFFFF)
        box(ex - 9 + i*22, 98, 11, 6, 0xFF8FB1 if outfit == "bow" else blush)
    box(-10, 100, 14, 5, led)
    if kind != "captain" or wave:
        box(-7, 105, 8, 4, led)

    if hat == "captain":
        box(-43, 0, 85, 8, 0x334E75)
        box(-53, 5, 106, 20, 0x1D2F4A)
        box(-48, 24, 96, 10, 0xF2C14E)
        box(-59, 33, 118, 9, 0x0F1724)
        box(-40, 34, 44, 2, 0x334B6E)
        box(-14, 10, 27, 10, 0xF2C14E)
        box(-5, 12, 9, 6, 0xD0473C)
    elif hat == "bow":
        for k in (20, 60):
            box(k, 13, 17, 31, 0xEC6F9A)
        box(36, 20, 9, 17, 0xEC6F9A)
        box(52, 20, 9, 17, 0xEC6F9A)
        box(44, 23, 9, 11, 0xB53C66)
        box(65, 82, 7, 13, 0xDA5887)
    elif hat == "blue":
        for side in (-1, 1):
            dx = side * 67
            box(dx - 11, 69, 22, 41, 0x151921)
            box(dx - 5, 77, 10, 26, 0x60A5FA)
            box(side*65 - 5, 39, 10, 32, 0x232833)
            box(side*56 - 7, 30, 14, 11, 0x232833)
        box(-51, 23, 102, 10, 0x232833)
        box(-33, 23, 66, 4, 0x60A5FA)
        box(-70, 109, 8, 15, 0x2B3240)
        box(-63, 120, 19, 7, 0x2B3240)
        box(-45, 120, 12, 7, 0x7EE8FF)

    c.restore()
    if wave:
        arm(1)
    c.restore()
