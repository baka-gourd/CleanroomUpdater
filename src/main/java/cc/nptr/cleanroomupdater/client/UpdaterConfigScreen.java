package cc.nptr.cleanroomupdater.client;

import cc.nptr.cleanroomupdater.Reference;
import cc.nptr.cleanroomupdater.runtime.UpdaterConfig;
import cc.nptr.cleanroomupdater.runtime.UpdaterPaths;
import cc.nptr.cleanroomupdater.runtime.UpdaterRuntime;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;

public final class UpdaterConfigScreen extends GuiScreen {
    private static final Logger LOGGER = LogManager.getLogger(Reference.MOD_NAME);
    private static final int DONE = 0;
    private static final int ENABLED = 1;
    private static final int COOLDOWN_DOWN = 2;
    private static final int COOLDOWN_UP = 3;
    private static final int FORCE_ONCE = 4;

    private final GuiScreen parent;
    private UpdaterPaths paths;
    private UpdaterConfig original;
    private boolean enabled;
    private int cooldownDays;
    private boolean forceOnce;
    private GuiButton enabledButton;
    private GuiButton cooldownButton;
    private GuiButton forceButton;
    private boolean initialized;
    private boolean saveAttempted;

    public UpdaterConfigScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        buttonList.clear();
        if (!initialized) {
            paths = UpdaterRuntime.INSTANCE.paths();
            if (paths == null) {
                LOGGER.error("Updater paths are unavailable; using in-memory defaults");
                original = UpdaterConfig.defaults();
            }
            try {
                if (paths != null) {
                    paths.create();
                    original = UpdaterConfig.load(paths);
                }
            } catch (Exception exception) {
                LOGGER.error("Could not load updater settings", exception);
                original = UpdaterConfig.defaults();
            }
            enabled = original.enabled();
            cooldownDays = original.cooldownDays();
            forceOnce = original.forceUpdateOnce();
            initialized = true;
        }

        int center = width / 2;
        enabledButton = addButton(new GuiButton(ENABLED, center - 100, 48, 200, 20, ""));
        addButton(new GuiButton(COOLDOWN_DOWN, center - 100, 92, 40, 20, "-"));
        cooldownButton = addButton(new GuiButton(-1, center - 55, 92, 110, 20, ""));
        cooldownButton.enabled = false;
        addButton(new GuiButton(COOLDOWN_UP, center + 60, 92, 40, 20, "+"));
        forceButton = addButton(new GuiButton(FORCE_ONCE, center - 100, 128, 200, 20, ""));
        addButton(new GuiButton(DONE, center - 100, height - 28, 200, 20, I18n.format("gui.done")));
        refreshLabels();
    }

    @Override protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        switch (button.id) {
            case DONE:
                save();
                mc.displayGuiScreen(parent);
                return;
            case ENABLED:
                enabled = !enabled;
                break;
            case COOLDOWN_DOWN:
                if (cooldownDays > 0) cooldownDays--;
                break;
            case COOLDOWN_UP:
                if (cooldownDays < 365) cooldownDays++;
                break;
            case FORCE_ONCE:
                forceOnce = !forceOnce;
                break;
            default:
                return;
        }
        refreshLabels();
    }

    private void refreshLabels() {
        enabledButton.displayString = I18n.format("config.cleanroomupdater.auto", onOff(enabled));
        cooldownButton.displayString = I18n.format("config.cleanroomupdater.cooldown", cooldownDays);
        forceButton.displayString = I18n.format("config.cleanroomupdater.force", yesNo(forceOnce));
    }

    private static String onOff(boolean value) {
        return I18n.format(value ? "options.on" : "options.off");
    }

    private static String yesNo(boolean value) {
        return I18n.format(value ? "gui.yes" : "gui.no");
    }

    private void save() {
        if (saveAttempted) return;
        saveAttempted = true;
        if (paths == null) return;
        try {
            original.userSettings(enabled, cooldownDays, forceOnce).save(paths);
        } catch (Exception exception) {
            LOGGER.error("Could not save updater settings", exception);
        }
    }

    @Override public void onGuiClosed() { save(); }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, I18n.format("config.cleanroomupdater.title"), width / 2, 20, 0xFFFFFF);
        drawCenteredString(fontRenderer, I18n.format("config.cleanroomupdater.cooldown.label"), width / 2, 78, 0xA0A0A0);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
