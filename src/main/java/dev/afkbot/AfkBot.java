package dev.afkbot;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class AfkBot implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("afkbot");

    private static BotConfig config;
    private static ChestTask task;
    /** Aufgabe, die durch Kick / Restart unterbrochen wurde und nach dem Reconnect weiterlaeuft. */
    private static ChestTask pausedTask;
    private static String pausedServer;
    private static int logoutTicks = -1;

    public static BotConfig config() { return config; }

    @Override
    public void onInitializeClient() {
        config = BotConfig.load();

        ClientTickEvents.END_CLIENT_TICK.register(AfkBot::tick);
        ScreenEvents.AFTER_INIT.register(AutoReconnect::onScreenInit);

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            ServerData server = mc.getCurrentServer();
            if (server != null && !server.isLan() && !server.isRealm()) {
                config.lastServerIp = server.ip;
                config.lastServerName = server.name;
            }
            config.stayOffline = false; // du bist wieder drin -> Reconnect wieder scharf
            config.save();
            AutoReconnect.onJoined();
            if (pausedTask != null) {
                if (server != null && server.ip.equals(pausedServer)) {
                    task = pausedTask;
                    task.resumeAfterReconnect();
                    say("Wieder verbunden, mache weiter: " + task.status());
                }
                pausedTask = null;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            // laufende Aufgabe merken, damit sie nach Kick / Restart weitergeht
            if (task != null && !task.isDone()) {
                pausedTask = task;
                pausedServer = config.lastServerIp;
                LOG.info("[AfkBot] Verbindung weg, Aufgabe pausiert: {}", task.status());
            }
            task = null;
            logoutTicks = -1;
        });

        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            if (sender == null || signed == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && sender.id().equals(mc.player.getUUID())) return;
            if (!config.isOwner(sender.name())) return;
            handleRemote(sender.name(), signed.signedContent());
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                literal("afkbot")
                        .executes(ctx -> help(ctx.getSource()))
                        .then(literal("take")
                                .then(argument("item", ItemArgument.item(registryAccess))
                                        .then(argument("anzahl", IntegerArgumentType.integer(1, 100000)) // Grenze ist das Inventar, nicht der Befehl (Mods wie StackSizeTweaks)
                                                .executes(ctx -> take(ctx, config.logoutAfterTask))
                                                .then(literal("logout").executes(ctx -> take(ctx, true)))
                                                .then(literal("bleiben").executes(ctx -> take(ctx, false))))))
                        .then(literal("stop").executes(ctx -> { stop(); return 1; }))
                        .then(literal("status").executes(ctx -> { say(status()); return 1; }))
                        .then(literal("logout").executes(ctx -> { scheduleLogout(1); return 1; }))
                        .then(literal("reconnect")
                                .then(literal("on").executes(ctx -> setReconnect(true)))
                                .then(literal("off").executes(ctx -> setReconnect(false))))
                        .then(literal("startjoin")
                                .then(literal("on").executes(ctx -> setStartJoin(true)))
                                .then(literal("off").executes(ctx -> setStartJoin(false))))
                        .then(literal("radius")
                                .then(argument("bloecke", IntegerArgumentType.integer(1, 6)).executes(ctx -> {
                                    config.chestRadius = IntegerArgumentType.getInteger(ctx, "bloecke");
                                    config.save();
                                    say("Suchradius: " + config.chestRadius);
                                    return 1;
                                })))
                        .then(literal("owner")
                                .then(literal("list").executes(ctx -> { say("Owner: " + config.owners); return 1; }))
                                .then(literal("add").then(argument("name", StringArgumentType.word()).executes(ctx -> {
                                    String n = StringArgumentType.getString(ctx, "name");
                                    if (!config.isOwner(n)) config.owners.add(n);
                                    config.save();
                                    say(n + " darf den Bot jetzt per Chat steuern (" + config.chatPrefix + " ...).");
                                    return 1;
                                })))
                                .then(literal("remove").then(argument("name", StringArgumentType.word()).executes(ctx -> {
                                    String n = StringArgumentType.getString(ctx, "name");
                                    config.owners.removeIf(o -> o.equalsIgnoreCase(n));
                                    config.save();
                                    say(n + " entfernt.");
                                    return 1;
                                }))))
        ));

        LOG.info("[AfkBot] geladen. Letzter Server: {}, stayOffline: {}", config.lastServerIp, config.stayOffline);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft mc) {
        AutoReconnect.tick(mc);

        if (task != null) {
            task.tick(mc);
            if (task.isDone()) task = null;
        }

        if (logoutTicks >= 0 && logoutTicks-- == 0) logoutAndStayOffline(mc);
    }

    // ------------------------------------------------------------------ Aktionen

    private static int take(CommandContext<FabricClientCommandSource> ctx, boolean logout) {
        Item item = ItemArgument.getItem(ctx, "item").item().value();
        int amount = IntegerArgumentType.getInteger(ctx, "anzahl");
        startTake(item, amount, logout, null);
        return 1;
    }

    private static void startTake(Item item, int amount, boolean logout, String requester) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (task != null) {
            reply(requester, "Laeuft schon: " + task.status() + " (" + "erst stoppen)");
            return;
        }
        ChestTask t = ChestTask.create(mc, item, amount, logout, requester);
        if (t.chestCount() == 0) {
            reply(requester, "Keine Kisten in Reichweite (Radius " + config.chestRadius + ").");
            return;
        }
        task = t;
        reply(requester, "Suche " + amount + "x " + t.itemName() + " in " + t.chestCount() + " Kiste(n)"
                + (logout ? ", danach Logout." : "."));
    }

    private static void stop() {
        if (task != null) task.abort(Minecraft.getInstance());
        task = null;
        pausedTask = null;
        logoutTicks = -1;
        say("Gestoppt.");
    }

    private static String status() {
        return (task != null ? task.status() : "Keine Aufgabe")
                + " | Reconnect: " + (config.autoReconnect ? "an" : "aus")
                + " | Server: " + config.lastServerIp
                + " | Owner: " + config.owners;
    }

    public static void scheduleLogout(int ticks) { logoutTicks = ticks; }

    /** Vom Server ausloggen und KEIN Auto-Reconnect, bis du selbst wieder joinst. */
    private static void logoutAndStayOffline(Minecraft mc) {
        config.stayOffline = true;
        config.save();
        LOG.info("[AfkBot] Logout, bleibe offline.");
        // absichtlicher Logout: laufende Aufgabe beenden, nicht beim naechsten Join fortsetzen
        if (task != null) task.abort(mc);
        task = null;
        pausedTask = null;
        if (mc.level != null) mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
    }

    private static int setReconnect(boolean on) {
        config.autoReconnect = on;
        config.save();
        say("Auto-Reconnect " + (on ? "an" : "aus"));
        return 1;
    }

    private static int setStartJoin(boolean on) {
        config.autoJoinOnStartup = on;
        config.save();
        say("Auto-Join beim Spielstart " + (on ? "an" : "aus"));
        return 1;
    }

    // ------------------------------------------------------------------ Fernsteuerung per Chat

    private static void handleRemote(String from, String text) {
        String[] p = text.trim().split("\\s+");
        if (p.length < 2 || !p[0].equalsIgnoreCase(config.chatPrefix)) return;
        LOG.info("[AfkBot] Befehl von {}: {}", from, text);
        switch (p[1].toLowerCase()) {
            case "take" -> {
                if (p.length < 4) { reply(from, "Nutzung: " + config.chatPrefix + " take <item> <anzahl> [logout|bleiben]"); return; }
                Identifier id = Identifier.tryParse(p[2].contains(":") ? p[2] : "minecraft:" + p[2]);
                Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
                if (item == Items.AIR) { reply(from, "Unbekanntes Item: " + p[2]); return; }
                int amount;
                try { amount = Integer.parseInt(p[3]); } catch (NumberFormatException e) { reply(from, "Anzahl ist keine Zahl"); return; }
                if (amount < 1) return;
                boolean logout = config.logoutAfterTask;
                if (p.length > 4) logout = p[4].equalsIgnoreCase("logout");
                startTake(item, amount, logout, from);
            }
            case "stop" -> { stop(); reply(from, "Gestoppt."); }
            case "status" -> reply(from, status());
            case "logout" -> { reply(from, "Logge aus und bleibe offline."); scheduleLogout(40); }
            default -> reply(from, "Befehle: take, stop, status, logout");
        }
    }

    // ------------------------------------------------------------------ Ausgabe

    private static int help(FabricClientCommandSource src) {
        say("/afkbot take <item> <anzahl> [logout|bleiben]  - Kisten in Reichweite durchsuchen");
        say("/afkbot stop | status | logout");
        say("/afkbot reconnect on|off  |  startjoin on|off  |  radius <1-6>");
        say("/afkbot owner add|remove|list <name>  - wer per Chat steuern darf");
        return 1;
    }

    public static void say(String msg) {
        LOG.info("[AfkBot] {}", msg);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[AfkBot] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(msg).withStyle(ChatFormatting.WHITE)));
        }
    }

    public static void whisper(String player, String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) mc.getConnection().sendCommand("msg " + player + " " + msg);
    }

    private static void reply(String requester, String msg) {
        say(msg);
        if (requester != null && config.replyToOwner) whisper(requester, msg);
    }
}
