# Strike Wing

[На русском](README.ru.md)

A mod for Minecraft 1.21.11 (Fabric) with aircraft you can fly: the B-2 bomber and two fighters, the BK-52 and the Su-57. Take off, drop bombs, fight other aircraft, fly missions and land again. Or play the story, which begins with a flying lesson and ends in a war.

| | |
| --- | --- |
| ![The bomber above a forest](docs/flight.jpg) | ![The Su-57 in the mountains](docs/mountains.jpg) |
| ![The Su-57 fighter](docs/su57.jpg) | ![The Su-57 doing the cobra](docs/cobra.jpg) |
| ![The BK-52 fighter](docs/fighter.jpg) | ![The cockpit of the BK-52](docs/fighter_cockpit.jpg) |
| ![The cockpit of the B-2](docs/cockpit.jpg) | ![The cockpit of the Su-57](docs/su57_cockpit.jpg) |
| ![Looking back from the cockpit](docs/back.jpg) | ![The sight and a locked target](docs/sight.jpg) |
| ![A duel with cannons](docs/duel.jpg) | ![Flares against missiles](docs/flares.jpg) |
| ![The enemy base](docs/base.jpg) | ![A hit on a fuel tank](docs/strike.jpg) |
| ![Two missiles launched](docs/rockets.jpg) | ![A crash](docs/crash.jpg) |
| ![Landing with the brake parachute](docs/parachute.jpg) | ![A turn](docs/turn.jpg) |

## What the mod can do

