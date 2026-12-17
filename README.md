# NIMM Chimera

*Procedural Pokémon fusion & genetic mutation for Cobblemon, made for Nimmerland SMP.*

**Status:** early alpha, not for live servers yet.
**Runs on:** Minecraft 1.21.1, NeoForge 21.1.265+, Cobblemon 1.8.4. Needed on **both server and client**.

Every Chimera is built from a **host** (body, skeleton, animations) and a **donor** (head, inheritable parts,
colours). A permanent genetic seed decides which traits get inherited, so the same two Pokémon can give
different Chimeras.

## Roadmap

1. **v0.1 Engine on NeoForge** (this version): fusion engine running on NeoForge with Cobblemon 1.8.4.
2. **v0.2 Genome:** genetic seeds, rarity, trait rolls, `/chimera inspect`.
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
