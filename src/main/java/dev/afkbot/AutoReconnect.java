package dev.afkbot;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** Verbindet nach Kick/Restart automatisch neu und joint optional beim Spielstart. */
public final class AutoReconnect {
    private static Screen trackedScreen;
    private static Button button;
    private static int ticksLeft = -1;
    private static int failedAttempts = 0;

    private static boolean startupChecked = false;
    private static int startupJoinTicks = -1;

    private AutoReconnect() {}

    private static boolean active() {
        BotConfig cfg = AfkBot.config();
        return cfg.autoReconnect && !cfg.stayOffline && cfg.lastServerIp != null;
    }

    /** ScreenEvents.AFTER_INIT: Countdown-Knopf auf dem "Verbindung getrennt"-Bildschirm einblenden. */
    public static void onScreenInit(Minecraft mc, Screen screen, int width, int height) {
        if (screen instanceof TitleScreen && !startupChecked) {
            startupChecked = true;
            BotConfig cfg = AfkBot.config();
            if (cfg.autoJoinOnStartup && !cfg.stayOffline && cfg.lastServerIp != null) {
                startupJoinTicks = 60; // kurz warten, bis der Client fertig geladen ist
            }
        }

        if (!(screen instanceof DisconnectedScreen) || !active()) return;

        if (screen != trackedScreen) {
            trackedScreen = screen;
            int delay = AfkBot.config().reconnectDelaySeconds << Math.min(failedAttempts, 4);
            ticksLeft = Math.min(delay, AfkBot.config().maxReconnectDelaySeconds) * 20;
        }
        button = Button.builder(label(), b -> cancel())
                .bounds(width / 2 - 110, 8, 220, 20)
                .build();
        Screens.getWidgets(screen).add(button);
    }

    public static void tick(Minecraft mc) {
        Screen current = mc.gui.screen();

        if (startupJoinTicks >= 0) {
            if (!(current instanceof TitleScreen)) {
                startupJoinTicks = -1; // Spieler hat schon etwas anderes geklickt
            } else if (startupJoinTicks-- == 0) {
                AfkBot.LOG.info("[AfkBot] Auto-Join beim Start: {}", AfkBot.config().lastServerIp);
                connect(mc);
            }
        }

        if (ticksLeft < 0) return;
        if (current != trackedScreen || !active()) {
            ticksLeft = -1;
            trackedScreen = null;
            return;
        }
        ticksLeft--;
        if (ticksLeft % 20 == 0 && button != null) button.setMessage(label());
        if (ticksLeft <= 0) {
            ticksLeft = -1;
            trackedScreen = null;
            failedAttempts++;
            AfkBot.LOG.info("[AfkBot] Reconnect-Versuch {} zu {}", failedAttempts, AfkBot.config().lastServerIp);
            connect(mc);
        }
    }

    /** Wird bei erfolgreichem Join aufgerufen. */
    public static void onJoined() {
        failedAttempts = 0;
        ticksLeft = -1;
        trackedScreen = null;
        startupJoinTicks = -1;
    }

    private static void cancel() {
        ticksLeft = -1;
        trackedScreen = null;
        if (button != null) {
            button.setMessage(Component.literal("Auto-Reconnect abgebrochen"));
            button.active = false;
        }
    }

    private static Component label() {
        int secs = Math.max(0, (ticksLeft + 19) / 20);
        return Component.literal("Auto-Reconnect in " + secs + "s  (klicken = abbrechen)");
    }

    public static void connect(Minecraft mc) {
        BotConfig cfg = AfkBot.config();
        String ip = cfg.lastServerIp;
        if (ip == null) return;

        // Eintrag aus der Serverliste verwenden, damit z.B. "Ressourcenpaket akzeptiert" erhalten bleibt
        ServerData data = null;
        try {
            ServerList list = new ServerList(mc);
            list.load();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).ip.equalsIgnoreCase(ip)) {
                    data = list.get(i);
                    break;
                }
            }
        } catch (Exception e) {
            AfkBot.LOG.warn("[AfkBot] Serverliste nicht lesbar", e);
        }
        if (data == null) data = new ServerData(cfg.lastServerName, ip, ServerData.Type.OTHER);

        ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc,
                ServerAddress.parseString(ip), data, false, null);
    }
}
