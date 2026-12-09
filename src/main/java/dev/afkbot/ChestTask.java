package dev.afkbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Durchsucht Kisten, Faesser und Shulkerkisten in Reichweite nach einem Item
 * und nimmt genau die gewuenschte Anzahl heraus.
 * Fehlen danach noch Items, wartet der Bot (retryWaitSeconds), sucht die Kisten
 * neu und holt nur noch den Rest.
 */
public final class ChestTask {
    private enum Phase { NEXT_CHEST, OPEN, WAIT_OPEN, SETTLE, TRANSFER, CLOSE, WAIT_RETRY, RESUME, DONE }

    private record Click(int slot, int button, ContainerInput input) {}

    private final Item item;
    private final int amount;
    private final boolean logoutAfter;
    private final String requester; // null = lokal gestartet

    private final Deque<BlockPos> chests;
    private int chestCount;
    private final Deque<Click> clicks = new ArrayDeque<>();
    private final int startCount;

    private Phase phase = Phase.NEXT_CHEST;
    private BlockPos current;
    private int wait;
    private int waitOpenTicks;
    private int lastTaken = -1;
    private int noProgress;
    private String problem;
    private int retries;          // wie oft schon neu gesucht wurde

    private ChestTask(Item item, int amount, boolean logoutAfter, String requester, List<BlockPos> chests, int startCount) {
        this.item = item;
        this.amount = amount;
        this.logoutAfter = logoutAfter;
        this.requester = requester;
        this.chests = new ArrayDeque<>(chests);
        this.chestCount = chests.size();
        this.startCount = startCount;
    }

    public static ChestTask create(Minecraft mc, Item item, int amount, boolean logoutAfter, String requester) {
        LocalPlayer player = mc.player;
        List<BlockPos> found = findContainers(mc.level, player, AfkBot.config().chestRadius);
        return new ChestTask(item, amount, logoutAfter, requester, found, countInInventory(player, item));
    }

    public int chestCount() { return chestCount; }

    public boolean isDone() { return phase == Phase.DONE; }

    public String itemName() { return BuiltInRegistries.ITEM.getKey(item).toString(); }

    public String status() {
        String s = "Hole " + itemName() + ": " + Math.max(0, taken()) + "/" + amount;
        if (phase == Phase.WAIT_RETRY) {
            return s + ", warte noch " + formatTime(wait / 20) + " bis zur naechsten Suche"
                    + " (Versuch " + (retries + 1) + maxRetriesText() + ")";
        }
        return s + ", Kiste " + (chestCount - chests.size()) + "/" + chestCount;
    }

    // ------------------------------------------------------------------ Suche

