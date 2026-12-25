# NIMM Chimera

*Procedural Pokémon fusion & genetic mutation for Cobblemon, made for Nimmerland SMP.*

**Status:** early alpha, not for live servers yet.
**Runs on:** Minecraft 1.21.1, NeoForge 21.1.265+, Cobblemon 1.8.4. Needed on **both server and client**.

Every Chimera is built from a **host** (body, skeleton, animations) and a **donor** (head, inheritable parts,
colours). A permanent genetic seed decides which traits get inherited, so the same two Pokémon can give
different Chimeras.

## Fusion Station (v0.3.0)

Right-click the **Fusion Injector** to open the **Fusion Station**: one screen for everything.

- **Party list (left):** press **H** or **B** on any Pokémon to make it the head or the body. Any order you like;
  **⇄ Swap** flips them.
- **Preview (middle):** head → fusion ← body in 3D (drag to turn, scroll to zoom), name, typing and base stats.
  Fusions you have never made show as a silhouette until you make them (Fusion Album).
- **Fusion mode (right):**
  - **✦ Chimera:** a genome decides which of the donor's parts grow on the body (see Genome below). The genome is
    fixed for each head + body pair in a world, so the preview shows exactly what you get, and separating and fusing
    again can't reroll it. Swapping head and body is a new pair with its own genome.
  - **Head / Body:** the classic fusion, the head on the body with every part that fits, no genome.
- **Typing:** pick Type 1 and Type 2 from the types of both Pokémon, or leave it on **Auto** (head's first type +
  body's type). The picked typing is used everywhere, battles included. The server only accepts types the two
  Pokémon really have.
- **Nature and ability:** each from the head (H) or the body (B).
- **Fuse** uses one injector (the number on the button is how many you have).
- **Edit** on a fusion in the list: **Separate** it (needs a second click to confirm, and room for the body), or
  **Re-fuse** its two parts with a new order, mode, typing, nature or ability.
- Server owners who want the old step-by-step pickers back: `"classicSelector": true` in `config/nimm_chimera.json`.
- Sneak + right-click still opens the Fusion Album.

## Megas and Soulbond on fusions (v0.3.1)

- **Mega Evolution** (needs Mega Showdown): a fusion mega evolves if either part has a mega and holds its stone.
  The part with the stone turns mega *inside* the fusion: a mega head is grafted in its mega form, a mega body
  becomes the mega body with the other head on it. Typing, stats and the battle species follow the mega.
- **Soulbond** (needs a Nimmermore build with the Soulbond hook, `dev.nimmermore.SoulbondProvider`): a fusion can
  Soulbond if either part is a Soulbond mon. Nimmermore does the rest exactly like for a normal Soulbond mon
  (255 friendship, battle button, wheel, `/soulbond`, Soul Evolution effect, turning back after battle). Chimera
  changes the right part: the head transforms in place, or the body gets its Soulbond form under the other head,
  and the fusion gets the Dreambound ability (its old ability comes back when it turns back). In battle it becomes
  its own Soulbond fusion species. Without Nimmermore, or with an older one, nothing changes.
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

## Roadmap

1. **v0.1 Engine on NeoForge:** fusion engine running on NeoForge with Cobblemon 1.8.4.
2. **v0.2 Genome + "make it better"**: see above. v0.2.1 adds `head_bone` / `tail_bone` and `/chimera scan`.
3. **v0.3 Fusion Station** (this version): all-in-one screen, Chimera / Head-Body modes, custom typing, safe
   fallback grafts. Next: visual genetics (markings, emissives, particles, auras).
4. **v0.4 Machines:** Chimera Fuser, Genetic Stabilizer, reroll, trait locking.
5. **v0.5 Wild Chimeras:** spawning, biome donors, notifications.
6. **v0.6 Nimmermore:** Astral, Lucid, Fakemon, Alpha, Mega and Dreambond support.
7. **v1.0:** multiplayer testing and docs.

## Performance

Performance is the top priority for Chimera, as for every Nimmerland mod. The server never scans or ticks all
Pokémon: genetics only run when something is fused, spawned or inspected, and normal Pokémon cost nothing. Visuals
are built once per Chimera on the client and cached. The Fusion Station sends nothing while you look at it: one
small preview request per pair you pick (cached, and capped at 8 per second per player on the server), and nothing
ticks while it is open. Every version is tested for server lag (spark) before it goes
on the live server, and anything that lags gets reworked until it runs smooth.

## Testing before the live server

1. **Singleplayer** (copy of the Prism instance): boots, log shows `0 sin aplicar` (all hooks attached), Fusion
   Station (fuse in both modes, pick typing and check it in a battle, swap, separate, re-fuse), look and animations, genome via `/fusionmon info`, survives relog / PC / evolution, `/chimera scan`.
2. **Test server with 2 players:** both see the same look, trading keeps look and seed with no duplication,
   **spark profile shows no extra tick lag** with several Chimeras out.
3. **Release:** back up the world, then add Chimera to the client pack and the server at the same time.

## Building

```
./gradlew build
```

The jar ends up in `build/libs/`.

## Credits & license

The fusion engine is based on [Fusionmon](https://github.com/arnime99/fusionmon) by Rupikola (MPL-2.0).
See [NOTICE.md](NOTICE.md) for which parts are MPL-2.0 and which are MIT.
