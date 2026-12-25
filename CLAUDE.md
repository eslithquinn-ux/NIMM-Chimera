# NIMM Chimera: rules for working in this repo

Standing rules from Es (2026-12-25):

1. **Every new mon gets checked for Chimera.** Whenever a mon is added to Nimmerland (Nimmermore fakemon, addon
   packs, datapack mons), run the checklist in TECHNICAL.md "Checklist: adding a new mon": `/chimera scan`, add a
   `chimera_anatomy/<species>.json` fix file if it only fuses as colours, test it as host and donor, tune sizes.
2. **Every change updates the docs.** What players and server owners need goes into README.md, in short and simple
   words. Technical details, fix files, performance and test logs go into TECHNICAL.md. Both in the same commit.
3. **Performance is top priority** (2026-12-25). Everything added to this mod (and every Nimmerland mod or
   addition) must be tested for server lag before it ships, and adjusted until it runs smooth. No feature goes
   live without that check (spark profile on a test server with several players/Chimeras around).

Other project rules:

- Never send it to the live server before the test stages in TECHNICAL.md/PR pass (Es: "no production deployment until tested").
- Design for it: nothing that scans or ticks all Pokémon; work only on events (fuse, spawn, command); client work is cached.
- Files with the MPL-2.0 header (derived from Fusionmon) stay MPL-2.0. New Chimera-only files are MIT; list them in NOTICE.md.
- Build: `./gradlew build` (runs the JUnit tests). Mixin targets can be checked against the Cobblemon jar with `javap`.
