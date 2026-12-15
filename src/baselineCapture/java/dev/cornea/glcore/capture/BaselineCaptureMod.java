package dev.cornea.glcore.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.Version;

/**
 * Development-only automated screenshot harness for capturing M0/M1 vanilla baseline scenes.
 */
public final class BaselineCaptureMod implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("cornea-baseline-capture");
    private static final String WORLD_FOLDER_NAME = "cornea_baseline_world";
    private static final long WORLD_SEED = 424242L;

    private enum Phase {
        WAIT_TITLE_SCREEN,
        CREATE_WORLD,
        WAIT_WORLD_JOIN,
        BUILD_OVERWORLD_STATIONS,
        WAIT_BUILD_SETTLE,
        SCENE_OVERWORLD_DAY,
        SCENE_F3_SCREEN,
        SCENE_INVENTORY_GUI,
        SCENE_ITEM_IN_HAND,
        SCENE_OVERWORLD_NIGHT,
        SCENE_WATER,
        SCENE_LAVA,
        SCENE_FOG,
        SCENE_RAIN,
        SCENE_ENTITIES,
        SCENE_PARTICLES,
        SCENE_TEXT_RENDERING,
        SCENE_NETHER,
        FINISH,
        DONE
    }

    private File outputDir;
    private Phase phase = Phase.WAIT_TITLE_SCREEN;
    private int waitTicks = 0;
    private boolean stepPrepared = false;
    private boolean initializedOptions = false;
    private final List<String> capturedScenes = new ArrayList<>();

    private int baseX = 0;
    private int baseY = 64;
    private int baseZ = 0;
    private int netherX = 0;
    private int netherY = 64;
    private int netherZ = 0;

    @Override
    public void onInitializeClient() {
        String prop = System.getProperty("cornea.baselineOutputDir");
        if (prop == null || prop.trim().isEmpty()) {
            LOGGER.info("Baseline capture harness loaded without cornea.baselineOutputDir; staying idle.");
            return;
        }
        outputDir = new File(prop);
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IllegalStateException("Failed to create baseline output directory: " + outputDir);
        }
        LOGGER.info("Baseline capture harness active; outputDir={}", outputDir.getAbsolutePath());
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft mc) {
        if (phase == Phase.DONE) {
            return;
        }
        if (mc.options != null) {
            if (!initializedOptions) {
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance = 8;
                mc.options.hideGui = false;
                mc.options.renderDebug = false;
                initializedOptions = true;
            }
            mc.options.tutorialStep = TutorialSteps.NONE;
            mc.getToasts().clear();
        }

        try {
            tickStateMachine(mc);
        } catch (Throwable t) {
            LOGGER.error("Baseline capture failed in phase {}", phase, t);
            phase = Phase.DONE;
            mc.stop();
        }
    }

    private void tickStateMachine(Minecraft mc) throws IOException {
        switch (phase) {
            case WAIT_TITLE_SCREEN: {
                if (mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                    if (++waitTicks >= 50) {
                        capture(mc, "01_title_screen.png");
                        transition(Phase.CREATE_WORLD);
                    }
                }
                break;
            }
            case CREATE_WORLD: {
                File worldDir = new File(new File(mc.gameDirectory, "saves"), WORLD_FOLDER_NAME);
                deleteRecursive(worldDir);
                LevelSettings settings = new LevelSettings(
                    "Cornea Baseline",
                    GameType.CREATIVE,
                    false,
                    Difficulty.NORMAL,
                    true,
                    new GameRules(),
                    DataPackConfig.DEFAULT
                );
                WorldGenSettings worldGen = WorldGenSettings.makeDefault()
                    .withSeed(false, OptionalLong.of(WORLD_SEED));
                mc.createLevel(WORLD_FOLDER_NAME, settings, RegistryAccess.builtin(), worldGen);
                transition(Phase.WAIT_WORLD_JOIN);
                break;
            }
            case WAIT_WORLD_JOIN: {
                if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null) {
                    if (++waitTicks >= 40) {
                        transition(Phase.BUILD_OVERWORLD_STATIONS);
                    }
                }
                break;
            }
            case BUILD_OVERWORLD_STATIONS: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    IntegratedServer server = mc.getSingleplayerServer();
                    server.execute(() -> prepareWorldStations(server));
                }
                if (++waitTicks >= 20) {
                    transition(Phase.WAIT_BUILD_SETTLE);
                }
                break;
            }
            case WAIT_BUILD_SETTLE: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, 6.0f);
                    clearHands(mc);
                }
                snapClientLook(mc, 180.0f, 6.0f);
                if (waitUntilChunksReady(mc, 45, 100)) {
                    transition(Phase.SCENE_OVERWORLD_DAY);
                }
                break;
            }
            case SCENE_OVERWORLD_DAY: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    mc.options.renderDebug = false;
                    mc.options.renderDistance = 8;
                    clearHands(mc);
                    runCommand(mc, "time set 6000");
                    runCommand(mc, "weather clear 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, 6.0f);
                }
                snapClientLook(mc, 180.0f, 6.0f);
                if (waitUntilChunksReady(mc, 35, 90)) {
                    capture(mc, "03_overworld_day.png");
                    transition(Phase.SCENE_F3_SCREEN);
                }
                break;
            }
            case SCENE_F3_SCREEN: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    mc.options.renderDebug = true;
                }
                snapClientLook(mc, 180.0f, 6.0f);
                if (++waitTicks >= 12) {
                    capture(mc, "14_f3_screen.png");
                    mc.options.renderDebug = false;
                    transition(Phase.SCENE_INVENTORY_GUI);
                }
                break;
            }
            case SCENE_INVENTORY_GUI: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    populatePlayerInventory(mc);
                    mc.setScreen(new InventoryScreen(mc.player));
                }
                if (++waitTicks >= 15) {
                    capture(mc, "02_inventory_gui.png");
                    mc.setScreen(null);
                    transition(Phase.SCENE_ITEM_IN_HAND);
                }
                break;
            }
            case SCENE_ITEM_IN_HAND: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    equipShowcaseHands(mc);
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, 6.0f);
                }
                snapClientLook(mc, 180.0f, 6.0f);
                if (++waitTicks >= 20) {
                    capture(mc, "12_item_block_in_hand.png");
                    clearHands(mc);
                    transition(Phase.SCENE_OVERWORLD_NIGHT);
                }
                break;
            }
            case SCENE_OVERWORLD_NIGHT: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 18000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, 4.0f);
                }
                snapClientLook(mc, 180.0f, 4.0f);
                if (waitUntilChunksReady(mc, 40, 80)) {
                    capture(mc, "04_overworld_night.png");
                    transition(Phase.SCENE_WATER);
                }
                break;
            }
            case SCENE_WATER: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 20.5, baseY + 2.0, baseZ + 6.5, 180.0f, 26.0f);
                }
                snapClientLook(mc, 180.0f, 26.0f);
                if (waitUntilChunksReady(mc, 40, 90)) {
                    capture(mc, "05_water.png");
                    transition(Phase.SCENE_LAVA);
                }
                break;
            }
            case SCENE_LAVA: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 12800");
                    teleportPlayer(mc, Level.OVERWORLD, baseX - 19.5, baseY + 2.0, baseZ + 6.5, 180.0f, 22.0f);
                }
                snapClientLook(mc, 180.0f, 22.0f);
                if (waitUntilChunksReady(mc, 40, 90)) {
                    capture(mc, "06_lava.png");
                    transition(Phase.SCENE_FOG);
                }
                break;
            }
            case SCENE_FOG: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 6000");
                    mc.options.renderDistance = 2;
                    mc.levelRenderer.allChanged();
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, 2.0f);
                }
                snapClientLook(mc, 180.0f, 2.0f);
                if (waitUntilChunksReady(mc, 50, 90)) {
                    capture(mc, "07_fog.png");
                    mc.options.renderDistance = 8;
                    mc.levelRenderer.allChanged();
                    transition(Phase.SCENE_RAIN);
                }
                break;
            }
            case SCENE_RAIN: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 6000");
                    runCommand(mc, "weather rain 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.0, baseZ + 0.5, 180.0f, -8.0f);
                }
                snapClientLook(mc, 180.0f, -8.0f);
                if (waitUntilChunksReady(mc, 55, 100)) {
                    capture(mc, "08_rain.png");
                    runCommand(mc, "weather clear 6000");
                    transition(Phase.SCENE_ENTITIES);
                }
                break;
            }
            case SCENE_ENTITIES: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 6000");
                    runCommand(mc, "weather clear 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 40.5, baseY + 1.0, baseZ + 6.5, 180.0f, 5.0f);
                }
                snapClientLook(mc, 180.0f, 5.0f);
                if (waitUntilChunksReady(mc, 70, 110)) {
                    capture(mc, "11_entities.png");
                    transition(Phase.SCENE_PARTICLES);
                }
                break;
            }
            case SCENE_PARTICLES: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 13000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 60.5, baseY + 1.0, baseZ + 2.5, 180.0f, 0.0f);
                }
                snapClientLook(mc, 180.0f, 0.0f);
                waitTicks++;
                if (waitTicks >= 25 && waitTicks <= 39) {
                    spawnShowcaseParticles(mc);
                }
                if (waitTicks >= 40) {
                    capture(mc, "10_particles.png");
                    transition(Phase.SCENE_TEXT_RENDERING);
                }
                break;
            }
            case SCENE_TEXT_RENDERING: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    runCommand(mc, "time set 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX - 39.5, baseY + 1.0, baseZ + 1.8, 180.0f, 2.0f);
                    mc.gui.getChat().addMessage(new TextComponent("[Cornea M0] Text check: ABCxyz 0123456789 !@#"));
                    mc.gui.getChat().addMessage(new TextComponent("[Cornea M0] Unmodified OpenGL 2.1 baseline"));
                }
                snapClientLook(mc, 180.0f, 2.0f);
                if (waitUntilChunksReady(mc, 30, 80)) {
                    capture(mc, "13_text_rendering.png");
                    transition(Phase.SCENE_NETHER);
                }
                break;
            }
            case SCENE_NETHER: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    teleportPlayer(mc, Level.NETHER, netherX + 0.5, netherY + 1.0, netherZ + 0.5, 180.0f, 8.0f);
                }
                snapClientLook(mc, 180.0f, 8.0f);
                if (waitUntilChunksReady(mc, 90, 140)) {
                    capture(mc, "09_nether.png");
                    transition(Phase.FINISH);
                }
                break;
            }
            case FINISH: {
                writeManifest();
                LOGGER.info("Captured all {} baseline scenes into {}", capturedScenes.size(), outputDir.getAbsolutePath());
                phase = Phase.DONE;
                mc.stop();
                break;
            }
            case DONE:
            default:
                break;
        }
    }

    private void transition(Phase next) {
        phase = next;
        waitTicks = 0;
        stepPrepared = false;
    }

    private boolean waitUntilChunksReady(Minecraft mc, int minTicks, int maxTicks) {
        waitTicks++;
        if (waitTicks < minTicks) {
            return false;
        }
        return mc.levelRenderer.hasRenderedAllChunks() || waitTicks >= maxTicks;
    }

    private void capture(Minecraft mc, String fileName) throws IOException {
        mc.options.tutorialStep = TutorialSteps.NONE;
        mc.getToasts().clear();
        RenderTarget target = mc.getMainRenderTarget();
        File outFile = new File(outputDir, fileName);
        try (NativeImage image = Screenshot.takeScreenshot(target.width, target.height, target)) {
            image.writeToFile(outFile);
        }
        capturedScenes.add(fileName);
        LOGGER.info("Captured baseline scene {} ({}x{})", fileName, target.width, target.height);
    }

    private void prepareWorldStations(IntegratedServer server) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            throw new IllegalStateException("Overworld level is null");
        }

        runServerCommand(server, "gamerule doDaylightCycle false");
        runServerCommand(server, "gamerule doWeatherCycle false");
        runServerCommand(server, "gamerule doMobSpawning false");
        runServerCommand(server, "gamerule doFireTick false");
        runServerCommand(server, "gamerule randomTickSpeed 0");
        runServerCommand(server, "gamerule sendCommandFeedback false");
        runServerCommand(server, "gamerule announceAdvancements false");
        runServerCommand(server, "time set 6000");
        runServerCommand(server, "weather clear 6000");

        int[] site = findRainSite(overworld);
        baseX = site[0];
        baseZ = site[1];
        baseY = Math.max(64, overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, baseX, baseZ));
        LOGGER.info("Selected Overworld RAIN baseline site at ({}, {}, {})", baseX, baseY, baseZ);

        // Vista pad + foreground torches for day/night/fog/rain/F3/hand shots
        fillSolid(overworld, baseX - 2, baseY - 3, baseZ - 2, baseX + 2, baseY, baseZ + 2, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, baseX - 3, baseY + 1, baseZ - 7, baseX + 3, baseY + 6, baseZ + 2);
        placeTorchPedestal(overworld, baseX - 3, baseY, baseZ - 4);
        placeTorchPedestal(overworld, baseX + 3, baseY, baseZ - 4);
        placeTorchPedestal(overworld, baseX - 3, baseY, baseZ - 8);
        placeTorchPedestal(overworld, baseX + 3, baseY, baseZ - 8);

        // Water pool station at (baseX + 20, baseY, baseZ)
        int wx = baseX + 20;
        fillSolid(overworld, wx - 4, baseY - 4, baseZ - 4, wx + 4, baseY, baseZ + 7, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, wx - 5, baseY + 1, baseZ - 5, wx + 5, baseY + 7, baseZ + 8);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockState floor = ((dx + dz) & 1) == 0 ? Blocks.SAND.defaultBlockState() : Blocks.PRISMARINE_BRICKS.defaultBlockState();
                overworld.setBlockAndUpdate(new BlockPos(wx + dx, baseY - 3, baseZ + dz), floor);
                for (int dy = -2; dy <= 0; dy++) {
                    overworld.setBlockAndUpdate(new BlockPos(wx + dx, baseY + dy, baseZ + dz), Blocks.WATER.defaultBlockState());
                }
            }
        }
        overworld.setBlockAndUpdate(new BlockPos(wx - 1, baseY - 3, baseZ - 1), Blocks.SEA_LANTERN.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(wx + 1, baseY - 3, baseZ + 1), Blocks.SEA_LANTERN.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(wx, baseY + 1, baseZ + 6), Blocks.STONE_BRICKS.defaultBlockState());

        // Lava pool + lava fall station at (baseX - 20, baseY, baseZ)
        int lx = baseX - 20;
        fillSolid(overworld, lx - 4, baseY - 2, baseZ - 5, lx + 4, baseY, baseZ + 7, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, lx - 5, baseY + 1, baseZ - 5, lx + 5, baseY + 7, baseZ + 8);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                overworld.setBlockAndUpdate(new BlockPos(lx + dx, baseY, baseZ + dz), Blocks.LAVA.defaultBlockState());
            }
        }
        fillSolid(overworld, lx - 1, baseY + 1, baseZ - 4, lx + 1, baseY + 3, baseZ - 4, Blocks.STONE_BRICKS.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(lx, baseY + 3, baseZ - 3), Blocks.LAVA.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(lx, baseY + 1, baseZ + 6), Blocks.STONE_BRICKS.defaultBlockState());

        // Entities station at (baseX + 40, baseY, baseZ)
        int ex = baseX + 40;
        fillSolid(overworld, ex - 6, baseY - 2, baseZ - 4, ex + 6, baseY, baseZ + 8, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, ex - 6, baseY + 1, baseZ - 4, ex + 6, baseY + 6, baseZ + 8);
        // Shade roof high overhead so zombie never ignites in daylight
        fillSolid(overworld, ex - 6, baseY + 6, baseZ - 4, ex + 6, baseY + 6, baseZ + 1, Blocks.STONE_BRICKS.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(ex - 5, baseY + 1, baseZ + 2), Blocks.TORCH.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(ex + 5, baseY + 1, baseZ + 2), Blocks.TORCH.defaultBlockState());
        double entityZ = baseZ - 1.5;
        runServerCommand(server, String.format(Locale.ROOT, "summon minecraft:cow %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,Rotation:[0f,0f]}", ex - 4.0, baseY + 1.0, entityZ));
        runServerCommand(server, String.format(Locale.ROOT, "summon minecraft:sheep %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,Rotation:[0f,0f]}", ex - 2.0, baseY + 1.0, entityZ));
        runServerCommand(server, String.format(Locale.ROOT, "summon minecraft:creeper %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,Rotation:[0f,0f]}", ex + 0.5, baseY + 1.0, entityZ));
        runServerCommand(server, String.format(Locale.ROOT, "summon minecraft:zombie %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b,Rotation:[0f,0f]}", ex + 2.5, baseY + 1.0, entityZ));
        runServerCommand(server, String.format(Locale.ROOT,
            "summon minecraft:armor_stand %.2f %.2f %.2f {NoGravity:1b,Invulnerable:1b,ShowArms:1b,Rotation:[0f,0f],ArmorItems:[{id:\"minecraft:diamond_boots\",Count:1b},{id:\"minecraft:diamond_leggings\",Count:1b},{id:\"minecraft:diamond_chestplate\",Count:1b},{id:\"minecraft:diamond_helmet\",Count:1b}],HandItems:[{id:\"minecraft:diamond_sword\",Count:1b},{}]}",
            ex + 4.5, baseY + 1.0, entityZ));

        // Particles station at (baseX + 60, baseY, baseZ)
        int px = baseX + 60;
        fillSolid(overworld, px - 4, baseY - 2, baseZ - 5, px + 4, baseY, baseZ + 4, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, px - 4, baseY + 1, baseZ - 5, px + 4, baseY + 6, baseZ + 4);
        fillSolid(overworld, px - 3, baseY + 1, baseZ - 4, px + 3, baseY + 3, baseZ - 4, Blocks.OBSIDIAN.defaultBlockState());

        // Text / sign station at (baseX - 40, baseY, baseZ)
        int tx = baseX - 40;
        fillSolid(overworld, tx - 4, baseY - 2, baseZ - 4, tx + 4, baseY, baseZ + 4, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, tx - 4, baseY + 1, baseZ - 4, tx + 4, baseY + 5, baseZ + 4);
        fillSolid(overworld, tx - 3, baseY + 1, baseZ - 3, tx + 3, baseY + 3, baseZ - 3, Blocks.STONE_BRICKS.defaultBlockState());
        placeSign(overworld, new BlockPos(tx - 1, baseY + 1, baseZ - 2), DyeColor.BLACK,
            "Cornea M0", "OpenGL 2.1", "Baseline", "1.16.1 Fabric");
        placeSign(overworld, new BlockPos(tx, baseY + 1, baseZ - 2), DyeColor.BLUE,
            "0123456789", "!@#$%^&*()", "AaBbCcXxYyZz", "Mojang Maps");
        placeSign(overworld, new BlockPos(tx + 1, baseY + 1, baseZ - 2), DyeColor.RED,
            "Signs & Text", "HUD Chat OK", "Fixed-Func", "--- OK ---");

        // Nether cavern balcony
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether != null) {
            int[] nSite = findNetherCavern(nether);
            netherX = nSite[0];
            netherY = nSite[1];
            netherZ = nSite[2];
            LOGGER.info("Selected Nether baseline site at ({}, {}, {})", netherX, netherY, netherZ);
            fillSolid(nether, netherX - 2, netherY, netherZ - 2, netherX + 2, netherY, netherZ + 2, Blocks.OBSIDIAN.defaultBlockState());
            fillAir(nether, netherX - 3, netherY + 1, netherZ - 8, netherX + 3, netherY + 5, netherZ + 3);
            nether.setBlockAndUpdate(new BlockPos(netherX - 2, netherY + 1, netherZ - 2), Blocks.GLOWSTONE.defaultBlockState());
            nether.setBlockAndUpdate(new BlockPos(netherX + 2, netherY + 1, netherZ - 2), Blocks.GLOWSTONE.defaultBlockState());
            // Guarantee lava visibility in cavern view
            nether.setBlockAndUpdate(new BlockPos(netherX + 3, netherY + 3, netherZ - 9), Blocks.NETHERRACK.defaultBlockState());
            nether.setBlockAndUpdate(new BlockPos(netherX + 2, netherY + 3, netherZ - 9), Blocks.LAVA.defaultBlockState());
        }
    }

    private int[] findRainSite(ServerLevel level) {
        int[] fallback = null;
        for (int radius = 0; radius <= 768; radius += 48) {
            for (int dx = -radius; dx <= radius; dx += 48) {
                for (int dz = -radius; dz <= radius; dz += 48) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius && radius != 0) {
                        continue;
                    }
                    Biome biome = level.getBiome(new BlockPos(dx, 70, dz));
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz);
                    if (biome.getPrecipitation() == Biome.Precipitation.RAIN && y >= 64 && y <= 90) {
                        if (fallback == null) {
                            fallback = new int[]{dx, dz};
                        }
                        int y16 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz - 16);
                        int y32 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz - 32);
                        if (y16 <= y + 2 && y32 <= y + 4) {
                            return new int[]{dx, dz};
                        }
                    }
                }
            }
        }
        return fallback != null ? fallback : new int[]{0, 0};
    }

    private int[] findNetherCavern(ServerLevel nether) {
        int bestX = 0;
        int bestY = 64;
        int bestZ = 0;
        int bestAir = -1;
        int[] coords = {0, 48, -48, 96, -96};
        int[] ys = {56, 66, 76};
        for (int cx : coords) {
            for (int cz : coords) {
                for (int cy : ys) {
                    int air = 0;
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int dy = 1; dy <= 4; dy++) {
                            for (int dz = -12; dz <= -1; dz++) {
                                if (nether.isEmptyBlock(new BlockPos(cx + dx, cy + dy, cz + dz))) {
                                    air++;
                                }
                            }
                        }
                    }
                    if (air > bestAir) {
                        bestAir = air;
                        bestX = cx;
                        bestY = cy;
                        bestZ = cz;
                    }
                }
            }
        }
        return new int[]{bestX, bestY, bestZ};
    }

    private void placeTorchPedestal(ServerLevel level, int x, int baseLevelY, int z) {
        level.setBlockAndUpdate(new BlockPos(x, baseLevelY + 1, z), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(x, baseLevelY + 2, z), Blocks.TORCH.defaultBlockState());
    }

    private void placeSign(ServerLevel level, BlockPos pos, DyeColor color, String l0, String l1, String l2, String l3) {
        BlockState state = Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, 0);
        level.setBlockAndUpdate(pos, state);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SignBlockEntity) {
            SignBlockEntity sign = (SignBlockEntity) be;
            sign.setColor(color);
            sign.setMessage(0, new TextComponent(l0));
            sign.setMessage(1, new TextComponent(l1));
            sign.setMessage(2, new TextComponent(l2));
            sign.setMessage(3, new TextComponent(l3));
            sign.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    private void fillSolid(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, z), state);
                }
            }
        }
    }

    private void fillAir(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
        fillSolid(level, x0, y0, z0, x1, y1, z1, Blocks.AIR.defaultBlockState());
    }

    private void spawnShowcaseParticles(Minecraft mc) {
        runCommand(mc, String.format("particle minecraft:flame %d.0 %d.2 %d.5 0.6 0.4 0.3 0.01 18 force", baseX + 59, baseY + 2, baseZ - 2));
        runCommand(mc, String.format("particle minecraft:heart %d.5 %d.6 %d.5 0.6 0.4 0.3 0.01 12 force", baseX + 60, baseY + 2, baseZ - 2));
        runCommand(mc, String.format("particle minecraft:cloud %d.0 %d.4 %d.5 0.6 0.4 0.3 0.01 14 force", baseX + 62, baseY + 2, baseZ - 2));
        runCommand(mc, String.format("particle minecraft:campfire_cosy_smoke %d.5 %d.2 %d.5 0.8 0.5 0.3 0.01 14 force", baseX + 60, baseY + 2, baseZ - 2));
        runCommand(mc, String.format("particle minecraft:enchant %d.5 %d.5 %d.5 1.2 0.6 0.4 0.2 35 force", baseX + 60, baseY + 2, baseZ - 2));
    }

    private void populatePlayerInventory(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        mc.player.inventory.clearContent();
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        pickaxe.enchant(Enchantments.BLOCK_EFFICIENCY, 5);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(Enchantments.SHARPNESS, 5);

        mc.player.inventory.setItem(0, new ItemStack(Items.CRAFTING_TABLE));
        mc.player.inventory.setItem(1, pickaxe);
        mc.player.inventory.setItem(2, sword);
        mc.player.inventory.setItem(3, new ItemStack(Items.GRASS_BLOCK, 64));
        mc.player.inventory.setItem(4, new ItemStack(Items.OAK_LOG, 32));
        mc.player.inventory.setItem(5, new ItemStack(Items.TORCH, 64));
        mc.player.inventory.setItem(6, new ItemStack(Items.WATER_BUCKET));
        mc.player.inventory.setItem(7, new ItemStack(Items.LAVA_BUCKET));
        mc.player.inventory.setItem(9, new ItemStack(Items.GOLDEN_APPLE, 16));
        mc.player.inventory.setItem(10, new ItemStack(Items.COMPASS));
        mc.player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.DIAMOND_SWORD));
        mc.player.inventory.selected = 0;
    }

    private void equipShowcaseHands(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        mc.player.inventory.setItem(0, new ItemStack(Items.CRAFTING_TABLE));
        mc.player.inventory.selected = 0;
        mc.player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.DIAMOND_SWORD));
        runCommand(mc, "replaceitem entity @p weapon.mainhand minecraft:crafting_table 1");
        runCommand(mc, "replaceitem entity @p weapon.offhand minecraft:diamond_sword 1");
    }

    private void clearHands(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        mc.player.inventory.selected = 8;
        mc.player.inventory.setItem(8, ItemStack.EMPTY);
        mc.player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        runCommand(mc, "replaceitem entity @p weapon.offhand minecraft:air");
    }

    private void teleportPlayer(Minecraft mc, net.minecraft.resources.ResourceKey<Level> dimension,
                                double x, double y, double z, float yaw, float pitch) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            return;
        }
        String playerName = mc.player.getGameProfile().getName();
        server.execute(() -> {
            ServerLevel target = server.getLevel(dimension);
            ServerPlayer sp = server.getPlayerList().getPlayerByName(playerName);
            if (target != null && sp != null) {
                sp.teleportTo(target, x, y, z, yaw, pitch);
            }
        });
    }

    private void snapClientLook(Minecraft mc, float yaw, float pitch) {
        if (mc.player == null) {
            return;
        }
        mc.player.yRot = yaw;
        mc.player.yRotO = yaw;
        mc.player.yHeadRot = yaw;
        mc.player.yHeadRotO = yaw;
        mc.player.xRot = pitch;
        mc.player.xRotO = pitch;
    }

    private void runCommand(Minecraft mc, String command) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> runServerCommand(server, command));
        }
    }

    private void runServerCommand(IntegratedServer server, String command) {
        server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private void writeManifest() throws IOException {
        String loaderVersion = FabricLoader.getInstance()
            .getModContainer("fabricloader")
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("unknown");
        StringBuilder scenesJson = new StringBuilder();
        for (int i = 0; i < capturedScenes.size(); i++) {
            if (i > 0) {
                scenesJson.append(",\n");
            }
            scenesJson.append("    \"").append(escapeJson(capturedScenes.get(i))).append("\"");
        }
        String json = "{\n"
            + "  \"minecraftVersion\": \"1.16.1\",\n"
            + "  \"fabricLoaderVersion\": \"" + escapeJson(loaderVersion) + "\",\n"
            + "  \"lwjglVersion\": \"" + escapeJson(Version.getVersion()) + "\",\n"
            + "  \"javaVersion\": \"" + escapeJson(System.getProperty("java.version", "unknown")) + "\",\n"
            + "  \"osArch\": \"" + escapeJson(System.getProperty("os.arch", "unknown")) + "\",\n"
            + "  \"glVendor\": \"" + escapeJson(GlUtil.getVendor()) + "\",\n"
            + "  \"glRenderer\": \"" + escapeJson(GlUtil.getRenderer()) + "\",\n"
            + "  \"glVersion\": \"" + escapeJson(GlUtil.getOpenGLVersion()) + "\",\n"
            + "  \"worldSeed\": " + WORLD_SEED + ",\n"
            + "  \"scenes\": [\n"
            + scenesJson + "\n"
            + "  ]\n"
            + "}\n";
        Files.write(new File(outputDir, "manifest.json").toPath(), json.getBytes(StandardCharsets.UTF_8));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursive(child);
            }
        }
        file.delete();
    }
}
