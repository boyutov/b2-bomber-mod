"""The thin letters of the instruments: two light cuts of the open font Exo 2 with Latin and Cyrillic letters only.

python3 make_font.py "Exo2[wght].ttf"        the variable font from github.com/google/fonts, folder ofl/exo2; its licence lies beside the result
"""
import os, sys
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/font/')
LETTERS = [*range(0x20, 0x7f), *range(0xa0, 0x180), *range(0x400, 0x500), *range(0x2010, 0x2016), 0x2018, 0x2019, 0x201a, 0x201c, 0x201d, 0x201e, 0x2020, 0x2022, 0x2026, 0x2030, 0x2032, 0x2033, 0x2039, 0x203a, 0x20ac, 0x2116, 0x2122, 0x2212, 0x2248, 0x2264, 0x2265]

for weight, name in ((345, 'exo2_light'), (250, 'exo2_fine')):
    font = instancer.instantiateVariableFont(TTFont(sys.argv[1]), {'wght': weight})
    options = subset.Options()
    options.layout_features, options.hinting, options.glyph_names, options.notdef_outline = [], False, False, True
    options.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]
    options.drop_tables += ['GSUB', 'GPOS', 'GDEF', 'STAT', 'HVAR', 'MVAR', 'avar', 'gasp']
    cut = subset.Subsetter(options)
    cut.populate(unicodes=LETTERS)
    cut.subset(font)
    font.save(OUT + name + '.ttf')
