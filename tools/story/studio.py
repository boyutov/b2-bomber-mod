#!/usr/bin/env python3
"""A small recording studio for the voices of the story, with ElevenLabs (https://elevenlabs.io).

    python3 studio.py

opens a page in the browser. There the key of the account is typed in (it stays in the memory of this program, nothing is written down),
every hero gets a voice, either one out of three that are made for him or one from the library, and all lines are recorded into the folder
"recordings". The strongest lines are spoken twice, and the better take is chosen by ear. Nothing but Python 3 is needed.
make_voices.py --raw with the unpacked archive then puts them into the mod.

    python3 studio.py --phone studio.html

writes the same studio as a single page that can be opened in the browser of a phone.

Only some own voices can exist at a time (three on the free plan, ten on the smallest paid one): those of the smaller roles are deleted again
when everything they have to say is recorded.
"""
import base64, hashlib, json, os, re, secrets, sys, threading, time, urllib.error, urllib.parse, urllib.request, webbrowser, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'recordings')
API = os.environ.get('ELEVENLABS_URL', 'https://api.elevenlabs.io').rstrip('/')
PORT = int(os.environ.get('STUDIO_PORT', '8765'))
TOKEN = secrets.token_hex(16)

# name on the page; what the voice is like (for Voice Design); the lines that the samples are spoken from; what to look for in the library: gender, age
# The first seven speak most of the time, the others have only a few lines each.
CAST = {
    'marek': ('Марек, напарник', 'Native Russian. Male, in his early 30s. Studio quality.\nPersona: cocky, warm-hearted fighter ace, the joker of the squadron, a lead role in a dramatic animated series. Emotion: playful, alive, always one breath away from laughing.\nA bright, slightly husky tenor with a grin in it. Quick and lively pace; his voice cracks when he is frightened.', ['hangar.marek2', 'hangar.marek4a', 'night.marek5'], ('male', 'young')),
    'vera': ('Вера, позывной Маяк', 'Native Russian. Female, in her early 30s. Studio quality.\nPersona: night flight controller, the calm voice that brings pilots home. Emotion: tender and restrained, with a storm underneath.\nLow, velvety and intimate, unhurried, breathy at the ends of phrases; able to break into tears or a cry.', ['canteen.vera1', 'canteen.vera2', 'ram.vera4'], ('female', 'middle_aged')),
    'ida': ('Ида, сестра', 'Native Russian. Female, in her mid 20s. Studio quality.\nPersona: a clever young translator, the beloved younger sister of a pilot. Emotion: gentle irony, light, luminous.\nClear, soft and youthful voice. She smiles while she speaks, with natural little laughs and sighs.', ['ida.5', 'ida.6', 'night.ida2'], ('female', 'young')),
    'yuna': ('Юна, механик', 'Native Russian. Female, in her early 20s. Studio quality.\nPersona: hot-blooded tomboy mechanic, an energetic heroine of a dramatic animated series. Emotion: impulsive, excitable, everything on her sleeve.\nBright, ringing, slightly boyish voice. Fast, jumps from shouting to whispering, and cries without holding back.', ['hangar.yuna1', 'hangar.yuna2', 'after.yuna3'], ('female', 'young')),
    'holt': ('Холт, командир', 'Native Russian. Male, in his late 50s. Studio quality.\nPersona: an old colonel who has buried friends and never speaks of it. Emotion: tired, stern, guilty underneath.\nDeep, dry, gravelly bass. Slow, short phrases with heavy pauses; he almost never raises his voice.', ['brief.holt1', 'canteen.holt2', 'after.holt3a'], ('male', 'old')),
    'oskar': ('Оскар, пилот', 'Native Russian. Male, in his 50s. Studio quality.\nPersona: the oldest pilot of a squadron, a fisherman, a father to everybody. Emotion: kind, calm, quietly brave.\nRough, smoky, warm baritone. Unhurried, with a smile in the voice even when it hurts.', ['canteen.oskar1', 'ram.oskar3', 'ram.oskar4'], ('male', 'middle_aged')),
    'nora': ('Нора, пилот', 'Native Russian. Female, about 30. Studio quality.\nPersona: a cool, sharp fighter ace. Emotion: dry and proud, hides her pain.\nLow, crisp, slightly hoarse voice. Short phrases; it breaks suddenly when she is hurt.', ['radar.nora1', 'alarm.nora3', 'ash.nora2'], ('female', 'middle_aged')),
    'guard': ('Эмиль, солдат', 'Native Russian. Male, about 20. Studio quality.\nPersona: a young soldier in love who is going to marry on Saturday. Emotion: overjoyed, naive, brave when it matters.\nLight, youthful tenor that trembles a little. Breathless, straight from the heart.', ['dawn.guard1', 'canteen.guard1', 'alarm.guard3'], ('male', 'young')),
    'cook': ('Марта, повариха', 'Native Russian. Female, in her 60s. Studio quality.\nPersona: the cook of an air base, a mother to all soldiers. Emotion: hearty, teasing, warm.\nFull, resonant, slightly cracked voice. She hums and laughs while she talks.', ['canteen.cook1', 'canteen.cook2', 'alarm.cook1'], ('female', 'old')),
    'tech': ('Йонас, техник', 'Native Russian. Male, in his 20s. Studio quality.\nPersona: a shy young technician. Emotion: shaken, close to tears.\nSoft, uncertain tenor that stumbles over words, and screams with all its strength when he is desperate.', ['alarm.tech1', 'ash.tech1'], ('male', 'young')),
    'teo': ('Тео, дипломат', 'Native Russian. Male, in his 70s. Studio quality.\nPersona: an old diplomat who has written treaties all his life. Emotion: gentle, amused, wise.\nThin, warm, cultured elderly voice. Unhurried, every word in its place.', ['night.teo1', 'night.teo2', 'night.teo3'], ('male', 'old')),
    'captain': ('Капитан борта один', 'Native Russian. Male, in his early 50s. Studio quality.\nPersona: captain of an airliner. Emotion: calm, kind, slightly tired.\nWarm baritone with a smile in it, even pace.', ['night.captain1', 'night.captain3', 'dark.captain1'], ('male', 'middle_aged')),
    'south': ('Пилот бомбардировщика', 'Native Russian. Male, in his early 20s. Studio quality.\nPersona: a very young pilot in a burning aircraft. Emotion: panic and terror.\nHigh, raw, breaking voice. Screams, sobs, gasps for air.', ['alarm.south1', 'alarm.south2', 'ram.south1'], ('male', 'young')),
    'flyer': ('Командир бомбардировщика', 'Native Russian. Male, in his 40s. Studio quality.\nPersona: commander of a bomber crew. Emotion: shock.\nHard, hoarse voice that shouts orders.', ['ram.flyer1'], ('male', 'middle_aged')),
    'veil': ('Адриан Вейл', 'Native Russian. Male, about 50. Studio quality.\nPersona: owner of a huge corporation, an elegant villain. Emotion: polite, amused, cold underneath.\nSoft velvet voice, very quiet and sure of himself. Long pauses, never in a hurry.', ['veil.veil2', 'veil.veil3'], ('male', 'middle_aged')),
    'voice': ('Голос в трубке', 'Native Russian. Male, in his 40s. Studio quality.\nPersona: an analyst who reads numbers. Emotion: none at all.\nFlat, quiet, faceless voice, even pace.', ['veil.voice1', 'veil.voice3'], ('male', 'middle_aged')),
    'staff': ('Голос штаба', 'Native Russian. Male, in his 40s. Studio quality.\nPersona: staff officer. Emotion: cold, impatient.\nClipped, commanding voice.', ['night.staff1', 'dark.staff1'], ('male', 'middle_aged')),
    'news': ('Диктор Норвеля', 'Native Russian. Female, in her late 30s. Studio quality.\nPersona: television news presenter. Emotion: professional warmth.\nPolished, clear broadcast voice, steady pace.', ['dawn.3', 'canteen.news2'], ('female', 'middle_aged')),
    'south_news': ('Диктор Меридана', 'Native Russian. Male, in his 40s. Studio quality.\nPersona: television news presenter. Emotion: confident.\nVelvety broadcast baritone, measured pace.', ['dawn.4', 'dawn.5'], ('male', 'middle_aged')),
}
MAIN = ('marek', 'vera', 'ida', 'yuna', 'holt', 'oskar', 'nora')
FILL = ' Сегодня хороший день, и небо над проливом чистое. Самолёты стоят в ангарах, люди пьют чай и ждут вечера.'
MODELS = {'eleven_v4': ('Eleven v4', 1.0), 'eleven_v4_turbo': ('Eleven v4 Turbo', .5)}
# how freely the words are acted: the less stable a voice is, the more it feels
PLAY = {'calm': ('Спокойнее', .15), 'usual': ('Как задумано', .0), 'wild': ('На разрыв', -.12)}
FEELS = re.compile('scream|cry|sob|tear|panic|terror|desperat|dying|grief|horror|plead|choking|pain|breaking|trembl', re.I)
FLAT = ('news', 'south_news', 'voice', 'staff')
# all of them say this one together
TOGETHER = 'toast.all', ('marek', 'vera', 'yuna', 'oskar', 'nora', 'guard', 'cook', 'holt')


