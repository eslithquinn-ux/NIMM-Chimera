# NIMM Chimera: rules for working in this repo

Standing rules from Es (2026-12-25):

1. **Every new mon gets checked for Chimera.** Whenever a mon is added to Nimmerland (Nimmermore fakemon, addon
   packs, datapack mons), run the checklist in README.md "Checklist: adding a new mon": `/chimera scan`, add a
   `chimera_anatomy/<species>.json` fix file if it only fuses as colours, test it as host and donor, tune sizes.
2. **Every change updates the README.** Any change that affects players, server owners, commands, config, fix
   files or behaviour goes into README.md in the same commit.

Other project rules:

- Never send it to the live server before the test stages in README/PR pass (Es: "no production deployment until tested").
- Server performance first: nothing that scans or ticks all Pokémon; client work is cached.
- Files with the MPL-2.0 header (derived from Fusionmon) stay MPL-2.0. New Chimera-only files are MIT; list them in NOTICE.md.
- Build: `./gradlew build` (runs the JUnit tests). Mixin targets can be checked against the Cobblemon jar with `javap`.
