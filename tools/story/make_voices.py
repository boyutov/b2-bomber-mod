"""Speaks the book of the story and puts it into the mod: a sound for every line, how long it is, how the mouth moves, and the texts of both languages.

The voices are computer-generated. studio.py designs them and records the lines with ElevenLabs; the recordings lie in a folder as key.mp3 or key.wav:
--raw folder. A line that is missing there is spoken by Supertonic 3 (https://github.com/supertone-inc/supertonic, OpenRAIL-M), run with sherpa-onnx. Its
folder is given with the variable SUPERTONIC. Some people share one of its ten voices and get another throat with Praat.

Usage: python3 tools/story/make_voices.py [--only part of a key] [--keep folder for the raw recordings] [--raw folder with recordings]
"""
import argparse, hashlib, json, os, re
import numpy as np, soundfile as sf
from scipy.signal import butter, sosfilt, resample_poly

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '../../src/main/resources/assets/b2')
DATA = os.path.join(HERE, '../../src/main/resources/data/b2/story/lines.json')

# number of the voice, how quickly it speaks, and how the throat is changed: resonances, pitch, melody (1 = as it is)
VOICES = {
    'marek': (5, 1.13, None), 'vera': (0, 1.08, None), 'ida': (4, 1.03, None), 'yuna': (1, 1.12, None), 'holt': (6, 1.0, (.97, .95, .9)),
    'news': (2, 1.10, None), 'south_news': (9, 1.10, (1.05, 1.05, 1.1)), 'staff': (7, 1.10, (.94, .90, .8)), 'captain': (9, 1.05, (.96, .92, .95)),
    'oskar': (5, 1.04, (.90, .82, .85)), 'nora': (3, 1.12, (1.05, 1.06, 1.05)), 'veil': (7, .97, None), 'voice': (8, .98, (1.0, 1.0, .72)),
    'guard': (7, 1.15, (1.03, 1.10, 1.2)), 'cook': (4, 1.05, (.93, .86, 1.05)), 'tech': (8, 1.14, (1.02, 1.06, 1.25)), 'teo': (6, .95, (1.02, 1.04, 1.1)),
    'south': (8, 1.15, (1.05, 1.16, 1.4)), 'flyer': (9, 1.18, (1.0, 1.06, 1.35)),
}
# spoken over the radio while the camera is beside the speaker: these lines are also there without the radio; whoever flies has his mask in front of his mouth
NEAR = re.compile(r'night\.(vera([24-79]|10)|marek[145])$|ram\.(vera|oskar)\d$|alarm\.south[12]$')
# what everybody says together
ALL = ('marek', 'vera', 'yuna', 'oskar', 'nora', 'guard', 'cook', 'holt')
# how loud somebody is without words, compared with his speech
BREATH = {'hum': .55, 'breath': .6, 'sigh': .7, 'gasp': .8, 'cry': .75, 'sob': .8, 'laugh': .85, 'scream': 1.1}
RATE = 44100