- **Story.** Two invented countries on both shores of a strait, a peace treaty and a mark on the radar that nobody wants to have seen. With cutscenes, people who speak, decisions and a lesson that teaches you to fly. See [The story](#the-story).
- **Free flight.** The strait of the story without the story: choose the aircraft, the time of day, the weather and the enemies, and take off. See [Free flight](#free-flight).
- **Flight.** Thrust, lift, stalls, banking in turns, landing gear with shock absorbers. The aircraft flies where the player looks.
- **Fighters.** The BK-52 and the Su-57 have a cannon, missiles and bombs, cockpits of their own and a brake parachute. The Su-57 hides its weapons in bays and can do the cobra.
- **Stunts.** Barrel roll, loop, vertical climb, knife-edge and inverted flight. There are no special keys, just throttle, nose up and bank. The wings leave a white trail.
- **Runway.** A building kit checks the place, levels the ground and builds a runway of 240 by 25 blocks with markings and lights.
- **Bombs and sight.** 16 bombs, a camera with zoom, target lock and a mark that shows where a bomb will fall.
- **Air combat.** Missiles you can fire at any moment and at targets up to two kilometres away, a cannon with an aiming mark, flares, a missile warning and a training opponent.
- **Missions.** An enemy base with a hangar, fuel tanks, a radar and anti-aircraft guns, seen from kilometres away. Bomb it, shake off the fighters and come home. When you return for a second pass, the fighters are in the air again too. You can close the world in the middle of a mission and go on later.
- **Damage.** The hull, the engines and the wings each take damage. A wrecked aircraft smokes, burns, loses control and explodes.
- **Cockpit.** A wide view, a look over the shoulder and a view that follows the target. Thin instruments on the screen, a radar that shows the terrain, sees aircraft two kilometres away or further and leads you back to your runway and your own aircraft, help with landing, and a voice that warns of danger. In English and Russian.
- **Distance.** Aircraft and missiles are seen and keep flying up to 8 kilometres away, far beyond the loaded land. You choose how far, in the menu of the mod.
- **Effects.** Smoke, fire, trails behind the aircraft and dust from the ground.
- **Sound.** An aircraft that flies past is heard as in real life: first the whine of its engines, then the roar that comes after it and drops in pitch, and far away only a low rumble. Rounds crack when they pass close to your head and thud into the ground. Everything that is far away is heard later than it is seen.
- **Crew.** The bomber has two seats, the fighters have one. All of them have ejection seats and parachutes. Whoever does not get out in time dies with the aircraft.

## Installation

1. Download `strike-wing-2.3.0.jar` from the [Releases](../../releases) page and put it into the `mods` folder of your game version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11 into the same folder.
3. Fabric Loader has to be version 0.17.3 or newer.

To play together, both players need the mod and Fabric API, and so does a dedicated server. Everybody needs the same version of the mod.

Up to version 1.6.1 the mod was called B-2 Bomber. Worlds, keys and commands have stayed the same, and the old `b2-bomber` file in the `mods` folder can be deleted.

## The story

"The Third Mark" is about Norvel in the north, Meridan in the south and the Grey Strait between them. After eight years of quarrel both are about to sign a peace treaty. You are a pilot with the call sign Quiet, because you say about two words a week, and tomorrow night you escort the aircraft of the delegation. Your sister is on board.

Press **Strike Wing: story** on the title screen. The story has a world of its own, so nothing happens to your other worlds, and it goes on where you stopped. This version holds the prologue and the first battle, about an hour:

1. **The last day of peace.** A flying lesson with your friend Marek: take-off, steering, stunts, signals with the wings, the radar, cannon, missile, bombs, flares and landing. If you know all that already, choose the short lesson. In the evening everybody meets in the canteen.
2. **Eleven seconds.** A night flight in a thunderstorm beside the aircraft of the delegation.
3. **Air raid.** Bombers from the south, a runway full of craters, the first losses, and a recording that somebody wants to have.

The war is shown as in a war film: people are wounded, people die, and there is blood. The blood can be switched off in the settings of the mod (`F10`), and so can the film look of the scenes.

| | |
| --- | --- |
| ![The morning in the hangar](docs/story_hangar.jpg) | ![A talk at the window](docs/story_canteen.jpg) |
| ![The photo of all of them](docs/story_photo.jpg) | ![On the terrace at sunset](docs/story_ida.jpg) |
| ![Rings over the bay](docs/story_rings.jpg) | ![Before the night flight](docs/story_brief.jpg) |
| ![Take-off in the thunderstorm](docs/story_night.jpg) | ![Air raid](docs/story_raid.jpg) |

**What you say and do counts.** People remember it, and later parts of the story will build on it. Answer with the keys `1` to `3`, or with the mouse wheel and a click. Some questions have a time limit, and then silence is an answer too. The prologue has an ending that most players will not find.

**When something goes wrong**, the story goes back to the last mark, and a place at which you fail several times becomes a little easier. You can also go back yourself: `Esc`, "From the last mark". The button "Scenes" beside it, which is in the menu of the story too, takes you to any part that you have reached before. Hold `Space` to skip a scene.

**The photo** of the last evening is a real one: the game takes it in the scene itself, with your own skin in it, and keeps it in `config/b2_photo.png`.

**Your own face** plays as well. The mod looks for the eyes in your skin, and in a scene they blink, look around, widen with fear and fill with tears, and the brows move. Where it cannot find any eyes, for example behind a helmet, your face stays as you have painted it. You never say a word, but your breath is heard: it gets faster when you run, trembles with fear, and under the mask of a fighter it follows tight turns and missiles. It can be switched off in the settings of the mod.

**Together.** Open the world to the network in the `Esc` menu, and a friend can join and fly beside you. Whoever opened the world makes the decisions, and the others see their own choice beside the answers. A friend who has fallen behind comes back with "Back to your friend" in the `Esc` menu.

**Voices.** Everybody speaks Russian, with subtitles in Russian or English. The voices were designed and recorded with ElevenLabs and belong to no real person. Their volume is the slider "Narrator/Voice" in the sound options. The sounds of the places, such as the canteen, the hangar or the sea, are on the slider "Ambient/Environment".

The map of the strait is about 14 by 7 kilometres and always the same: two shores, eight islands, three towns, the airbase and the port. Without other mods you see all of it, from the first ring to the mountains on the horizon.

## Free flight

Press **Strike Wing: story** on the title screen and then **Free flight**. It has a world of its own with the whole strait, so nothing happens to the story.

| Line | What you can choose |
| --- | --- |
| Aircraft | BK-52, Su-57 or B-2 |
| Time | morning, noon, sunset or night |
| Weather | clear, rain or thunderstorm |
| Start | on the runway, in the air or at the hangar |
| Enemy | nobody, one fighter or three fighters |

A click or the mouse wheel changes a line, and "Take off" starts the flight. Later `Esc` has the buttons "Take off again" and "Change".

In the air a missile and a few flares come back every twenty seconds, and bombs when there are none left. At the base the ground crew repairs and loads everything while the aircraft stands still. Shoot down all enemies, and others come about half a minute later. Two friends fly their rounds low over the base: stand on the apron and listen to them. A friend of yours can join over the network here as well.

## First flight

1. Creative mode, the "Strike Wing" tab. Or the commands `/give @s b2:runway_kit` and `/give @s b2:b2`.
2. Find a level place. Stand in the middle of the future runway, look in the direction it should run and use the kit on the ground. The mod checks how uneven the place is and shows the outline. A second click builds the runway.
3. Stand at the beginning of the runway, look along it and place the aircraft. It lines itself up.
4. Right-click the aircraft with an empty hand.
5. Hold `W`. When "ROTATE" appears, look slightly above the horizon. After take-off, raise the landing gear: `G`.

You can do without a runway. A level area of 55 by 25 blocks is enough to place the aircraft, but the take-off run is about 150 blocks long. A fighter needs 16 by 22 blocks and a run of 130 blocks.

## Controls

| Key | Action |
| --- | --- |
| Mouse | where to fly, even straight up |
| `W` | speed up; let go, and the aircraft flies on at this speed |
| `S` | slow down |
| `W` and `S` together | nose up: vertical climb, loop |
| `A` / `D` | bank: tap to lean a little, hold for a barrel roll, press in turn to rock the wings; steer on the ground |
| `Space` | brake as well; in the Su-57, together with nose up, the cobra |
| `G` | landing gear |
| `B` | bomb bay doors; in a fighter, switch between cannon and bombs |
| `V` | sight: wide, zoom, off |
| `X` | lock the target under the cross; without the sight, the next target on the radar, aircraft first. In a mission with the doors open, or with the bombs chosen in a fighter, the targets of the base one after another. Hold: keep looking at the locked target |
| Left mouse button | drop a bomb; in a fighter, also fire the cannon |
| `R` | missile: at the locked target, or straight ahead without one |
| `C` | flares |
| `Left Alt` | hold: look around without changing course |
| Mouse wheel | turn: wider or closer view; press and hold: look back |
| `F5` | outside view |
| `Shift` | on the ground, get out; in the air, hold for half a second to eject; under the parachute, hold to come down faster |
| `H` | help on the screen |
| `1` to `3`, `Space` | in the story: answers; hold to skip a scene |
| `F10` | menu of the mod: how far you see aircraft and missiles, and where your own aircraft stands |

You can change the keys in the options of the game, under "Strike Wing". In an aircraft they come first: if another mod uses the same key, it has to wait until you get out.

## Speed

Hold `W` to speed up. Let go, and the aircraft flies on at the same speed and gives away the excess little by little. After about a minute it settles at a calm speed: 260 km/h for a fighter, 165 for the bomber. It does not drop below that by itself. In a climb the engines add thrust, and what you gain in a dive stays with you.

`S` and `Space` slow you down while you hold them. Let go at the speed you want, and the aircraft keeps it. You cannot brake so hard that you fall: slightly above that limit the engines come on by themselves.

With the landing gear down, the aircraft slows to its approach speed by itself.

## Fast flight and chunks

The game loads chunks in a circle around the player, just as many beside and behind as ahead, and at 260 km/h they come too late. So from about 140 km/h, and near the ground at any speed, the land on the course of the aircraft is loaded first. The faster you fly, the further ahead this strip reaches, and it turns together with the aircraft. When a computer cannot make the chunks fast enough, the mod gives up the next two or three hundred metres, and further ahead the land is in place again before you arrive. Chunks beside and behind you follow after the strip. On foot everything works as usual.

Where the land has not arrived yet, the aircraft flies on without slowing down, and so do missiles, bombs and other aircraft. How high the ground is there is known in advance from the formulas of the world, so the height above the ground and the warnings stay right. Only when you fly low towards such a place does the aircraft slow down until it can see where it is going.

If chunks are still late, set the simulation distance to 5 and the render distance to 8–12 in the video settings. A simulation distance of 32 means more than 4000 chunks around you.

## How far you see aircraft

The game shows entities only above the loaded land, which is about 190 metres with a render distance of 12. A fighter crosses that in three seconds. Aircraft, missiles, bombs, flares and explosions are therefore seen much further, with or without land below them, and they really fly there: far away a missile can hit, an aircraft can burn and fall, and a bomb leaves a crater.

Press `F10` and choose the distance, from half a kilometre to eight. The usual one is 4 km. In the options of the game there is a button for the same menu. Everybody has their own setting, also when you play together. It is kept in `config/strike-wing.json`.

It loads no more land than before. From afar an aircraft is drawn with a simpler model, and a very distant one slightly larger than it is, so that it does not get lost between the pixels. The haze hides it less than the land. An aircraft that stands somewhere is seen from afar too, and only the one chunk below it stays loaded for that. The mod notices an aircraft when you are near it, so those that you left standing before version 1.8.0 have to be visited once.

The enemy base is seen from afar as well. Its buildings are drawn in simple shapes until the real ones are there, with lamps at night, and a building that has been hit lies in ruins there too. If you also have [Backdrop](https://github.com/boyutov/backdrop), which draws the land beyond the loaded chunks, it draws the ground level where the base stands. Neither mod needs the other.

## View

- **From the cockpit** you see more than usual in the game. The mouse wheel makes the view even wider or brings it closer.
- **Behind you.** Press the wheel and hold it: the pilot turns to look over the shoulder, and you can look around with the mouse. The head turns to the side where the locked target is, or where the aircraft is turning. The B-2 has no windows at the back, so a camera on the tail takes over.
- **After a target.** Lock an aircraft (`X`) and hold `X`: your eyes follow it wherever it flies, while you steer as usual.
- **Around you.** With `Alt` the head follows the mouse. The pilot leans to the side to look down and peers round the seat.
- **From outside** all of this works as well, and the wheel moves the camera away or closer.

## The BK-52 fighter

A single-seat fighter. It is faster than the bomber, withstands 7 g and turns at once to where you look, even steeply up or down. The aircraft is fictional and does not copy any real one.

Take it from the creative tab or with `/give @s b2:jet`, place it at the beginning of the runway and get in, just like the bomber. The keys are the same except for two: `B` switches between cannon and bombs, and the left button fires or drops a bomb, depending on what is selected.

**Cannon.** There are 150 rounds on board. Lock an aircraft (`X`) and come closer than 300 metres: a yellow circle appears. It shows where to aim so that the round and the aircraft meet. Put the crosshair on the circle and hold the left button. When the circle is red, you are hitting. The cannon works against targets on the ground too: a tank or a radar takes one or two passes.

**Missiles and bombs.** 6 missiles, 4 bombs and 8 salvos of flares. They work as in the bomber, only without bay doors.

**Diving.** If you forget about the ground, the aircraft pulls out of the dive just above the trees. When you fly stunts with the keys, watch the height yourself.

**Landing.** Come in at 150–160 km/h and hold `Space` after touching down: the brake parachute opens. In the air, `Space` raises the airbrake on the back.

**Together.** One player flies the B-2 to bomb, the other covers it in a fighter.

## The Su-57 fighter

Built from the measurements and photos of the real aircraft: digital camouflage, a wide flat body, tail fins that turn as a whole, a cockpit with two large screens. It has no national insignia, only the number 57.

Take it from the creative tab or with `/give @s b2:su57`. The keys and the load are the same as in the BK-52. These are the differences:

**Bays.** Nothing hangs outside. Four bombs and four missiles lie in two bays under the body, and one more missile is hidden under each wing. The doors open by themselves: for the bombs when you switch to them, for the missiles for a second at launch.

**Stealth.** With the bays closed and the landing gear up, the base notices it at about 230 metres. It sees the BK-52 at 340.

**Agility.** The nozzles turn together with the control surfaces, so it turns more tightly and withstands 8 g.

**Cobra.** Raise the landing gear, pull the nose up (`W` and `S` together, or sharply with the mouse) and hold `Space` right away. The aircraft stands almost upright but flies on straight ahead, loses more than half of its speed in two seconds and lowers the nose by itself. A friend on your tail shoots past, and an enemy fighter breaks off so as not to collide. Let go of `Space` earlier, and it levels out earlier. You need at least 40 blocks above the ground and more than 140 km/h.

## Stunts

Raise the landing gear, and the aircraft obeys without limits:

| What to do | What you get |
| --- | --- |
| `W` and nose up (mouse, or together with `S`) until vertical | a climb straight up |
| keep pulling the nose over the top | a loop |
| stop at the top, upside down | the aircraft rolls upright by itself and flies back |
| hold `A` or `D` | a barrel roll, as many turns as you like |
| let go earlier | the aircraft stays in this bank and turns gently to that side |
| let go at about a quarter of a turn | knife-edge flight |
| let go at about half a turn | inverted flight |
| hold `W` and `S` in knife-edge flight | a tight turn |

The bank builds up smoothly: the aircraft turns slowly at first, and the longer you hold the key, the faster it gets. A short tap leans it by just a few degrees, and the other key brings it back just as gently.

A roll needs about 40 blocks above the ground. Lower than that, or with the landing gear down, `A` and `D` only bank the aircraft: let go, and it levels out and flies in the direction it has turned to.

Move the mouse, and the aircraft levels out by itself. If the ground is too close, it leaves the stunt by itself too. Without thrust a vertical climb ends in a fall: the nose drops, the aircraft picks up speed and levels out.

A real B-2 cannot fly like this, so during stunts the engines and the wing work harder than usual.

## Flying side by side

Come up beside a friend at about the same height and speed and let go of `W`. Your aircraft adjusts to theirs and keeps its place. "In formation" appears under the speed, and all you have to do is hold the course. The one who lets go of `W` first adjusts, the other stays the leader and flies as they like. This is handy for flying wing to wing or for escorting the bomber. You can also stay behind a locked aircraft (`X`), up to about 220 metres. `W`, `S` or `Space` put the speed back into your hands.

## Signals

Pilots give signs with the aircraft itself. There are no keys for this:

| What to do | Signal |
| --- | --- |
| quickly `A`, `D`, `A` | rock the wings: attention |
| mouse up, down, up | nod with the nose |
| `G` in the air | lower the landing gear: we are landing |
| let go of `W` beside another aircraft | fly in formation |

A friend within 700 metres sees on the screen who did what. When an enemy fighter is near or a missile is on its way, no signals are sent: that is just dodging.

## Radar

The circle at the bottom left. Up to the second ring, 250 metres in the bomber and 350 in a fighter, it shows the ground, animals, enemies and targets to scale. Between this ring and the edge the distances are squeezed together, up to two kilometres, or up to the distance from the menu if that is more. Only aircraft in the air can be seen there: the further away, the smaller the mark and the closer it is to the edge. Red marks are enemies, yellow ones are friends and the training opponent.

Your runways and your own standing aircraft are always there, however far away they are: the aircraft are green, and beside the nearest one you read the distance. On foot, the menu of the mod (`F10`) tells you how far away your nearest aircraft stands and in which direction. The thin amber ring is the reach of the missiles.

Chat messages appear above the radar in the same thin letters. Older ones can be read as usual, with `T`.

## Bombs and sight

Open the doors (`B`), switch on the sight (`V`), put the cross on the target and press `X`. When "RELEASE" lights up, drop. The bomb steers itself to the locked target. Without a lock it falls where the yellow circle is on the screen. In the sight the mouse wheel changes the zoom. In a fighter you switch to bombs instead of opening the doors.

While the sight is on, the aircraft holds its course and height by itself.

## Air combat

**Attack.** You can fire a missile at any moment, even while standing on the runway: `R`. If the locked target (`X`) is ahead, the missile follows it. Without a lock it picks an enemy aircraft near the crosshair by itself, and if there is none, it flies straight on. It is best to fire at an aircraft when the frame has turned red and "Fire" appears: it is less than 280 metres away then, and hard for it to escape. Two or three hits usually bring an aircraft down.

**From afar.** A missile reaches aircraft and buildings of the enemy base up to two kilometres away. When such a target is locked and ahead, an amber line under the frame shows the key and how many seconds the missile will fly, 14 at most. On a long way it flies over the hills. An aircraft has time to dodge, so about one missile in three hits. A building stays where it is.

**Missile at the ground.** Lock a target on the ground, a mob or a spot under the cross of the sight, and the missile flies there. The explosion is weaker than that of a bomb.

**Defence.** When a missile is after you, the voice says "Missile! Break!", the edges of the screen turn red, and an arrow shows where it is coming from. A loop or a tight turn helps most: roll onto the side (`A` or `D`) and hold `W` and `S`. A barrel roll saves you about every other time, an ordinary turn less often, and at low speed hardly ever. When the missile is closer than 150 metres, drop flares: `C`. Dodging and flares together work best.

**Supplies.** The B-2 has 4 missiles and 8 salvos of flares, the fighters have 6 missiles, 8 salvos and 150 rounds. All of this refills by itself while the aircraft stands on the runway.

**Practice without a friend.** Take the "Training opponent" from the creative tab (or `/give @s b2:opponent`) and right-click. An aircraft appears in the air ahead of you. It shoots, dodges, flies stunts and drops flares. From the bomber you call a bomber, from a fighter or beside one an enemy fighter.

If fighting between players is switched off on the server, or you are in the same team, your missiles do not harm each other.

## Missions

Take the "Combat order" from the creative tab (or `/give @s b2:order`), right-click, choose the difficulty and sign it. The mod finds a level place one or two kilometres away and builds an enemy base there. It stays away from places where somebody has lived or built.

| Difficulty | Targets | Fighters | Guns |
| --- | --- | --- | --- |
| Easy | 3 | 1 | none |
| Normal | 5 | 2 | 2 |
| Hard | 6 | 4 | 4 |

1. **Approach.** Take off and fly to the "BASE" mark. Keep the doors closed and the landing gear up: then the bomber is noticed at about 185 metres and the Su-57 at 230, otherwise both at 340. The BK-52 is always seen at 340. Low above the ground, all of them are noticed even later.
2. **Strike.** Open the doors (`B`) and press `X`: the aircraft locks the nearest target ahead, and the next press moves on to another. When the red frame lights up, drop a bomb. One is enough for a tank, the radar and the depot, the hangar and the headquarters take two. Missiles will do as well, from up to two kilometres away: one for a tank, the radar or a gun, two for the depot, three for the hangar or the headquarters. From a fighter you can also use the cannon on the targets.
3. **Alarm.** The siren wails, the fighters take off from the runway or come back from patrol, and the guns open fire. You can bomb the guns and the parked fighters too, and nobody takes off from a runway with a crater in it.
4. **Escape.** The fighters give up a kilometre away from their base, near your home, or when they run out of missiles. Or shoot them down: one missile is enough for each.
5. **Landing.** Land where you took off. In the end you get up to five stars: for coming back, for half of the targets, for all of the targets, for an aircraft that is at least 70 % intact, and for all fighters shot down. The fighters that are left fly away.

**Second pass.** Not enough bombs? Land at home: during a mission the bombs load by themselves, and you can fly again. But in the meantime the fighters return to their base too, land on the runway, take new missiles and wait for you. While you circle above the base, they hardly have time to reload. The missiles are kept in the hangar: destroy it, and there will be no new ones. A fighter that has been shot down is not replaced. After the first alarm the base notices aircraft earlier, as long as the radar stands.

To finish early, open the order next to the aircraft that stands at home and press "Hand in".

**Together.** A friend takes part if they stood nearby when you signed, if they fly beside you, or if they sign an order of their own while your mission is on.

The base and the craters stay in the world, and every new mission builds a base in a different place. In survival mode, success brings experience and bombs.

**Later.** You can close the world in the middle of a mission. When you open it again, the mission goes on: what was destroyed stays destroyed, and the fighters are where they were. For the first ten seconds nobody shoots at you. On a server it waits as soon as nobody of the crew has been there for two minutes.

## Landing

Lower the landing gear (`G`) and come in at 120–130 km/h, in a fighter at 150–160. There are two lines at the bottom of the screen: bring them together in the middle. The lights below them show the height: two white and two red means right, all white is too high, all red is too low. With the gear down, the aircraft slows to the right speed by itself and keeps it. If you are in a hurry, brake with `S`. Just above the ground hold `Space`: it cuts the thrust, and after touching down it brakes. Keep the nose slightly above the horizon.

You can land without a runway too: with the gear down, the screen shows whether the ground ahead is level.

## Damage and repairs

A damaged engine smokes and gets weaker, then it burns. When the hull is wrecked, the aircraft loses control, spirals down and explodes together with its fuel and the remaining bombs. A rough landing breaks the landing gear.

If the aircraft cannot be saved, hold `Shift` to eject. The parachute opens by itself and carries you where you look. Hold `Shift` under it too: the canopy folds up, and you come down almost five times faster. Right above the ground it opens again, so there is no impact.

Whoever is still inside when the aircraft explodes dies on every difficulty, even on Peaceful. Their things do not burn: go back to the crash site and pick them up. In creative mode the crew stays alive.

If your bed stands near the runway, you may come back right beside your wreck. For the first five seconds its explosions and its fire do you no harm.

Repairs on the ground: an iron ingot gives +4 %, an iron block +30 %. To load bombs, click the aircraft with them. An intact, empty aircraft can be packed into an item: `Shift` and right-click with an empty hand.

## Recipes

| Item | Top row | Middle row | Bottom row |
| --- | --- | --- | --- |
| B-2 | block of iron, block of redstone, block of iron | blast furnace, block of diamond, blast furnace | block of iron, block of redstone, block of iron |
| BK-52 | empty, glass, empty | block of iron, diamond, block of iron | blast furnace, block of redstone, blast furnace |
| Su-57 | empty, glass, empty | block of iron, block of diamond, block of iron | blast furnace, block of redstone, blast furnace |
| Guided bomb, 2 pcs. | empty, iron ingot, empty | iron ingot, TNT, iron ingot | empty, redstone dust, empty |
| Runway kit | gray concrete, sea lantern, gray concrete | gray concrete, compass, gray concrete | gray concrete, sea lantern, gray concrete |
| Combat order | paper, red dye, paper | paper, empty map, paper | paper, paper, paper |

## Building

You need Java 25, Gradle downloads the rest by itself:

```
./gradlew build
```

The finished file appears in `build/libs`. For Linux and macOS there is a script that also finds or downloads Java and then copies the mod into the game:

```
bash build.sh                      # into ~/.minecraft/mods
bash build.sh "/path/to/mods"      # into another folder
```

## How the project is laid out

| Folder | What is inside |
| --- | --- |
| `src/main/java/.../flight` | flight physics: thrust, lift, landing gear, aerobatics |
| `src/main/java/.../entity` | bomber, fighters, enemy pilot, cannon, bomb, missile, flare, wreckage, parachute, the enemy base for those who see it from afar |
| `src/main/java/.../world` | building the runway, explosions, the enemy base and the course of a mission, the land ahead of a fast aircraft, who sees aircraft from how far away |
| `src/main/java/.../story` | the story: its engine, the episodes, and in `land` the map with the base, the port and the towns |
| `src/client/java/.../client` | graphics, camera, sight, instruments, sound and voice; in `story` scenes, subtitles and questions, in `land` the view to the horizon |
| `src/client/resources/assets/b2/shaders` | the haze through which distant aircraft are seen |
| `src/main/resources/assets/b2/meshes` | the model `b2.obj`, its joints `b2_rig.json`, the fighters `fighter.obj` and `su57.obj`, their cockpits `*_cockpit.obj`, the missile `rocket.obj` |
| `src/main/resources/assets/b2/textures` | textures of the aircraft, smoke and fire |
| `src/main/resources/assets/b2/font` | the thin font of the instruments |
| `src/main/resources/assets/b2/sounds` | sounds and the voice |
| `tools` | the scripts that made the fighters with their cockpits, the missile, sounds, smoke and fire, icons, the font and the texts |
| `tools/story` | everything that is said and written in the story (`book.txt`, `texts.txt`), and the scripts for the voices, the people, the large aircraft and the television |

Inside, the mod is still called `b2`, so that older worlds open without losses.

The flight physics does not depend on Minecraft, so it can be tested separately:

```
javac -d out src/main/java/io/github/boyutov/b2/flight/{FlightModel,Airframe,Vectors,Aerobatics}.java tools/flighttest/*.java
java -cp out FlightTest
java -cp out StuntTest
java -cp out FighterTest
java -cp out FighterTest su57
```

What is heard of an aircraft that flies past does not depend on Minecraft either: `tools/soundtest/Fly.java` writes such flights into sound files, and the commands for it are at its top.

Texts and recipes are changed in `tools/make_data.py`: after editing, run `python3 tools/make_data.py` and build the mod again. The texts of the story are in `tools/story/texts.txt`, run `python3 tools/story/make_texts.py` for them.

The lines are in `tools/story/book.txt`, and the directions for the actors in `tools/story/acting.txt`. `python3 tools/story/studio.py` opens a small studio in the browser that designs the voices and records the lines with ElevenLabs, and `studio.py --phone studio.html` writes the same studio as a page for a phone. `make_voices.py --raw folder` puts the recordings into the mod and works out how the lips move. Lines without a recording are spoken by a free speech synthesis, [Supertonic 3](https://github.com/supertone-inc/supertonic). `make_places.py` makes the sounds of the places, and in `tools` itself `make_air.py` those of engines and rounds and `make_breath.py` the breath. `staged.json` holds the lengths for which the scenes were timed: when a line takes longer, the scene around it waits.

## License

All rights reserved, see the [LICENSE](LICENSE) file for details.

The instruments use the [Exo 2](https://github.com/googlefonts/Exo-2.0) font (SIL Open Font License, its text lies next to the font). The cockpit voice was made with [RHVoice](https://github.com/RHVoice/RHVoice) (GPL-3.0): the Russian voice Elena (GPL-3.0) and the English voice SLT (CMU). The people of the story speak with computer-generated voices from [ElevenLabs](https://elevenlabs.io). The music of the story is the game's own. The build files are based on the official Fabric example (CC0).
