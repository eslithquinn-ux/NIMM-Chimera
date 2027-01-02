# Technical notes

How Chimera works in detail, for developers and pack makers: engine, look, fix files, performance and tests.
For normal use, the [README](README.md) is enough.

## What's new in v0.10.12: words fit in the fusion viewer

`SpeciesInspectorScreen` makes long words smaller instead of cutting them or letting them touch, and the size button says "Size: grow soft". Client only, nothing else changed.

## What's new in v0.10.11: the Storybook look

- NIMM Core 0.14.0 has a second look for all screens, chosen in the phone under NimmSettings. The Lab follows it: `client/screen/Look.java` asks Core's `Storybook.fill` for the colour of every line and area that
  `Holo` and `ChimeraUi` draw past the game's own `GuiGraphics`. Everything else Core recolours by itself.
- Without NIMM Core, with an older one, or in the night look every colour stays as it was. Client only, the server can stay on 0.10.10.

## What's new in v0.10.10: ears and horns in the right place

Found while testing Lucario_2.0 fusions (Es, 2027-01-01: "yes pls fix it"): when a fusion keeps the base's own head, the donor's
head pieces (`placeCrowns` in `FusionGraft`) landed in the wrong place. On Charizard they stuck out of the snout (Lucario_2.0,
Pikachu, Eevee), Lucario's black head pieces stood up on top, and on Greninja Lucario_2.0's ears floated above the head.

- **Measured standing, not in the file's pose.** Both skulls and every piece were measured in the pose of the model file. Many
  files are only put upright by the idle animation: Charizard's head is modelled facing up (snout at +Y, horns hanging down), so
  "on top of the skull" in the file is the snout once it stands. Now everything is measured in `ModelStance` (the first moment of
  the idle animation), like the rest of the graft since 0.10.3. The inverse of the base skull's standing matrix takes it from
  there to the current frame. A skull or piece that the idle animation shrinks to nothing (Hatterene) falls back to the file's
  pose, or the piece is left out; without that, Skwovet + Hatterene drew NaN.
- **Only solid cubes make the skull box** (`solidBoxInModel`): Greninja's skull has a paper-thin fin standing 4 pixels above it.
- **Placed where the piece touches the head** (`anchor`): the point of the piece's cubes nearest the middle of the skull is
  mapped onto the base's skull, not the pivot. Lucario_2.0's ears hang from a pivot low inside his head and stand far above it.
- **No good spot, no piece** (Es, 2027-01-01: "if the mod cannot find a good placement it shouldn't place that part at
  all"). A piece whose contact point lies more than 1.5 skull sizes from its own skull (`FLOAT_NEAR`, `nearSkull`) is left
  out instead of being pulled onto the head. So is every piece when a skull can't be measured standing (Hatterene), and
  any piece whose matrix isn't finite. Pieces made to float near the head keep their gap, in skull sizes: MissingNo's
  >_ sign now hovers above the fusion's head as it does on him. Before, it was pulled down onto the head.
- All of it runs once per graft while fitting; nothing new per frame, nothing on the server.

## What's new in v0.10.9: new look of the screens

- **One look for all Nimmerland windows** (Es, 2026-12-31): Lab, album, viewer, inspector and confirm screens use night violet panels with
  a title bar, stripes that fade out, cut corners (top right and bottom left) and solid buttons. The gold filigree and the
  star chart picture are gone. Colours and shapes live in `Holo` (`panel`, `bar`, `header`, `background`) and `HoloButton`.
  Nothing moved and nothing works differently. The colours of donor, base and fusion are the same.
- `FusionStationScreen` draws the party cards in `renderBackground`: they are solid now and would cover the Donor and Base buttons.
- The viewer's key list shrinks to the window.
- Speed on a PC without a graphics card, 1920x1080, median per picture of the Lab with 5 Pokémon: 105.5 ms before, 105.8 ms after.
- **Broken rings** (`StageArt`, Es, 2027-01-01: "lets do chimera lab 6"): logo, Donor and Base platforms and the fusion circle are drawn
  from lines, no pictures. A short jump every 2.6 seconds, never on a slot or button. Es, same day: "can u make the fusion lines go away":
  the two curves from the platforms to the circle and the moving scan line are gone.
- **Centred by what is seen** (`ModelViewport.look`, Es, 2027-01-01: "i want all pokemon perfectly centered based on their model and size"):
  when a viewer gets another model it draws it once from the front and once from the side into a 256 x 256 picture that nobody sees, and
  reads which pixels are painted. Size and height come from the painted edges, the middle from the body: every column counts by the square
  of its painted height, so a tail or a wing tip hardly pulls. Stray sparks (under 1/30 of the longest line) don't count. In the Lab the
  lowest pixel stands on the platform (`standing`). Applies to Lab, album, viewer, inspector, fusion animation, and to any new mon by itself.
  Cost: 5 to 45 ms once per new model without a graphics card (about one frame there), nothing in the frames after it, nothing on the server.
  Trap: Cobblemon's `drawProfilePokemon` turns the rotation it gets around, so always hand it a copy.

## What's new in v0.10.8

Player report (MinakKru, 2026-12-31): a Physics Assembler (Create Aeronautics) on any part of the Lab except the bottom middle
left phantom blocks, one invisible block, and no item when that was broken. (0.10.5 to 0.10.7 are the NimmPhone branch.)

- **Cause 1:** the assembler starts at the block it touches and only takes neighbours that belong to it. Create knows that
  for beds and doors in its own code; there is **no block tag** for it. So it took one Lab part. `compat/CreateCompat.java`
  now answers for the Lab through Create's API (`BlockMovementChecks.registerAttachedCheck`): all six parts come along, also
  when glue touches only one of them. Only loaded with Create installed, which stays optional.
- **Cause 2:** `ChimeraLabBlock.onRemove` deleted the other five parts as soon as one was picked up, as if it had been
  broken. The game doesn't send block changes to players in that moment, so they kept seeing blocks that were gone. A part
  that is only moved (`moved`) now leaves the others alone.
- **Only the core draws the Lab and drops the item,** so a torn off side part was invisible and gave nothing. Breaking such a
  leftover (a part without its core) now drops the Lab. One Lab can't give two: normal breaking takes all six parts at once.
- Fusing at a Lab on a moving build works: distance check and animation message are right there (Sable translates them).
- Server only: players can stay on 0.10.4.

## What's new in v0.10.7

- Fusion Lab in narrow, high windows (4:3, 640x480): heights have their own unit `v`, and both panels get wider (`roomy`) where a unit
  is hardly more than a screen pixel. 16:9 windows from 854x480 up look as before, apart from a chip that shows only the name when
  role and name don't fit together.

## What's new in v0.10.6

- **Turning and zooming** (`ModelViewport`, so Lab, album, viewer, inspector and the classic screens): a model only moves while the
  mouse is held, it no longer turns by itself. It turns like a ball under the mouse (a quaternion in screen space, angle = way /
  drawn radius), so its front goes exactly where the mouse goes, also up and over. The wheel keeps the point under the mouse in
  place, on the way out the model returns to the middle. The right button still moves it.
- **No covered or cut words** (Es, 2026-12-31): `Holo.drawIn` makes a long text smaller instead of ending it with "…"
  (`FusionScreenLayout.centered`/`fitted` in the classic screens). The hover box sits between the two pads and never grows out of
  that room, long texts get smaller, a refusal is shown there too. Names and levels under the pads are two lines, not wider than the room beside
  the fusion's box. The four fields at the bottom right are taller, stats and body parts moved up. At most six rows
  of body parts, then "3 more parts" with the list on hover.
- Client only, a server can stay on 0.10.5.

## What's new in v0.10.5

- **Fusing from other items:** `FusionStation.openWith(player, carried)` opens the portable screen for an item with a Fusion Injector built in.
  `carried` is asked again on every button, like the injector itself. NIMM Core's NimmPhone calls it by name (Fusion app), so
  keep the name and the two parameters. Nothing else changed, prices and checks are the same.

## What's new in v0.10.4

- **Hover help shows its whole text** (`FusionStationScreen.renderInfo`). The box cut everything after three lines, so
  the end of the Chimera and Chaos texts was missing at bigger GUI scales. A long text now gets a wider box (up to 330
  units instead of 230) and as many lines as it needs. Client only, the server can stay on 0.10.2.
- **Small windows:** with a big GUI scale the Lab's text stayed bigger than its boxes and ran over the frame. It now shrinks with the
  layout down to two screen pixels per font pixel (`textScale()`),
  and the small labels keep 3/4 of the normal size there (`Holo.size`).

## What's new in v0.10.3

Es, 2026-12-30: "make sure that if we fuse that the animations work together", after a Lucario fused with another Lucario
moved weirdly. Older than any Nimmermore update: every Chimera and Chaos Fusion had it (Base Fusions have no donor parts).

- **One clock.** The donor's parts ran on Cobblemon's `FloatingState`, which adds the partial tick in every frame: the more
  FPS, the faster (about 1.5 times at 60 FPS, 3.6 times at 144), never in step with the base. Now they have their own
  `DonorState` (`FusionGraft`), always set to the base's time. It also no longer plays the donor's animation sounds
  through the menu at full volume.
- **The parts hang from the base.** Both models are fitted together once, standing still (`client/model/ModelStance.java`:
  every bone in the first moment of the idle animation). From then on the head follows the base's head bone, wings and
  other parts its trunk, the tail its tail bone; the donor only adds the part's own movement (wing beat, tail swing,
  blink). Before, they kept the direction they have in their own model while the base bent, lay down or fainted.
