<p align="center">
  <img src="src/main/resources/assets/nimm_chimera/icon.png" alt="NIMM Chimera icon" width="96">
</p>

# NIMM Chimera

Fuse two of your Pokémon into a new one, with its own look, types, stats and name.

`0.10.10-alpha` · `Minecraft 1.21.1` · `NeoForge 21.1.265+` · `Cobblemon 1.8.4` · `Client + server`

> [!WARNING]
> This is an alpha. Don't put it on a live server yet, and back up your world before you try it.

## How to fuse

1. Craft a **Chimera Lab** and place it, or use the portable **Fusion Injector**.
2. Right-click it and pick a **Base** (gives the body) and a **Donor** (gives colours and parts) from your party.
3. Choose a tier. The price is on the **Fuse** button. A fusion you have never made shows as a silhouette.
4. Press **Fuse**. You pay with Poké dollars from CobbleDollars. Without CobbleDollars, and in creative, fusing is free.

**Separating is free** (a MissingNo. fusion costs 1,000,000): open the fusion with **Edit** and you get both Pokémon back. Click or press a key to skip an animation, and close any screen with **Escape**. The screens use Minecraft's normal font, so they are easy to read.

## The three tiers

| Tier | What you get | Price |
|---|---|---|
| **Base Fusion** | Works like the old Project Fusion: the base in the donor's colours, and the base goes on living | up to 100,000 |
| **Chimera Fusion** | The base in the donor's colours, swapped colour for colour (its main colour takes the donor's main colour), and the donor's most striking part always grows on it, plus more horns, ears, wings or tail | 100,000 to 500,000 |
| **Chaos Fusion** | Anything goes, even the donor's head, arms and legs. 10 % better base stats. | 500,000 to 1,000,000 |

Stronger, rarer and shiny Pokémon cost more. Every pair has a fixed rarity from Common to Legendary, which decides how many parts the donor gives.

### Base Fusion, the Project Fusion way

- **The base goes on living.** Its level, IVs, EVs, moves, friendship, ball and held item stay. The donor's moves go to the bench.
- **Stats:** two thirds of the donor's HP, Sp. Atk and Sp. Def with one third of the base's, and the other way round for Attack, Defence and Speed.
- **Look closer:** hold the left mouse button and drag to turn a Pokémon exactly the way the mouse goes. The wheel zooms to the spot under the mouse.
- **Types:** the first from the donor, the second from the base. You can change them in the Lab.
- **Ability and nature:** you pick whose it keeps. At first the base's are picked.
- **Shiny or alpha** if one of the two is.
- **Separating** gives both back. They share the experience the fusion earned.

## Good to know

- You choose the fusion's nature, ability and up to three types from what its two Pokémon bring.
- Fusions still **evolve** through their two Pokémon and stay fused.
- With Mega Showdown, fusions can **mega evolve**. With Project Nimmermore, they can **Soulbond**.
- It works with every Pokémon, also from addons. A few unusual models only pass on their colours.
- **Horns and ears sit where they belong.** When a fusion keeps the base's own head, the donor's ears and horns grow on top of it, also on heads like Charizard's or Greninja's. A part that has no good spot on the new head is left out.
- **Both Pokémon move as one.** The donor's head, wings and tail move in time with the base: they walk, fly, sleep, attack and cry together.
- Particles, flames and glowing parts of a fusion (Charizard's tail flame, Gastly's smoke, Magcargo's lava...) take the fusion's colours.
- **MissingNo. corrupts whatever it fuses with.** Any fusion with MissingNo. (every look, also the admin one) is always a pure Glitch-type Chaos Fusion, costs 1,000,000 to split, and comes out deranged: glitched skin with missing-texture squares, twitching parts, glitch squares floating off it, a scrambled name and its own fusion animation. It works with every Pokémon, also ones from addons and datapacks.
- **Stellar Pokémon can't be fused.** Try it anyway and the Lab tells you why, with a different line each time.
- Fusions never spawn in the wild.
- **On ships and other moving builds:** with Create Aeronautics, a Physics Assembler on any part of the Chimera Lab takes the whole Lab, and you can fuse there too. A Lab that an older version tore apart: break what is left of it, you get the Lab back, then place it again.

## Recipes

Search **fusion** in EMI or JEI to see everything.

| Item | Recipe |
|---|---|
| **Helix Core** | Diamond block in the middle, echo shards in the corners, amethyst shards on the sides |
| **Chimera Lab** | Top: tinted glass, Helix Core, tinted glass. Middle: netherite ingot, Healing Machine, netherite ingot. Bottom: 3 iron blocks. |
| **Fusion Injector** | Top: echo shard. Middle: amethyst, diamond, amethyst. Bottom: netherite ingot. |
| **4 Chimera Balls** | 4 Ultra Balls around an echo shard. They catch every Pokémon at 3x. |

## Install

1. Download the newest `.jar` from [Releases](https://github.com/eslithquinn-ux/NIMM-Chimera/releases).
2. Put it in the `mods` folder of the server **and** of every player.

You can change the prices in `config/nimm_chimera_prices.json` (`corruptedSeparate` is the MissingNo. split price). Which species corrupt their fusions is `corruptorSpecies` in `config/nimm_chimera.json` (default: MissingNo.).

**Coming from Project Fusion?** Back up the world and try it on a copy first. Then remove the Project Fusion jar and add Chimera. Fusions, machines and items are converted by themselves when players and chunks load. [What happens to what](TECHNICAL.md#replacing-project-fusion-v040)

**Did an older Chimera version already convert them?** Fusions get their shiny or alpha look and their better IVs and EVs back by themselves. To get everything else back too (ability, nature, types), take the `pokemon` folder out of a world backup from **before** the switch and put it in the server's main folder as `old-pokemon`. Start the server. Each player's fusions are repaired once, when the player joins. If someone separated an old fusion or fused it anew since then, they get a copy of it in their PC.

## Credits and licence

The fusion engine is based on [Fusionmon](https://github.com/arnime99/fusionmon) by Rupikola (MPL-2.0). [NOTICE.md](NOTICE.md) says which parts are MPL-2.0 and which are MIT.

[Technical notes](TECHNICAL.md) · [Report a problem](https://github.com/eslithquinn-ux/NIMM-Chimera/issues)