def table(name, columns):
    for line in open(os.path.join(HERE, name), encoding='utf-8'):
        line = line.strip()
        if line and not line.startswith('#'): yield ([s.strip() for s in line.split('|')] + [''] * columns)[:columns]


ACTING = {p[0]: (p[1], p[2]) for p in table('acting.txt', 3)}
LINES = [dict(key=p[0], who=p[1], how=p[2], ru=p[3]) for p in table('book.txt', 5) if p[0] != TOGETHER[0]] + [dict(key=f'{p[0]}.{w}', who=w, how=p[2], ru=p[3]) for p in table('book.txt', 5) if p[0] == TOGETHER[0] for w in TOGETHER[1]]
BY_KEY = {l['key']: l for l in LINES}


def acting(line): return ACTING.get(line['key'], ACTING.get(TOGETHER[0]) if line['key'].startswith(TOGETHER[0] + '.') else None) or ('', '')


def strong(line): return line['who'] not in FLAT and bool(FEELS.search(acting(line)[0] + ' ' + ' '.join(re.findall(r'\[(.*?)\]', acting(line)[1]))))


def script(line, own=None):
    """What the actor gets to read: the words with breaths, pauses and cries in brackets."""
    if own: return own
    how, text = acting(line)
    return text or (f'[{how}] {line["ru"]}' if how else line['ru'])