- **The same thing at the same time.** The donor's pose is chosen by the fusion's own pose type, with its conditions
  (battle, sprint, water) asked of the fusion, and glides over like the base's. Attacks, cries, recoil and fainting play on
  both (`PosableStateMixin`, `PokemonClientDelegateMixin`). A donor without such an animation goes along with the base.
- **Tails that a model shrinks to nothing** (Koraidon's, Ekans's asleep) broke the placing maths and vanished on the
  fusion. They now show at full size.
- A model that can't be posed on its own is placed anew in every frame, as before, with one warning in the log.
- Players only: nothing changes on the server, and saved fusions stay as they are.

## What's new in v0.10.2

Es, 2026-12-29: everything "should run on a toaster". Nimmermore now packs the pictures of its Pokémon tightly (every
different piece only once), which halves the graphics memory they need.

- **Fusions keep their colours** (`client/texture/PictureColours.java`): the palettes choose colours by how much of the
  picture and the model each colour fills, and that is different in a packed picture. So Nimmermore puts the numbers of
  the original beside it (`<picture>.png.colours`, one line per colour: ARGB, faces that show it, pixels), and Chimera
  counts with those. Without that file a picture is counted as before. If a resource pack brings its own picture, the
  numbers of another pack are ignored.
- **No blur behind the album, the fusion viewer and the confirm screens:** the game's blur took longer than everything
  else on them. The world behind is still darkened. Time to draw on a PC without a graphics card: album 60 to 0.6 ms,
  viewer 58 to 3 ms. The Lab screen needs 16 ms, about as much as Cobblemon's PC (17 ms), nearly all of it for its live
  Pokémon.
- Players only: nothing changes on the server, and saved fusions stay as they are.

## What's new in v0.10.1

Es, 2026-12-28: players who replaced an old fusion since the switch should get a copy of it.

