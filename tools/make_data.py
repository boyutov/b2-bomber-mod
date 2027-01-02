"""Writes the small JSON files of the mod: sounds, item models, texts, recipes and the death in a crash."""
import json, os
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources')

def put(path, data):
    path = os.path.join(ROOT, path); os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f: json.dump(data, f, ensure_ascii=False, indent='\t'); f.write('\n')

def join(path, own):
    """The story has its own tools, and what they have written into the same file stays there."""
    p = f'{ROOT}/{path}'; old = json.load(open(p, encoding='utf-8')) if os.path.exists(p) else {}
    put(path, {**own, **{k: v for k, v in old.items() if k not in own}})


# ---- sounds: name -> how many blocks away it can be heard
REACH = dict(engine_near=130, engine_far=420, engine_cabin=16, wind=80, fire=70, gear_move=45, bay_move=45, bomb_release=60, bomb_fall=110, explosion_near=260, explosion_huge=460,
             explosion_far=900, crash=130, tyre=90, eject=110, ping=16, locked=16, beep=16, switch=16, alarm=16, rocket_launch=220, decoys=160, siren=560, flak=230,
             cannon=330, cannon_end=330, burner=340, boom=700, strike=150)
HEARD = dict(engine_near='engine', engine_far='engine', fire='fire', bomb_fall='bomb', explosion_near='explosion', explosion_huge='explosion', explosion_far='explosion', crash='crash', eject='eject', rocket_launch='rocket', decoys='decoys', siren='siren', flak='explosion', cannon='cannon', burner='engine', boom='boom')
sounds = {n: {**({'subtitle': 'subtitles.b2.' + HEARD[n]} if n in HEARD else {}), 'sounds': [{'name': 'b2:' + n, 'attenuation_distance': d}]} for n, d in REACH.items()}
# the same with several recordings, of which the game takes another one every time: name -> recording, how many of them, how many blocks away
MANY = dict(shot_crack=('shot/crack', 6, 70), shot_whiz=('shot/whiz', 4, 30), shot_ricochet=('shot/ricochet', 4, 130), shot_soil=('shot/soil', 4, 190), shot_stone=('shot/stone', 4, 190), shot_metal=('shot/metal', 4, 200),
            shot_wood=('shot/wood', 4, 180), shot_water=('shot/water', 4, 180), shot_hull=('shot/hull', 4, 60),
            **{'breath_' + n: ('breath/' + f, k, 14) for n, f, k in (('calm_in', 'calm_in', 3), ('calm_out', 'calm_out', 3), ('run_in', 'run_in', 4), ('run_out', 'run_out', 4), ('fear_in', 'fear_in', 3), ('fear_out', 'fear_out', 3), ('mask_in', 'mask_in', 4),
               ('mask_out', 'mask_out', 4), ('gasp', 'gasp', 3), ('sigh', 'sigh', 3), ('relief', 'relief', 3), ('pain', 'pain', 3), ('sob', 'sob', 3), ('press', 'mask_press', 3), ('puff', 'run_out', 4))})
HEARD |= dict(shot_crack='rounds', shot_whiz='rounds', shot_hull='hull')
for n, (f, k, d) in MANY.items():
    sounds[n] = {**({'subtitle': 'subtitles.b2.' + HEARD[n]} if n in HEARD else {}), 'sounds': [{'name': f'b2:{f}{i + 1}', 'attenuation_distance': d, **({'pitch': .86} if n == 'breath_puff' else {})} for i in range(k)]}
