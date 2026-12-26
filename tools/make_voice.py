"""Cockpit voice. RHVoice (GPLv3): Russian voice Elena (GPLv3), English voice SLT (CMU licence), then a cockpit-speaker filter."""
import os, subprocess, sys, tempfile
import numpy as np
from scipy.signal import butter, lfilter, sosfilt
import make_sounds
SAY, DATA = sys.argv[1:3]      # the program built from say.c and RHVoice's data folder; names of single lines may follow
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/sounds/voice')
# id: (urgent, Russian, English)
LINES = {
 'eject': (2, 'Катапультируйся! Катапультируйся!', 'Eject! Eject!'),
 'fire_left': (1, 'Пожар левого двигателя.', 'Fire, left engine.'),
 'fire_right': (1, 'Пожар правого двигателя.', 'Fire, right engine.'),
 'engine_left': (1, 'Повреждён левый двигатель.', 'Left engine damaged.'),
 'engine_right': (1, 'Повреждён правый двигатель.', 'Right engine damaged.'),
 'damage': (1, 'Самолёт повреждён.', 'Aircraft damaged.'),
 'critical': (2, 'Критические повреждения!', 'Critical damage!'),
 'control_lost': (2, 'Управление потеряно!', 'Control lost!'),
 'pull_up': (2, 'Земля! Тяни вверх!', 'Terrain! Pull up!'),
 'low_speed': (1, 'Мала скорость.', 'Airspeed low.'),
 'stall': (2, 'Сваливание! Сваливание!', 'Stall! Stall!'),
 'bank': (1, 'Большой крен.', 'Bank angle.'),
 'gear': (1, 'Выпусти шасси.', 'Landing gear.'),
 'gear_down': (0, 'Шасси выпущено.', 'Gear down.'),
 'gear_up': (0, 'Шасси убрано.', 'Gear up.'),
 'gear_broken': (1, 'Шасси повреждено.', 'Landing gear damaged.'),
 'bay_open': (0, 'Створки открыты.', 'Bay doors open.'),
 'bay_closed': (0, 'Створки закрыты.', 'Bay doors closed.'),
 'lock': (0, 'Цель захвачена.', 'Target locked.'),
 'lost': (0, 'Цель потеряна.', 'Target lost.'),
 'in_range': (0, 'Цель в зоне. Сброс!', 'In range. Release!'),
 'bomb_away': (0, 'Бомба пошла.', 'Bomb away.'),
 'hit': (0, 'Цель поражена.', 'Target destroyed.'),
 'no_bombs': (0, 'Бомб нет.', 'No bombs left.'),
 'contact': (0, 'Контакт на радаре.', 'Radar contact.'),
 'ground_ok': (0, 'Площадка ровная.', 'Landing area clear.'),
 'ground_bad': (1, 'Площадка неровная.', 'Landing area rough.'),
 'engines': (0, 'Двигатели запущены.', 'Engines running.'),
 'repaired': (0, 'Ремонт завершён.', 'Repair complete.'),
 'rocket': (2, 'Ракета! Уходи!', 'Missile! Break!'),
 'use_decoys': (1, 'Бросай ловушки!', 'Flares! Flares!'),
 'aimed': (1, 'Нас взяли на прицел.', 'We are locked.'),
 'dodged': (0, 'Ракета прошла мимо.', 'Missile defeated.'),
 'splash': (0, 'Самолёт сбит!', 'Enemy down!'),
 'rocket_away': (0, 'Ракета пошла.', 'Missile away.'),
 'no_rockets': (0, 'Ракет больше нет.', 'No missiles left.'),
 'no_decoys': (1, 'Ловушек больше нет.', 'No flares left.'),
 'rearmed': (0, 'Ракеты и ловушки на борту.', 'Missiles and flares loaded.'),
 'recover': (2, 'Земля! Вывожу!', 'Terrain! Recovering!'),
 'order': (0, 'Приказ принят.', 'Orders received.'),
 'target_marked': (0, 'Цель отмечена на радаре.', 'Target marked on the radar.'),
 'target_near': (0, 'Подходим к цели.', 'Approaching the target.'),
 'spotted': (2, 'Нас обнаружили! Истребители!', 'We are spotted! Fighters incoming!'),
 'flak': (1, 'Зенитный огонь!', 'Anti-aircraft fire!'),
 'target_down': (0, 'Объект уничтожен.', 'Target destroyed.'),
 'all_down': (1, 'Все цели уничтожены! Уходим!', 'All targets destroyed! Get out of here!'),
 'clear': (0, 'Истребители ушли на базу.', 'The fighters returned to base.'),
 'sky_clear': (0, 'Небо чистое.', 'The sky is clear.'),
 'cannon': (0, 'Пушка.', 'Guns.'),
 'bombs': (0, 'Бомбы.', 'Bombs.'),
 'no_rounds': (0, 'Снаряды кончились.', 'Guns empty.'),
 'hold': (0, 'Держу скорость.', 'Holding speed.'),
 'beside': (0, 'Держусь рядом.', 'Holding formation.'),
 'sign': (0, 'Сигнал от напарника.', 'Signal from your wingman.'),
 'clear_home': (0, 'Чисто. Возвращаемся домой.', 'All clear. Returning home.'),
 'mission_done': (0, 'Задание выполнено. Отличная работа!', 'Mission accomplished. Great work!'),
 'mission_failed': (1, 'Задание провалено.', 'Mission failed.'),
}
if len(sys.argv) > 3: LINES = {k: LINES[k] for k in sys.argv[3:]}
os.makedirs(OUT, exist_ok=True)
tmp = tempfile.mkdtemp(); total = 0
for key, (urgent, ru, en) in LINES.items():
    for lang, text, voice, rate in (('ru', ru, 'elena', .12), ('en', en, 'slt', .02)):
        wav = f'{tmp}/{key}_{lang}.raw'; subprocess.run([SAY, DATA, voice, str(rate + .10 * (urgent == 2)), str(.08 * urgent), wav], input=text.encode(), check=True, stdout=subprocess.DEVNULL)
        x = np.fromfile(wav, '<i2') / 32768.; n = 24000; loud = np.flatnonzero(np.abs(x) > .01); x = x[max(loud[0] - 120, 0):loud[-1] + 1200]
        f = lambda kind, hz, y: sosfilt(butter(2, hz, kind, fs=n, output='sos'), y)
        y = f('high', 260, f('low', 5200, x)); y = y + .8 * f('band', [1300, 2800], y); y /= np.abs(y).max()      # small loudspeaker
        env = np.sqrt(np.maximum(lfilter([.004], [1, -.996], y * y), 1e-5)); y = np.tanh(y / (env + .10) * .42)       # compressor
        for d, g in ((264, .20), (560, .11)): y[d:] += g * y[:-d]                                                      # cabin reflections
        if urgent:                                                                                                    # attention tone first
            t = np.arange(int(n * (.30 if urgent == 1 else .40))) / n; tone = np.sin(2 * np.pi * 880 * t) * (t % .16 < .10) if urgent == 1 else np.sin(2 * np.pi * np.where(t % .2 < .1, 1150, 800) * t)
            y = np.concatenate([tone * .42 * np.clip((t[-1] - t) / .02, 0, 1), np.zeros(900), y])
        make_sounds.ogg(f'voice/{key}_{lang}', y, n, .92, 3); total += os.path.getsize(f'{OUT}/{key}_{lang}.ogg')
print(len(LINES) * 2, 'lines', total // 1024, 'KB')
