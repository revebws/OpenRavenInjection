# Notices

This Arcadium port is derived from the provided Raven bS source, version beta-17-1101726.
Raven bS is copyright (c) 2026 Strangerrrs and is licensed under the MIT License.
The original license is retained in upstream/RAVEN-BS-LICENSE and included in the JAR.

The Bridge Assist OpenJade mode adapts behavior from the user-provided OpenJade
reconstruction in other-clients-source/OpenJade-main. Rendering and input use the
native Arcadium port.

RightClicker adapts behavior and timing algorithms from the user-provided
arcadic-nextgen source. Input scheduling uses the native event loop.

ToggleSounds adapts Minecraft/Sigma modes from the user-provided arcadic-nextgen
source. The supplied toggle_enable/toggle_disable recordings are converted from
WAV to Ogg Vorbis and played by Minecraft's native sound engine. Source and asset
provenance is recorded in upstream/toggle-sounds-reference.json.

Chest Stealer adapts the user-provided Stealer.java script. Its source snapshot
and adaptation notes are recorded in upstream/chest-stealer/.

Velocity Hypixel adapts the Dynamic packet-delay behavior from the supplied
Project Coolware source, with the existing Velocity Jump conditions.

Velocity Watchdog 2, Keep Sprint Hypixel and InvMove Watchdog A adapt the
user-provided OpenAstralis 2.2 source. Minecraft 26.2 packet, input and rotation
operations are mapped to the existing Minecraft 1.8.9 runtime. Backend services
and native loader code are not included.

NoSlow Watchdog Prediction and Scaffold Rise Telly adapt behavior from the
user-provided Rise 6.9.7 restoration. Rise Telly defaults reflect the selected
Scaffold values from the local portable client's latest saved configuration.

HUD effects adapt the Interface options and the separable Gaussian blur and
bloom pipeline from the user-provided Rise 6.9.7 restoration. The Arcadium
renderer limits filtering to the visible HUD region.

The built-in Rise presentation adapts the user-provided Rise.java script.
tools/prepare_rise_native.py preserves its GUI, overlays and animations while
compiling them into the client with native events and bundled Product Sans.

Rise text metrics and baseline alignment follow BoxDevelopment/FontChanger at
78ed12d9d050366bad12f515b15842b58c313af0. The native implementation batches
glyphs into an atlas; upstream/fontchanger retains the renderer for QA comparisons.

AutoPlace adapts Speed Telly Mod 1.6.28, Copyright (C) 2026 DanielAtias
(original developer: DanielAtias; playtester: GriGlow; security guardian: aliaggah).
The original mod is licensed under GPL-3.0-only; its LICENSE, NOTICE and TERMS are
kept in upstream/speed-telly. On 2026-12-06 the bridge controller and planning code
were ported from Fabric 1.21.11 to the Minecraft 1.8.9 runtime as the AutoPlace module:
key bindings and preferences became module settings, Fabric mixins became Raven hooks,
and the settings, credits and diagnostics screens were removed. The files in
src/main/java/keystrokesmod/module/impl/player/autoplace and AutoPlace.java remain
under GPL-3.0-only.

The Animation module of the Minecraft 26.3 port adapts the block animations of LiquidBounce
(https://github.com/CCBlueX/LiquidBounce), Copyright (c) 2015 - 2026 CCBlueX, licensed under
GPL-3.0-or-later. On 2026-12-19 they were ported from Kotlin to Java. The license is kept in
upstream/liquidbounce, and ports/raven-fabric26/src/main/java/keystrokesmod/module/impl/render/Animation.java
remains under GPL-3.0-or-later.

The 1.8.9 resource pack conversion table of the Minecraft 26.3 port
(ports/raven-fabric26/src/main/resources/assets/raveninjection/legacy_pack.txt) uses the sheet
coordinates of slicer (https://github.com/Mojang/slicer), Copyright (c) Microsoft Corporation,
and the texture names and chest layout of ResourcePackConverter
(https://github.com/agentdid127/ResourcePackConverter), Copyright (c) 2024 agentdid127.
Both are licensed under the MIT License, kept in upstream/mojang-slicer and
upstream/resourcepackconverter.

Inter is distributed under the SIL Open Font License 1.1. Its license is bundled with the font.
Inter SemiBold uses the Inter 4.1 release. Product Sans is from the supplied arcadic-nextgen reference fonts.
GUI icons are from Lucide 0.468.0 (https://github.com/lucide-icons/lucide).
The Lucide license is included under META-INF/licenses.
Java-WebSocket 1.6.0 is included as a nested dependency with its upstream license metadata.

Minecraft is required at runtime and is not included. Development mapping provenance is
recorded in mappings/sources.json. Arcadium is a separate required client runtime.
