package cc.nptr.cleanroomupdater.client;

import cc.nptr.cleanroomupdater.runtime.UpdateStatus;
import cc.nptr.cleanroomupdater.runtime.UpdaterRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.toasts.SystemToast;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.concurrent.atomic.AtomicBoolean;

public final class UpdateNotifier {
    public static final UpdateNotifier INSTANCE = new UpdateNotifier();
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean shown = new AtomicBoolean();

    private UpdateNotifier() {}

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (!(event.getGui() instanceof GuiMainMenu) || !started.compareAndSet(false, true)) return;
        if (showIfReady() || isFinishedWithoutUpdate()) return;

        Thread notifier = new Thread(() -> {
            for (int attempt = 0; attempt < 300; attempt++) {
                try {
                    Thread.sleep(1000L);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (showIfReady() || isFinishedWithoutUpdate()) return;
            }
        }, "Cleanroom Update Notifier");
        notifier.setDaemon(true);
        notifier.start();
    }

    private boolean showIfReady() {
        UpdateStatus.Snapshot status = UpdaterRuntime.INSTANCE.status().snapshot();
        if (shown.get() || status.state() != UpdateStatus.State.READY) return shown.get();
        if (!shown.compareAndSet(false, true)) return true;
        Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.addScheduledTask(() -> {
            String subtitle = status.launcherRestartRequired()
                    ? "toast.cleanroomupdater.ready.restart"
                    : "toast.cleanroomupdater.ready.nextlaunch";
            minecraft.getToastGui().add(new SystemToast(
                    SystemToast.Type.TUTORIAL_HINT,
                    new TextComponentTranslation("toast.cleanroomupdater.ready.title"),
                    new TextComponentTranslation(subtitle)
            ));
        });
        return true;
    }

    private boolean isFinishedWithoutUpdate() {
        UpdateStatus.State state = UpdaterRuntime.INSTANCE.status().snapshot().state();
        return state == UpdateStatus.State.DISABLED || state == UpdateStatus.State.UP_TO_DATE ||
                state == UpdateStatus.State.FAILED || state == UpdateStatus.State.ROLLED_BACK;
    }
}