def stability(line, play):
    return round(min(1, max(0, (.62 if line['who'] in FLAT else .30 if strong(line) else .44) + PLAY.get(play, PLAY['usual'])[1])), 2)


def sample(who):
    text = ' '.join(script(BY_KEY[k]) for k in CAST[who][2])
    return (text if len(text) >= 100 else text + FILL)[:900]


class Trouble(Exception):
    pass


class Studio:
    def __init__(self):
        self.key, self.lock, self.busy, self.stop, self.note = '', threading.Lock(), '', False, ''
        for d in ('samples', 'takes'): os.makedirs(os.path.join(OUT, d), exist_ok=True)
        self.path = os.path.join(OUT, 'cast.json')
        self.cast = json.load(open(self.path, encoding='utf-8')) if os.path.exists(self.path) else {}

    def save(self):
        with open(self.path + '.new', 'w', encoding='utf-8') as f: json.dump(self.cast, f, ensure_ascii=False, indent=1)
        os.replace(self.path + '.new', self.path)

    # ---- the service -------------------------------------------------------------------------------------------------------------
    def call(self, method, path, body=None, raw=False):
        if not self.key: raise Trouble('Сначала введи ключ.')
        for attempt in range(4):
            q = urllib.request.Request(API + path, method=method, data=None if body is None else json.dumps(body).encode(), headers={'xi-api-key': self.key, 'Content-Type': 'application/json', 'User-Agent': 'story-studio'})
            try:
                with urllib.request.urlopen(q, timeout=180) as r:
                    data = r.read()
                    return data if raw else json.loads(data or b'{}')
            except urllib.error.HTTPError as e:
                text = e.read().decode('utf-8', 'replace')
                try:
                    d = json.loads(text).get('detail')
                    text = d.get('message') or d.get('status') if isinstance(d, dict) else str(d)
                except ValueError: pass
                if e.code in (429, 500, 502, 503) and attempt < 3 and 'quota' not in (text or ''): time.sleep(3 * 2 ** attempt); continue
                raise Trouble({401: 'Ключ не подошёл или ему не хватает прав', 402: 'Это доступно только на платном тарифе'}.get(e.code, f'Сервис ответил {e.code}') + f': {text}')
            except OSError as e:
                if attempt < 3: time.sleep(3); continue
                raise Trouble(f'Нет связи с сервисом: {e}')

    def plan(self):
        s = self.call('GET', '/v1/user/subscription')
        return dict(tier=s.get('tier', '?'), used=s.get('character_count', 0), limit=s.get('character_limit', 0), slots=s.get('voice_slots_used', 0), all_slots=s.get('voice_limit', 0))

    def design(self, who):
        """Three samples of a new voice."""
        c = self.cast.setdefault(who, {})
        r = self.call('POST', '/v1/text-to-voice/design', dict(voice_description=CAST[who][1], model_id='eleven_ttv_v4', text=sample(who)))
        c['samples'] = []
        for i, p in enumerate(r.get('previews', [])):
            name = f'{who}_{int(time.time())}_{i}.mp3'
            with open(os.path.join(OUT, 'samples', name), 'wb') as f: f.write(base64.b64decode(p['audio_base_64']))
            c['samples'].append(dict(file=name, id=p['generated_voice_id']))
        c.pop('chosen', None)
        self.save()

    def library(self, who):
        """Voices of real actors who have put them into the library. Nothing is paid for looking at them."""
        gender, age = CAST[who][3]
        found = []
        for some in (dict(gender=gender, age=age), dict(gender=gender)):
            q = urllib.parse.urlencode(dict(page_size=40, language='ru', sort='usage_character_count_1y', **some))
            for v in self.call('GET', '/v1/shared-voices?' + q).get('voices', []):
                if (v.get('rate') or 1) <= 1 and v.get('preview_url') and all(v['voice_id'] != f['id'] for f in found):
                    found.append(dict(id=v['voice_id'], owner=v['public_owner_id'], name=v.get('name', ''), about=', '.join(x for x in (v.get('age'), v.get('descriptive'), v.get('use_case')) if x).replace('_', ' '), url=v['preview_url']))
            if len(found) >= 8: break
        if not found: raise Trouble(f'В библиотеке не нашлось русских голосов: {CAST[who][0]}.')
        self.cast.setdefault(who, {})['library'] = found[:10]
        self.save()

    def choose(self, who, kind, i):
        c = self.cast[who]
        if c.get('voice'): raise Trouble('Этот голос уже записывается. Чтобы взять другой, нажми «Сменить голос».')
        c['chosen'] = dict(kind=kind, i=i, **{k: v for k, v in (c['samples'][i] if kind == 'samples' else c['library'][i]).items() if k in ('id', 'owner', 'name')})
        self.save()

    def first(self):
        """Nobody has to listen to three news presenters."""
        for who, c in self.cast.items():
            if who in CAST and who not in MAIN and c.get('samples') and not c.get('chosen') and not c.get('voice'): self.choose(who, 'samples', 0)

    def voice(self, who):
        """The number of the chosen voice; it is made when it does not exist yet."""
        c = self.cast.get(who, {})
        if c.get('voice'): return c['voice']
        v = c.get('chosen')
        if not v: raise Trouble(f'Выбери голос: {CAST[who][0]}.')
        name = 'Strike Wing ' + who
        if v['kind'] == 'samples': r = self.call('POST', '/v1/text-to-voice', dict(voice_name=name, voice_description=CAST[who][1], generated_voice_id=v['id']))
        else: r = self.call('POST', f'/v1/voices/add/{v["owner"]}/{v["id"]}', dict(new_name=name))
        c['voice'] = r['voice_id']
        self.save()
        return c['voice']

    def free(self, who):
        """Gives the place of a voice back."""
        c = self.cast.get(who, {})
        if c.get('voice'):
            self.call('DELETE', '/v1/voices/' + c['voice'])
            del c['voice']
            self.save()

    def takes(self, key): return self.cast.setdefault('takes', {}).get(key, [])

    def file(self, key, n): return os.path.join(OUT, 'takes', f'{key}_{n}.mp3')

    def record(self, key, model, play='usual', text=None):
        line, old = BY_KEY[key], self.takes(key)
        n = max(old, default=0) + 1
        seed = int(hashlib.sha1(f'{key}{n}'.encode()).hexdigest()[:8], 16)
        body = dict(text=script(line, text or self.cast.get('texts', {}).get(key)), model_id=model, language_code='ru', seed=seed, voice_settings=dict(stability=stability(line, play), similarity_boost=.75))
        path = f'/v1/text-to-speech/{self.voice(line["who"])}?output_format=mp3_44100_128'
        try: a = self.call('POST', path, body, raw=True)
        except Trouble as e:
            # a model that does not know one of the finer settings still knows the words
            if 'ответил 4' not in str(e): raise
            a = self.call('POST', path, dict(text=body['text'], model_id=model), raw=True)
        with open(self.file(key, n) + '.new', 'wb') as f: f.write(a)
        os.replace(self.file(key, n) + '.new', self.file(key, n))
        self.cast['takes'][key] = old + [n]
        # whoever records a line again wants to hear the new one
        if text or not old or play == 'again': self.cast.setdefault('picked', {})[key] = n
        if text and text != script(line): self.cast.setdefault('texts', {})[key] = text
        self.save()

    def picked(self, key):
        t = self.takes(key)
        return self.cast.get('picked', {}).get(key, t[0] if t else 0)

    # ---- work that takes a while ----------------------------------------------------------------------------------------------------
    def start(self, name, work):
        with self.lock:
            if self.busy: raise Trouble('Подожди, ещё идёт: ' + self.busy)
            self.busy, self.stop, self.note = name, False, ''

        def run():
            try:
                work()
                self.note = 'Готово: ' + name
            except Trouble as e: self.note = str(e)
            except Exception as e: self.note = f'Ошибка: {e!r}'
            finally: self.busy = ''
        threading.Thread(target=run, daemon=True).start()

    def missing(self, who, twice):
        """How often every line still has to be spoken."""
        return [(l, n) for l in LINES if l['who'] == who for n in [(2 if twice and strong(l) else 1) - len(self.takes(l['key']))] if n > 0]

    def record_all(self, whom, model, play, twice, slots):
        for who in whom:
            left = [l['key'] for l, n in self.missing(who, twice) for _ in range(n)]
            for i, key in enumerate(left):
                if self.stop: raise Trouble('Остановлено. Всё записанное на месте.')
                self.busy = f'{CAST[who][0]}, запись {i + 1} из {len(left)}'
                self.record(key, model, play)
            # the seven who speak most keep their places, so that single lines can be spoken again
            if left and (slots < len(MAIN) + 1 or who not in MAIN and slots < len(CAST)): self.free(who)

    def state(self):
        heroes = []
        for who, (name, *_) in CAST.items():
            mine = [l for l in LINES if l['who'] == who]
            c = self.cast.get(who, {})
            heroes.append(dict(id=who, name=name, main=who in MAIN, lines=len(mine), done=sum(bool(self.takes(l['key'])) for l in mine), letters=[sum(len(script(l)) * n for l, n in self.missing(who, t)) for t in (False, True)], sample=len(sample(who)),
                               samples=[s['file'] for s in c.get('samples', [])], library=[dict(name=v['name'], about=v['about'], url=v['url']) for v in c.get('library', [])], chosen=c.get('chosen'), voice=bool(c.get('voice'))))
        return dict(key=bool(self.key), busy=self.busy, note=self.note, heroes=heroes)

    def pack(self):
        path = os.path.join(OUT, 'strike-wing-voices.zip')
        with zipfile.ZipFile(path, 'w', zipfile.ZIP_STORED) as z:
            for l in LINES:
                p = self.file(l['key'], self.picked(l['key']))
                if os.path.exists(p): z.write(p, l['key'] + '.mp3')
        return path


