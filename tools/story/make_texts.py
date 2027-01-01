"""Puts the written texts of the story into the language files of the mod. Usage: python3 tools/story/make_texts.py"""
import json, os
HERE = os.path.dirname(os.path.abspath(__file__)); LANG = os.path.join(HERE, '../../src/main/resources/assets/b2/lang')
rows = [[s.strip() for s in l.split(' | ')] for l in open(os.path.join(HERE, 'texts.txt'), encoding='utf-8') if l.strip() and not l.startswith('#')]
assert all(len(r) == 3 for r in rows), [r for r in rows if len(r) != 3]
assert len({r[0] for r in rows}) == len(rows), 'a key is there twice'
for code, col in (('ru_ru', 1), ('en_us', 2)):
    p = os.path.join(LANG, code + '.json'); t = json.load(open(p))
    t.update({r[0]: r[col].replace('\\n', '\n') for r in rows})
    json.dump(t, open(p, 'w'), indent='\t', ensure_ascii=False); open(p, 'a').write('\n')
print(len(rows), 'texts')