# everything that flies outside is calculated while the game runs, see AirSynth
sounds['air'] = {'sounds': [{'name': 'fabric-sound-api-v1:empty', 'stream': True}]}
VOICE = {
 'eject': ('Катапультируйся!', 'EJECT!'), 'fire_left': ('Пожар левого двигателя', 'Fire: left engine'), 'fire_right': ('Пожар правого двигателя', 'Fire: right engine'),
 'engine_left': ('Повреждён левый двигатель', 'Left engine damaged'), 'engine_right': ('Повреждён правый двигатель', 'Right engine damaged'), 'damage': ('Самолёт повреждён', 'Aircraft damaged'),
 'critical': ('Критические повреждения!', 'Critical damage!'), 'control_lost': ('Управление потеряно!', 'Control lost!'), 'pull_up': ('Земля! Тяни вверх!', 'Terrain! Pull up!'),
 'low_speed': ('Мала скорость', 'Airspeed low'), 'stall': ('Сваливание!', 'Stall!'), 'bank': ('Большой крен', 'Bank angle'), 'gear': ('Выпусти шасси', 'Landing gear'),
 'gear_down': ('Шасси выпущено', 'Gear down'), 'gear_up': ('Шасси убрано', 'Gear up'), 'gear_broken': ('Шасси повреждено', 'Landing gear damaged'), 'bay_open': ('Створки открыты', 'Bay doors open'),
 'bay_closed': ('Створки закрыты', 'Bay doors closed'), 'lock': ('Цель захвачена', 'Target locked'), 'lost': ('Цель потеряна', 'Target lost'), 'in_range': ('Цель в зоне. Сброс!', 'In range. Release!'),
 'bomb_away': ('Бомба пошла', 'Bomb away'), 'hit': ('Цель поражена', 'Target destroyed'), 'no_bombs': ('Бомб нет', 'No bombs left'), 'contact': ('Контакт на радаре', 'Radar contact'),
 'ground_ok': ('Площадка ровная', 'Landing area clear'), 'ground_bad': ('Площадка неровная', 'Landing area rough'), 'engines': ('Двигатели запущены', 'Engines running'), 'repaired': ('Ремонт завершён', 'Repair complete'),
 'rocket': ('Ракета! Уходи!', 'MISSILE! BREAK!'), 'use_decoys': ('Бросай ловушки!', 'Flares!'), 'aimed': ('Нас взяли на прицел', 'We are locked'), 'dodged': ('Ракета прошла мимо', 'Missile defeated'),
 'splash': ('Самолёт сбит!', 'Enemy down!'), 'rocket_away': ('Ракета пошла', 'Missile away'), 'no_rockets': ('Ракет больше нет', 'No missiles left'), 'no_decoys': ('Ловушек больше нет', 'No flares left'),
 'rearmed': ('Ракеты и ловушки на борту', 'Missiles and flares loaded'),
 'recover': ('Земля! Вывожу!', 'TERRAIN! RECOVERING!'),
 'order': ('Приказ принят', 'Orders received'), 'target_marked': ('Цель отмечена на радаре', 'Target marked on the radar'), 'target_near': ('Подходим к цели', 'Approaching the target'),
 'spotted': ('Нас обнаружили! Истребители!', 'WE ARE SPOTTED! FIGHTERS!'), 'flak': ('Зенитный огонь!', 'Anti-aircraft fire!'), 'target_down': ('Объект уничтожен', 'Target destroyed'),
 'all_down': ('Все цели уничтожены! Уходим!', 'All targets destroyed! Get out!'), 'clear': ('Истребители ушли на базу', 'The fighters returned to base'), 'sky_clear': ('Небо чистое', 'The sky is clear'),
 'cannon': ('Пушка', 'Guns'), 'bombs': ('Бомбы', 'Bombs'), 'no_rounds': ('Снаряды кончились', 'Guns empty'), 'beside': ('Держусь рядом', 'Holding formation'), 'sign': ('Сигнал от напарника', 'Signal from your wingman'), 'clear_home': ('Чисто. Возвращаемся домой', 'All clear. Returning home'),
 'mission_done': ('Задание выполнено. Отличная работа!', 'Mission accomplished. Great work!'), 'mission_failed': ('Задание провалено', 'Mission failed'),
}
for v in VOICE:
    for lang in ('ru', 'en'):
        assert os.path.exists(f'{ROOT}/assets/b2/sounds/voice/{v}_{lang}.ogg'), v
        sounds[f'voice.{v}.{lang}'] = {'sounds': [f'b2:voice/{v}_{lang}']}
for n in REACH: assert os.path.exists(f'{ROOT}/assets/b2/sounds/{n}.ogg'), n
join('assets/b2/sounds.json', sounds)

