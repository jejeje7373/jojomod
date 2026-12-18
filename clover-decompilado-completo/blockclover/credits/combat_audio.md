# Block Clover combat sound credits

The earlier Wind Blades Shower master fits nine releases. The playable wind pages and Spirit Dive use the Studio scores credited in yuno_audio.md.

# Swift White Hawk

Status: Moves Lab audition · Last reviewed: 2026-11-24

The broad wings above Yuno and the ribbons of air around him in the dungeon scene informed the wing and wind layers. The sweep around his shoulder, dive, talon rake and landing follow the Moves Lab choreography. [Episode 16, *Friends*](https://www.crunchyroll.com/watch/G14UV4MPX/friends) · Reference frame · Hawk motion

## Recordings

Each creator's Freesound page identified the recording as [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) on 2026-11-24. The mix uses the public HQ Ogg previews. Source hashes and cut boundaries are in the build recipe.

| Layer | Recording and credit | Edit |
| --- | --- | --- |
| Wind lifting Yuno, following the dive and blowing outward after contact | Félix Blume, [wind on bushes close to desert ground](https://freesound.org/people/felix.blume/sounds/711106/) | Excerpts from 2.30–4.80 s. The dive reads a brief strip of this wind progressively faster as the hawk gains speed. |
| Wings unfurling and beating | DigPro120, [Wings flapping.mp3](https://freesound.org/people/DigPro120/sounds/395242/) | Four individual strokes from an umbrella recorded on a Zoom H2n. Successive strokes soften as the hawk starts gliding. |
| Air displaced by the body | Sadiquecat, [Low Whoosh Bamboo 4](https://freesound.org/people/Sadiquecat/sounds/706679/) | Three differently paced passes from the recorded bamboo swing for formation, orbit and dive. |
| Leading edge of the talons | Evan_McLoud, [swoosh_bamboo_03](https://freesound.org/people/Evan_McLoud/sounds/850166/) | A second, brighter swing, slightly slowed and peak-aligned to the contact frame. |
| Dirt displaced by claws and boots | C-V, [Dirt drag](https://freesound.org/people/C-V/sounds/813533/) | Three short cuts from a shoe raking real soil. The two touchdown accents use a darker filter. |

## Cast timing

| Time | Action |
| --- | --- |
| 0.25 s | The whirl lifts dust at Yuno's feet. Ground-level wind fades up. |
| 0.60–0.90 s | The hawk gathers and emerges. A broad pass grows out of the wind. |
| 0.97, 1.22, 1.47 s | Three downstrokes follow the model's five-tick wing cycle through the rise and orbit. |
| 1.61–1.90 s | The close pass swells behind the shoulder, then softens and loses its high edge as the bird slows over the top. The wings snap at launch. |
| 1.90–2.25 s | A thread of wind bridges the folded-wing glide into the rush. Its playback rate follows the dive's acceleration. The talon cut, dirt and expelled wind mark contact. |
| 2.75 and 2.825 s | Yuno lands on the right foot and settles onto the left. The air fades by 3.41 s. |

Run `python tools/labs/moves/audio/yuno/hawk/build.py` from the repository root. The script fetches missing recordings into the ignored takes cache, verifies their hashes, then writes the cast mix. The decoded file is mono Vorbis at 48 kHz, aligned to tick zero across the full 4.20-second cast. It measures -18.1 LUFS maximum momentary and -1.6 dBFS peak. The strongest 15 ms windows around launch and contact center at 1.900 and 2.243 s.

The second audition edits two parts of the flight. The bank at 1.655–1.785 s measures 1.7 dB quieter. During the dive the gap at 2.06–2.11 s now carries wind at -31.5 dBFS RMS. A sample comparison with the first audition found all decoded changes within 1.593–1.819 and 1.950–2.222 s.


---

# Towering Tornado sound

Status: Fourth Moves Lab audition · Last reviewed: 2026-11-24

In the episode 5 exam, Yuno's wind rises at Salim, takes up the incoming lightning and throws him. The lab mix follows the same movement. A small gust gathers at the palm, the pressure arrives at the target's feet, and brighter gusts sweep up and around the lifted target. One outward pass follows Yuno's throw. [Crunchyroll's Yuno vs Salim](https://www.youtube.com/watch?v=dZ-od68Odew) · Episode 5 frame notes

## Recordings and reuse

**Wind in Swedish pine forest at 25 mps** by **W.carter**. The artist recorded a 25 m/s gale in Tuntorp, Sweden, on November 1, 2024. This adaptation cuts three gusts from the original, folds them to mono, filters them, changes their playback speed and mixes them with storm and soil recordings. The adapted full mix, palm, funnel body, funnel air, throw and the three `forest_*.flac` excerpts are distributed under **CC BY-SA 4.0**. This applies to the WAV and Ogg versions of those wind parts. They carry the source and license in their metadata. [Artist's release and original](https://commons.wikimedia.org/wiki/File:Wind_in_Swedish_pine_forest_at_25_mps.ogg) · [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)

| Recording | Edit | Source |
| --- | --- | --- |
| W.carter, *Wind in Swedish pine forest at 25 mps* | In the original, the 4.60–6.60 s gust shapes the palm and first near pass. The 14.00–17.70 s gust climbs around the target and supplies the outward throw. The 40.80–47.00 s squall darkens the foot, sweeps back across the top and recedes. | [Original Ogg](https://upload.wikimedia.org/wikipedia/commons/f/f3/Wind_in_Swedish_pine_forest_at_25_mps.ogg) |
| Tsorthan Grove, *Storm Arwen 2022* | The artist recorded Storm Arwen from a window and edited the recordings into a loop. Two short, broad gusts from the 50.80–58.90 s excerpt give the column low pressure as the ground ring opens and again near the throw. | [Artist's release](https://opengameart.org/content/storm-arwen-2022) · [Original FLAC](https://opengameart.org/sites/default/files/storm_arwen_2022.flac) |
| NeoSpica, *Soil Slide* | A scrape beginning at 0.351 s catches the first clods when the turf lifts. Quieter pieces beginning at 0.418, 8.25 and 0.49 s settle with the three visible landings. | [Artist's release](https://freesound.org/people/NeoSpica/sounds/426174/) · [HQ MP3](https://cdn.freesound.org/previews/426/426174_7704891-hq.mp3) |
| FocusBay, *Falling In Dirt.wav* | The cut at 0.755 s keeps the contact and short dirt scrape when the target lands. | [Artist's release](https://freesound.org/people/FocusBay/sounds/210867/) · [HQ MP3](https://cdn.freesound.org/previews/210/210867_1901640-hq.mp3) |

Tsorthan Grove, NeoSpica and FocusBay released their source recordings under CC0. The isolated landing and the bundled `storm_gust.flac`, `soil.flac` and `fall.flac` edits are also offered under CC0. [CC0 1.0 Universal](https://creativecommons.org/publicdomain/zero/1.0/)

## Cast and isolated stems

| Stem | Cast time | Audible action |
| --- | --- | --- |
| `palm` | 0.70–1.28 s | A short gust rises off Yuno's opening hand. |
| `funnel_body` | 1.20–3.23 s | A storm gust catches at the target's feet. Dirt scours outward from 1.27 s as the first turf breaks loose, then a second gust builds from below. |
| `funnel_air` | 1.23–3.42 s | A bright pass wraps over the first crest around 1.69 s, softens on the far side, then sweeps close again around 2.42 s. Varying speed and high-frequency detail convey the two passes in mono. |
| `throw` | 2.56–3.44 s | The leading edge crests just past the 2.70 s throw. A darker, slowing tail recedes as the funnel unravels. |
| `landing` | 3.58–4.04 s | The target lands at 3.60 s. Three clods follow at 3.78, 3.84 and 3.90 s. |

## Mix checks

The decoded fourth preview runs 4.20 s in 44.1 kHz mono. Its loudest 400 ms measure -17.68 LUFS, compared with -17.59 in the previous preview. During the 1.55–2.70 s hold, the level span between the 15th and 85th percentiles of 20 ms RMS windows widened from 2.05 to 5.55 dB. In the new hold, 80–250 Hz accounts for 24.8% of energy and 800–3200 Hz for 35.9%. The strongest third-octave band accounts for 10.3%. These measurements use a 4,096-sample Hann-window Welch spectrum over the decoded hold.

The release measures -18.3 dBFS RMS at 2.70–2.85 s, then -28.5 at 2.90–3.15 s. The landing at 3.58–3.74 s measures -23.7 dBFS in both auditions. The hold waveform's correlation with the prior mix is 0.005. The landing correlation is 0.9995.

## Rebuild

Run `python tools/labs/moves/audio/yuno/tornado/author.py` from the checkout. Add `--stems DIRECTORY` to write the five full-duration 44.1 kHz mono WAVs at their mix levels. The stems share a start time and gain. Their summed signal correlates at 0.992 with the decoded Vorbis preview. Authoring script and SHA-256 manifest · Lab mix

The normal build verifies six bundled lossless excerpts and runs offline. To re-cut them, put the four credited originals together in a directory and pass `--restore-excerpts SOURCE_DIR`. The author reads the move's beats and uses the motion module's rise, lifetime and clod contact times.


---

# Wind Blades Shower

Fourteenth Moves Lab audition · 2026-11-24

Wind gathers around the grimoire, then sixty white knives fly in twenty groups of three. The pair in each group leaves first, followed by its third knife 50 ms later. Episodes 16 and 22 inform the fan of blades. The launch and flight times come from the lab animation. Episode frame study · Lab motion

## Current mix

Killy’s **Knife Throw** marks each group as it leaves the book, every 100 ms from 1.30 to 3.20 s. Five longer **Throw a Shuriken** effects cross the volley on the third knife in groups 1, 5, 10, 14 and 18. Their starts are 1.35, 1.75, 2.25, 2.65 and 3.05 s. Play **First blades** to hear both sounds in the opening group.

| Sound Effect Lab original | Use in the spell |
| --- | --- |
| Killy · *ナイフを投げる* (Knife Throw) | In the opening group the edit plays source 0.032–0.162 s. Later groups start between 0.028 and 0.050 s and end at 0.162 s, varying the approach to the same sharp crest. [Creator’s player and download button](https://soundeffect-lab.info/sound/search.php?s=%E6%8A%95%E3%81%92%E3%82%8B) |
| Killy · *手裏剣を投げる* (Throw a Shuriken) | The brighter turning sound in each of the five crossings uses source 0.035–0.345 s. [Creator’s player and download button](https://soundeffect-lab.info/sound/search.php?s=%E6%8A%95%E3%81%92%E3%82%8B) |

Sound Effect Lab permits free commercial game use and editing. The build downloads the originals from the publisher’s page into the private authoring cache and verifies each file. The lab presents these effects in the timed cast. Use the creator’s players above to hear them individually. [Killy’s profile](https://soundeffect-lab.info/profile/) · [Sound Effect Lab terms](https://soundeffect-lab.info/agreement/) · Source restore and SHA-256 values

## Game projectile

The other full cast plays one of **Checkmaty’s three javelin throws** on each of the twenty group releases. OpenClonk itself calls this sound family when a javelin leaves the hand. The alternate trims, filters and levels the three effects at their native speed. Throw1 uses source 0.052–0.198 s, Throw2 uses 0.044–0.130 s and Throw3 uses 0.032–0.136 s. Throw3 opens the volley at 1.30 s. The gathering wind, moving grass and final flyby use the same recordings as the current mix. [Throw1, Throw2 and Throw3](https://github.com/openclonk/openclonk/tree/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/Objects.ocg/Weapons.ocg/Javelin.ocg) · Local credits and file hashes · [OpenClonk sound credits](https://github.com/openclonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/authors.txt#L26-L28) · [Game launch event](https://github.com/openclonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Objects.ocd/Items.ocd/Weapons.ocd/Javelin.ocd/Script.c#L168) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)

## Wind and final flight

**Gathering wind** plays from 0.20 to 1.40 s at the same gain as the eleventh audition. Wind recorded between rocks on Canigou at source 228.890–230.090 s rises first, then the brighter mistral in tall grass at source 8.650–9.620 s joins at 0.43 s. The sustained wind retains its earlier level under the moving knives. The first wave includes the designed gust at source 0.425–1.120 s. Canigou gusts at 221.910–222.560 and 237.710–238.180 s return at cast times 1.95 and 2.80 s.

The mistral runs uninterrupted from source 72.980 to 75.480 s. After the final launch at 3.25 s, it carries the knives through their eight-tick flight. The final swish crests at the target plane at 3.65 s, and the grass fades through the visible breakup at 3.80 s.

| Recording | Where it is heard |
| --- | --- |
| David Lagarde · *Tramontane Wind on Top of the Canigou Mountain (French Pyrenees)* | Wind between large rocks supplies the opening pressure and two later gusts. Lagarde used a stereo Audio-Technica BP4025 at the summit. The source FLAC in the kit covers 221.000–240.000 s of his original WAV. [Artist’s CC0 release](https://freesound.org/people/davidlagarde/sounds/759918/) · [radio aporee archive](https://archive.org/details/aporee_65562_75723) · [Original WAV](https://archive.org/download/aporee_65562_75723/tramontanesurlescaillouxausommetduCanigou.wav) |
| silencyo · *Silencyo_CC_Wind Mistral_Rustling_Gusts_High Grass.aif* | Mistral brushing tall grass in Aubagne, France, recorded close with two Neumann KM 84 microphones. A long excerpt keeps the air continuous. Small cuts of the grass make individual edges in the shorter version. [Artist’s CC0 release](https://freesound.org/people/silencyo/sounds/81793/) · [Full-length MP3 copy](https://sfxfree.com/audio/fs-81793) |
| cabled_mess · *20180327_Bellows.wav* | Hand bellows, recorded with a Røde NT5 and Zoom H6. Outgoing puffs mark the releases in the **Short wind cuts** alternate. [Recordist’s CC0 release](https://freesound.org/people/cabled_mess/sounds/567083/) · [Full-length MP3 copy](https://sfxfree.com/audio/fs-567083) |
| Articulated Sounds · *MAGIC AIR Large Whoosh, Swirl, Wind Gust, Foliage 01.wav* from *Magic Elements vol.1* | This designed wind swirl supplies the first wave in **Current mix** and **Game projectile**. The free 2019 Sonniss Game Audio GDC Bundle grants a license to synchronize the recording with games and interactive projects. The raw WAV is restored to the local authoring cache. The published cast and its **Projectile volley** layer include the gust mixed with other recordings. [Articulated Sounds library](https://articulatedsounds.com/audio-royalty-free-library/sfx/magic-elements-vol-1) · [2019 bundle](https://sonniss.com/gameaudiogdc/) · [Bundle license](https://sonniss.com/gdc-bundle-license/) |
| Joseph SARDIN · *Sword Through the Air* | 0.064–0.319 s in the source. The unbroken 255 ms swish begins at cast time 3.555 s and reaches its native crest (0.159 s) at the last knives’ target plane, 3.65 s. [Recordist and CC0](https://bigsoundbank.com/sword-through-the-air-s0128.html) · [Creator’s MP3](https://bigsoundbank.com/UPLOAD/mp3/0128.mp3) |

The mountain wind, grass, bellows and final studio flyby carry CC0 1.0. The designed gust under the first release is licensed for synchronized use in the Sonniss Game Audio GDC Bundle. Both **Current mix** and **Game projectile** include that gust. **Short wind cuts** uses three CC0 recordings. [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) · [Sonniss terms](https://sonniss.com/gdc-bundle-license/)

## Listen and rebuild

Switch between **Current mix**, **Game projectile** and **Previous mix** at **First blades** (1.30 s) to hear the designed knife throw, javelin and wooden-stick pass at the same release. **Middle blades** starts at 2.20 s and **Last blades** at 3.10 s. The final studio flyby crests at 3.65 s as the last knife reaches the target plane. The wind fades through its breakup at 3.80 s. **Short wind cuts** plays the eighteen-stroke grass and bellows alternate. **Original mix** plays the first audition. **Projectile volley** and **Gathering wind** solo the current cast. Current cast · Game projectile · Short wind cuts · Previous-mix credits · Original-mix credits

With the published mixes decoded, **Current mix** measures −19.2 LUFS maximum momentary, **Game projectile** −19.7 and **Previous mix** −19.5.

Compare the projectiles with the unedited grass and sword pass. [Sound Effect Lab’s original players](https://soundeffect-lab.info/sound/search.php?s=%E6%8A%95%E3%81%92%E3%82%8B) · [OpenClonk’s original throws](https://github.com/openclonk/openclonk/tree/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/Objects.ocg/Weapons.ocg/Javelin.ocg) · Raw final sword swish · Raw mistral

Run `python tools/labs/moves/audio/yuno/blades/build.py` from the repository root to render the spell. Add `--check` to compare the published current cast and both alternates with fresh renders, or `--stems DIRECTORY` to export both full alternates and the current solo layers. The builder restores the licensed game effects and the Articulated Sounds WAV into ignored authoring caches on first use. To populate those caches individually, run `restore_projectiles.py` or `restore_magic_air.py` from this directory. The mix and solos share a 4.50 s clock. Restore the game throws · Restore the first-wave gust · Build script · Mix and timing


---

# Demon-Slayer Sword draw and return

When the hilt rises, the five-leaf grimoire’s low, rough spell sound swells inward. It carries across the grip while a narrower band of the spell strains against the pull. The steel briefly cuts through as the point breaks free, then the low energy falls away beneath the drifting cinders. The sound follows the existing episode 1 draw animation. Move timing

| Animation | Cast time | Hear the lab cue |
| --- | --- | --- |
| Hilt begins rising, tick 11 | 0.55 s | Five-leaf swell |
| Asta grips the hilt, tick 19. His wrist starts pulling at tick 21. | 0.95 s, steel enters at 1.05 s | Spell strain and steel |
| Sword point clears the page, tick 25 | 1.25 s | Blade release and fading energy |
| Sword point enters the page, tick 110. The hilt disappears at 120. | 0.50 s and 1.00 s after the return animation starts | Steel, five-leaf pulse and paper seal |

## Recordings and edits

All source works are CC0. The recipe checks the seven original files by SHA-256. The tower and sword draw share one original FLAC. The draw uses its own excerpts and mix. [CC0 terms](https://creativecommons.org/publicdomain/zero/1.0/) · Render recipe

| Creator and source | Original cuts, in seconds | Use in the draw |
| --- | --- | --- |
| qubodup, *3 Dark Magic Spells*. [Release and license](https://opengameart.org/content/3-dark-magic-spells) | `fout-01.flac`, 0.514–0.985 and 0.276–0.506. [Original lossless archive](https://opengameart.org/sites/default/files/dark_magic.7z) | Two reversed excerpts bring the tower's five-leaf sound into the book. The first carries the whole extraction. The second emphasizes its rough upper harmonics as the sword moves through the page. |
| qubodup, *Energy Drain*. [Release, license and recording notes](https://opengameart.org/content/energy-drain) | qubodup-PowerDrain.flac, 0.185–0.760 and 0.080–0.405 | The creator transformed a recorded shout into a spell. The first excerpt runs backward under the emerging hilt. The second runs forward and decays as the tip comes free. |
| StarNinjas, *10 Book Page Flips*. [Release and license](https://opengameart.org/content/10-book-page-flips) | book_flip.5.ogg, 0.252–0.510. book_flip.3.ogg, 0.397–0.470. | Quiet paper movement at the beginning and end of the draw. |
| Vehicle (Jan Schupke), *Fantasy Weapons and Apparel SFX Library*. [Release and license](https://opengameart.org/content/fantasy-weapons-and-apparel-sfx-library) | sword-table-leg-scrape-03.wav, 0.100–0.265 | A short, muted friction sound under the grip. |
| artisticdude, *RPG Sound Pack*. [Release and license](https://opengameart.org/content/rpg-sound-pack) | sword-unsheathe.wav, 0.020–0.166. sword-unsheathe2.wav, 0.018–0.090. | A restrained edge during the pull and a brief metallic accent on clearance. |

The return uses the reversed steel slide (0.026–0.259 s), the table-leg scrape (0.099–0.302 s), a forward cut of the five-leaf recording (0.521–0.906 s), and page flip 3 (0.368–0.542 s). The paper transient lands 0.50 s after the tip enters. The finished cue measures −21.9 LUFS-M and −5.9 dBTP.

## Rebuild

The “Im not done!” activation uses the 1.5-second Positive Magic Effect 4-2 from Magic Spell SFX Pack Vol. 1 in the Unreal SFX Lab. Build the positional mono cut with `node tools/labs/moves/art/asta_strain_sound.mjs`.

Run `python tools/labs/moves/audio/asta/draw/build.py` from the repository root. Add `--check` to verify the recording hashes and compare fresh renders with all four mono Vorbis cues. The move author schedules them from `RISE0`, `GRAB`, `OUT` and `U_AIM`.


---

# Demon-Slayer Leap Slam

Six sound cues follow Asta as he takes the sword’s weight, pushes off the paving, swings overhead and drives the edge into the courtyard. The entrance-exam still in episode 5 shows broken paving radiating away from the sword. The lab places the lowest point of the blade on the same paving texel in both camera views at tick 22. Episode 5 reference · Move and contact geometry

| Cue | Lab time | What to listen for |
| --- | --- | --- |
| Load | Tick 1 · 0.050 s | A few quiet grains shift underfoot as Asta loads his stance. They settle before he pushes off. |
| Push and ascent | Tick 4 · 0.200 s | A light tread gives way to a low rush as Asta leaves the paving. The swish climbs in pitch and brightness, stays near its crest through the apex at 0.575 s, then tapers into the downswing. |
| Fall | Tick 19 · 0.950 s | A sabre pass gives the edge a distinct leading sound over the air displaced by an axe. |
| Impact | Tick 22 · 1.100 s | A close stone crack cuts through the concrete strike. The first loose chips follow 48 ms later with the second slate burst. Finer particles scatter from 175 ms. The rubble settles during the recovery. |

The Great Sword pack supplies the other two cues. The two-handed sweep plays at tick 7.43 and the body landing at tick 20.8. The move generator cuts 60–300 ms from `SW_Whoosh_Metal_4-1` and 12–312 ms from `SW_Body_Fall_1-2`.

## Recordings and rights

The two OtoLogic movement effects are credited under CC BY 4.0. The other four source works are available under [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/).

| Source | Material used |
| --- | --- |
| OtoLogic, *Motion Agility 14-1 (Mid)* and *Motion Agility 15-1 (Long)* | Both are authored game movement swishes. The takeoff uses the low part of 14-1 at 0.133–0.300 s, moving forward beneath the first lift. For the ascent, 15-1 at 0.177–0.590 s runs backward at 1.15×. Its original descending sweep rises this way. Filtering brings out the upper air near the apex and a short fade clears the downward swing. Both original MP3s are included for reproducibility. [Originals and creator notes](https://otologic.jp/free/se/motion-agility01.html) · [Creator’s terms](https://otologic.jp/free/license.html) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| TinyWorlds, *Different steps on wood, stone, leaves, gravel and mud* | The author edited pdsounds.org recordings for Minetest. The quiet weight shift uses 0.434–0.506 s of `gravel.ogg`. Its 0.066–0.148 s crunch and the low pressure at the beginning of `stone01.ogg` (0.002–0.036 s, low-pass at 430 Hz) sit under the takeoff. [Author, recording notes and license](https://opengameart.org/content/different-steps-on-wood-stone-leaves-gravel-and-mud) · [Original ZIP](https://opengameart.org/sites/default/files/%5Bkdd%5DDifferentSteps_0.zip) |
| Ben Jaszczak and Brian Nelson (Still North Media), *Medieval Sound Effects – Weapon Textures* | `Sabre Swing.wav`, source 4.514–4.669 s at 0.92× speed, supplies the forward edge. `Axe Swing.wav`, 1.530–1.672 s at native speed, supplies the weight. The included 48 kHz lossless crops begin at 4.500 s and 1.490 s respectively. [Recording team and license](https://opengameart.org/content/medieval-sound-effects-weapon-textures) · [Original archive, part 2](https://opengameart.org/sites/default/files/medieval_sfx_textures_2_of_2.7z) |
| magnuswaker, *Concrete SMASH 2* | The author recorded concrete and rebar from demolition debris in Glasgow, then layered and equalized those recordings. The landing uses source 0.065–0.579 s. The cue preserves the initial slab strike and shortens the rumble to reveal departing chips. [Recordist and license](https://freesound.org/people/magnuswaker/sounds/522099/) · Bundled source preview |
| rubberduck, *75 CC0 breaking / falling / hit sfx* | `bfh1_rock_breaking_01.ogg`, 0.006–0.194 s, provides the leading fracture. `bfh1_rock_falling_02.ogg`, 0.003–0.296 s, supplies the first rolling chips. A separate 0.232–0.455 s passage from the breaking take supplies finer grit. [Author and license](https://opengameart.org/content/75-cc0-breaking-falling-hit-sfx) · [Original ZIP](https://opengameart.org/sites/default/files/sfx_breaking_and_falling.zip) |

## Rebuild and check

Run `python tools/labs/moves/audio/asta/slam/build.py` from the repository root. It reads the included sources and writes four 48 kHz mono Vorbis cues. Add `--check` to rebuild in a temporary folder and compare the encoded bytes against the published files.

The loudest 400 ms of each decoded cue measures −32.3, −20.7, −21.1 and −17.3 LUFS respectively, before timeline gain. The ascent’s spectral centroid rises from 570 Hz in the 25–90 ms takeoff window to 2.23 kHz at 290–325 ms. Its final 20 ms average more than 30 dB below the crest. The ground strike peaks at −1.7 dBTP with 4× oversampling. Its strongest 10 ms window is centered 5 ms after contact. The first 20 ms measures −8.6 dBFS RMS and the 100–300 ms rubble averages −21.4 dBFS RMS.


---

# Asta’s Dash Slash and Flank Lunge

Dash Slash carries the weight of the Demon-Slayer through one long pass. The coat and rear boot push first, the steel grows louder as it crosses the body, and the leading foot catches Asta at the far end. Each target the steel crosses adds a sharp contact snap with a lower sword impact under it. The lab’s visual reference for the trailing sword is Asta’s dash in episode 64. Dash Slash authoring

Flank Lunge keeps the blade beside Asta’s right hip. Loose grit breaks traction before a short swish carries the three-tick burst. On arrival, a sneaker catches concrete and the second foot settles on grit. The air recedes and small stones settle as Asta brings the sword back to the carry. This page plays movement and footing only. Episodes 5 and 72 informed the stance and low carry. Flank Lunge authoring

## Cue timing

The lab runs at 20 ticks per second. Durations are the authored one-shots. Loudness is the decoded mono Vorbis maximum over a 400 ms K-weighted window. The final column gives the approximate crest of a 5 ms K-weighted window measured from that cue’s start.

| File | Trigger | Duration | LUFS-M | Crest |
|---|---|---:|---:|---:|
| `asta_dash_rush.ogg` | Tick 5, rear foot drives | 164 ms | −24.4 | 48 ms |
| `asta_dash_cut.ogg` | Tick 5, steel starts its pass | 319 ms | −20.7 | 118 ms |
| `asta_dash_contact.ogg` | First swept-blade overlap with each body | 45 ms | −24.3 | 3 ms |
| `asta_dash_brake.ogg` | Tick 10, end of dash travel | 144 ms | −25.8 | 38 ms |
| `asta_flank_launch.ogg` | Tick 4, burst toward the chosen side | 142 ms | −23.0 | 58 ms |
| `asta_flank_plant.ogg` | Tick 7, first sole catches | 225 ms | −23.0 | 8 ms |

The default dash crosses three targets at ticks 6.0679, 7.2563 and 8.0164 (0.3034, 0.3628 and 0.4008 s). The steel’s approach reaches 20 dB below its crest around 0.275 s, then crests near 0.368 s. The 45 ms contact plays once per crossed target. Its front crests within 3 ms and 90% of its K-weighted energy has passed after 30 ms. The nominal 7.5 entry in the cue table provides the timing reference for `requiresSwordHit`. The geometry solver supplies the actual play times. The empty route plays the rush, steel and brake. Swept-blade contact calculation

Either Flank Lunge route reaches the first planted sole at tick 7 and the trailing sole at 7.5. The two sole accents crest about 9 and 29 ms into the plant file in 2.5 ms windows, only 0.5 dB apart. Air and shifting gravel continue past the second foot. The recovery carries the sound to the next melee input at tick 11, 200 ms after the first foot lands. An unreachable flank produces no cast. Flank movement and availability

## Great Sword takes (2026-11-28)

Both pages now play Great Sword pack takes at their authored rate, so the six cues above sit on the takes' frames and the tick numbers in the table and paragraphs above describe the earlier hand-keyed timing. Dash Slash (Run Attack 01, 37 ticks): rush at tick 0, steel at 6.93 so its crest meets the contact frame at 9.33, brake at 9.67 as his soles catch; the default dummies are crossed at ticks 1.60, 5.90 and 9.22. Flank Lunge (Dodge Combat Right or Left 90°, 27 ticks): launch at 4.33, plant at 11, M1 from 11.33. Four cuts from the pack's sound bundle fill the beats that had none, trimmed from `tools/labs/unreal-sfx/media` by the two generators (`PACK_CUTS`, `art/unreal_pack_cuts.mjs`): sword swinging round at dash tick 1.03 (`SW_Whoosh_Metal_4-3`, 55–285 ms), effort at dash tick 7.5 (`SW_Male_-_Effort_2-14`, 30–270 ms), sword lifting at flank tick 2.33 (`SW_Whoosh_Metal_4-5`, 30–230 ms) and flight at flank tick 6.53 (`SW_Whoosh_7-3`, 70–330 ms). The loudness figures below were measured on the earlier timing.

## Credits and recording cuts

- **Checkmaty, “WeaponHit1,” CC BY 3.0.** OpenClonk calls this family when its sword crosses a damageable target. The bundled `openclonk_weapon_hit_1.ogg` is a byte-identical renamed copy. Dash uses 0.012–0.055 s of the lower strike at native speed, starting 1.5 ms after the leading snap. The mixed hit has filtered layers, rounded peaks and a polarity adjustment for the overlapping sword stroke. The output Ogg embeds the title, artist, source, license and edits. [Sword hit in the game](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Objects.ocd/Items.ocd/Weapons.ocd/Sword.ocd/Script.c#L239-L249) · [Sound credits](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/authors.txt#L1-L28) · [Original Ogg](https://raw.githubusercontent.com/OpenClonk/openclonk/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/Objects.ocg/Weapons.ocg/WeaponHit1.ogg) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)
- **Iwan “qubodup” Gabovitch, “40 wet towel club/pound/hit/attack sounds,” CC0.** The performer recorded a wet towel striking a back. `qubodup_body_snap_31.flac` is the original archive member `wet_towel_on_body/wet_towel_on_body-31.flac`, renamed. Its 0.057–0.090 s snap supplies the upper attack. The creator explicitly grants CC0 on the release page, superseding the archive’s older text. [Creator’s release](https://opengameart.org/content/40-wet-towel-clubpoundhitattack-sounds) · [Original archive](https://opengameart.org/sites/default/files/wet_towel_on_body.7z) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)

- **DavidW, “Sword Swing,” OGA-BY 4.0.** `sword_sfx.wav` is the original game-designed metallic sweep. Dash Slash folds it to mono, resamples from 48 to 44.1 kHz, takes 0.001–0.218 s, filters it and mixes it with artisticdude’s wider swish. The standalone cut Ogg embeds the source, license and edit credit. [Creator’s release](https://opengameart.org/content/sword-swing) · [Original WAV](https://opengameart.org/sites/default/files/sword_sfx.wav) · [OpenGameArt Attribution 4.0](https://opengameart.org/sites/default/files/archive/oga-by-40.txt)
- **artisticdude, “Battle Sound Effects,” CC0.** These performances were made for the RPG *Summoning Wars*. `battle_sound_effects/swish_3.wav` at 0.002–0.241 s provides the center and passing tail of Dash Slash. `swish_4.wav` at 0.037–0.201 s supplies the broader shove at takeoff. [Creator’s release](https://lpc.opengameart.org/content/battle-sound-effects) · [Original ZIP](https://opengameart.org/sites/default/files/battle_sound_effects_0.zip) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)
- **artisticdude, “RPG Sound Pack,” CC0.** `RPG Sound Pack/inventory/cloth-heavy.wav` at 0.043–0.126 s follows the body on Dash takeoff. [Creator’s release](https://opengameart.org/content/rpg-sound-pack) · [Original ZIP](https://opengameart.org/sites/default/files/rpg_sound_pack.zip) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)
- **Jan Schupke (Vehicle), “Fantasy Sound Effects (Tinysized SFX),” CC0.** The artist describes the pack as organic recordings normalized for games. The original archive’s `readme.txt` confirms the dedication. The WAVs below come from its `sfx-cc0/` directory. [Creator’s release](https://lpc.opengameart.org/content/fantasy-sound-effects-tinysized-sfx) · [Original ZIP](https://opengameart.org/sites/default/files/tinysized.zip) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)

| Tinysized performance | Native excerpt in seconds | Use |
|---|---|---|
| `soil-steps-01.wav` | 0.808–0.867, 0.161–0.282 | Dash push and distinct braking step |
| `tube-plastic-whoosh-02.wav` | 0.036–0.156, 0.062–0.238 | Flank travel and the air receding 46 ms into its landing |
| `quiver-leather-squeeze-01.wav` | 0.253–0.372 | Quiet leather flex as Asta settles after Dash |

**Flank field recordings.** Joseph Sardin recorded a man running outdoors in sneakers on a concrete floor. Joseph Sardin and Axeline T. recorded the separate gravel footsteps on a mountain path. Both recordings are CC0. The source excerpts preserve the original channels, 48 kHz sample clock and PCM precision. Mono folding, filtering and gain adjustments happen in the cue build. [Concrete recording](https://bigsoundbank.com/footsteps-shoe-on-concrete-s0514.html) · [Concrete BWF](https://bigsoundbank.com/UPLOAD/bwf-en/0514.wav) · [Gravel recording](https://bigsoundbank.com/footsteps-on-gravels-4-s3216.html) · [Gravel BWF](https://bigsoundbank.com/UPLOAD/bwf-en/3216.wav) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)

| Source | Preserved excerpt | Native performance in the cue |
|---|---|---|
| `concrete_0514_4s.wav` | 4.940–5.450 s of recording 0514, mono 16-bit | 4.997–5.058 s supplies the first sole. A different stride at 5.358–5.408 s adds weight 25 ms later. |
| `gravel_3216_9s.wav` | 9.400–10.860 s of recording 3216, stereo 24-bit | 10.711–10.782 s supplies takeoff traction. The return uses a separate 10.005–10.053 s stroke under the second foot. The receding 10.033–10.227 s portion contributes traction as the weight settles. |

The downloadable BWFs have SHA-256 digests `e424c7d07c7197f0d9aa5e3570de72d2572c1930984a92254013fa5e8fa76397` (concrete) and `8e7f5bdecf9729c32e040a08027dcb9735d3eab34b49535bcd2852d8bd6daf18` (gravel). The original Flank mix used the leather jump, leather step, heavy cloth, quiver squeeze and a mud step. The revised pair uses only concrete, gravel and the plastic-tube air pass.

## Rebuild and verification

Run from the repository root with Python, NumPy, SciPy and FFmpeg on PATH. The build verifies the bundled source recordings against their recorded hashes, applies the cuts at native speed, folds them to mono and encodes six 44.1 kHz Vorbis one-shots. `--out DIRECTORY` changes their destination. `--check` encodes into a temporary directory and byte-compares all six with the installed cues. Original SHA-256 hashes

```powershell
python tools/labs/moves/audio/asta/mobility/build.py
python tools/labs/moves/audio/asta/mobility/build.py --check
node tools/labs/moves/art/asta_demon_slayer_dash_slash.mjs --check
node tools/labs/moves/art/asta_demon_slayer_flank_lunge.mjs --check
```

At unity gain before the lab’s volume control, the default Dash measured **−15.94 LUFS-M and −2.19 dBTP**. With only the selected target raised, the two remaining contacts measured −16.55 LUFS-M and −2.19 dBTP. An entirely clear path measured −18.37 LUFS-M and −2.99 dBTP. The check covered all 23 integer distance settings plus the 3.7-block preset at 25 heights each. The 600 poses produced ten distinct audio schedules with a maximum of −1.62 dBTP. In the first 15 ms at each default crossing, the contact’s 1.7–5.6 kHz attack measured 2.5, 6.2 and 5.6 dB above the rushing body and airborne blade together. The previous apple-and-boot contact measured 6.4, 2.6 and 3.3 dB below them.

Flank measured **−19.99 LUFS-M and −1.76 dBTP** on both routes. In the previous version the 75 ms plant stopped 125 ms before the recovery finished. The revised plant’s combined air and grit measures −23.8 dBFS RMS 100–125 ms after the first sole, −35.8 at 150–175 ms and −46.9 at 195–215 ms, across the melee handoff. The file ends at 225 ms. True peaks use fourfold oversampling of decoded files.


---

# Demon-Slayer Sword combo

The overhead strike borrows Asta’s shoulder carry and downward blow against Sekke in episode 5. The lab adds a chest-high sweep and a rising finisher. Three different sword swishes follow the accelerating blade. Each target hit has its own blunt thud. The overhead cut also breaks the paving after it passes the dummy. Anime reference notes · Combo animation and sound events

## Hear it on the attack

In the Moves Lab, select **Demon-Slayer Combo** and play the chain or a single step. Turn the target off to hear the three swings in open air. The overhead swing still hits the ground. Times below count from the beginning of the full chain at 20 ticks per second.

| Attack | Source of the swing | Contact and follow-through |
| --- | --- | --- |
| Overhead chop | WeaponSwing3, source 0.006–0.142 s at 81% speed. Its low, short rush starts on tick 8 and crests just before the blade reaches the dummy. Hear the edited swing | At tick 10 (0.50 s), WeaponHit1 gives the target a blunt downward hit. At tick 12 (0.60 s), the low edge of the sword reaches the paving and separate stone chips strike. Target hit · Paving |
| Horizontal sweep | WeaponSwing1, source 0.018–0.192 s at 90% speed. This is the longest of the three swishes. It opens at tick 23.5 as the right shoulder turns across the target. Hear the edited swing | WeaponHit2, source 0.017–0.161 s at native speed, makes a short double-edged thud on tick 26 (1.30 s). The sword continues across at chest height. Target hit |
| Rising finisher | WeaponSwing2, source 0.000–0.153 s at 98% speed. The brightest swish opens at tick 40.5 as the sword leaves the low left hip. Hear the edited swing | WeaponHit3, source 0.071–0.247 s at 92% speed, puts its heavier low end on tick 43 (2.15 s). The blade’s follow-through carries up past the target. Target hit |

## Sources and rights

**Checkmaty** created *WeaponSwing1*, *WeaponSwing2*, *WeaponSwing3*, *WeaponHit1*, *WeaponHit2* and *WeaponHit3* for OpenClonk. The game’s sword script plays a swing at attack commitment and chooses a hit when the sword connects. OpenClonk licenses these six sounds under **Creative Commons Attribution 3.0 Unported**. The lab edits their timing, pitch where specified, filtering, gain and fades, then exports mono Vorbis. The original files are included in this directory’s `sources` folder. [Game sound files](https://github.com/OpenClonk/openclonk/tree/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/Objects.ocg/Weapons.ocg) · [Credit and license](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/authors.txt#L1-L28) · [Swing in the game](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Objects.ocd/Items.ocd/Weapons.ocd/Sword.ocd/Script.c#L144) · [Hit in the game](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Objects.ocd/Items.ocd/Weapons.ocd/Sword.ocd/Script.c#L245) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)

**mbezzola** recorded stones landing and sliding on rocks at Klöntal, Switzerland. OpenClonk credits that field recording for *RockHit1*, *RockHit2* and *RockHit3* under **CC0 1.0**. The overhead cut uses RockHit3 (0.000–0.191 s) for the weight of the paving and the brighter RockHit1 (0.010–0.276 s) for scattered stone entering 29 ms later. [OpenClonk stone cuts](https://github.com/OpenClonk/openclonk/tree/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/Hits.ocg/Materials.ocg/Rock.ocg) · [Game credits and CC0 section](https://github.com/OpenClonk/openclonk/blob/36de799544af0459014ea088867fe263779a8bdd/planet/Sound.ocg/authors.txt#L98-L115) · [Original recording](https://freesound.org/people/mbezzola/sounds/105282/) · [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)

## Rebuild

Run `python tools/labs/moves/audio/asta/combo/build.py` from the repository root. Add `--check` to verify that all seven published one-shots match fresh encodes. The script checks all eight original OGG hashes. Its source-time and gain table includes the 0.000–0.156 s overhead contact at 84% speed. Each file carries its creator and license in its audio metadata. Edit the cue table in the combo author and regenerate the combo with `node tools/labs/moves/art/combo_asta_demon_slayer.mjs`. Audio recipe · Generated combo


---

# Basic Brawl punch recordings

Doex is the originator credited in the six user-supplied `Ma_Doex_PunchFight.10.wav` through `.15.wav` files. Their embedded iXML identifies the project as `Asset_SFX_15112024_03` and the date as 2024-11-16. Each original is a 48 kHz, 24-bit stereo PCM WAV. The original filename, originator, project, date, time and UMID are included in each edited Ogg. The supplied files contained no license text, and no separate distribution license was supplied. The original WAVs are external build inputs.

| Cue | Take | Native excerpt | What plays in Basic Brawl |
| --- | ---: | --- | --- |
| Swing | 12 | 0.040–0.112 s and 0.174 s to end | The approach and withdrawal meet in an 8 ms crossfade. The motion starts one tick before contact and plays through on a miss. The file lasts 0.685 s. |
| Jab | 15 | 0.076 s to end | Compact attack and a quick recovery on local tick 3, chain tick 3. The file lasts 0.729 s. |
| Cross | 10 | 0.089 s to end | Two joined crests give the straight a heavier follow-through on local tick 4, chain tick 9. The file lasts 0.699 s. |
| Body hook | 13 | 0.078 s to end | Sharp first contact followed by a low body thud on local tick 3, chain tick 15. The file lasts 0.713 s. |
| Front kick | 14 | 0.055 s to end | The weight lands up front on local tick 5, chain tick 23. The file lasts 0.806 s. |
| Overhand | 11 | 0.077 s to end | A heavy low-mid strike trails into the recovery on local tick 6, chain tick 33. The file lasts 0.712 s. |

The score uses the five body hits only for confirmed contact. The air plays at 76%, 84%, 83%, 98% and 100% gain over the five steps. The contact takes keep their original speed and pitch. Each edit folds the source to mono, high-passes before trimming, fades its boundaries and levels the result. Brief look-ahead peak control retains the quieter body of the jab and hook. The six Oggs use 48 kHz mono Vorbis.

## Rebuild and audition

From the repository root, run `python tools/labs/moves/audio/brawl/build.py --source-dir "<folder containing the six WAVs>"`. The script defaults to the user's Downloads folder. It verifies the SHA-256 of every original before rendering. Append `--check` for a byte comparison against the published Oggs.

In the Moves Lab, select **Basic Brawl**, press **Play**, and toggle **target** to compare hits and misses. The individual step buttons play each movement on its own local clock. **Listen from** starts playback at the chosen strike's approach.

The original follow-through rises in the mix after 90 ms and then dies away naturally. The decoded swing stays within 35 dB of its loudest 15 ms window through 270 ms. The five impacts reach that threshold through 225, 330, 405, 285 and 345 ms respectively. The full chain measures −16.7 LUFS momentary maximum and −1.02 dBTP at unity, before the lab’s 0.64 master gain. The Moves Lab lets the last recording finish when auditioning a single step or the full chain.


---

# Magna’s fire magic

The five game mixes follow the timing and gain of the Moves Lab's Unreal fire score (`tools/sfx/build_magna_unreal.py`; every layer, source window and level is listed in unreal-sources.md). The fire layers are edited recordings from the Magic Spell SFX Pack Vol. 1 (Fire Magic Spell, Fire Burn) and the NaPH RPG Fantasy Sounds Bundle (Fire Whoosh, Fire Burning Loop, Small, Medium and Large Explosion), purchased marketplace packs in the CloverKingdom Unreal project; they were cropped, filtered, faded, leveled and given a short mono hall. The bat and impact recordings below were cropped, mixed to mono, retimed, faded and leveled for these casts and are unchanged from the earlier score.

| Recording | Credit and license |
| --- | --- |
| Magic Spell SFX Pack Vol. 1 | Unreal Marketplace pack (CloverKingdom) |
| NaPH RPG Fantasy Sounds Bundle | Unreal Marketplace pack (CloverKingdom) |
| [Hitting baseball w. wooden bat.wav](https://freesound.org/people/CGEffex/sounds/93136/) | CGEffex · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [2 High Quality Explosions](https://opengameart.org/content/2-high-quality-explosions) | Michel Baradari · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| [75 CC0 breaking / falling / hit sfx](https://opengameart.org/content/75-cc0-breaking-falling-hit-sfx) | rubberduck · [CC0](https://creativecommons.org/publicdomain/zero/1.0/) |
| [Concrete SMASH 2](https://freesound.org/people/magnuswaker/sounds/522099/) | magnuswaker · [CC0](https://creativecommons.org/publicdomain/zero/1.0/) |


---

# Phase 1 light magic of the boss knight

Status: lab only, generated by `python tools/sfx/build_knight_light_p1.py` (`--check` compares).

Every recording is from the Unreal SFX Lab (the user's purchased packs). Confirm the pack licence covers use outside Unreal before publishing. A cue at `beat - lead` ticks peaks on the beat.

| Stem | Sound | Lead (ticks) | LUFS | Recordings (pack: title, cut) |
|---|---|---|---|---|
| `knight_p1_sword_form` | One light sword forms (rising notes by rate) | 1 | -25.1 | NaPH RPG Fantasy Sounds Bundle: Glass 2-1, 0-0.4 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.7 s; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6, 0-0.35 s |
| `knight_p1_swords_hover` | The swords hang in the air, humming | 9 | -27.1 | Magic Spell SFX Pack Vol. 1: Positive Magic Effect 6-1, 0.1-0.45 s; Magic Spell SFX Pack Vol. 1: General Magic Loop 2, 1-2.1 s |
| `knight_p1_swords_commit` | The swords flare: two rising rings | 1 | -20.1 | NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.9 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.9 s; NaPH RPG Fantasy Sounds Bundle: Glass 2-1, 0-0.4 s; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.1-0.6 s |
| `knight_p1_sword_launch` | One sword is loosed | 3 | -21.3 | NaPH RPG Fantasy Sounds Bundle: Whoosh 9-2, 0-0.5 s; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-4, 0-0.5 s; NaPH RPG Fantasy Sounds Bundle: Whoosh Metal 3-1, 0-0.4 s |
| `knight_p1_sword_strike` | A sword sticks in the stone and bursts | 1 | -17.2 | NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-15, 0-0.5 s; NaPH RPG Fantasy Sounds Bundle: Rock Impact 09, 0-0.5 s; Magic Spell SFX Pack Vol. 1: Special Hit 2-4, 0.1-0.6 s; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9, 0.05-1.1 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.6 s |
| `knight_p1_whip_payout` | The cord of light runs out of his hand | 8 | -22.1 | Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.34-0.5 s; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 5-6, 0-0.75 s |
| `knight_p1_whip_sweep` | The whip cuts round through the air | 3 | -20.2 | NaPH RPG Fantasy Sounds Bundle: Whoosh 7-2, 0-0.6 s; NaPH RPG Fantasy Sounds Bundle: Whoosh 9-4, 0-0.6 s; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-1, 0.15-0.8 s |
| `knight_p1_whip_crack` | The crack, with a bright body | 1 | -16.5 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-4, 0-0.45 s; Magic Spell SFX Pack Vol. 1: Special Hit 3-1, 0-0.5 s; NaPH RPG Fantasy Sounds Bundle: Arrow Shot 1-3, 0-0.4 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.7 s |
| `knight_p1_ray_charge` | Light gathers at his hand | 21 | -21.2 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 7-2, 0.1-1.35 s; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.34-0.62 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0.02-1.2 s |
| `knight_p1_ray_fire` | The beam fires and burns down the lane | 1 | -15.3 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-3, 0-0.5 s; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 4-3, 0-0.7 s; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 1-4, 0.12-0.62 s; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 7-2, 1-1.7 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-1.2 s; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.3-0.9 s |
| `knight_p1_ray_scorch` | The burnt lane glitters and hisses out | 4 | -27.4 | NaPH RPG Fantasy Sounds Bundle: Sizzle 1-1, 0.1-1.3 s; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6, 0-0.6 s |
| `knight_p1_burst_gather` | Light is drawn in | 15 | -21.3 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-3, 0.04-0.8 s; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.34-0.54 s; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-2, 0.2-0.9 s |
| `knight_p1_burst_blast` | The ring of light blades detonates | 1 | -15.3 | NaPH RPG Fantasy Sounds Bundle: Medium Explosion 4-3, 0-0.8 s; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-4, 0-0.7 s; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4, 0-0.7 s; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-7, 0.04-0.9 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-1.2 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-1 s |
| `knight_p1_burst_shards` | The blades scatter and ring out | 2 | -24.1 | NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9, 0.05-1.2 s; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6, 0-0.5 s |
| `knight_p1_step_coil` | He coils: a short tense rise | 11 | -22.3 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 5-6, 0-0.75 s; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3, 0.34-0.48 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0.02-0.8 s |
| `knight_p1_step_zip` | He crosses the line in one tick | 2 | -20.3 | NaPH RPG Fantasy Sounds Bundle: Whoosh 7-3, 0-0.45 s; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-4, 0-0.45 s; NaPH RPG Fantasy Sounds Bundle: Whoosh Metal 3-1, 0-0.4 s |
| `knight_p1_step_arrive` | He arrives: a flash and a soft landing | 1 | -17.3 | Magic Spell SFX Pack Vol. 1: Special Hit 2-4, 0.1-0.6 s; NaPH RPG Fantasy Sounds Bundle: Glass 2-1, 0-0.4 s; NaPH RPG Fantasy Sounds Bundle: Body Fall 1-2, 0-0.6 s; NaPH RPG Fantasy Sounds Bundle: Dirt Run Surface 1-3, 0-0.5 s; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3, 0-0.7 s |


---

# Phase 2 and 3 light magic of the boss knight

Status: lab only, generated by `python tools/sfx/build_knight_light_p23_unreal.py` (`--check` compares).

Every recording is from the Unreal SFX Lab (the user's purchased packs). Confirm the pack licence covers use outside Unreal before publishing. A cue at `beat - lead` ticks lands on the beat. Cuts are in the builder.

| Stem | Sound | Lead (ticks) | LUFS | Recordings (pack: title) |
|---|---|---|---|---|
| `knight_p23_flash_open` | The book opens on a shimmer of light | 2 | -23.0 | NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; NaPH RPG Fantasy Sounds Bundle: Glass 2-1; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_flash_orbs` | Six orbs fly out on a rush of air, six notes | 7 | -21.3 | NaPH RPG Fantasy Sounds Bundle: Whoosh 9-4; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-2; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_flash_sight` | The sighting lines hum and climb | 13.6 | -21.3 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 7-2; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_flash_burst` | The hexagram flashes and splits the sky | 1 | -14.8 | Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-3; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 4-3; Magic Spell SFX Pack Vol. 1: Lightning Magic Spell 5-4; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-7; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_arrows_charge` | The sphere of swords rises and fills with light | 11.6 | -22.2 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3; NaPH RPG Fantasy Sounds Bundle: Draw Weapon Metal 2-2 |
| `knight_p23_arrows_volley` | Seven swords are loosed together | 3 | -19.2 | NaPH RPG Fantasy Sounds Bundle: Whoosh 7-3; NaPH RPG Fantasy Sounds Bundle: Whoosh 9-2; NaPH RPG Fantasy Sounds Bundle: Whoosh 9-3; NaPH RPG Fantasy Sounds Bundle: Whoosh Metal 3-1; NaPH RPG Fantasy Sounds Bundle: Whoosh Metal 3-3; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_arrows_rain_a` | Seven swords strike the ground as one | 1 | -16.0 | NaPH RPG Fantasy Sounds Bundle: Rock Impact 09; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 1-1; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-15; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-1; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-12; Magic Spell SFX Pack Vol. 1: Special Hit 2-4; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_arrows_rain_b` | Seven swords strike the ground as one | 1 | -15.9 | NaPH RPG Fantasy Sounds Bundle: Rock Impact 01; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 1-1; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-6; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-15; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-8; Magic Spell SFX Pack Vol. 1: Special Hit 2-4; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_arrows_rain_c` | Seven swords strike the ground as one | 1 | -15.9 | NaPH RPG Fantasy Sounds Bundle: Rock Impact 09; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 1-1; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-4; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-15; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-12; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4; Magic Spell SFX Pack Vol. 1: Special Hit 2-4; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_ring_tell` | The ring draws itself, humming tighter | 17.6 | -23.2 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 5-7 |
| `knight_p23_ring_clamp` | The cage locks shut, metal and glass | 1 | -18.0 | NaPH RPG Fantasy Sounds Bundle: Shield Metal 2-6; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4; NaPH RPG Fantasy Sounds Bundle: Glass 2-1; NaPH RPG Fantasy Sounds Bundle: Lockpicking 1-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_ring_hold` | The cage holds, shimmering | 14 | -27.2 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_ring_break` | The cage of swords breaks into light: glass, no metal | 1 | -20.2 | NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-7; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Glass 2-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_ring_thrust` | The lance drives through and the cage shatters | 3 | -15.8 | Magic Spell SFX Pack Vol. 1: Special Hit 2-2; NaPH RPG Fantasy Sounds Bundle: Whoosh 7-3; NaPH RPG Fantasy Sounds Bundle: Stab 1-3; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-1; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_punish_charge` | The sky fills: a deep swell under a choir of light | 38 | -18.7 | Magic Spell SFX Pack Vol. 1: General Magic Loop 4; Magic Spell SFX Pack Vol. 1: General Magic Loop 2; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 7-2 |
| `knight_p23_punish_fall` | The shaft comes down on them | 8 | -19.3 | Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 1-2; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 1-5; NaPH RPG Fantasy Sounds Bundle: Whoosh 5-5 |
| `knight_p23_punish_impact` | The shaft strikes: the signature hit | 1.2 | -13.8 | NaPH RPG Fantasy Sounds Bundle: Large Explosion 2-1; NaPH RPG Fantasy Sounds Bundle: Large Explosion 3-1; Magic Spell SFX Pack Vol. 1: Frost Magic Spell 2-3; Magic Spell SFX Pack Vol. 1: Lightning Magic Spell 5-1; NaPH RPG Fantasy Sounds Bundle: Glass Shatter 1-9; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: General Magic Loop 2 |
| `knight_p23_punish_ring` | The ring of light rushes past and burns out | 7 | -19.2 | NaPH RPG Fantasy Sounds Bundle: Whoosh 7-2; NaPH RPG Fantasy Sounds Bundle: Whoosh 9-4; NaPH RPG Fantasy Sounds Bundle: Sizzle 1-3; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_awaken_lift` | He rises as the light climbs into him | 24 | -20.3 | Magic Spell SFX Pack Vol. 1: General Magic Loop 4; Magic Spell SFX Pack Vol. 1: General Magic Loop 2; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 6-3; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3 |
| `knight_p23_awaken_flare` | Light bursts off him, a great push of air | 3 | -15.7 | NaPH RPG Fantasy Sounds Bundle: Whoosh 7-1; Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 1-3; NaPH RPG Fantasy Sounds Bundle: Medium Explosion 2-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: General Magic Loop 2 |
| `knight_p23_awaken_plant_a` | A sword of light plants itself in the ground | 0.6 | -21.1 | NaPH RPG Fantasy Sounds Bundle: Rock Impact 09; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 1-15; NaPH RPG Fantasy Sounds Bundle: Glass 2-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_awaken_plant_b` | A sword of light plants itself in the ground | 0.6 | -21.5 | NaPH RPG Fantasy Sounds Bundle: Rock Impact 01; NaPH RPG Fantasy Sounds Bundle: Metal Weapon Clash 2-4; NaPH RPG Fantasy Sounds Bundle: Glass 2-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3 |
| `knight_p23_awaken_settle` | The ring of swords rings out and settles | 10 | -25.1 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6; Magic Spell SFX Pack Vol. 1: General Magic Loop 4 |
| `knight_p23_mantle_don` | The mantle ignites around him | 2 | -19.3 | Magic Spell SFX Pack Vol. 1: Magic Cast Whoosh 1-3; NaPH RPG Fantasy Sounds Bundle: Fire Whoosh 1-1; NaPH RPG Fantasy Sounds Bundle: Magical Interface 11-3; Magic Spell SFX Pack Vol. 1: Positive Magic Effect 8-3; Magic Spell SFX Pack Vol. 1: General Magic Loop 2 |
| `knight_p23_mantle_loop` | The mantle hums, a seamless 40 tick loop | 0 | -30.1 | Magic Spell SFX Pack Vol. 1: General Magic Loop 2; Magic Spell SFX Pack Vol. 1: General Magic Loop 4; Magic Spell SFX Pack Vol. 1: Wind Loop 1; NaPH RPG Fantasy Sounds Bundle: Magic Chimes 1-6 |
| `music_p3_layer` | Phase 3 drums and choir over the boss loop (proposal) | | | NaPH RPG Fantasy Sounds Bundle: Medium Explosion 1-5; NaPH RPG Fantasy Sounds Bundle: Footstep Monster Large 1-1; NaPH RPG Fantasy Sounds Bundle: Shield Wood 1-10; Magic Spell SFX Pack Vol. 1: General Magic Loop 4 |


---

# Wild boar vocals

The fight lab uses recorded wild-boar calls for both the boar and the matriarch. Two different field calls give repeated charges different lengths. The two hurt cues come from separate examples of a squeal and a scream. The quieter recovery uses the low, breathy ending of the scream recording. The fight names describe where the edits play. The recordists observed animals in the woods and in wildlife parks.

| Lab cue | Native source excerpt | Edit |
| --- | --- | --- |
| Alert grunt | Swiss grunt, 0.012–0.299 s | A short, pulsing grunt. The upper harmonics carry its shape on smaller speakers. |
| Charge | Florida call, 4.265–4.920 s. Swiss grunt, 0.280–0.635 s. | A long nasal call with a low throat underneath, entering 30 ms later. |
| Second charge | Florida call, 2.495–2.855 s | A shorter, single call. Its naturally quicker attack marks a second rush. |
| Hurt squeal | Swiss squeal, 0.353–0.707 s | The pitched crest of the call and a short taper. |
| Second hurt call | Swiss scream, 1.611–1.942 s | A rougher crest with a softer high end and a 64 ms release. |
| Recovery breath | Swiss scream, 2.090–2.823 s | The low, uneven expiration after the high call. The upper cutoff is 1170 Hz. |

## Recordings and rights

**Anne-Laure Maigrot, Edna Hillmann and Elodie F. Briefer, *Encoding of Emotional Valence in Wild Boar (Sus scrofa) Calls* (2018).** The authors recorded 19 wild boars at four Swiss wildlife parks with a Sennheiser MKH 70 and a Marantz recorder. Their supplementary audio files correspond to the three calls illustrated in Figure 1. The included WAVs are the original archive members, renamed for the build. They are credited here and in each derived Ogg. The excerpts were trimmed, filtered, faded and leveled. The main charge also layers the grunt with a Florida field call. The Swiss recordings and their edits in this folder are available under CC BY 4.0. [Paper, Figure 1 and license](https://www.mdpi.com/2076-2615/8/6/85) · [Publisher’s original supplement](https://mdpi-res.com/d_attachment/animals/animals-08-00085/article_deploy/animals-08-00085-s001.zip) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

- Audio S1, grunt was supplied as `Audio S1 - (a) Grunt.wav`.
- Audio S2, scream was supplied as `Audio S2 - (b) Scream.wav`.
- Audio S3, squeal was supplied as `Audio S3 - (c) Squeal.wav`.

**Félix Blume, *Wild boars* (2021), FL-211203-001.** Blume recorded animals calling in the woods at Canaveral National Seashore in Florida, using a Schoeps CCM41/CCM8 pair and a Sound Devices MixPre-6. He released the field recording under CC0. The included source is the first five seconds of Freesound’s stereo high-quality preview, saved to FLAC for the offline build. The two selected calls are trimmed, folded to mono, filtered and faded. They keep the original pitch and speed. [Recordist’s release and license](https://freesound.org/people/felix.blume/sounds/612995/) · [Complete field preview](https://cdn.freesound.org/previews/612/612995_1661766-hq.mp3) · Included first five seconds · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)

## Rebuild and verify

Run `python tools/labs/fights/audio/boar/voice/build.py` from the repository root. Add `--check` to render from the four hash-checked source files in a temporary directory and compare every result byte for byte with the published cue. The build uses NumPy, SciPy, FFmpeg and the shared SFX helpers. It reports the duration, maximum 400 ms loudness and 4× oversampled true peak of each mono Vorbis file. Recipe and source hashes

The publisher’s ZIP has SHA-256 `918cffad5552f34520e945747b416dab3eb7db671f5586590d0b85da3925b1d8`. The complete Florida preview has SHA-256 `c998b2742b3fe267c7804c09bb5f599b02defa14d4eb0bb6c83469d27d151327`. To recreate its five-second source from that MP3 with FFmpeg 9.0.2, run the following command in a scratch directory.

```sh
ffmpeg -v error -i field.mp3 -map_metadata -1 -af atrim=start_sample=0:end_sample=240000 -ar 48000 -sample_fmt s32 -c:a flac -fflags +bitexact -flags:a +bitexact blume_wild_boars_first_5s.flac
```


---

# Boar footwork and body contact

Each run cycle follows four foot plants over 0.56 seconds. Three lighter recorded contacts cover the hind feet and three heavier contacts cover the forefeet. The fight chooses a new performance for each plant from that foot's group and keeps the recording at its native speed for the field boar. Hoof recordings, edits and listening files · Boar animation

A charging boar hitting the player has two takes with the weight and settling sound of a body landing on padding. Striking the boar uses two closer, shorter padded contacts. The fight chooses a take on the tick that damage is dealt. Impact recordings, edits and listening files

## Braking on dirt

When the boar runs past the player, its leading foot catches and drags through grass and soil. The 468 ms skid combines three CC0 recordings, folded to mono, filtered, faded and leveled. Listen · [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)

| Recording | Native excerpt used | Source |
|---|---|---|
| Joao_Janz, *Boots Dirt Foot Slide 1_2* | 0.265–0.729 s. Loose soil slides under the leading foot. | [Freesound](https://freesound.org/people/Joao_Janz/sounds/504283/) |
| Joseph Sardin, *Horse gallop, arrival, tall grass* | 8.801–8.876 s. Hoof contact on grass supplies the initial bite. | [BigSoundBank](https://bigsoundbank.com/horse-gallop-arrival-tall-grass-s1848.html) |
| bruno.auzet, *wild boars bassing by* | 23.765–24.043 s. Field-recorded vegetation moves behind the animal. | [Freesound](https://freesound.org/people/bruno.auzet/sounds/810908/) |

Other CC0 takes from the earlier audition are retained in the source library. [Joseph Sardin’s studio gallop](https://bigsoundbank.com/horse-gallop-s0611.html) · [FocusBay’s dirt fall](https://freesound.org/people/FocusBay/sounds/210867/) · [Independent.nu’s body hits](https://opengameart.org/content/37-hitspunches)

## Rebuild and verify

The recipe checks the bundled source hashes, builds the positional mono 44.1 kHz Vorbis files, and reports decoded level and true peak. Use `--check` to compare the outputs byte for byte. Build · Source hashes

```powershell
python tools/labs/fights/audio/boar/motion/build.py
python tools/labs/fights/audio/boar/motion/build.py --check
node tools/labs/fights/check-boar-sfx.mjs --preview
```


---

# Boar body-contact foley

When the boar runs into the player, the first sound is the contact of two padded surfaces. Underneath it, a recorded body landing on a sofa bed provides the weight of the collision and the sound of the cushion settling. When the player hits the boar, a single, smaller boxing-pad contact leaves a short slide. The two versions of each action use different performances at their recorded speed and pitch.

| Cue | Native source windows | Duration | Maximum 400 ms loudness | True peak |
| --- | --- | ---: | ---: | ---: |
| Charge into player | Sofa landing 12.838–13.222 s. Boxing targets 4.004–4.142 s, starting 1 ms into the cue. | 384 ms | −21.1 LUFS-M | −5.4 dBTP |
| Second charge into player | Sofa landing 49.670–50.066 s. Boxing targets 0.378–0.457 s, starting 1 ms into the cue. | 396 ms | −20.2 LUFS-M | −5.4 dBTP |
| Player strikes boar | Boxing targets 30.296–30.558 s | 262 ms | −24.9 LUFS-M | −5.9 dBTP |
| Second player strike | Boxing targets 18.588–18.852 s | 264 ms | −25.6 LUFS-M | −5.8 dBTP |

## Original recordings and rights

**Breezy2000uk, *Body Fall Drop Sit Down on Sofa Bed.WAV* (2021).** The recordist identifies the original as a soft body landing on a sofa bed. The two takes have different contact shapes. The first has a quick compression and the second shifts more gradually into the cushion. [Creator’s release and CC0 license](https://freesound.org/people/Breezy2000uk/sounds/608368/) · [Complete Freesound HQ preview](https://cdn.freesound.org/previews/608/608368_2626411-hq.mp3) · Bundled recording

**Ephisus, *body falls.wav* (2015).** Ephisus struck two boxing targets together and recorded their thuds and slides with a Zoom H4n. Four separate contacts from that reel supply the fronts of the two charges and both player strikes. [Creator’s release and CC0 license](https://freesound.org/people/Ephisus/sounds/266346/) · [Complete Freesound HQ preview](https://cdn.freesound.org/previews/266/266346_364527-hq.mp3) · Bundled recording

Both recordings are CC0 1.0, allowing commercial use, editing and redistribution. The bundled files are the complete HQ preview MP3s published by Freesound. SHA-256 for the sofa recording is `7702cbb4ba628483eef9adfa5acc0735784624791edc18444405d56366987709`. For the boxing targets it is `431b12566db6a841d6d436330eeb58602fb4563d7c158c905b6fb207abbe7c7c`. [CC0 terms](https://creativecommons.org/publicdomain/zero/1.0/)

## Rebuild and verify

The cuts retain the original contact and the settling movement after it. The recipe folds stereo to mono, resamples to 44.1 kHz, filters the material and fades the boundaries. The player-strike edits turn the trailing pad movement down slightly after 60 ms. The movement build encodes Vorbis with its shared 1 dB output trim. Contact recipe · Movement build

Run `python tools/labs/fights/audio/boar/motion/build.py --check` from the repository root to recreate the published files in temporary storage and compare their bytes. Levels above were measured after decoding. Ninety-five percent of total signal energy arrives by 252 and 306 ms for the two charges, and by 220 and 212 ms for the two player strikes.


---

# Boar running on earth

The boar's six footfalls come from six separate steps in TRP's 2011 field recording of a person running along a dirt path covered with leaves. TRP recorded it with a Sony M10 in Niagara-on-the-Lake, Ontario, and published it on Freesound under CC0. The field recording supplies the initial touch, the pressure on the earth and the rustle as each foot leaves. The Fight Lab supplies the four-foot gait. [TRP's recording and license declaration](https://freesound.org/people/TRP/sounds/577313/) · [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)

| Footfall | Native seconds | Contact | Crest after cue start | Decoded LUFS-M |
|---|---|---|---:|---:|
| 1 | 22.707–22.915 | Hind push, leaf brush | 55 ms | −26.4 |
| 2 | 25.276–25.497 | Hind push, strongest leaf friction | 50 ms | −27.1 |
| 3 | 28.710–28.925 | Hind push, softer brush over earth | 55 ms | −26.1 |
| 4 | 25.677–25.904 | Fore plant, pressure builds into loose leaves | 60 ms | −24.7 |
| 5 | 20.031–20.259 | Fore plant, quick load with a longer release | 30 ms | −24.3 |
| 6 | 21.610–21.842 | Fore plant, compact and bass-heavy | 45 ms | −24.8 |

The bundled input is Freesound's full-length HQ stereo MP3 preview. Its SHA-256 is `b4cb7d7e2b11c2b09491b48f128cc82f4b3339b8f388fb916010af4a443e17d0`. The authoring recipe folds the stereo pair to mono, removes rumble below 42 Hz with a second-order high-pass filter, excerpts each step at its original speed, and converts it to 44.1 kHz. It applies 4 ms entry and 18 ms exit fades and a single constant gain per performance. The shared motion build applies its final 1 dB trim and encodes mono Vorbis. [Source download](https://cdn.freesound.org/previews/577/577313_97550-hq.mp3) · Footfall recipe · Build and verification

In the decoded clips the strongest 5 ms window falls 30–60 ms after first playback. The preceding three footfalls reached that crest after 5–10 ms. The middle 90% of the new steps' energy spans 89–149 ms, and their individual true peaks range from −8.7 to −4.5 dBTP. Six consecutive charge cycles at the field boar's 0.56 s stride, four foot placements per stride, and 0.90 base gain measured −21.2 LUFS-M and −4.8 dBTP before voice and combat cues.
