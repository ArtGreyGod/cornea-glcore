package dev.cornea.glcore;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client entrypoint for Cornea GLCore.
 */
public final class CorneaGlCoreMod implements ClientModInitializer {
    public static final String MOD_ID = "cornea-glcore";
    private static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("Cornea GLCore {} initialized (M0 unmodified-GL baseline)", version());
    }

    /**
     * Returns the loaded mod version string, or "dev" if queried outside a loader container.
     */
    public static String version() {
        return FabricLoader.getInstance()
            .getModContainer(MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("dev");
    }
}