def book():
    for line in open(os.path.join(HERE, 'book.txt'), encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'): continue
        p = [s.strip() for s in line.split('|')]
        yield dict(key=p[0], who=p[1], how=p[2], ru=p[3], en=p[4], say=p[5] if len(p) > 5 else p[3])


# what the face shows, from the first word that is found in the direction of a line
MOODS = [('laugh|chuckl|giggl', 'LAUGH'), ('near tears|crying|voice breaking|trembl', 'CRY'), ('grin|teasing|sarcas|ironic|mischiev|joking|deadpan|innocent', 'GRIN'), ('sly|smiling coldly', 'SLY'), ('indignant|offended|furious|upset', 'ANGRY'), ('frighten|panick|shock|startled|alarmed', 'FEAR'), ('pleading|worried|nervous|lost|shaken|anxious', 'WORRY'),
         ('tender|warm|caring|motherly|soft,|moved|soothing|confiding|shy|admiring|remembering|conspir|relieved', 'TENDER'), ('cheerful|excited|delight|satisfied|triumph|smil|amused|friendly|bright|light|playful|proud|impressed|overjoyed|grateful|hearty|encourag|good-natured', 'SMILE'), ('sigh|dreamy|tired|exhaust|sleepy|heavy', 'TIRED'), ('surpris|puzzled|disbeliev', 'SURPRISE'),
         ('grave|strict|stern|cold|low|dry|threat|serious|firm|calm|flat|short', 'STERN'), ('determined|focus|urgent|tense|strained|sharp|attentive', 'FOCUS'), ('thoughtful|sincere|quiet|whisper', 'CALM')]


def directions():
    d = {}
    for line in open(os.path.join(HERE, 'acting.txt'), encoding='utf-8'):
        if line.strip() and not line.startswith('#'): k, v = line.split('|')[:2]; d[k.strip()] = v.strip()
    return d


def mood(direction):
    first = [(name == 'CALM', m.start(), name) for words, name in MOODS for m in [re.search(words, direction)] if m]
    return min(first)[2] if first else None


class Throat:
    def __init__(self, keep):
        self.tts, self.keep = None, keep

    def speak(self, text, sid, speed, seed=0):
        name = os.path.join(self.keep, hashlib.sha1(f'{text}|{sid}|{speed}|{seed}'.encode()).hexdigest()[:16] + '.wav') if self.keep else None
        if name and os.path.exists(name): return sf.read(name, dtype='float32')[0]
        import sherpa_onnx as so
        if self.tts is None:
            d = os.environ['SUPERTONIC'] + '/'
            self.tts = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(supertonic=so.OfflineTtsSupertonicModelConfig(
                duration_predictor=d + 'duration_predictor.int8.onnx', text_encoder=d + 'text_encoder.int8.onnx', vector_estimator=d + 'vector_estimator.int8.onnx', vocoder=d + 'vocoder.int8.onnx',
                tts_json=d + 'tts.json', unicode_indexer=d + 'unicode_indexer.bin', voice_style=d + 'voice.bin'), num_threads=2, provider='cpu')))
        g = so.GenerationConfig(); g.sid, g.num_steps, g.speed = sid, 24, speed; g.extra['lang'] = 'ru'
        if seed: g.extra['seed'] = str(seed)
        a = self.tts.generate(text, g)
        a = np.array(a.samples, dtype=np.float32) if a.sample_rate == RATE else resample_poly(np.array(a.samples), RATE, a.sample_rate).astype(np.float32)
        if name: os.makedirs(self.keep, exist_ok=True); sf.write(name, a, RATE)
        return a


def recorded(folder, key):
    """A line from somebody else's recording, or None."""
    for end in ('.wav', '.mp3', '.ogg', '.flac'):
        p = os.path.join(folder, key + end)
        if folder and os.path.exists(p):
            a, rate = sf.read(p, dtype='float32', always_2d=True); a = a.mean(1)
            return a if rate == RATE else resample_poly(a, RATE, rate).astype(np.float32)
    return None


def change(a, how):
    if how is None: return a
    import parselmouth
    from parselmouth.praat import call
    s = parselmouth.Sound(a.astype(np.float64), RATE)
    f = s.to_pitch(pitch_floor=65, pitch_ceiling=420).selected_array['frequency']; f = f[f > 0]
    if len(f) == 0: return a
    return call(s, 'Change gender', 65, 420, how[0], float(np.median(f)) * how[1], how[2], 1.0).values[0].astype(np.float32)


def band(a, low, high, order=4): return sosfilt(butter(order, [low, high], 'band', fs=RATE, output='sos'), a)


def level(a, window=.03):
    n = int(RATE * window)
    return np.sqrt(np.maximum(np.convolve(a * a, np.ones(n) / n, 'same'), 1e-12))


def trim(a, before=.03, after=.10):
    loud = np.nonzero(level(a, .02) > .012 * max(1e-3, np.abs(a).max()) * 2.2)[0]
    if len(loud) == 0: return a
    b = a[max(0, loud[0] - int(before * RATE)):min(len(a), loud[-1] + int(after * RATE))].copy()
    n = int(.012 * RATE); b[:n] *= np.linspace(0, 1, n); b[-n:] *= np.linspace(1, 0, n)
    return b


def even(a, target=.155, hard=.45):
    """The same loudness for everybody, and quiet words not too far below the loud ones."""
    e = level(a, .12); talk = e > .15 * e.max()
    a = a * (np.sqrt((e[talk] ** 2).mean()) / np.maximum(e, .12 * e.max())) ** hard
    a = a * target / np.sqrt((a[talk] ** 2).mean())
    return np.tanh(a * 1.1) / 1.1


