"""Build hint-canary.ttf: a harmless one-glyph TrueType font whose hinting moves the glyph.

Glyph "A" is a plain box. Its hinting moves it 100 pixels up, and the move needs all three kinds of
TrueType program to have run:

- prep (control-value program) writes the distance, 100 px, into CVT entry 0;
- fpgm (font program) defines function 0, which shifts the box's four points by the distance on the stack;
- the glyph program touches the four points, reads CVT 0 and calls function 0.

If FreeType runs the font's bytecode, the glyph comes out 100 px too high; if hinting is off, it sits
where its outline says. If only the glyph program ran (no fpgm, no prep: tools/strip_hint_programs.py
makes that variant, plain.ttf), the call has no function to reach and the distance is 0, so it does not
move either. The unit tests compare the two to prove Minecraft's load flags run all three programs and
SlashGuard's run none, without any exploit code.

The fpgm and prep tables also make this a font SlashGuard *reports*: the alert layer names packs that
ship a font or control-value program, and a font with only a per-glyph program is not named.

Usage (needs fontTools): python tools/make_test_font.py <out.ttf>
"""
import sys
from array import array

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import newTable
from fontTools.ttLib.tables import ttProgram

SHIFT_PX = 100


def box():
    pen = TTGlyphPen(None)
    pen.moveTo((100, 0))
    pen.lineTo((100, 600))
    pen.lineTo((500, 600))
    pen.lineTo((500, 0))
    pen.closePath()
    return pen.glyph()


def assemble(lines):
    program = ttProgram.Program()
    program.fromAssembly(lines)
    return program


def main(out):
    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder([".notdef", "A"])
    fb.setupCharacterMap({ord("A"): "A"})
    fb.setupGlyf({".notdef": TTGlyphPen(None).glyph(), "A": box()})

    # prep: CVT[0] = 100 px (F26Dot6). WCVTP pops the value, then the CVT index.
    prep = assemble([f"PUSH[ ] 0 {SHIFT_PX * 64}", "WCVTP[ ]"])

    # fpgm: function 0 shifts points 0-3 by the distance it is called with.
    # On entry the stack is [distance]; MINDEX(5) brings it back to the top after the point numbers.
    fpgm = assemble([
        "PUSH[ ] 0",
        "FDEF[ ]",
        "PUSH[ ] 0 1 2 3 5",
        "MINDEX[ ]",                                   # [0 1 2 3 distance]
        "PUSH[ ] 4",
        "SLOOP[ ]",                                    # repeat SHPIX for 4 points
        "SHPIX[ ]",
        "ENDF[ ]",
    ])

    # Glyph program. FreeType's default v40 interpreter ignores SHPIX on points not yet touched in y,
    # so touch all four first (MDAP without rounding doesn't move them), then shift by CVT 0 via fn 0.
    glyph = assemble([
        "SVTCA[0]",                                    # freedom/projection vector = y axis
        "PUSH[ ] 3 2 1 0",
        "MDAP[0]", "MDAP[0]", "MDAP[0]", "MDAP[0]",
        "PUSH[ ] 0",
        "RCVT[ ]",                                     # [distance from prep]
        "PUSH[ ] 0",
        "CALL[ ]",                                     # function 0 from fpgm
    ])
    fb.font["glyf"]["A"].program = glyph

    fb.setupHorizontalMetrics({".notdef": (600, 0), "A": (600, 100)})
    fb.setupHorizontalHeader(ascent=800, descent=-200)
    fb.setupNameTable({"familyName": "HintCanary", "styleName": "Regular"})
    fb.setupOS2(sTypoAscender=800, sTypoDescender=-200, usWinAscent=800, usWinDescent=200)
    fb.setupPost()

    for tag, program in (("fpgm", fpgm), ("prep", prep)):
        table = newTable(tag)
        table.program = program
        fb.font[tag] = table
    cvt = newTable("cvt ")
    cvt.values = array("h", [0])
    fb.font["cvt "] = cvt

    maxp = fb.font["maxp"]
    maxp.maxZones = 1
    maxp.maxStackElements = 16
    maxp.maxSizeOfInstructions = max(len(p.getBytecode()) for p in (glyph, fpgm, prep))
    maxp.maxTwilightPoints = 0
    maxp.maxStorage = 0
    maxp.maxFunctionDefs = 1
    maxp.maxInstructionDefs = 0
    fb.save(out)
    print(f"wrote {out}")


if __name__ == "__main__":
    main(sys.argv[1])
