# Licensing notice

NIMM Chimera is its own mod, made for Nimmerland SMP. Its graft, texture and fusion engine started from
**[Fusionmon](https://github.com/arnime99/fusionmon) by Rupikola**, which is licensed under the
**Mozilla Public License 2.0**.

- Every file that contains code or assets derived from Fusionmon keeps the MPL-2.0 header and stays under
  MPL-2.0 (full text in [LICENSE-MPL-2.0](LICENSE-MPL-2.0)). Changes to those files are MPL-2.0 too.
- Code written only for Chimera, in files without that header, is licensed under the MIT license in [LICENSE](LICENSE)
  (currently `genetics/`, `client/model/ChimeraAnatomy.java`, `client/ChimeraScan.java`, the Fusion Station files
  `fusion/FusionStation.java`, `fusion/FusionSoulbond.java`, `compat/NimmermoreSoulbondCompat.java`, `client/screen/FusionStationScreen.java`, `network/Station*.java`,
  `network/OpenStationPayload.java`, the v0.4 files `block/`, `economy/`, `compat/pf/`, `item/ChimeraBall.java`,
  `item/ChimeraTooltipBlockItem.java`, `client/screen/ChimeraUi.java`, the v0.5
  files `client/LabRenderer.java`, `network/LabFxPayload.java`, the v0.6 files `client/screen/Holo.java`,
  `client/screen/HoloButton.java`, the v0.7 files `client/screen/TierAnimation.java`,
  `fusion/FusionFacts.java`, `fusion/FusionLoadCheck.java`, the v0.8 files `fusion/FusionCorruption.java`,
  `client/FusionGlitch.java`, `client/texture/CorruptedPixels.java`, the v0.9 files `client/texture/RolePalette.java`,
  `client/texture/GreyParticleSprites.java`, `client/FusionParticles.java`, `client/FusionStorm.java`,
  `client/mixin/BedrockParticleKeyframeMixin.java`, `client/mixin/ParticleStormMixin.java`,
  `client/mixin/SnowstormParticleMixin.java`, `fusion/FusionSouls.java`, the v0.10 files `fusion/BaseFusion.java`,
  `client/texture/BasePalette.java`, `client/texture/ModelTexels.java`, `client/texture/PictureColours.java`,
  `client/model/ModelStance.java`, `client/mixin/PosableStateMixin.java`, `client/mixin/PokemonClientDelegateMixin.java`,
  `compat/CreateCompat.java`,
  and the tests).
- Project Fusion (All Rights Reserved) is not used: no code or assets. Chimera only reads the ids and save-data keys
  it left in worlds, to convert them.
- The source of every MPL-2.0 file is published in this repository, which covers MPL's source availability
  requirement for anyone who receives the jar.
- All textures (Chimera Lab, Fusion Injector, Helix Core, Chimera Ball, mod icon, the Lab screen's `gui/lab/*`) are
  Chimera's own art (MIT) since v0.4.0; the dark alchemy versions since v0.5.0. The Chimera Ball's 3D texture is painted on Cobblemon's shared Poké Ball UV layout.

- Since v0.9.1 the screens use Minecraft's own font; no fonts are shipped (Marcellus and Cinzel, SIL OFL, were
  shipped from v0.6.0 to v0.9.0).
- The screen background `gui/lab/holo_bg.png` is Chimera's own art (MIT, v0.6.0; the star-chart version v0.7.0).
- The mod icon `assets/nimm_chimera/icon.png` is a simpler version of the v0.5 icon with the NIMM ribbon, own art (MIT).

Thank you to Rupikola and the Fusionmon contributors.