- **Copies of replaced fusions** (`compat/pf/PfRestore.java`): when an old Project Fusion fusion can't be repaired because
  it was separated, fused anew or a part evolved, its owner gets a copy from the backup, see
  [below](#repairing-fusions-converted-before-v0100).
- **A copy is a fusion like any other** and can be separated too (Es's choice), so such a player can end up with both
  Pokémon twice. Once per old fusion, never again.

## What's new in v0.10.0

Es, 2026-12-28: "make the Basic Fusion the one which replaced the old project fusion mod exactly how project fusion
worked", after a player's bug report (patchy colours, lost abilities and types, lost shiny, endless "loading").

- **Base Fusion follows Project Fusion's rules** (`fusion/BaseFusion.java`, MIT, written from scratch):
  - The **body goes on living**. Level and progress to the next one, IVs (also hyper trained), EVs, moves, friendship,
    ball, Tera type, cosmetic and held item come from the body. The head's moves go to the bench.
  - **Stats:** `2 * strong / 3 + weak / 3` (each rounded down, at least 1). The head is strong in HP, Sp. Atk and
    Sp. Def, the body in Attack, Defence and Speed.
  - **Types:** head's first (Flying for a Normal/Flying head), then the body's second or only one.
  - **Name:** first half of the head's, last half of the body's, six letters each at most.
  - **Ability and nature** are picked, the body's are preselected. Wonder Guard comes with 1 HP, also in battle.
  - **Shiny or alpha** if one of the two is. Healed after fusing.
  - **Separating** shares the experience earned together, half each, an odd point goes to the body.
  - **Different on purpose:** gender stays the head's (the look needs it); if only the head holds an item, the fusion
    keeps it; third types (Soul, Glitch) stay; megas, Soulbond and evolving work as in every tier.
  - Chimera and Chaos Fusions keep their own rules.
- **Cleaner colours** (`client/texture/BasePalette.java`, `ModelTexels.java`): the body's colours are grouped by the
  area they cover on the model, not by their number in the picture, and each group takes a head colour of similar
  brightness and share. No more patches. About 7 ms per texture, once, then cached. Same style as Project Fusion's,
  not pixel for pixel. Mean colour distance to it on 8 pairs: 0.156 before, 0.029 now.
- **No endless "loading":** the Lab asks again every 1.2 s, six times at most, then says that the server didn't answer.
- **Alpha survives separating** in every tier (Cobblemon's `Pokemon.loadFromNBT` forgets it, `FusionData.load` adds it).
- **Cosmetic items** are no longer doubled or lost when separating.
- **Project Fusion's fusions** are converted with everything they had, see [below](#replacing-project-fusion-v040).

## What's new in v0.9.1

- **Minecraft's normal font** in every Chimera screen (Es, 2026-12-27: "change the chimera UI font to something better
  readable", then after a sheet of 7 fonts: "cant we just do regular font?", "nothing fancy"). `Holo` keeps its text
  sizes (XS..HERO) but draws them all with the default font: S/M/L at 1x so they stay pixel-sharp, TITLE 1.5x, HERO
  2x, XS about 3/4 rounded to whole screen pixels (2 of 3 at GUI scale 3). Marcellus, Cinzel Decorative, their font
  JSONs, the OFL texts and `FontSetMixin` are removed (the jar is about 150 KB smaller). Longer labels now fit, e.g.
  "Donor · Ceruledge" in the body-part buttons.
- **No more cracks in the corners** (Es: "little cracks in the corners fix it it should be glowing all around"):
  `Holo.stroke` now closes every bend with a round join (`Holo.join`/`ring`): solid core, soft edge and glow, so the
  neon frame glows all the way around. Checked at GUI scale 3 on the panels, mode buttons and Donor/Base buttons.

## What's new in v0.9.0

- **Darkzor-style Chimera Fusions** (Es, 2026-12-26, showing Infinite Fusion's hand-made Darkzor: "is it possible to
  make the mod be able to do it on its own?"). Chimera Fusions now recolour by role with `RolePalette`: each
  texture's colours are grouped into materials (one hue family each, plus one grey group); materials are ranked by
  area (greys count 0.6, so Lucario reads as blue but Umbreon as black) and the base's n-th material takes the
  donor's n-th, every shade keeping its place on the dark-to-light ramp. Small strongly coloured spots (eyes, gems,
  under 1.5 %) take the donor's most saturated spot. Near-black outlines and near-white shines stay. Base Fusions
  have their own colours (v0.10.0). Cached like every fusion texture (key prefix `role|`).
- **Signature feature first:** in a Chimera Fusion the donor's biggest part that fits (crown, back decoration or
  tail, by cube volume, `FusionGraft.signature`) is always expressed first (`ChimeraGenome.expression(majors, first)`),
  so even a Common one shows it. Rarity still decides how many more parts come.
- **Fusion particles and layers in the fusion's colours** (Es: "all fusions who have particles or flames etc will
  always adjust the colors to fit the model"). When a fusion texture is made, how its colours changed is kept
  (`FusionParticles`, at most 64 colour pairs). Particles a fusion's own animations spawn (`BedrockParticleKeyframe`)
  are drawn from a grey copy of their picture (`GreyParticleSprites`, a sprite source added to the particle atlas
  by `assets/minecraft/atlases/particles.json`, made once at resource load) and tinted with the mapped colour at
  their old brightness. Body layers (flames, glow, emissive parts) get repainted copies (`FusionGraft.recoloredLayers`,
  `FusionTextures.layerFor`), cached per layer picture and fusion texture. Attack and Poké Ball effects keep
  their colours.
- **MissingNo. fusions are pure Glitch** (Es: "the fusion will always only be glitch too"): `FusionCorruption.types`
  is used by `FusionFacts`, Showdown species data and the Lab preview; no extra types are added and the Lab offers
  no typing to pick. If the Glitch type is missing on a server, the normal typing stays.
- **Splitting a MissingNo. fusion costs 1,000,000** (Es: "it can be split but its expensive 1 mil for each split"),
  in the Lab and with the injector (checked before the injector is used). `corruptedSeparate` in
  `nimm_chimera_prices.json`. Creative stays free. Other fusions still separate for free.

- **Stellar Pokémon can't be fused** (Es: "stellar pokemon cannot be fused"). See "Stellar can't be fused" below.

## Stellar can't be fused

- **Who:** every Pokémon with Nimmermore's `stellar` typing, as donor or base, whatever species or mod
  (`FusionSouls`). A Stellar Tera type doesn't count. No list to keep up: a new Stellar mon is blocked by itself.
- **Where:** the Lab and injector screen refuse to pick it, the server checks again before every fusion and re-fusion
  (before any money is taken, and once more after the animation, with a refund), and so does `/fusionmon spawn`.
  Separating is never blocked. Project Fusion fusions are still converted, so nothing gets lost.
- **What the player sees:** one of five random lines, never the same twice in a row, for 5 seconds in a gold box over
  the stage (`message.nimm_chimera.soulless.1` to `.5`; for more lines raise `FusionSouls.LINES`).
- **Cost:** a look at one or two types when a Pokémon is picked or a fusion starts. Nothing ticks, nothing extra is sent.

## What's new in v0.8.0

- **MissingNo. corrupts the mon** (Es, 2026-12-26). See "MissingNo. corruption" below.

## MissingNo. corruption (v0.8.0)

Es: "everytime any missing no version gets fused its always chaos fusion as well as it will be a deranged version of
the mon with glitch effects", "its like missingno corrupts the mon", for all mons "even newly added ones that come
from datapacks or mods".

- **Who corrupts:** `corruptorSpecies` in `config/nimm_chimera.json`, default `missingno:missingno` and
  `missingno:missingno_admin` (the new Nimmermore MissingNo. keeps these ids, so every look and the mega count).
  Donor or base, either way. Server side only; clients learn it from the aspect `chimera-corrupted`.
- **Always Chaos:** the Lab locks Base and Chimera for such a pair (hover text "MissingNo. refuses to be tamed"), the
  server turns any other tier into Chaos, and `ChimeraOptions.mode` reads Chaos for every corrupted fusion, also one
  saved with another tier. Price and stats are the normal Chaos ones (Chaos price band, +10 % stats). Since v0.9.0
  the fusion is pure Glitch and splitting costs 1,000,000.
- **Look, for any species:** `CorruptedPixels` corrupts the fusion's texture (any size, any UV layout): blocks swap
  places, some become the purple/black missing-texture checker or MissingNo. data colours, a few go missing, short
  scanlines shift. Empty UV space stays empty. The pattern comes from the fusion's genome seed (the same on every
  PC) and is made once per texture and cached with the other fusion textures. Grafted body parts get it too.
- **Glitches while drawn** (`FusionGlitch`, client only): about every second a body part snaps a few pixels out of
  place for 90 ms; now and then the whole mon jumps sideways or stretches; small purple, magenta, cyan, black and
  white glitch squares drift off it in the world. Nothing ticks: it only runs while the fusion is on screen.
- **Name:** about a third of the letters are glitched (`Missizard` becomes e.g. `%issiza#d`), worked out once per
  fusion and remembered (`FusionFacts`), also shown in the Lab.
- **Animation:** the Chaos animation with pixel tears instead of glass, MISSINGNO./ERR 0x00/Lv.██ junk flashing
  through, the mon tearing in slices, a glitched title, and at the end everything falls apart in squares.

## What's new in v0.7.1

- **No idle work:** Chimera does nothing while nothing happens to a fusion: no timers, no scans. A fusion works out
  its types, name, forms and evolutions once and remembers them until it changes (see Performance).
- **Restart check:** after a server restart each player's fusions are checked once, when the player first joins;
  broken parts (a species from a mod that was removed) go to the server log only, players get no message.

## What's new in v0.7.0

- **Three tiers** (Base, Chimera, Chaos) with their own price bands and their own fusion animations (below).
- **Both parts go mega**, up to **three types**, evolution inside every tier.
- **Alchemy look** for every screen (gold frames, star chart; replaced in 0.10.9); every screen closes with **Escape**
  and has an **X**.

## Three fusion tiers (v0.7.0)

Es's tiers (2026-12-25). Every tier uses a **Donor** and a **Base** (no more "Head/Body"):

| Tier | What it does | Price band |
|---|---|---|
| **Base Fusion** | Works like Project Fusion (rules in [v0.10.0](#whats-new-in-v0100)): the base's own model, shape and animations, painted in the donor's colours. Nothing grafted, works with every model. | 0 .. 100,000 |
| **Chimera Fusion** | The Infinite Fusion look ("Darkzor"): the base keeps its **whole form** (model, skeleton, animations), takes the donor's colours, and the donor's **features grow onto it**: horns, ears, hair, manes, crests on its own head; wings, spikes, fins on its back; the donor's tail. Each feature keeps its spot on the skull, stretched to the base's skull and sized to its head. The genome decides how many (Common 1 .. Legendary all). The base's own feature of the same kind (its horns, its ears) makes room. Works with almost every pair; a pair where nothing fits is still the base in the donor's colours. | 100,000 .. 500,000 |
| **Chaos Fusion** | Anything goes: the donor's head, tail, arms & legs, every kind of extra part, and **horns, ears, hair, crests as their own genes** (so the donor's horns can sit on the base's own head). The donor's whole head and single head features exclude each other (the head brings its own). **+10 % base stats** (`chaosStatBonusPercent` in `config/nimm_chimera.json`, on top of `statBonusPercent`; synced to players, used in battles and the summary). | 500,000 .. 1,000,000 |

Fusions saved before the tiers keep their look: old Head/Body fusions are Base Fusions, old Chimera fusions are
Chaos Fusions (saved names `BASE`, `MERGE` = Chimera, `CHAOS`). The Lab screen picks the tier with three buttons
(Base mint, Chimera lavender, Chaos rose); the Gene Analysis lists head features as e.g. "Horns (head)".

**Every tier has its own fusion animation** (v0.7.0, Es: Chaos chaotic and breaking the 4th wall, Chimera the
prettiest, Base basic but still a wow). Client only, click or press a key to skip:

- **Base Fusion** (about 3 s): donor and base stand on two gold rings, the donor dissolves into streams of light that
  pour into the base, a gold shockwave pops, the fusion bounces out and a gleam of light sweeps across it.
- **Chimera Fusion** (about 5 s): a transmutation circle draws itself (Roman numerals, hexagram), the two souls
  spiral inwards trailing violet and blue ribbons, petals of light bloom open, and the fusion rises in god rays with
  motes floating up.
- **Chaos Fusion** (about 5 s): the screen shakes and glitches, the two slam together and **crack your screen like
  glass** with their energy alone; a second surge of energy from the fusion cracks it again and shards fall out
  into a red void, then the whole broken
  screen falls off in pieces so you see the fusion clearly.

## Chimera Lab (v0.4.0)

Chimera replaces **Project Fusion** on Nimmerland. Fusing happens at the **Chimera Lab**, a 3 wide x 2 tall machine
(placed as one block), or anywhere with the **Fusion Injector**, its portable version. Both open the same screen and
**cost Poké dollars** (CobbleDollars). Search **fusion** in EMI/JEI to find everything (tooltip line, and the item
tag `#nimm_chimera:fusion`).

| Recipe | Pattern |
|---|---|
| **Helix Core** | diamond block in the middle, echo shards in the corners, amethyst shards on the sides |
| **Chimera Lab** | tinted glass / Helix Core / tinted glass, netherite ingot / Cobblemon Healing Machine / netherite ingot, 3 iron blocks |
| **Fusion Injector** | echo shard on top, amethyst / diamond / amethyst, netherite ingot handle at the bottom (reusable, not used up) |
| **Chimera Ball** x4 | 4 Ultra Balls around 1 echo shard |

**Look (v0.5.0, "dark alchemy", Es's pick):** the Lab is an alchemist's altar: two round glass flasks (head =
lavender, body = blue) held by gold claws, glass tubes into a gothic gold arch, and a floating crystal on a
transmutation circle with three rings turning around it. Round parts are built from 16-sided pieces. The injector
(32 px), the Chimera Ball and the mod icon match it (gold filigree on a night sky). The screen got its own
holographic look in v0.6.0 (below).

**Animations (v0.5.0):**

- **At the Lab, for everyone nearby:** fusing makes both flasks pour beams of light into the crystal while the rings
  speed up, then a flash and sparkles (3.2 s). Separating makes the crystal shake and the rings spin backwards, then
  a crack, a flash, and beams back into both flasks (2.8 s). Drawn only on players' PCs; the server sends one tiny
  message per fusion.
- **Closing:** every Chimera screen (Lab, animations, album, viewer, inspector, the classic confirm screens) closes
  with **Escape** at any time and has an **X** in the top-right corner (v0.7.0, Es). Other keys and clicks skip an
  animation to its end.
- **In the screen:** fusing plays the animation of the fusion's tier (see "Three fusion tiers"). Separating plays the reverse (the fusion shakes, cracks, and head and body
  fly out into their own rings), then you are back in the Lab screen. Click or press a key to skip.

**The alchemy look (v0.7.0, Es: "more alchemy style and less modern"):** text is Minecraft's normal font since
v0.9.1 (Marcellus and Cinzel Decorative from v0.7.0 to v0.9.0). Panels have a double
gold frame with a flourish in every corner and a centred header between filigree lines, buttons are engraved plates
(the Fuse button is gold), and the background is a warm ink night sky with a faint engraved star chart.

**The screen (v0.6.0, "cyberpunk alchemy, holographic", Es's pick)** fills the whole game window: a night-sky
background, glass panels with thin glowing edges, holograms, in the **Chimera Lab block's own colours** (gold
frames, ink-blue glass, lavender for the donor/head, blue for the base/body, mint for the fusion), and smooth vector shapes instead of pixel art. Text
was **Cinzel** and **Cinzel Decorative** in v0.6 (Marcellus since v0.7.0), small so the models get the room. It scales to any window size and GUI scale (checked at 1280x720, 1920x1080
at GUI scale 3 and 4, and 2560x1080 ultrawide: wider screens get a wider stage).

- **Party (left):** each Pokémon shows its **head portrait** like Cobblemon's own party. In Chimera mode the buttons
  say **Donor** and **Base**, in Head/Body mode **Head** and **Body** (written out, not single letters). **Edit**
  opens a fusion. Fusions show what they are made of.
- **Stage (centre):** the donor and the base stand as holograms on their own pads, the fusion big on a turning
  holographic transmutation circle (drag a model to turn it, scroll to zoom). Below: name, level, type chips, and
  the **Fuse** button with the **price on it** (Swap and Cancel beside it; on a fusion: Back, Swap, Re-fuse,
  Separate, Cancel). Fusions you never made show as a silhouette.
- **Gene Analysis (right):**
  - **Mode:** **Head/Body** is like Project Fusion's colour fusions: the **body's model and animations, painted in
    the head's colours** (palette matching), nothing grafted, works with every model. **Chimera** is random
    body-part genes: the **Base** keeps its body, skeleton and animations, the **Donor** gives parts. The genome
    (fixed per pair, so preview = result, no reroll) picks how many: Common 1 part, Uncommon 2, Rare 3, Epic 4,
    Legendary all that fit. **The head is a part too.** Head accessories (horns, ears, manes) come with the head.
  - **Genome rarity** with five marks.
  - **Body parts:** which part comes from which Pokémon (head, tail, wings, arms & legs, fins..., body & skeleton,
    colours), read from the real preview model, so it always matches what you see.
  - **Base stats** of donor, base and fusion side by side.
  - **Typing** (Auto or any two types of the parts), **nature** and **ability** (from donor or base).
- **Top and bottom:** the title "Chimera Lab" with the subtitle "Fuse two souls", and "Nimmerland SMP" at the
  bottom.
- **Hover help:** point at anything for a short explanation in one small Jade-style box at the top of the screen, always
  with its whole text.
  It never covers the models or the result.
- **Separating is always free.** Re-fusing costs part of a fusion's price (`refusePercent`).
- Creative mode is free. Without CobbleDollars installed, fusing is free.
- Sneak + right-click with the injector still opens the Fusion Album.

### Prices

Expensive on purpose. Since v0.7.0 every tier has its own **price band** (Es: "set prices ... can vary in between
that range"), and every number is in `config/nimm_chimera_prices.json`:

| Tier | Default band (keys) |
|---|---|
| Base Fusion | 0 .. 100,000 (`baseMin`, `baseMax`) |
| Chimera Fusion | 100,000 .. 500,000 (`chimeraMin`, `chimeraMax`) |
| Chaos Fusion | 500,000 .. 1,000,000 (`chaosMin`, `chaosMax`) |

Where a pair lands inside its band comes from its strength:

```
strength = base x (1 + average level / levelDivisor) x (fused base stat total / statsReference) ^ statsPower
           x legendary / mythical / ultra beast / paradox (per part) x shiny x Glitch/Soul x genome rarity
price    = bandMin + min(1, strength / strengthForMax) x (bandMax - bandMin), rounded
```

Defaults: base 5,000, level 100 = x5, legendary x4 per part, shiny x2, Glitch/Soul x3, Legendary genome x8,
`strengthForMax` 1,000,000. Weak low-level pairs sit near the bottom of their band, strong legendary or shiny pairs
reach the top. The server checks and takes the money in one step when you press Fuse, and gives it back if the
fusion can't happen after the animation.

### Chimera Ball

A Cobblemon Poké Ball in the Lab's look. Its only perk: **3x catch rate on every Pokémon** (an Ultra Ball is 2x).
Pokémon caught in Project Fusion's Fusion Ball show the Chimera Ball once PF is removed.

## Replacing Project Fusion (v0.4.0)

Remove the Project Fusion jar and add Chimera. Everything happens when chunks and players load, so nothing scans the
world and there's no lag spike:

- **PF fusions** in a player's party and PCs become **Base Fusions** when they log in. Since v0.10.0 everything stays:
  slot, id, level, nickname, moves, friendship, item, ball, IVs, EVs, ability, nature, types, stats, shiny, alpha.
- **PF Fusers become Chimera Labs** on the same spot, facing the same way. Pokémon inside go to the owner's **PC**
  (also while they're offline). A finished fusion comes back once; otherwise head and body. Each one is removed
  from the machine as soon as it's in the PC, so nothing is copied or lost. If the PC is full or the owner unknown,
  the machine waits and tries again later. If a Lab doesn't fit, a barrel with the Lab item stands there.
- **Mutation Chambers** become barrels with everything that was inside.
- **Every other PF block, item and fluid** becomes a vanilla one (ores → stone, splicestone → stone family,
  chimerite gear → netherite gear with enchantments and trims kept, fluids → water...). The full list is in
  `config/nimm_chimera_pf_replacements.json`, written on first start; edit a line to change it.
- Wild fusion spawns, ores, liquids, genomes and the Geneticist villager are gone (villagers become jobless).
- With Project Fusion still installed, none of this runs, so both can sit in a test pack.
- **Before the switch:** back up the world and try it on a copy first.

### Repairing fusions converted before v0.10.0

Older versions dropped ability, nature, types and the shiny or alpha look of one part, and averaged IVs and EVs.

- **Without a backup:** at the first login shiny, alpha and better IVs and EVs come back from the two saved parts. The
  ability, nature and types picked in Project Fusion were not saved, so they can't.
- **With a backup** (`compat/pf/PfRestore.java`): put the world's `pokemon` folder from before the switch in the
  server's main folder. Its name has to start with `old-pokemon`. It is read once at the start, in the background.
  At login each fusion is matched by its id and restored, 3 per step in spare time. Levels, training and moves since
  then stay.
- **Replaced since the backup** (v0.10.1): separated, fused anew, or a part evolved. The player who had the fusion in the
  backup gets a copy of it, as it was then, into the PC. At least one of its two Pokémon has to be with them still, alone
  or in another fusion; if both are gone (released, traded), there is only a line in the log. A copy has new ids, also
  for its saved parts, and holds no item. What the head held before it was fused goes to the player's inventory. With a
  full PC the copy waits for the next login.
- Every fusion is repaired once (saved with the world), so nothing can be doubled. The replaced versions are kept in
  `old-pokemon.../replaced`. Fusions changed since the backup stay as they are.
- The folder can go once everybody has joined.

## Megas, Soulbond, typing and evolution on fusions (v0.3.1, v0.7.0)

- **Mega Evolution** (needs Mega Showdown): a fusion mega evolves if either part has a mega and holds its stone,
  in every tier. **Both parts go mega (v0.7.0, Es's rule):** the stone's part turns mega, and the other part turns
  into its own mega too if it has one (its first mega stone's form, e.g. Mega Charizard X), with no second stone
  needed. Out of battle, in battle (the battle species is both megas fused) and when re-fusing parts that were mega.
  Everything turns back together. Typing, stats and the battle species follow the megas. Tested in the cloud
  client with Mega Showdown 1.4: Charizard > Venusaur holding Charizardite X became Mega Charizard X > Mega Venusaur,
  Blastoise > Charizard holding Charizardite Y became Mega Blastoise > Mega Charizard Y, both turned back.
- **Soulbond** (needs a Nimmermore build with the Soulbond hook, `dev.nimmermore.SoulbondProvider`): a fusion can
  Soulbond if either part is a Soulbond mon. Nimmermore does the rest exactly like for a normal Soulbond mon
  (255 friendship, battle button, wheel, `/soulbond`, Soul Evolution effect, turning back after battle). Chimera
  changes the right part: the head transforms in place, or the body gets its Soulbond form under the other head,
  and the fusion gets the Dreambound ability (its old ability comes back when it turns back). In battle it becomes
  its own Soulbond fusion species. Without Nimmermore, or with an older one, nothing changes.
- **Up to three types (v0.7.0):** the Lab offers a third type field when the two parts bring three or more different
  types. You pick up to three, in order; exclusive types (below) always come along and count towards the three, so
  a fusion never has more than three types. The battle species carries the picked typing.
- **Evolving:** a fusion that can still evolve evolves through its parts: the donor or the base evolves inside the
  fusion and it stays fused (in every tier).
- **Exclusive typings stay:** a part with an extra typing (Nimmermore's Soul on Soulbond mons, or any third type
  a mod adds to a form) passes it on to the fusion, as head or as body, in and out of battle, whatever typing was
  picked in the Fusion Station.

## What's new in v0.2

- **Genome:** every new Chimera gets a permanent seed and a genetic rarity (Common 50%, Uncommon 28%, Rare 15%,
  Epic 6%, Legendary 1%). The rarity decides how many of the donor's parts show:
  Common = head + colours, Uncommon = + horns/ears/manes, Rare = + one part group (wings, tail, fins, limbs...),
  Epic = + two, Legendary = everything that fits. Only parts that fit the host are ever picked.
  Same two Pokémon, different seed, different Chimera. `/fusionmon info <slot>` shows the genome.
- **Fit checks:** inherited parts can't grow far past the grafted head's size (no more giant fins and shells on
  bulky hosts), and head accessories on round "body-is-head" hosts are capped.
- **Animations follow the host:** donor parts play the donor's walk/fly/swim/sleep animation when the host does,
  instead of always the standing idle.
- **Colour fix:** big white areas (Voltorb, Togekiss...) now carry over to the fusion.
- **Per-species fix files:** see below.

## Per-species fix files

Resource packs can tune any species with `assets/<namespace>/chimera_anatomy/<species>.json`:

```json
{
  "head_scale": 0.8,
  "part_scale": 0.7,
  "tail_scale": 1.0,
  "gives_tail": true,
  "gives_parts": true,
  "never_give": ["tongue"],
  "keeps": ["wing"],
  "head_bone": "skull_main",
  "tail_bone": "tail_base"
}
```

`head_scale`, `part_scale`, `tail_scale`, `gives_*` and `never_give` apply when the species is the **donor**;
`keeps` (part groups such as `wing`, `tail`, `fin`, `limbs`) applies when it is the **host**.
`head_bone` and `tail_bone` point the engine at the right bones in models with unusual bone names, in both roles.
All fields are optional.

## Works with any Pokémon

Chimera keeps no species list. It reads whatever Cobblemon has loaded: Cobblemon species (including future ones),
addon mods, datapack and resource pack mons. Grafting finds parts by **bone names** in the model:

- **Normal bone names:** full graft.
- **Unusual bone names:** fuses as colours only, until a fix file sets `head_bone` (and `tail_bone`).
- **No model:** the host in the donor's colours.

It never crashes over a model, and it never leaves a broken one on screen. If a pair's full graft fails to build
or to draw (odd rig, missing bones, a broken model from a pack), Chimera steps down by itself, per pair:
**full graft → head only → colours only**. So a weird model gives a clean head-on-body fusion instead of a headless
body or floating parts. Both modes (Chimera and Head/Body) use the same engine, so this works the same in both.
The log names every pair that stepped down; add a fix file for that species to get its full graft back.

### `/chimera scan`

A client command. It checks every loaded model and writes `nimm_chimera/scan.txt` in the game folder: how many
models graft fully, which are grafted whole (body-is-head mons like Voltorb) and which only fuse as **colours**.
Every species on the colours list needs a fix file.

### Bone names for new models

Models graft best with these bone names (Blockbench group names): `head`, `neck`, `torso` or `body`, `tail`
(more segments as `tail2`, `tail3`...), `wing_left` / `wing_right`, `arm_left` / `arm_right`,
`leg_front_left` ... `leg_back_right` (or `leg_left` / `leg_right` for bipeds). Eyes and mouth inside the head bone.

### Checklist: adding a new mon to Nimmerland

1. Load the game with the new mon and run `/chimera scan`.
2. If the mon is on the colours list, add `chimera_anatomy/<species>.json` with `head_bone` (and `tail_bone`).
3. Fuse it both ways (as host and as donor) with 2 or 3 different partners and check that it doesn't look off.
4. Fix sizes with `head_scale` / `part_scale` / `tail_scale` if needed, and note the mon in the changelog.

A Stellar mon skips all of this: only check that the Lab refuses it.

## Roadmap

1. **v0.1 Engine on NeoForge:** fusion engine running on NeoForge with Cobblemon 1.8.4.
2. **v0.2 Genome + "make it better"**: see above. v0.2.1 adds `head_bone` / `tail_bone` and `/chimera scan`.
3. **v0.3 Fusion Station:** all-in-one screen, Chimera / Head-Body modes, custom typing, safe fallback grafts.
4. **v0.4 Chimera Lab:** Lab machine, Poké dollar prices, PF-style colour fusions, head as a gene,
   Chimera Ball, Project Fusion switch-over.
5. **v0.5 Dark alchemy Lab:** new Lab model, fusion and defusion animations at the Lab and on screen.
6. **v0.6 Holographic Lab screen:** full-screen screen, party portraits, Donor/Base words, hover info.
7. **v0.7 Three tiers:** Base / Chimera / Chaos, tier animations, both parts mega, three types, alchemy look,
   Escape + X everywhere. **v0.7.1:** no idle work, restart check.
   **v0.8:** MissingNo. corrupts its fusions. **v0.9:** Darkzor-style Chimera colours, signature feature first,
   particles and flames in the fusion's colours, MissingNo. fusions pure Glitch with a 1,000,000 split (this version).
   **Later (Es):** hand-made fusions per pair as resource packs (`FusionCustomModels`) next to the automatic ones.
8. No wild fusion spawns (Es, 2026-12-25).
9. **Next:** both parts Soulbond (today only one part), the 3-type picker tested with a real Nimmermore Soul/Astral
   mon, Astral/Lucid/Fakemon/Alpha support checks.
10. **v1.0:** dedicated server with 2+ players, spark profile, the Project Fusion switch-over on a copy of the live
    world, then the live server.

## Performance

Performance is the top priority for Chimera, as for every Nimmerland mod. The server never scans or ticks all
Pokémon: genetics only run when something is fused, spawned or inspected, and normal Pokémon cost nothing. Visuals
are built once per Chimera on the client and cached. The Fusion Station sends nothing while you look at it: one
small preview request per pair you pick (cached, and capped at 8 per second per player on the server), and nothing
ticks while it is open. The Chimera Lab never ticks: its core has an empty block entity only so players' PCs can
draw the crystal, rings and animations (only while the Lab is on screen, up to 48 blocks away); the server sends
one small message per fusion or defusion to players near that Lab, nothing else. Prices are only worked out when you pick a pair or press a button. The Project Fusion switch-over works
as chunks and players load (one scheduled tick per old machine, one look through a player's party and PCs at login),
never by scanning the world. The v0.7.0 check (2026-12-25): normal Pokémon leave Chimera's render hooks after one
check, a fusion's part forms are looked up once and remembered (cleared on /reload and when leaving a server), the
tier animations and the screen run only on the player's PC. With 80 Pokémon around (21 of them fusions) plus the
three tests' fusions and evolutions, a stack sampler put Chimera's code at about 0.4 % of the server thread; on the
client most of Chimera's time is drawing the grafted parts themselves.

**MissingNo. corruption (v0.8.0):** the server only checks the two saved part names when aspects are worked out (no extra data sent); the corrupted texture is made once per fusion texture and cached, the glitches run only while a corrupted fusion is drawn, normal Pokémon cost one set lookup. With 24 corrupted fusions on screen the glitch code was in 9 of 3,432 render samples.

**Darkzor colours, particles and layers (v0.9.0):** all client side and event based. The role palette runs once per
fusion texture (cached), grey particle copies are made once at resource load (about 690 small sprites in the
particle atlas), a fusion particle costs one cached colour lookup per frame, and repainted layers are cached per
layer picture. With 40 fusions and about 190 particles on screen: server tick about 3 ms, Chimera in about 18 % of
render-thread samples, nearly all of it drawing the grafted parts (as before); the particle code was in 1 to 3 of
about 3,250 samples.

**Base Fusion rules, colours and repair (v0.10.0):** test server with the whole Nimmerland pack (slow cloud machine,
so compare, don't read the numbers as your server's). 80 normal Pokémon out: median tick 24.7 ms. 80 Base Fusions of
the same species: 22.8 ms, so no difference beyond the usual noise. Asking a fusion for a stat takes 0.3 µs.
Converting an old fusion takes 1.5 to 3 ms, once. The backup folder is read in the background (15 files: 3 to 7 ms) and
repaired 3 fusions per step at login. On the client a texture takes about 7 ms, once per pair, and drawing a Base
Fusion costs the same as its body. The Lab's retry sends at most six small messages.
Copies of replaced fusions (v0.10.1): 6 to 10 ms each, once, so only one per step. Looking through a completely full PC
(3,000 Pokémon) for them takes 3 to 7 ms, once per login while the backup folder is there. Without the folder: nothing.

**Animations in step (v0.10.3):** client only, no server code. The fitting is measured once per model and once per fusion
look, not per frame, and the donor's pose is looked up when the base changes its own or 4 times a second. Drawing time per
fusion (60 random ones, software PC, old and new side by side, medians of 5 rounds): 0.23 to 0.33 ms, before 0.26 to
0.34 ms.

**Original colour numbers (v0.10.2):** read once per fusion texture, when it is made; nothing per frame and nothing on
the server.

**Idle cost (v0.7.1):** Chimera does nothing on its own. No timers, nothing that walks through Pokémon or the world.
It only works when something happens: fusing, splitting, a part evolving, a mega/Soulbond change, the Lab screen.
Cobblemon itself keeps asking every Pokémon for its types, name, stats and evolutions (evolutions once a second for
each party member); for a fusion these answers are worked out once and remembered until the fusion changes
(`FusionFacts`), so asking again costs a few pointer compares. Normal Pokémon cost one lookup. After a server
restart, each player's fusions are looked at once, the first time the player joins (when Cobblemon loads their party
and PCs anyway): a fusion with a part from a mod that is no longer installed is reported in the server log only
(player, fusion and missing species; players get no message, they can't fix it anyway); the fusion is kept and works
again once the mod is back; the others get their look refreshed. Nothing else until
the next restart. Every version is tested for server lag (spark) before it goes
on the live server, and anything that lags gets reworked until it runs smooth.

## Testing before the live server

1. **Singleplayer** (copy of the Prism instance): boots, log shows `0 sin aplicar` (all hooks attached), craft and
   place the Chimera Lab (all 4 directions, breaking any part drops it once), the screen (fuse in both modes, prices
   with and without enough money, creative free, separate free, swap, re-fuse, typing in a battle), Head/Body colour
   look on several models, Chimera head gene, Chimera Ball catch, injector away from the Lab, genome via
   `/fusionmon info`, survives relog / PC / evolution, `/chimera scan`.
2. **Project Fusion switch-over on a copy of the live world:** party/PC fusions converted, a Fuser with Pokémon inside
   (owner online and offline), a Mutation Chamber with items, PF blocks in a build, PF items in chests and inventories,
   a Fusion Ball Pokémon.
3. **Test server with 2 players:** both see the same look, trading keeps look and seed with no duplication,
   **spark profile shows no extra tick lag** with several Chimeras out.
4. **Release:** back up the world, then add Chimera to the client pack and the server at the same time.

### Test log

- **0.4.1-alpha, 2026-12-25 (cloud test client, integrated server, Chimera + Cobblemon 1.8.4 + CobbleDollars):**
  boots with all hooks attached; Lab places (6 parts), renders, breaking one part removes all; screen opens from
  the Lab in both modes with prices; Head/Body fusion charged 8,800, two level-100 legendaries hit the 1,000,000 cap;
  not enough money refused with a message; separating free; walking away from the Lab refused; Head/Body fusion
  renders as the body in the head's colours in the world; Chimera Ball registered with 3x; PF ids load as their
  replacements (blocks, items, a parsed item stack); an old fuser with two Pokémon became a Lab and both Pokémon went
  to the PC; an old chamber became a barrel with its (converted) item; a PF fusion in the party became a Chimera
  Head/Body fusion keeping nickname and level. Server tick during the whole test: 7.3 ms average, 49 ms worst
  (world creation), no lag from Chimera. Screen checked at 1280x720 and 1920x1080.
- **0.5.0-alpha, 2026-12-25 (same cloud test client):** new alchemy Lab model loads and renders (all 16-sided
  parts, crystal and rings turning), the fusion and defusion animations play at the Lab (beams, flash, particles,
  sounds), the alchemy screen in both modes at 1280x720 and 1920x1080 (bigger result preview), the screen's fusion
  and split animations, new injector/ball/Lab icons in the hotbar. Server tick during the test 11.8 ms average on
  the integrated server with world creation (the Lab adds no server work); the test client renders in software,
  so its FPS (25) says nothing about real PCs.
- **0.6.0-alpha, 2026-12-25 (same cloud test client):** the full-screen holographic Lab screen in Chimera and
  Head/Body mode, with an undiscovered pair (silhouette) and a fusion being edited, at 1280x720 (GUI scale 2 and 3),
  1920x1080 (GUI scale 3 and 4) and 2560x1080; party head portraits; Donor/Base and Head/Body words; the body-parts
  list matched the preview model (e.g. Mewtwo donor + Lugia base: head and tail from Mewtwo); stats compared;
  hover box. Lag: the screen is client-only and sends nothing while open; the test client (software rendering)
  ran the open screen at the same FPS as the plain world (13 vs 12), turning the six portraits off changed nothing
  measurable, and server tick stayed 11.1 ms average. The shapes are batched into a few dozen draw calls a frame.
- **0.7.0 work in progress, 2026-12-25 (same cloud test client):** the three tiers in the Lab screen. Chimera
  Fusions tested with Nidoking > Charmander (horn, ears, tail, all at Legendary), Absol > Scizor (horn, hair) and
  Pikachu > Squirtle (ears, tail); Chaos with head features on the base's own head; Base Fusion recolours. Head
  features follow the base's head when it moves. Lag: features are placed once per pair (cached) and drawn as a few
  extra model parts; server tick 6.7 ms average during the test. JUnit tests for price bands, saved tier names and
  head-vs-head-feature genes pass.
- **0.7.0, 2026-12-25 (same cloud test client):** both parts mega (Mega Showdown 1.4 loaded): battle and out of
  battle, both plans, revert. The alchemy screen at 1280x720 and 1920x1080 (GUI scale auto and 2). The three tier
  animations frame by frame (Nidoking > Charmander): FPS during the animations the same as on the Lab screen (9-13 in
  the software-rendered test client). Evolving inside a fusion in every tier: Base Nidoking > Charmander became
  Nidoeleon (body Charmeleon), Chimera Absol > Squirtle became Absortle (Wartortle), Chaos Scizor > Pikachu became
  Scichu (Raichu); each kept its tier. The Chaos animation's falling pane recorded as a GIF: every piece leaves the screen, the fusion stands clear. Escape and the X tested on every screen (each closed). Lag: the animations, fonts and screen are client only; server tick 6.1 ms
  average with three fusions made and evolved.
- **0.7.0 full check, 2026-12-25 (same cloud test client):** code review for lag and errors; fixed one load error
  (the font licence file sat at an invalid resource path, now `licenses/OFL-fonts.txt`), added the fast exit for
  normal Pokémon and the form cache. Crowd test: 80 Pokémon spawned in front of the player (21 fusion copies of all
  three tiers, 59 normal), Lab screen opened on top: server tick 8.3-12.4 ms average (the same crowd without
  fusions 7.9-9.9 ms, the difference is mostly noise between runs; the sampler found Chimera in 13-16 of about
  3,300 samples), no warnings or errors from Chimera in the log, every hook applied.
- **0.7.1, 2026-12-25 (same cloud test client):** remembered fusion answers and the restart check. Same crowd test
  (80 Pokémon, 21 fusions, Lab screen): the sampler found Chimera in 8-9 of about 3,400 server samples (before:
  13-16), server tick 10.4-11.7 ms crowd, 8.3-10.0 ms with the Lab screen (noise between runs, as before). All three
  fusions evolved and their names, types and looks followed (Absortle, Scichu, Nidoeleon), so remembered answers are
  renewed on change. Restart check: 3 fusions checked, 0 problems; with one part set to a species that doesn't
  exist it reported "1 with problems" in the log, and the fusion was fine again once
  the species was back.
- **0.8.0, 2026-12-26 (same cloud test client, with the new Nimmermore MissingNo. test jar):** MissingNo. + Charizard
  in the Lab with Base picked: the tier switched to Chaos, Base and Chimera locked, name `%issiza#d`. Four fusions
  asked as Base Fusions (MissingNo. + Charizard, MissingNo. Kabutops + Pikachu, Gengar + MissingNo. Ghost, Lucario +
  MissingNo. Aerodactyl): all came out Chaos and corrupted, while Eevee + Squirtle next to them stayed a normal Base
  Fusion. Corrupted skins, twitching, glitch squares and the animation checked on screenshots. Lag: 60 Pokémon
  around (24 corrupted fusions): server tick 8.3 ms average (6.1 ms before the crowd); on the render thread the
  glitch code was in 9 of 3,432 samples (the grafted parts themselves stay the main client cost).
- **0.9.0, 2026-12-26 (same cloud test client):** Chimera Fusions Scizor + Umbreon, Charizard + Lucario, Lucario +
  Absol, Scizor + Gengar, Charizard + Squirtle, Magcargo + Squirtle shot with old and new colours; Ceruledge and
  Scizor fused both ways in all three tiers. Gastly + Charizard (Base): the purple smoke turned orange. Charizard
  with a Lucario or Squirtle donor: the tail flame turned blue; Magcargo's lava turned cyan. MissingNo. + Magcargo:
  types = Glitch only; in survival splitting was refused at 999,999 and worked at 1,500,000 (500,000 left); creative
  showed price 0. 40 fusions around: server tick 3.0 ms. `./gradlew build`: 20 tests pass.
- **Stellar block, 2026-12-26 (same cloud test client, Nimmermore with a temporary Stellar Lucario):** the Lab refuses it
  as donor and as base and shows every line, never one twice in a row in 80 tries; a fuse message sent around the
  screen is refused by the server and nobody leaves the party; `/fusionmon spawn` refuses it; Absol + Eevee still
  previews as before. `./gradlew build`: 22 tests pass.
- **0.9.1, 2026-12-27 (same cloud test client, 1920x1080, GUI scale 3):** Lab with Ceruledge, Scizor, Lucario,
  Charizard shot before and after: corners closed, all text in the normal font, nothing runs past its box. Only
  drawing changed (no new per-frame work, no server code), so the server-side lag check is unchanged from 0.9.0.
- **0.10.0, 2026-12-28:** ten fusions made by the real Project Fusion on a test server (Smeargle, Kyogre, Charizard,
  Lucario, Snorlax, Shedinja, Garchomp, Gardevoir, Tyranitar, Ditto as bodies), compared field by field: level, IVs,
  EVs, stats, types, name, ability, nature, shiny, alpha, moves, item, ball. Converting: 0 differences. A Base Fusion of
  the same two parts in the Lab: 0 differences. Separating: 10 of 10 right, with the heads' items. Fusions converted by
  0.9.1 and repaired from the backup folder: 0 differences, nothing given twice on a second login. In the full
  Nimmerland client ten Base Fusions were looked at: no patches, details keep their own colour.
  Ten Base Fusions in wild battles: Showdown gets the same HP and stats, the right ability, and 1 HP for the one with
  Wonder Guard. `./gradlew build`: 33 tests pass. Not looked at in this version: the "no answer" message on the Lab
  screen, two players at once.
- **0.10.1, 2026-12-28:** the same ten real Project Fusion fusions, converted by 0.9.1, then changed in every way before the
  repair. Copies came back for: separated, separated and fused again, turned around in the Lab, body fused with another
  Pokémon, a part evolved. No copy for: both parts released, the fusion released. A traded one was repaired with its new
  owner, two untouched ones were repaired. With a full PC nothing was lost, the copies came at the next login. All
  copies the same as the original (level, IVs, EVs, stats, types, ability, nature, shiny, alpha, moves, ball), and so
  are both Pokémon when a copy is separated. No item twice, no id twice, no second copy at a later login.
- **0.10.2, 2026-12-29:** 66 Base Fusions with every Nimmermore Pokémon as base and donor, photographed with the old
  and the packed pictures: same shapes and colours (with 0.10.1 a few get other colours, because it counts the packed
  picture). Five MissingNo. fusions with the packed pictures: corrupted as they should be. `/chimera scan` on all 1,089
  models: nothing falls back to colours only. Lab, album, viewer and tier animations clicked through without an error.
- **Not tested yet:** a real server restart with fusions in party and PC (the check was run directly), the 3-type picker with a real Nimmermore Soul/Astral mon, a real battle with both parts
  mega, the full Nimmerland pack, a dedicated server with 2+ players, throwing the Chimera Ball, the
  switch-over on Es's real world copy, Iris shaders.
- **0.10.9, 2027-01-01:** real client, 1920x1080 at GUI scale 3, few mods: Lab empty and with Charizard + Kallista, Rayquaza + Joltik and
  Wailord + Pikachu, one Chimera Fusion with its animation, album and viewer. Every body stands in the middle, nothing cut off. Median per
  picture of the Lab as before (105.5 and 105.8 ms without a graphics card, measured before the centring). Not tested: the full pack, a dedicated server.
- **0.10.8, 2026-12-31:** real client with its own server, Create 6.0.10, Create Aeronautics 1.3.3 and Sable 2.0.7 (as in pack v12),
  old and new build side by side. A Physics Assembler on each of the six parts (all four directions), and on a glued deck
  whose glue touches one side part. Old: one part taken every time, five phantom blocks on the player's side, no item from
  a side part. New: all six parts every time, no phantom blocks, one item when broken on the build, and whole again after
  putting it down (4 of 4). Fusing at the Lab on a build: allowed when close, refused 30 blocks away. Normal breaking of
  each part: one item. Leftovers of the old bug: one item. Lag: nothing ticks; Create's question costs about 0.3
  microseconds per block side, the same as before, and only while something is assembled. Starts without Create too. Not tested: the full pack, a
  dedicated server with several players, a ship under way.
- **0.10.4, 2026-12-30:** the Lab's hover texts in the real client with the full players' pack.
- **0.10.7, 2026-12-31:** real client, the Lab at 640x480, 854x480 and 1024x768, empty and with Garchomp + Crabominable: no words touch.
- **0.10.10, 2027-01-01 (cloud test client, Chimera + Cobblemon + Mega Showdown + Nimmermore main with the new
  Lucario_2.0 fix file):** Chaos, Legendary, filmed front and side with the old and new build. Fixed: Lucario_2.0 + Charizard
  (seeds 2, 4, 5), Pikachu + Charizard (2), Eevee + Charizard (1), Lucario + Charizard (1), Lucario_2.0 + Greninja (2, 3).
  Unchanged and still right: Lucario_2.0 + Garchomp, Pikachu + Garchomp, Lucario + Venusaur, Charizard + Pikachu, Absol + Eevee.
  Mass test (624 random pairs in every pose and attack): 624 fine, no NaN (the first try found Skwovet + Hatterene, fixed).
  Drawing speed, 60 fusions, median per fusion: old build 274 to 394 us over two runs, new 289 to 347 us over two runs: the same
  within this machine's noise, as expected (no per-frame change). `./gradlew build` passes. With "no good spot, no piece":
  mass test of 924 pairs, all fine, no NaN. Only floating pieces were beyond the old quarter-skull margin (MissingNo's
  halo and >_ sign, a spirit ball); they are now kept at their real gap. Filmed Shedinja, MissingNo admin and the
  Charizard pairs old and new: only the >_ sign moved.
- **0.10.6, 2026-12-31:** real client, windows of 1280x720 at GUI scale 1, 2 and 3, 854x480 and 1024x768: dragged right and down, zoomed in
  and out at the edge, short and long names, the biggest silhouettes (Blastoise + Crabominable), four donor parts, empty screen: nothing covered or cut.
  At 640x480 the smallest labels touched, fixed in 0.10.7. The Lab with the
  software renderer: 12 ms per frame. One Base Fusion made, then turned and zoomed in the album and
  the viewer. The inspector and the classic screens use the same viewer but were not clicked through.
- **0.10.5, 2026-12-31:** dedicated server and two real clients with NIMM Core 0.9.0: opened from the phone, two Pokémon fused
  for 105,000, refused after the phone left the inventory. Opening costs the server 0.1 ms. The Lab and the injector in the hand use the same
  code as before and were not clicked through again.
- **0.10.3, 2026-12-30:** filmed in the real client with the old and the new build: Lucario and Lucario_2.0 (Chimera and
  Chaos, both ways) and 20 more pairs, most with our own Pokémon, standing, walking, flying, swimming, asleep, attacking and
  crying. Donor clock against base clock: 1.00 in every pair (old build 2.3 to 9.9 at the slowed test speed). 704 random
  Chimera and Chaos Fusions (every Pokémon of ours 6 times as head and as body) in 7 poses and 5 attacks: no error, no part
  flying off; the one with broken coordinates was the shrunken tail, fixed and drawn again 60 times. Not tested: a real
  battle, the full players' pack, several players.

## Building

```
./gradlew build
```

The jar ends up in `build/libs/`.
