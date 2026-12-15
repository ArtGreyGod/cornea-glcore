# M0 Vanilla Baseline Screenshots (Unmodified OpenGL 2.1 Legacy)

Captured with unmodified Minecraft 1.16.1 + Fabric Loader 0.16.14 running on Apple Silicon (M4, macOS 27.0.1) via Zulu JDK 8 (`1.8.0_514`, arm64) and LWJGL 3.3.1 arm64 (`MacOsWindowIconMixin` skips `Window#setIcon` on macOS only, with zero OpenGL or rendering modifications).

See [`manifest.json`](./manifest.json) for recorded GL vendor, renderer, version (`2.1 Metal - 91.7`), seed (`424242`), and runtime metadata.

## Captured Scenes

| File | Scene | Notes |
|------|-------|-------|
| `01_title_screen.png` | Title Screen | Panorama, logo, buttons, `Minecraft 1.16.1/Fabric (Modded)` |
| `02_inventory_gui.png` | Inventory GUI | Creative Building Blocks grid, enchanted gear, offhand sword |
| `03_overworld_day.png` | Overworld Day | Daylight sky, clouds, dark oak terrain, stone pad + torches |
| `04_overworld_night.png` | Overworld Night | Moonlit sky, stars, warm torch blocklight falloff |
| `05_water.png` | Water | Translucent water pool over sand, prismarine, and sea lanterns |
| `06_lava.png` | Lava | Lava pool and 3-block flowing lava column at dusk |
| `07_fog.png` | Fog | Vanilla distance fog at render distance 2 |
| `08_rain.png` | Rain | Rain streaks and overcast sky in a verified `RAIN` biome |
| `09_nether.png` | Nether | Nether cavern with red fog, glowstone, obsidian, and lava |
| `10_particles.png` | Particles | Flame, heart, cloud, campfire smoke, and enchant particles |
| `11_entities.png` | Entities | Cow, sheep, creeper, zombie, and diamond-armored armor stand |
| `12_item_block_in_hand.png` | Item / Block in Hand | 3D `crafting_table` in main hand, 2D `diamond_sword` in off-hand |
| `13_text_rendering.png` | Text Rendering | Colored oak signs (`BLACK`, `BLUE`, `RED`) and HUD chat text |
| `14_f3_screen.png` | F3 Debug Screen | Full F3 overlay showing `2.1 Metal - 91.7` and `Apple M4` |

## Reproducing

Run from `cornea-glcore/` (with `JAVA_HOME` pointing to JBR 21 / JDK 21 for Gradle + Loom; client runs under Zulu JDK 8 arm64):

```bash
./gradlew runBaselineCapture
```