PAGE = r'''<!doctype html><html lang="ru"><meta charset="utf-8"><title>Студия озвучки</title><meta name="viewport" content="width=device-width"><link rel="icon" href="data:,">
<style>
:root{color-scheme:dark}body{margin:0;background:#0d1117;color:#dde6ee;font:15px/1.5 system-ui,sans-serif}main{max-width:980px;margin:auto;padding:24px 20px 120px}
h1{font-weight:600;font-size:22px;margin:0 0 4px}p{margin:4px 0;color:#93a1af}section{background:#151b23;border:1px solid #232c37;border-radius:10px;padding:14px 16px;margin:14px 0}
input,select,textarea{background:#0d1117;color:inherit;border:1px solid #303b48;border-radius:7px;padding:8px 10px;font:inherit}button{background:#ffb25a;color:#1a1206;border:0;border-radius:7px;padding:8px 14px;font:inherit;font-weight:600;cursor:pointer}
button.b{background:#232c37;color:#dde6ee;font-weight:400}button:disabled{opacity:.4;cursor:default}.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap}.grow{flex:1}audio{height:32px;width:230px}
label.v{display:flex;gap:6px;align-items:center;padding:4px 8px;border:1px solid #232c37;border-radius:8px}label.v small{color:#93a1af;max-width:170px;line-height:1.25}label.v.on{border-color:#ffb25a}#bar{position:fixed;left:0;right:0;bottom:0;background:#151b23;border-top:1px solid #232c37;padding:12px 20px}
.ok{color:#9cf0b4}.warn{color:#ffb25a}details{margin-top:8px}.takes{display:flex;flex-direction:column;gap:4px}.takes label{display:flex;gap:6px;align-items:center}.line{display:grid;grid-template-columns:130px 1fr 262px auto;gap:8px;align-items:center;padding:5px 0;border-top:1px solid #1d2530}.line textarea{width:100%;box-sizing:border-box;resize:vertical;min-height:38px}code{color:#93a1af;font-size:12px}
</style><main><h1>Студия озвучки «Третьей отметки»</h1><p>Ключ нужен только этой программе на твоём компьютере: он не сохраняется и никуда, кроме ElevenLabs, не уходит.</p>
<section><div class="row"><input id="key" type="password" class="grow" placeholder="Ключ API из ElevenLabs" autocomplete="off"><button onclick="login()">Войти</button></div><p id="plan"></p>
<div class="row"><span>Модель</span><select id="model" onchange="draw()"></select><span>Игра</span><select id="play"></select><label><input type="checkbox" id="twice" checked onchange="draw()"> сильные сцены по два дубля</label></div><p id="cost"></p></section>
<section><div class="row"><b class="grow">1. Голоса героев</b><button class="b" onclick="act('design_all')">Сделать варианты всем, у кого их нет</button><button class="b" onclick="act('first')">Небольшим ролям взять первый</button></div><p>Послушай варианты и отметь лучший. Не нравится ни один: сделай новые или загляни в библиотеку, там голоса живых актёров (на платном тарифе).</p></section>
<div id="heroes"></div></main><div id="bar"><div class="row"><span id="note" class="grow"></span><button class="b" onclick="act('stop')">Стоп</button><button onclick="all_()">2. Озвучить всё</button><button class="b" onclick="location='/zip?t='+T">3. Скачать архив</button></div></div>
<script>
const T='@TOKEN@',M=@MODELS@,G=@PLAY@,$=i=>document.getElementById(i);let S=null,P=null,open_={},shown='';
for(const k in M){const o=document.createElement('option');o.value=k;o.textContent=M[k][0]+', '+(M[k][1]==1?'1 кредит за знак':'полкредита за знак');$('model').append(o)}
for(const k in G){const o=document.createElement('option');o.value=k;o.textContent=G[k][0];$('play').append(o)}$('play').value='usual';
async function post(p,b){const r=await fetch(p,{method:'POST',headers:{'X-Studio':T,'Content-Type':'application/json'},body:JSON.stringify(b||{})});const j=await r.json();if(j.error)$('note').textContent=j.error;return j}
async function login(){const j=await post('/key',{key:$('key').value.trim()});if(j.error)return;$('key').value='';P=j.plan;if(P.tier=='free'){$('model').value='eleven_v4_turbo';$('twice').checked=false}plan();shown='';load()}
function plan(){if(P)$('plan').innerHTML='<span class=ok>Вошли.</span> Тариф '+P.tier+', осталось кредитов: <b>'+(P.limit-P.used)+'</b> из '+P.limit+', своих голосов '+P.slots+' из '+P.all_slots}
async function act(what,who,extra){const j=await post('/do',Object.assign({what,who,model:$('model').value,play:$('play').value,twice:$('twice').checked,slots:P?P.all_slots:3},extra||{}));await load();return j}
function all_(){const need=S.heroes.filter(h=>h.done<h.lines&&!h.chosen&&!h.voice);if(need.length&&!confirm('Без голоса пока: '+need.map(h=>h.name).join(', ')+'. Озвучить остальных?'))return;act('all')}
async function load(){const r=await fetch('/state',{headers:{'X-Studio':T}});S=await r.json();draw()}
function el(t,c,x){const e=document.createElement(t);if(c)e.className=c;if(x!=null)e.textContent=x;return e}
function draw(){if(!S)return;const k=M[$('model').value][1],w=$('twice').checked?1:0,l=S.heroes.reduce((a,h)=>a+h.letters[w],0),d=S.heroes.reduce((a,h)=>a+(h.samples.length||h.chosen||h.done==h.lines?0:h.sample),0),need=Math.round(l*k),have=P?P.limit-P.used:1e9;
$('cost').textContent='Осталось озвучить примерно на '+need+' кредитов, на варианты голосов ещё '+d+'.'+(need+d>have?' Кредитов не хватит: сними галочку с двух дублей или возьми Turbo.':'');$('cost').className=need+d>have?'warn':'';if(S.busy)$('note').textContent='Идёт: '+S.busy;else if(S.note)$('note').textContent=S.note;
const sig=JSON.stringify(S.heroes)+!!S.busy;if(sig==shown)return;const y=scrollY;shown=sig;const box=$('heroes');box.innerHTML='';for(const h of S.heroes){const s=el('section'),r=el('div','row');
r.append(el('b','',h.name),el('span','grow '+(h.done==h.lines?'ok':''),h.done+' из '+h.lines+' реплик'));s.append(r);
const b=(t,f,off)=>{const e=el('button','b',t);e.onclick=f;e.disabled=off||!!S.busy;r.append(e)};if(h.voice)b('Сменить голос',()=>{if(confirm('Голос будет удалён, записанные реплики останутся. Сменить?'))act('free',h.id)});else{b(h.samples.length?'Новые варианты':'Сделать варианты',()=>act('design',h.id));b('Библиотека',()=>act('library',h.id))}b('Озвучить',()=>act('hero',h.id),!h.letters[w]||!h.chosen&&!h.voice);
const pick=(kind,list,src,text)=>{if(!list.length)return;const v=el('div','row');v.style.marginTop='10px';list.forEach((f,i)=>{const on=h.chosen&&h.chosen.kind==kind&&h.chosen.i===i,e=el('label','v'+(on?' on':'')),q=el('input'),a=el('audio');q.type='radio';q.checked=!!on;q.disabled=!!h.voice;q.onchange=()=>act('choose',h.id,{kind,i});a.controls=true;a.preload='none';a.src=src(f);e.append(q,el(kind=='library'?'small':'span','',text(f,i)),a);v.append(e)});s.append(v)};
pick('samples',h.samples,f=>'/file/samples/'+f+'?t='+T,(f,i)=>i+1);pick('library',h.library,f=>f.url,f=>f.name+(f.about?' · '+f.about:''));
const t=el('details');t.append(el('summary','','Реплики'));t.open=!!open_[h.id];t.ontoggle=()=>{open_[h.id]=t.open;if(t.open&&t.children.length<2)lines(t,h.id)};if(t.open)lines(t,h.id);s.append(t);box.append(s)}scrollTo(0,y)}
async function lines(t,who){const r=await fetch('/lines?who='+who,{headers:{'X-Studio':T}}),all=await r.json();while(t.children.length>1)t.lastChild.remove();for(const l of all){const e=el('div','line'),x=el('textarea'),c=el('div','takes'),b=el('button','b',l.takes.length?'Ещё дубль':'Записать');x.rows=3;x.value=l.text;
for(const n of l.takes){const g=el('label'),q=el('input'),a=el('audio');q.type='radio';q.name=l.key;q.checked=n==l.picked;q.onchange=()=>post('/do',{what:'pick',key:l.key,n});a.controls=true;a.preload='none';a.src='/file/takes/'+l.key+'_'+n+'.mp3?t='+T;g.append(q,a);c.append(g)}
b.onclick=async()=>{await act('line',who,{key:l.key,text:x.value})};e.append(el('code','',l.key),x,c,b);t.append(e)}}
setInterval(async()=>{if(S){const was=S.busy;await load();if(was&&!S.busy){shown='';draw();if(P){const j=await post('/plan');if(j.plan){P=j.plan;plan()}}}}},1500);load()
</script></html>'''