def radio(a, rng, dirt=1.):
    """What is left of a voice between two helmets: a narrow band, hard compression, noise, and the click of the key at both ends."""
    lead, tail = int(.055 * RATE), int(.09 * RATE)
    a = np.concatenate([np.zeros(lead), a, np.zeros(tail)])
    b = even(band(a, 330, 3300), .17, .75)
    b = np.tanh(b * (2.0 + dirt)) / (1.55 + .4 * dirt)
    n = len(b); t = np.arange(n) / RATE
    hiss = band(rng.normal(0, 1, n), 600, 3600) * .010 * (1 + dirt) * (1 + .35 * np.sin(2 * np.pi * 7.3 * t + rng.random() * 6))
    hum = .0035 * np.sin(2 * np.pi * 400 * t)
    out = b * (1 - .05 * dirt * (np.sin(2 * np.pi * 11 * t + 1) > .97)) + hiss + hum
    for at, k in ((0, 1.), (n - tail, .8)):
        m = int(.035 * RATE); c = band(rng.normal(0, 1, m), 500, 3400) * np.exp(-np.arange(m) / (RATE * .006)) * .20 * k; out[at:at + m] += c[:len(out[at:at + m])]
    n = int(.004 * RATE); out[:n] *= np.linspace(0, 1, n); out[-n:] *= np.linspace(1, 0, n)
    return band(out, 260, 3800, 2) * .92


def tv(a):
    b = even(band(a, 180, 5200, 2), .14, .5)
    d = int(.011 * RATE); c = b.copy(); c[d:] += .22 * b[:-d]
    return c * .85


def hall(a, rng):
    """Loudspeakers on masts: a horn, and the walls that answer."""
    b = np.concatenate([even(band(a, 380, 3100, 3), .16, .6), np.zeros(int(.9 * RATE))])
    b = np.tanh(b * 1.8) / 1.5; out = b.copy()
    for ms, k in ((93, .42), (171, .30), (262, .24), (390, .17), (560, .10), (720, .06)):
        d = int(ms / 1000 * RATE); out[d:] += k * band(b, 400, 2300, 2)[:-d]
    return out * .8


def mask(a):
    """From inside a helmet: nearly everything is there, only the brightest is missing."""
    b = even(band(a, 150, 4600, 2), .165, .55); d = int(.0042 * RATE); c = b.copy(); c[d:] += .28 * b[:-d]
    return np.tanh(c * 1.25) / 1.3


def force(direction):
    """A scream is louder than a whisper, also after everybody has been brought to the same loudness."""
    d = (direction or '').lower(); loud = any(w in d for w in ('scream', 'shout', 'yell', 'roar', 'furious')); soft = any(w in d for w in ('whisper', 'barely', 'weak', 'dying', 'quiet'))
    return 1.34 if loud and not soft else .78 if soft and not loud else 1.


def finish(a, how, rng, k=1.):
    if how == 'radio': return radio(a, rng) * (.45 + .55 * k if k < 1 else min(k, 1.16))
    if how == 'tv': return tv(a)
    if how == 'hall': return hall(a, rng)
    return even(a, .155 * k)


