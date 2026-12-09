package dev.afkbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Einstellungen, gespeichert in config/afkbot.json. */
public final class BotConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("afkbot.json");

    /** Nach einem Kick / Server-Restart automatisch neu verbinden. */
    public boolean autoReconnect = true;
    /** Erste Wartezeit vor dem Reconnect (verdoppelt sich bei Fehlversuchen). */
    public int reconnectDelaySeconds = 15;
    /** Maximale Wartezeit zwischen zwei Versuchen. */
    public int maxReconnectDelaySeconds = 120;
    /** Beim Spielstart automatisch dem zuletzt besuchten Server beitreten. */
    public boolean autoJoinOnStartup = true;

    /** Wird gesetzt, wenn der Bot sich absichtlich ausgeloggt hat: dann kein Reconnect, bis du selbst wieder joinst. */
    public boolean stayOffline = false;

    /** Zuletzt besuchter Server (wird beim Joinen automatisch gesetzt). */
    public String lastServerIp = null;
    public String lastServerName = "AFK Server";

    /** Suchradius fuer Kisten um den Spieler (wird zusaetzlich durch die Reichweite begrenzt). */
    public int chestRadius = 4;
    /** Ticks zwischen Aktionen (20 Ticks = 1 Sekunde). Hoeher = vorsichtiger gegenueber Anti-Cheat. */
    public int actionDelayTicks = 3;
    /** Klicks pro Aktion beim Abzaehlen einzelner Items. */
    public int clicksPerAction = 2;
    /** Nach der Kisten-Aufgabe ausloggen und ausgeloggt bleiben. */
    public boolean logoutAfterTask = true;
    /** Fehlen nach allen Kisten noch Items: so lange warten und dann neu suchen (0 = nicht warten, sofort aufhoeren). */
    public int retryWaitSeconds = 300;
    /** Wie oft hoechstens neu gesucht wird (0 = unbegrenzt, bis die Anzahl erreicht ist oder /afkbot stop). */
    public int maxRetries = 0;

    /** Spieler, die den Bot per Chat/Whisper steuern duerfen (leer = Fernsteuerung aus). */
    public List<String> owners = new ArrayList<>();
    /** Praefix fuer Chat-Befehle, z.B. "!afkbot take diamond 32". */
    public String chatPrefix = "!afkbot";
    /** Ergebnis per /msg an den Auftraggeber zuruecksenden. */
    public boolean replyToOwner = true;

    public static BotConfig load() {
        if (Files.exists(FILE)) {
            try {
                BotConfig cfg = GSON.fromJson(Files.readString(FILE), BotConfig.class);
                if (cfg != null) {
                    if (cfg.owners == null) cfg.owners = new ArrayList<>();
                    cfg.save();
                    return cfg;
                }
            } catch (Exception e) {
                AfkBot.LOG.error("afkbot.json konnte nicht gelesen werden, nutze Standardwerte", e);
            }
        }
        BotConfig cfg = new BotConfig();
        cfg.save();
        return cfg;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            AfkBot.LOG.error("afkbot.json konnte nicht gespeichert werden", e);
        }
    }

    public boolean isOwner(String name) {
        return owners.stream().anyMatch(o -> o.equalsIgnoreCase(name));
    }
}