class Page(BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def give(self, data, kind='application/json; charset=utf-8', code=200, name=None):
        if not isinstance(data, bytes): data = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(code); self.send_header('Content-Type', kind); self.send_header('Content-Length', str(len(data))); self.send_header('Cache-Control', 'no-store')
        if name: self.send_header('Content-Disposition', f'attachment; filename="{name}"')
        self.end_headers(); self.wfile.write(data)

    def allowed(self):
        """Only the page of this program may ask, no other one in the same browser."""
        host = self.headers.get('Host', '')
        return host in (f'127.0.0.1:{PORT}', f'localhost:{PORT}') and (self.headers.get('X-Studio') == TOKEN or f't={TOKEN}' in self.path)

    def do_GET(self):
        path = self.path.split('?')[0]
        if path == '/':
            if self.headers.get('Host', '') not in (f'127.0.0.1:{PORT}', f'localhost:{PORT}'): return self.give({}, code=403)
            return self.give(PAGE.replace('@TOKEN@', TOKEN).replace('@MODELS@', json.dumps(MODELS, ensure_ascii=False)).replace('@PLAY@', json.dumps(PLAY, ensure_ascii=False)).encode(), 'text/html; charset=utf-8')
        if not self.allowed(): return self.give({'error': 'Обнови страницу.'}, code=403)
        if path == '/state': return self.give(studio.state())
        if path == '/lines':
            who = self.path.split('who=')[-1].split('&')[0]
            return self.give([dict(key=l['key'], text=script(l, studio.cast.get('texts', {}).get(l['key'])), takes=studio.takes(l['key']), picked=studio.picked(l['key'])) for l in LINES if l['who'] == who])
        if path == '/zip': return self.give(open(studio.pack(), 'rb').read(), 'application/zip', name='strike-wing-voices.zip')
        if path.startswith('/file/'):
            p = os.path.realpath(os.path.join(OUT, path[6:]))
            if p.startswith(os.path.realpath(OUT) + os.sep) and p.endswith('.mp3') and os.path.exists(p): return self.give(open(p, 'rb').read(), 'audio/mpeg')
        self.give({}, code=404)

    def do_POST(self):
        b = json.loads(self.rfile.read(int(self.headers.get('Content-Length') or 0)) or b'{}')
        if not self.allowed(): return self.give({'error': 'Обнови страницу.'}, code=403)
        try:
            if self.path == '/key':
                studio.key = b.get('key', '')
                try: return self.give(dict(plan=studio.plan()))
                except Trouble: studio.key = ''; raise
            if self.path == '/plan': return self.give(dict(plan=studio.plan()))
            what, who, model, play = b.get('what'), b.get('who'), b.get('model') if b.get('model') in MODELS else 'eleven_v4', b.get('play') if b.get('play') in PLAY else 'usual'
            twice, slots = bool(b.get('twice')), int(b.get('slots') or 3)
            if who is not None and who not in CAST: raise Trouble('Такого героя нет.')
            if what in ('line', 'pick') and b.get('key') not in BY_KEY: raise Trouble('Такой реплики нет.')
            if what == 'design': studio.start('варианты голоса, ' + CAST[who][0], lambda: studio.design(who))
            elif what == 'design_all':
                def work():
                    for w in CAST:
                        if studio.stop: raise Trouble('Остановлено.')
                        c = studio.cast.get(w, {})
                        if not c.get('samples') and not c.get('chosen'): studio.busy = 'варианты голоса, ' + CAST[w][0]; studio.design(w)
                studio.start('варианты голосов', work)
            elif what == 'library': studio.start('библиотека, ' + CAST[who][0], lambda: studio.library(who))
            elif what == 'choose': studio.choose(who, 'library' if b.get('kind') == 'library' else 'samples', int(b['i']))
            elif what == 'first': studio.first()
            elif what == 'free': studio.start('смена голоса, ' + CAST[who][0], lambda: studio.free(who))
            elif what == 'hero': studio.start(CAST[who][0], lambda: studio.record_all([who], model, play, twice, slots))
            elif what == 'all': studio.start('вся озвучка', lambda: studio.record_all([w for w in CAST if studio.cast.get(w, {}).get('voice') or studio.cast.get(w, {}).get('chosen')], model, play, twice, slots))
            elif what == 'line': studio.start('реплика ' + b['key'], lambda: studio.record(b['key'], model, play, b.get('text')))
            elif what == 'pick':
                if int(b['n']) in studio.takes(b['key']): studio.cast.setdefault('picked', {})[b['key']] = int(b['n']); studio.save()
            elif what == 'stop': studio.stop = True
            self.give(dict(ok=True))
        except Trouble as e: self.give(dict(error=str(e)))


def phone(path):
    """The same studio as one page without this program, for a phone: everything happens in its browser."""
    data = dict(main=MAIN, play=PLAY, cast={w: dict(name=c[0], voice=c[1], sample=sample(w), gender=c[3][0], age=c[3][1]) for w, c in CAST.items()},
                lines=[dict(key=l['key'], who=l['who'], text=script(l), strong=strong(l), calm=stability(l, 'usual')) for l in LINES])
    page = open(os.path.join(HERE, 'phone.html'), encoding='utf-8').read().replace('/*DATA*/null', json.dumps(data, ensure_ascii=False, separators=(',', ':')).replace('</', '<\\/'))
    with open(path, 'w', encoding='utf-8') as f: f.write(page)


if __name__ == '__main__':
    if len(sys.argv) == 3 and sys.argv[1] == '--phone': sys.exit(phone(sys.argv[2]))
    studio = Studio()
    try: server = ThreadingHTTPServer(('127.0.0.1', PORT), Page)
    except OSError: sys.exit(f'Порт {PORT} занят. Закрой другую студию или запусти так: STUDIO_PORT=8766 python3 studio.py')
    url = f'http://127.0.0.1:{PORT}/'
    print('Студия открыта:', url, '\nЗакрыть: Ctrl+C')
    if not os.environ.get('STUDIO_QUIET'): webbrowser.open(url)
    try: server.serve_forever()
    except KeyboardInterrupt: print('\nЗаписи лежат в папке', OUT)