def mouth(a, ticks):
    """How far the mouth is open, 0 to 9, for every two ticks."""
    e = level(band(a, 200, 4000, 2), .04); top = np.percentile(e, 93)
    n = int(np.ceil(ticks / 2)); out = ''
    for i in range(n):
        p = e[int(i * .1 * RATE):int((i + 1) * .1 * RATE)]
        k = 0 if len(p) == 0 else np.clip(np.max(p) / top * (.55 + .45 * p[len(p) // 2] / max(1e-6, p.max())), 0, 1)
        out += str(int(round(9 * k ** 1.15)))
    return out


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--only', default=''); ap.add_argument('--keep', default=''); ap.add_argument('--raw', default='')
    o = ap.parse_args(); throat = Throat(o.keep); lines = json.load(open(DATA)) if os.path.exists(DATA) else {}
    all_, how_ = list(book()), directions(); sounds = os.path.join(ASSETS, 'sounds/story'); os.makedirs(sounds, exist_ok=True); os.makedirs(os.path.dirname(DATA), exist_ok=True)
    for l in all_:
        if o.only not in l['key'] and l['key'] in lines: continue
        if l['how'] == 'breath' and recorded(o.raw, l['key']) is None: lines.pop(l['key'], None); continue
        seed = int(hashlib.sha1(l['key'].encode()).hexdigest()[:6], 16)
        def one(who, key):
            a = recorded(o.raw, key)
            return trim(a if a is not None else change(throat.speak(l['say'], *VOICES[who][:2]), VOICES[who][2]))
        if l['who'] == 'all':
            # nobody begins at the same moment
            r = np.random.default_rng(seed); parts = [even(one(w, l['key'] + '.' + w)) for w in ALL]; starts = [int(r.uniform(0, .16) * RATE) for _ in parts]
            a = np.zeros(max(x + len(p) for x, p in zip(starts, parts)))
            for x, p in zip(starts, parts): a[x:x + len(p)] += p * r.uniform(.55, .9)
        else: a = one(l['who'], l['key'])
        path = os.path.join(sounds, l['key'].replace('.', '/') + '.ogg'); os.makedirs(os.path.dirname(path), exist_ok=True)
        near = l['how'] == 'radio' and NEAR.match(l['key']) is not None
        if near:
            # as long as the other one, so that the lips fit
            b = np.concatenate([np.zeros(int(.055 * RATE)), even(a, .155 * force(how_.get(l['key']))) if l['who'] == 'vera' else mask(a) * min(1.15, force(how_.get(l['key'])))]); sf.write(path[:-4] + '_near.ogg', np.clip(b, -.98, .98).astype(np.float32), RATE, format='OGG', subtype='VORBIS')
        a = finish(a, l['how'], np.random.default_rng(seed), force(how_.get(l['key'])) * BREATH.get(l['key'].split('.')[-1], 1) if l['how'] == 'breath' else force(how_.get(l['key'])))
        a = np.clip(a, -.98, .98); rate = RATE
        if l['how'] == 'radio': a, rate = resample_poly(a, 1, 2), RATE // 2
        sf.write(path, a.astype(np.float32), rate, format='OGG', subtype='VORBIS')
        ticks = int(np.ceil(len(a) / rate * 20))
        up = a if rate == RATE else resample_poly(a, 2, 1)
        lines[l['key']] = dict(who=l['who'], radio=l['how'] == 'radio' or l['how'] == 'tv' or l['how'] == 'hall', ticks=ticks, mouth=mouth(up, ticks) if l['how'] != 'hall' else '')
        if near: lines[l['key']]['near'] = True
        print(l['key'], l['who'], ticks, flush=True)
    keys = [l['key'] for l in all_]
    lines = {k: lines[k] for k in keys if k in lines}
    for k, d in how_.items():
        if k in lines and mood(d): lines[k]['mood'] = mood(d)
    # the scenes were timed with other voices: whoever takes longer over his words gets the time for it, see Talk.pace
    for k, n in json.load(open(os.path.join(HERE, 'staged.json'))).items():
        if k in lines:
            lines[k].pop('staged', None)
            if abs(lines[k]['ticks'] - n) > 2: lines[k]['staged'] = n
    json.dump(lines, open(DATA, 'w'), indent='\t', ensure_ascii=False)
    # the sounds and the texts of the mod
    p = os.path.join(ASSETS, 'sounds.json'); s = {k: v for k, v in json.load(open(p)).items() if not k.startswith('story.')}
    for l in all_:
        if l['key'] not in lines: continue
        if lines[l['key']].get('near'): s['story.' + l['key'] + '.near'] = {'sounds': [{'name': 'b2:story/' + l['key'].replace('.', '/') + '_near'}]}
        e = {'name': 'b2:story/' + l['key'].replace('.', '/')}
        if l['how'] in ('live', 'breath'): e['attenuation_distance'] = 40
        s['story.' + l['key']] = {'sounds': [e]}
    json.dump(s, open(p, 'w'), indent='\t', ensure_ascii=False); open(p, 'a').write('\n')
    for code, col in (('ru_ru', 'ru'), ('en_us', 'en')):
        p = os.path.join(ASSETS, f'lang/{code}.json'); t = {k: v for k, v in json.load(open(p)).items() if not (k.startswith('b2.story.') and k[9:] in keys)}
        for l in all_:
            if l['how'] != 'breath': t['b2.story.' + l['key']] = l[col]
        json.dump(t, open(p, 'w'), indent='\t', ensure_ascii=False); open(p, 'a').write('\n')


if __name__ == '__main__': main()