# ---- items
for name in ('b2', 'jet', 'su57', 'bomb', 'runway_kit', 'opponent', 'order'):
    put(f'assets/b2/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'b2:item/{name}'}})
    put(f'assets/b2/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'b2:item/{name}'}})

# ---- recipes
def shaped(name, rows, key, count, unlock, category='misc'):
    put(f'data/b2/recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': category, 'key': {k: 'minecraft:' + v for k, v in key.items()}, 'pattern': rows, 'result': {'count': count, 'id': f'b2:{name}'}})
    put(f'data/b2/advancement/recipes/{name}.json', {'parent': 'minecraft:recipes/root', 'criteria': {
        'has_material': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'minecraft:' + unlock}]}},
        'has_the_recipe': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': f'b2:{name}'}}},
        'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'b2:{name}']}})
shaped('b2', ['IRI', 'BDB', 'IRI'], dict(I='iron_block', R='redstone_block', B='blast_furnace', D='diamond_block'), 1, 'diamond_block', 'equipment')
shaped('jet', [' G ', 'IFI', 'BRB'], dict(G='glass', I='iron_block', F='diamond', B='blast_furnace', R='redstone_block'), 1, 'diamond', 'equipment')
shaped('su57', [' G ', 'IDI', 'BRB'], dict(G='glass', I='iron_block', D='diamond_block', B='blast_furnace', R='redstone_block'), 1, 'diamond_block', 'equipment')
shaped('bomb', [' I ', 'ITI', ' R '], dict(I='iron_ingot', T='tnt', R='redstone'), 2, 'tnt', 'equipment')
shaped('runway_kit', ['CLC', 'CKC', 'CLC'], dict(C='gray_concrete', L='sea_lantern', K='compass'), 1, 'compass')
shaped('order', ['PRP', 'PMP', 'PPP'], dict(P='paper', R='red_dye', M='map'), 1, 'map')

# ---- the death in a crash: the same on every difficulty, and no armour or potion helps
put('data/b2/damage_type/crash.json', {'message_id': 'b2.crash', 'scaling': 'never', 'exhaustion': 0.0})
for tag in ('bypasses_armor', 'bypasses_effects'): put(f'data/minecraft/tags/damage_type/{tag}.json', {'values': ['b2:crash']})

