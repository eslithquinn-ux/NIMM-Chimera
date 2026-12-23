# NIMM Chimera

*Procedural Pokémon fusion & genetic mutation for Cobblemon, made for Nimmerland SMP.*

**Status:** early alpha, not for live servers yet.
**Runs on:** Minecraft 1.21.1, NeoForge 21.1.265+, Cobblemon 1.8.4. Needed on **both server and client**.

Every Chimera is built from a **host** (body, skeleton, animations) and a **donor** (head, inheritable parts,
colours). A permanent genetic seed decides which traits get inherited, so the same two Pokémon can give
different Chimeras.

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
  "keeps": ["wing"]
}
```

`head_scale`, `part_scale`, `tail_scale`, `gives_*` and `never_give` apply when the species is the **donor**;
`keeps` (part groups such as `wing`, `tail`, `fin`, `limbs`) applies when it is the **host**. All fields are optional.

## Roadmap

1. **v0.1 Engine on NeoForge:** fusion engine running on NeoForge with Cobblemon 1.8.4.
2. **v0.2 Genome + "make it better"** (this version): see above.
3. **v0.3 Visual genetics:** markings, emissives, particles, auras.
4. **v0.4 Machines:** Chimera Fuser, Genetic Stabilizer, reroll, trait locking.
5. **v0.5 Wild Chimeras:** spawning, biome donors, notifications.
6. **v0.6 Nimmermore:** Astral, Lucid, Fakemon, Alpha, Mega and Dreambond support.
7. **v1.0:** multiplayer testing and docs.

## Building

```
./gradlew build
```

The jar ends up in `build/libs/`.

## Credits & license

The fusion engine is based on [Fusionmon](https://github.com/arnime99/fusionmon) by Rupikola (MPL-2.0).
See [NOTICE.md](NOTICE.md) for which parts are MPL-2.0 and which are MIT.
