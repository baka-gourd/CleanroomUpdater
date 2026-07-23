package cc.nptr.cleanroomupdater.core;

import cc.nptr.cleanroomupdater.runtime.UpdaterRuntime;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import java.io.File;
import java.util.Collections;
import java.util.Map;

@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.Name("CleanroomUpdater")
@IFMLLoadingPlugin.SortingIndex(-1000)
@IFMLLoadingPlugin.TransformerExclusions("cc.nptr.cleanroomupdater.")
public final class CleanroomUpdaterCorePlugin implements IFMLLoadingPlugin {
    @Override public String[] getASMTransformerClass() { return new String[0]; }
    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }

    @Override @SuppressWarnings("unchecked")
    public void injectData(Map<String, Object> data) {
        if (FMLLaunchHandler.side().isServer()) return;
        Object location = data.get("mcLocation");
        if (!(location instanceof File)) return;
        Object rawArguments = Launch.blackboard.get("forgeLaunchArgs");
        Map<String, String> arguments = rawArguments instanceof Map ? (Map<String, String>) rawArguments : Collections.<String, String>emptyMap();
        UpdaterRuntime.INSTANCE.start((File) location, arguments);
    }

    @Override public String getAccessTransformerClass() { return null; }
}