# ---- texts: key -> (Russian, English)
T = {
 'itemGroup.b2': ('Strike Wing', 'Strike Wing'),
 'item.b2.b2': ('Бомбардировщик B-2', 'B-2 bomber'), 'item.b2.jet': ('Истребитель БК-52', 'BK-52 fighter'), 'entity.b2.jet': ('Истребитель БК-52', 'BK-52 fighter'), 'item.b2.su57': ('Истребитель Су-57', 'Su-57 fighter'), 'entity.b2.su57': ('Истребитель Су-57', 'Su-57 fighter'), 'item.b2.bomb': ('Управляемая авиабомба', 'Guided bomb'), 'item.b2.runway_kit': ('Набор для постройки ВПП', 'Runway kit'),
 'item.b2.opponent': ('Учебный противник', 'Training opponent'), 'item.b2.order': ('Боевой приказ', 'Combat order'), 'entity.b2.fighter': ('Истребитель противника', 'Enemy fighter'), 'entity.b2.rocket': ('Ракета', 'Missile'), 'entity.b2.decoy': ('Ловушка', 'Flare'),
 'entity.b2.b2': ('Бомбардировщик B-2', 'B-2 bomber'), 'entity.b2.bomb': ('Авиабомба', 'Bomb'), 'entity.b2.debris': ('Обломок самолёта', 'Aircraft wreckage'), 'entity.b2.parachute': ('Парашют', 'Parachute'),
 'key.category.b2.aircraft': ('Strike Wing', 'Strike Wing'),
 'key.b2.gear': ('Шасси', 'Landing gear'), 'key.b2.bay': ('Створки бомболюка, у истребителя пушка или бомбы', 'Bomb bay doors, in the fighter guns or bombs'), 'key.b2.lock': ('Захват цели, держать: смотреть на неё', 'Lock target, hold: keep looking at it'), 'key.b2.sight': ('Прицел', 'Targeting camera'),
 'key.b2.rocket': ('Пуск ракеты', 'Fire missile'), 'key.b2.decoys': ('Бросить ловушки', 'Drop flares'),
 'key.b2.look': ('Осмотреться', 'Look around'), 'key.b2.back': ('Посмотреть назад', 'Look back'), 'key.b2.help': ('Подсказка по управлению', 'Controls help'),
 'key.b2.menu': ('Меню мода', 'Settings of the mod'),
 'subtitles.b2.engine': ('Гудят реактивные двигатели', 'Jet engines roar'), 'subtitles.b2.fire': ('Горит самолёт', 'Aircraft burns'), 'subtitles.b2.bomb': ('Падает бомба', 'Bomb falls'),
 'subtitles.b2.rocket': ('Взлетает ракета', 'Missile launches'), 'subtitles.b2.decoys': ('Шипят ловушки', 'Flares hiss'),
 'subtitles.b2.cannon': ('Стреляет пушка', 'Cannon fires'), 'subtitles.b2.boom': ('Самолёт обгоняет звук', 'Sonic boom'),
 'subtitles.b2.siren': ('Воет сирена', 'Siren wails'), 'subtitles.b2.explosion': ('Взрыв', 'Explosion'), 'subtitles.b2.crash': ('Скрежет металла', 'Metal grinds'), 'subtitles.b2.eject': ('Срабатывает катапульта', 'Seat ejects'),
 'subtitles.b2.rounds': ('Снаряды пролетают рядом', 'Rounds fly past'), 'subtitles.b2.hull': ('Попадание в самолёт', 'The aircraft is hit'),
 'b2.message.repair_first': ('Сначала почини самолёт железными слитками', 'Repair the aircraft with iron ingots first'), 'b2.message.bombs_full': ('Бомболюк полон', 'The bomb bay is full'),
 'b2.message.bombs': ('Бомб на борту: %s из %s', 'Bombs aboard: %s of %s'), 'b2.message.intact': ('Самолёт цел', 'The aircraft is intact'), 'b2.message.hull': ('Прочность корпуса: %s%%', 'Hull: %s%%'), 'b2.message.rocket_straight': ('Цели впереди нет: ракета летит прямо', 'No target ahead: the missile flies straight on'), 'b2.message.rocket_far': ('До цели далеко: ракета летит прямо', 'The target is too far: the missile flies straight on'),

 'b2.message.fall': ('Держи %s, чтобы спускаться быстрее', 'Hold %s to come down faster'), 'b2.message.too_low': ('Для бочки низко, поднимись выше', 'Too low for a roll, climb first'),
 'b2.message.wheels_first': ('Хочешь трюки? Сначала убери шасси: %s', 'For stunts raise the landing gear first: %s'),
 'b2.message.no_fight': ('В этого игрока стрелять нельзя', 'You cannot shoot at this player'), 'b2.message.opponent': ('Учебный противник в воздухе', 'Training opponent in the air'), 'b2.message.opponent_name': ('Учебный противник', 'Training opponent'),
 'b2.message.shot_down': ('%s сбивает самолёт: %s', '%s shot down an aircraft: %s'),
 'b2.message.no_room': ('Самолёт не помещается: нужна ровная площадка 55 на 25 блоков', 'No room for the aircraft: it needs a flat area of 55 by 25 blocks'), 'b2.message.no_room_jet': ('Истребитель не помещается: нужна ровная площадка 16 на 22 блока', 'No room for the fighter: it needs a flat area of 16 by 22 blocks'), 'b2.message.open_bay': ('Сначала открой бомболюк: %s', 'Open the bomb bay first: %s'),
 'b2.runway.building': ('Строю полосу…', 'Building the runway…'), 'b2.runway.ready': ('Место подходит, перепад %s. Нажми ещё раз, чтобы построить', 'Good place, height difference %s. Click again to build'),
 'b2.runway.not_loaded': ('Полоса не вся загружена: подожди или увеличь дальность', 'The runway ends are not loaded: wait or raise the distance'),
 'b2.runway.water': ('Здесь слишком много воды', 'Too much water here'), 'b2.runway.uneven': ('Слишком неровно: перепад %s блоков. Поищи место ровнее', 'Too uneven: height difference %s blocks. Look for flatter ground'), 'b2.runway.done': ('Полоса построена', 'The runway is ready'),
 'b2.hud.north': ('С', 'N'), 'b2.hud.side0': ('С', 'N'), 'b2.hud.side1': ('В', 'E'), 'b2.hud.side2': ('Ю', 'S'), 'b2.hud.side3': ('З', 'W'),
 'b2.hud.metres': ('%s м', '%s m'), 'b2.hud.kilometres': ('%s км', '%s km'), 'b2.hud.beside': ('держусь рядом', 'in formation'), 'b2.hud.seconds': ('%s с', '%s s'), 'b2.hud.kmh': ('км/ч', 'km/h'), 'b2.hud.above': ('до земли %s', 'above ground %s'),
 'b2.hud.sight': ('Прицел ×%s', 'Sight ×%s'), 'b2.hud.lock_hint': ('Наведи крест на цель и нажми %s', 'Point the cross at the target and press %s'), 'b2.hud.bay_hint': ('Открой бомболюк: %s', 'Open the bomb bay: %s'),
 'b2.hud.drop': ('СБРОС', 'RELEASE'), 'b2.hud.hold': ('Цель захвачена, подлетай ближе', 'Target locked, fly closer'),
 'b2.hud.gear': ('шасси', 'gear'), 'b2.hud.bay': ('створки', 'bay'), 'b2.hud.bombs': ('бомбы', 'bombs'), 'b2.hud.broken': ('сломано', 'broken'), 'b2.hud.moving': ('движется', 'moving'),
 'b2.hud.rockets': ('ракеты', 'missiles'), 'b2.hud.decoys': ('ловушки', 'flares'), 'b2.hud.fire_far': ('Пуск: %s, %s с', 'Fire: %s, %s s'), 'b2.hud.fire': ('Пуск: %s', 'Fire: %s'),
 'b2.hud.rounds': ('пушка', 'cannon'), 'b2.hud.mach': ('М %s', 'M %s'),
 'b2.hud.down': ('выпущено', 'down'), 'b2.hud.open': ('открыты', 'open'),
 'b2.hud.runway': ('Полоса %s   %s', 'Runway %s   %s'), 'b2.hud.flat': ('Площадка ровная, можно садиться', 'Flat ground, clear to land'), 'b2.hud.rough': ('Здесь не садись: перепад %s', 'Do not land here: uneven by %s'),
 'b2.hud.terrain': ('мир впереди ещё загружается', 'terrain ahead is still loading'), 'b2.hud.start': ('Держи %s: разгон', 'Hold %s to speed up'), 'b2.hud.rear': ('хвостовая камера', 'tail camera'), 'b2.hud.rotate': ('ПОДНИМАЙ НОС', 'ROTATE'),
 'b2.help.key.steer': ('мышь', 'mouse'), 'b2.help.key.wheel': ('колесо', 'wheel'), 'b2.help.slow': ('тормозить', 'slow down'), 'b2.help.thrust': ('разгон, отпустишь: скорость держится', 'speed up, let go: the speed stays'), 'b2.help.pull': ('нос вверх: свеча, петля', 'nose up: climb, loop'), 'b2.help.steer': ('куда лететь', 'where to fly'), 'b2.help.roll': ('крен, держать: бочка', 'bank, hold: roll'),
 'b2.help.brake': ('тормоз', 'brake'), 'b2.help.cobra': ('тормоз, с %s + %s кобра', 'brake, with %s + %s cobra'), 'b2.help.gear': ('шасси', 'landing gear'), 'b2.help.bay': ('створки бомболюка', 'bomb bay doors'), 'b2.help.drop': ('сбросить бомбу', 'drop a bomb'), 'b2.help.mode': ('пушка или бомбы', 'guns or bombs'), 'b2.help.cannon': ('стрелять, сбросить бомбу', 'fire, drop a bomb'),
 'b2.help.sight': ('прицел: обзор, зум, выкл', 'sight: wide, zoom, off'), 'b2.help.lock': ('цель, держать: смотреть на неё', 'target, hold: keep looking at it'), 'b2.help.look': ('держать: осмотреться', 'hold: look around'), 'b2.help.behind': ('держать: посмотреть назад', 'hold: look back'), 'b2.help.wheel': ('обзор шире или ближе', 'wider or closer view'),
 'b2.figure.roll': ('Бочка', 'Barrel roll'), 'b2.figure.rolls': ('Бочка ×%s', 'Barrel roll ×%s'), 'b2.figure.loop': ('Мёртвая петля', 'Loop'), 'b2.figure.climb': ('Свеча вверх', 'Vertical climb'),
 'b2.figure.circle': ('Крутой вираж', 'Full circle'), 'b2.figure.dive': ('Пике', 'Dive'), 'b2.figure.inverted': ('Полёт вверх ногами', 'Inverted flight'), 'b2.figure.knife': ('Полёт на ребре', 'Knife edge'), 'b2.figure.wings': ('Качаю крыльями', 'Rocking the wings'), 'b2.figure.nose': ('Качаю носом', 'Nodding'), 'b2.figure.cobra': ('Кобра', 'Cobra'),
 'b2.sign.wings': ('%s качает крыльями', '%s rocks the wings'), 'b2.sign.nose': ('%s качает носом', '%s nods with the nose'), 'b2.sign.wheels': ('%s выпускает шасси', '%s lowers the landing gear'),
 'b2.hud.back': ('Двинь мышью, и самолёт выровняется', 'Move the mouse to level out'),
 'b2.help.rocket': ('ракета: в цель или прямо', 'missile: at the target or straight on'), 'b2.help.decoys': ('бросить ловушки', 'drop flares'),
 'b2.help.camera': ('вид из кабины / снаружи', 'cockpit / outside view'), 'b2.help.eject': ('держать: катапульта', 'hold: eject'), 'b2.help.menu': ('настройки мода', 'settings of the mod'), 'b2.help.help': ('скрыть подсказку', 'hide this help'),
 'b2.settings.title': ('Strike Wing', 'Strike Wing'), 'b2.settings.open': ('Strike Wing...', 'Strike Wing...'),
 'b2.settings.distance': ('Дальность самолётов и ракет: %s км', 'Aircraft and missiles: %s km'), 'b2.settings.half': ('%s,5', '%s.5'),
 'b2.settings.distance.note': ('Так далеко видны и летают самолёты и ракеты, даже если земля под ними не загружена.', 'Aircraft and missiles are seen and keep flying up to this distance, even where the land is not loaded.'),
 'b2.settings.film': ('Кино в сценах', 'Film look'), 'b2.settings.blood': ('Кровь', 'Blood'), 'b2.settings.breath': ('Дыхание', 'Breath'),
 'b2.settings.state': ('%s FPS. Видно в воздухе: %s', '%s FPS. In the air: %s'),
 'b2.settings.own': ('Твой самолёт: %s, %s м на %s', 'Your aircraft: %s, %s m to the %s'),
 'b2.side0': ('север', 'north'), 'b2.side1': ('северо-восток', 'north-east'), 'b2.side2': ('восток', 'east'), 'b2.side3': ('юго-восток', 'south-east'),
 'b2.side4': ('юг', 'south'), 'b2.side5': ('юго-запад', 'south-west'), 'b2.side6': ('запад', 'west'), 'b2.side7': ('северо-запад', 'north-west'),
 'b2.order.title': ('Боевой приказ', 'Combat order'), 'b2.order.stamp': ('СЕКРЕТНО', 'SECRET'),
 'b2.order.text': ('Уничтожь цели, оторвись от истребителей и сядь дома. B-2 и Су-57 с закрытыми отсеками заметят позже. Истребители возвращаются на базу за ракетами: их склад в ангаре.', 'Destroy the targets, shake off the fighters and land at home. A B-2 or Su-57 with its bays shut is noticed later. The fighters return to base for missiles: they keep them in the hangar.'),
 'b2.order.choose': ('Сложность:', 'Difficulty:'), 'b2.order.sign': ('Подписать и лететь', 'Sign and fly'), 'b2.order.cancel': ('Отменить', 'Cancel'), 'b2.order.hand_in': ('Сдать приказ', 'Hand in'),
 'b2.order.level0': ('3 цели и 1 истребитель. Зениток нет.', '3 targets and 1 fighter. No guns.'), 'b2.order.level1': ('5 целей, 2 истребителя, 2 зенитки.', '5 targets, 2 fighters, 2 guns.'),
 'b2.order.level2': ('6 целей, 4 истребителя, 4 зенитки. Лучше лететь вдвоём.', '6 targets, 4 fighters, 4 guns. Better with a friend.'),
 'b2.order.running': ('Задание идёт. Цели:', 'The mission is on. Targets:'), 'b2.order.hand_in_hint': ('Сдай приказ, когда самолёт стоит дома, и задание засчитают и без остальных целей.', 'Hand it in while the aircraft stands at home, and the mission counts without the other targets.'),
 'b2.mission.level0': ('Лёгкое', 'Easy'), 'b2.mission.level1': ('Обычное', 'Normal'), 'b2.mission.level2': ('Сложное', 'Hard'),
 'b2.mission.title': ('ЗАДАНИЕ: %s', 'MISSION: %s'), 'b2.mission.planning': ('Разведка ищет базу…', 'Scouts look for the base…'), 'b2.mission.board': ('Садись в самолёт и взлетай', 'Board the aircraft and take off'),
 'b2.mission.approach': ('Лети к базе: %s м', 'Fly to the base: %s m'), 'b2.mission.strike': ('Уничтожь цели!', 'Destroy the targets!'), 'b2.mission.come_back': ('Цели ещё стоят, база: %s м', 'Targets left, base: %s m'),
 'b2.mission.escape': ('Уходи! Отстанут через %s м', 'Get away! Safe in %s m'), 'b2.mission.return': ('Садись дома: %s м', 'Land at home: %s m'), 'b2.mission.fighters': ('В погоне %s, сбито %s из %s', 'Chasing %s, down %s of %s'), 'b2.mission.guards': ('Ждут у базы %s, сбито %s из %s', 'At the base %s, down %s of %s'),
 'b2.mission.no_supplies': ('Ангар уничтожен: новых ракет у истребителей не будет', 'The hangar is gone: the fighters get no new missiles'),
 'b2.mission.base': ('БАЗА', 'BASE'), 'b2.mission.home': ('ДОМ', 'HOME'), 'b2.mission.won': ('ЗАДАНИЕ ВЫПОЛНЕНО', 'MISSION ACCOMPLISHED'), 'b2.mission.lost': ('ЗАДАНИЕ ПРОВАЛЕНО', 'MISSION FAILED'),
 'b2.mission.result.targets': ('Целей уничтожено: %s из %s', 'Targets destroyed: %s of %s'), 'b2.mission.result.fighters': ('Истребителей сбито: %s из %s', 'Fighters shot down: %s of %s'), 'b2.mission.result.hull': ('Самолёт цел на %s%%', 'Aircraft intact: %s%%'),
 'b2.mission.result.lost': ('Самолёт потерян', 'The aircraft is lost'), 'b2.mission.result.time': ('Время: %s', 'Time: %s'),
 'b2.mission.ready': ('База противника найдена, до неё %s м. Летите!', 'The enemy base has been found, %s m away. Go!'), 'b2.mission.no_place': ('Рядом нет ровного места для базы. Попробуй из другой точки', 'No level place for a base nearby. Try from somewhere else'),
 'b2.mission.no_sky': ('Приказ действует только под открытым небом', 'The order only works under an open sky'), 'b2.mission.joined': ('%s присоединяется к заданию', '%s joins the mission'), 'b2.mission.goes_on': ('Задание продолжается', 'The mission goes on'), 'b2.mission.not_home': ('Сначала посади дома самолёт, который был на задании', 'First land the aircraft of this mission at home'), 'b2.mission.cancelled': ('Задание отменено', 'Mission cancelled'),
 'b2.mission.target_down': ('Уничтожено: %s (%s из %s)', 'Destroyed: %s (%s of %s)'),
 'b2.target.tank': ('Топливный бак', 'Fuel tank'), 'b2.target.radar': ('Радар', 'Radar'), 'b2.target.depot': ('Склад боеприпасов', 'Ammunition depot'), 'b2.target.hangar': ('Ангар', 'Hangar'), 'b2.target.staff': ('Штаб', 'Headquarters'), 'b2.target.gun': ('Зенитка', 'Gun'),
 **{'death.attack.b2.crash' + end: ('%1$s разбился на самолёте', '%1$s died in a plane crash') for end in ('', '.player', '.item')},
 'b2.voice.hit.count': ('Цель поражена: %s', 'Targets destroyed: %s'), 'b2.voice.repaired.count': ('Ремонт завершён', 'Repair complete'),
}
for v, (ru, en) in VOICE.items(): T['b2.voice.' + v] = (ru, en)
join('assets/b2/lang/ru_ru.json', {k: v[0] for k, v in T.items()})
join('assets/b2/lang/en_us.json', {k: v[1] for k, v in T.items()})
print(len(T), 'texts,', len(sounds), 'sounds')