    private static List<BlockPos> findContainers(Level level, LocalPlayer player, int radius) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        BlockPos center = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            BlockEntity be = level.getBlockEntity(p);
            if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity)) continue;
            BlockPos pos = p.immutable();
            if (!player.isWithinBlockInteractionRange(pos, 0.0)) continue;
            if (seen.contains(pos)) continue;
            seen.add(pos);

            // Doppelkiste: beide Haelften oeffnen dasselbe Inventar -> nur eine nehmen
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                seen.add(pos.relative(ChestBlock.getConnectedDirection(state)));
            }
            result.add(pos);
        }
        Vec3 eye = player.getEyePosition();
        result.sort(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(eye)));
        return result;
    }

    // ------------------------------------------------------------------ Ablauf

    public void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || phase == Phase.DONE) return;
        if (wait > 0) { wait--; return; }

        switch (phase) {
            case NEXT_CHEST -> {
                if (taken() >= amount) { finish(mc); return; }
                if (chests.isEmpty()) {
                    if (canRetry()) startWaiting();
                    else finish(mc);
                    return;
                }
                current = chests.poll();
                lookAt(player, Vec3.atCenterOf(current));
                phase = Phase.OPEN;
                wait = 2; // Blickrichtung zuerst an den Server schicken
            }
            case OPEN -> {
                if (player.containerMenu != player.inventoryMenu) player.closeContainer();
                Vec3 hit = Vec3.atCenterOf(current);
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(hit, nearestFace(player, current), current, false));
                waitOpenTicks = 0;
                phase = Phase.WAIT_OPEN;
            }
            case WAIT_OPEN -> {
                if (player.containerMenu != player.inventoryMenu) {
                    phase = Phase.SETTLE;
                    wait = 4; // Inhalt der Kiste kommt in einem eigenen Paket
                } else if (++waitOpenTicks > 60) {
                    AfkBot.LOG.warn("[AfkBot] Kiste bei {} liess sich nicht oeffnen", current);
                    phase = Phase.NEXT_CHEST;
                }
            }
            case SETTLE -> { phase = Phase.TRANSFER; lastTaken = taken(); noProgress = 0; }
            case TRANSFER -> transfer(player, mc);
            case CLOSE -> {
                if (player.containerMenu != player.inventoryMenu) player.closeContainer();
                phase = Phase.NEXT_CHEST;
                wait = AfkBot.config().actionDelayTicks;
            }
            case WAIT_RETRY -> { // Wartezeit ist um -> Kisten neu suchen
                retries++;
                rescan(mc, player);
            }
            case RESUME -> rescan(mc, player); // nach Reconnect: Welt ist geladen, weitermachen
            default -> {}
        }
    }

    private void transfer(LocalPlayer player, Minecraft mc) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu) { phase = Phase.NEXT_CHEST; return; } // Kiste wurde geschlossen

        // geplante Klicks ausfuehren
        if (!clicks.isEmpty()) {
            for (int i = 0; i < Math.max(1, AfkBot.config().clicksPerAction) && !clicks.isEmpty(); i++) {
                Click c = clicks.poll();
                mc.gameMode.handleContainerInput(menu.containerId, c.slot, c.button, c.input, player);
            }
            wait = AfkBot.config().actionDelayTicks;
            return;
        }

        int taken = taken();
        int remaining = amount - taken;
        if (remaining <= 0) { phase = Phase.CLOSE; return; }

        if (taken == lastTaken) {
            if (++noProgress > 3) { // Klicks bewirken nichts mehr -> Inventar voll
                problem = "Inventar ist voll";
                chests.clear();
                phase = Phase.CLOSE;
                return;
            }
        } else {
            noProgress = 0;
            lastTaken = taken;
        }

        Inventory inv = player.getInventory();
        Slot source = null;
        for (Slot s : menu.slots) {
            if (s.container != inv && s.hasItem() && s.getItem().getItem() == item) { source = s; break; }
        }
        if (source == null) { phase = Phase.CLOSE; return; } // in dieser Kiste nichts (mehr)

        int count = source.getItem().getCount();
        if (count <= remaining) {
            clicks.add(new Click(source.index, 0, ContainerInput.QUICK_MOVE)); // Shift-Klick: ganzer Stapel
            return;
        }

        // Nur einen Teil des Stapels: aufnehmen und einzeln ablegen
        Slot target = null;
        for (Slot s : menu.slots) {
            if (s.container == inv && !s.hasItem() && s.getContainerSlot() < 36) { target = s; break; }
        }
        if (target == null) {
            problem = "kein freier Inventarplatz fuer den Rest";
            chests.clear();
            phase = Phase.CLOSE;
            return;
        }
        clicks.add(new Click(source.index, 0, ContainerInput.PICKUP));          // ganzen Stapel aufnehmen
        if (remaining <= count - remaining) {
            for (int i = 0; i < remaining; i++)                                    // r Stueck ins Inventar
                clicks.add(new Click(target.index, 1, ContainerInput.PICKUP));
            clicks.add(new Click(source.index, 0, ContainerInput.PICKUP));      // Rest zurueck
        } else {
            for (int i = 0; i < count - remaining; i++)                            // Ueberschuss zurueck
                clicks.add(new Click(source.index, 1, ContainerInput.PICKUP));
            clicks.add(new Click(target.index, 0, ContainerInput.PICKUP));      // r Stueck ablegen
        }
    }

    // ------------------------------------------------------------------ Warten und neu suchen

    /** Nochmal versuchen? Nicht bei vollem Inventar, sonst nach Einstellung. */
    private boolean canRetry() {
        BotConfig cfg = AfkBot.config();
        if (problem != null || cfg.retryWaitSeconds <= 0) return false;
        return cfg.maxRetries <= 0 || retries < cfg.maxRetries;
    }

    private void rescan(Minecraft mc, LocalPlayer player) {
        List<BlockPos> found = findContainers(mc.level, player, AfkBot.config().chestRadius);
        chests.clear();
        chests.addAll(found);
        chestCount = found.size();
        AfkBot.LOG.info("[AfkBot] Suche erneut ({} Kiste(n)), es fehlen noch {}", chestCount, amount - taken());
        phase = Phase.NEXT_CHEST; // keine Kisten gefunden -> NEXT_CHEST wartet direkt wieder
    }

    /**
     * Nach Kick / Server-Restart weitermachen. Das Inventar bleibt auf dem Server erhalten,
     * deshalb zaehlt taken() mit dem alten startCount einfach weiter.
     */
    public void resumeAfterReconnect() {
        clicks.clear();
        chests.clear();
        problem = null;
        phase = Phase.RESUME;
        wait = 100; // 5 Sekunden, bis Welt und Kisten geladen sind
    }

    private void startWaiting() {
        int seconds = AfkBot.config().retryWaitSeconds;
        int missing = amount - Math.max(0, taken());
        String msg = Math.max(0, taken()) + "/" + amount + " " + itemName() + ", es fehlen noch " + missing
                + ". Warte " + formatTime(seconds) + " und schaue dann nochmal nach"
                + " (Versuch " + (retries + 1) + maxRetriesText() + ").";
        AfkBot.say(msg);
        // Auftraggeber nur beim ersten Mal anschreiben, sonst kommt alle paar Minuten eine /msg
        if (retries == 0 && requester != null && AfkBot.config().replyToOwner) AfkBot.whisper(requester, msg);
        phase = Phase.WAIT_RETRY;
        wait = seconds * 20;
    }

    private String maxRetriesText() {
        int max = AfkBot.config().maxRetries;
        return max > 0 ? " von " + max : "";
    }

    private static String formatTime(int seconds) {
        if (seconds < 60) return seconds + " s";
        int m = seconds / 60, s = seconds % 60;
        return s == 0 ? m + " min" : m + " min " + s + " s";
    }

    private void finish(Minecraft mc) {
        phase = Phase.DONE;
        LocalPlayer player = mc.player;
        if (player != null && player.containerMenu != player.inventoryMenu) player.closeContainer();

        int got = Math.max(0, taken());
        String msg = (got >= amount ? "Fertig: " : "Nicht genug gefunden: ")
                + got + "/" + amount + " " + itemName() + " genommen"
                + (retries > 0 ? " (nach " + retries + "x neu suchen)" : "")
                + (problem != null ? " (" + problem + ")" : "") + ".";
        AfkBot.say(msg);
        if (requester != null && AfkBot.config().replyToOwner) AfkBot.whisper(requester, msg);

        if (logoutAfter) AfkBot.scheduleLogout(40); // 2 Sekunden, damit die Nachricht noch rausgeht
    }

    public void abort(Minecraft mc) {
        clicks.clear();
        phase = Phase.DONE;
        LocalPlayer player = mc.player;
        if (player != null && player.containerMenu != player.inventoryMenu) player.closeContainer();
    }

    // ------------------------------------------------------------------ Hilfen

    private int taken() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? 0 : countInInventory(player, item) - startCount;
    }

    private static int countInInventory(LocalPlayer player, Item item) {
        Inventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() == item) n += s.getCount();
        }
        return n;
    }

    private static Direction nearestFace(LocalPlayer player, BlockPos pos) {
        Vec3 d = player.getEyePosition().subtract(Vec3.atCenterOf(pos));
        return Direction.getApproximateNearest(d.x, d.y, d.z);
    }

    private static void lookAt(LocalPlayer player, Vec3 target) {
        Vec3 d = target.subtract(player.getEyePosition());
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horiz));
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setYHeadRot(yaw);
    }
}
