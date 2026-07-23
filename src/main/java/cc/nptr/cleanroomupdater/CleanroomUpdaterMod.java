package cc.nptr.cleanroomupdater;

import cc.nptr.cleanroomupdater.client.UpdateNotifier;
import cc.nptr.cleanroomupdater.runtime.UpdateStatus;
import cc.nptr.cleanroomupdater.runtime.UpdaterConfig;
import cc.nptr.cleanroomupdater.runtime.UpdaterPaths;
import cc.nptr.cleanroomupdater.runtime.UpdaterRuntime;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = Reference.MOD_ID, name = Reference.MOD_NAME, version = Reference.VERSION,
        clientSideOnly = true, acceptableRemoteVersions = "*",
        guiFactory = "cc.nptr.cleanroomupdater.client.CleanroomUpdaterGuiFactory")
public final class CleanroomUpdaterMod {
    private static final Logger LOGGER = LogManager.getLogger(Reference.MOD_NAME);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(UpdateNotifier.INSTANCE);
        try {
            UpdaterPaths paths = UpdaterRuntime.INSTANCE.paths();
            if (paths != null) UpdaterConfig.load(paths);
        } catch (Exception exception) {
            LOGGER.error("Could not load Cleanroom Updater configuration", exception);
        }
    }

    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        UpdaterRuntime.INSTANCE.markHealthy();
        UpdateStatus.Snapshot status = UpdaterRuntime.INSTANCE.status().snapshot();
        LOGGER.info(status.message());
    }
}
