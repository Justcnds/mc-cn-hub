package com.cnhub.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1934;
import net.minecraft.class_2784;
import net.minecraft.class_304;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.server.MinecraftServer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Central public API for the CN Game Mods ecosystem (mc-cn-hub / modid "cnhub").
 * Resides permanently in KnotClassLoader so all child mods can register metadata,
 * creative items, keybinds (for conflict scanning), toggle/cleanup hooks, and menu openers.
 */
public final class CnHubApi {
    public static final String HUB_MOD_ID = "cnhub";
    public static final String CREATIVE_TAB_TITLE = "西恩游戏模组";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public enum ModCategory {
        GAMEPLAY("玩法模组", true),
        UTILITY("底层工具", false);

        public final String displayName;
        public final boolean syncToClients;

        ModCategory(String displayName, boolean syncToClients) {
            this.displayName = displayName;
            this.syncToClients = syncToClients;
        }
    }

    @FunctionalInterface
    public interface ToggleCallback {
        void onToggle(boolean enabled, MinecraftServer server);
    }

    public static final class KeyBindRef {
        public final String actionLabel;
        public final int defaultGlfwKey;
        public final Supplier<Object> clientKeySupplier;

        public KeyBindRef(String actionLabel, int defaultGlfwKey, Supplier<Object> clientKeySupplier) {
            this.actionLabel = actionLabel;
            this.defaultGlfwKey = defaultGlfwKey;
            this.clientKeySupplier = clientKeySupplier;
        }
    }

    public static final class ModDescriptor {
        public final String modId;
        public final String displayName;
        public final String subtitle;
        public final ModCategory category;
        public final int sortOrder;
        public final boolean defaultEnabled;
        public final ToggleCallback toggleCallback;
        public volatile Runnable clientMenuOpener;
        public final List<KeyBindRef> clientKeyBinds = new ArrayList<>();

        public ModDescriptor(
                String modId,
                String displayName,
                String subtitle,
                ModCategory category,
                int sortOrder,
                boolean defaultEnabled,
                ToggleCallback toggleCallback
        ) {
            this.modId = modId;
            this.displayName = displayName;
            this.subtitle = subtitle;
            this.category = category == null ? ModCategory.GAMEPLAY : category;
            this.sortOrder = sortOrder;
            this.defaultEnabled = defaultEnabled;
            this.toggleCallback = toggleCallback;
        }
    }

    public static final class CreativeGroup {
        public final String modId;
        public final String groupTitle;
        public final int sortOrder;
        public final Supplier<List<class_1799>> itemsSupplier;

        public CreativeGroup(String modId, String groupTitle, int sortOrder, Supplier<List<class_1799>> itemsSupplier) {
            this.modId = modId;
            this.groupTitle = groupTitle;
            this.sortOrder = sortOrder;
            this.itemsSupplier = itemsSupplier;
        }
    }

    public static final class ResolvedKeyInfo {
        public final String modId;
        public final String modName;
        public final String actionLabel;
        public final String keyToken;     // canonical translation key or fallback token
        public final String keyDisplay;   // e.g. "H", "F9"
        public volatile boolean conflicting;

        public ResolvedKeyInfo(String modId, String modName, String actionLabel, String keyToken, String keyDisplay) {
            this.modId = modId;
            this.modName = modName;
            this.actionLabel = actionLabel;
            this.keyToken = keyToken;
            this.keyDisplay = keyDisplay;
        }
    }

    public static final class KeyConflict {
        public final String keyDisplay;
        public final List<ResolvedKeyInfo> owners = new ArrayList<>();

        public KeyConflict(String keyDisplay) {
            this.keyDisplay = keyDisplay;
        }
    }

    private static final Map<String, ModDescriptor> MODS = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, Boolean> ENABLED_STATES = new ConcurrentHashMap<>();
    private static final List<CreativeGroup> CREATIVE_GROUPS = Collections.synchronizedList(new ArrayList<>());
    private static final Map<class_1792, String> ITEM_TO_MOD_LABEL = new ConcurrentHashMap<>();
    private static volatile boolean configLoaded = false;
    private static volatile Runnable stateBroadcastListener = null;

    private CnHubApi() {}

    public static void setStateBroadcastListener(Runnable listener) {
        stateBroadcastListener = listener;
    }

    public static synchronized void ensureConfigLoaded() {
        if (configLoaded) return;
        configLoaded = true;
        Path path = getConfigFile();
        if (!Files.isRegularFile(path)) return;
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            if (root.has("enabled") && root.get("enabled").isJsonObject()) {
                JsonObject obj = root.getAsJsonObject("enabled");
                for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                    if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isBoolean()) {
                        ENABLED_STATES.put(entry.getKey(), entry.getValue().getAsBoolean());
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("[CnHub] Failed reading config/cn-hub/config.json: " + t.getMessage());
        }
    }

    public static synchronized void saveConfig() {
        ensureConfigLoaded();
        Path path = getConfigFile();
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            JsonObject enabledObj = new JsonObject();
            for (ModDescriptor desc : getMods()) {
                enabledObj.addProperty(desc.modId, isEnabled(desc.modId));
            }
            for (Map.Entry<String, Boolean> extra : ENABLED_STATES.entrySet()) {
                if (!enabledObj.has(extra.getKey())) {
                    enabledObj.addProperty(extra.getKey(), extra.getValue());
                }
            }
            root.add("enabled", enabledObj);
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            System.err.println("[CnHub] Failed writing config/cn-hub/config.json: " + t.getMessage());
        }
    }

    private static Path getConfigFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("cn-hub").resolve("config.json");
    }

    public static synchronized void registerMod(ModDescriptor desc) {
        if (desc == null || desc.modId == null || desc.modId.isBlank()) return;
        ensureConfigLoaded();
        ModDescriptor existing = MODS.get(desc.modId);
        if (existing != null && !existing.clientKeyBinds.isEmpty() && desc.clientKeyBinds.isEmpty()) {
            desc.clientKeyBinds.addAll(existing.clientKeyBinds);
        }
        if (existing != null && existing.clientMenuOpener != null && desc.clientMenuOpener == null) {
            desc.clientMenuOpener = existing.clientMenuOpener;
        }
        MODS.put(desc.modId, desc);
        ENABLED_STATES.putIfAbsent(desc.modId, desc.defaultEnabled);
    }

    public static synchronized void setClientMenuOpener(String modId, Runnable opener) {
        ModDescriptor d = MODS.get(modId);
        if (d != null) {
            d.clientMenuOpener = opener;
        }
    }

    public static synchronized void bindClientKey(String modId, String actionLabel, int defaultGlfwKey, Supplier<Object> clientKeySupplier) {
        ModDescriptor d = MODS.get(modId);
        if (d == null) return;
        for (KeyBindRef ref : d.clientKeyBinds) {
            if (ref.actionLabel.equals(actionLabel) && ref.defaultGlfwKey == defaultGlfwKey) {
                return;
            }
        }
        d.clientKeyBinds.add(new KeyBindRef(actionLabel, defaultGlfwKey, clientKeySupplier));
    }

    public static synchronized void registerCreativeItems(String modId, String groupTitle, int sortOrder, Supplier<List<class_1799>> itemsSupplier) {
        CREATIVE_GROUPS.removeIf(g -> g.modId.equals(modId));
        CREATIVE_GROUPS.add(new CreativeGroup(modId, groupTitle, sortOrder, itemsSupplier));
        CREATIVE_GROUPS.sort(Comparator.comparingInt(g -> g.sortOrder));
        refreshItemOriginCache();
    }

    public static synchronized void refreshItemOriginCache() {
        ITEM_TO_MOD_LABEL.clear();
        for (CreativeGroup g : getCreativeGroups()) {
            if (g.itemsSupplier == null) continue;
            try {
                List<class_1799> stacks = g.itemsSupplier.get();
                if (stacks == null) continue;
                for (class_1799 stack : stacks) {
                    if (stack != null && !stack.method_7960()) {
                        ITEM_TO_MOD_LABEL.put(stack.method_7909(), g.groupTitle);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    public static String getItemOriginLabel(class_1792 item) {
        if (item == null) return null;
        if (ITEM_TO_MOD_LABEL.isEmpty()) {
            refreshItemOriginCache();
        }
        return ITEM_TO_MOD_LABEL.get(item);
    }

    public static boolean isEnabled(String modId) {
        if (modId == null || HUB_MOD_ID.equals(modId)) return true;
        ensureConfigLoaded();
        Boolean b = ENABLED_STATES.get(modId);
        if (b != null) return b;
        ModDescriptor d = MODS.get(modId);
        return d == null || d.defaultEnabled;
    }

    public static synchronized boolean setEnabled(String modId, boolean enabled, MinecraftServer server, boolean persistAndBroadcast) {
        if (modId == null || HUB_MOD_ID.equals(modId)) return false;
        ensureConfigLoaded();
        ModDescriptor desc = MODS.get(modId);
        boolean prev = isEnabled(modId);
        ENABLED_STATES.put(modId, enabled);

        if (prev != enabled && desc != null && desc.toggleCallback != null) {
            try {
                desc.toggleCallback.onToggle(enabled, server);
            } catch (Throwable t) {
                System.err.println("[CnHub] Toggle callback failed for " + modId + ": " + t.getMessage());
                t.printStackTrace(System.err);
            }
        }
        if (persistAndBroadcast) {
            saveConfig();
            if (stateBroadcastListener != null) {
                try {
                    stateBroadcastListener.run();
                } catch (Throwable ignored) {}
            }
        }
        return true;
    }

    public static synchronized void focusGameplayMod(String targetModId, MinecraftServer server) {
        ensureConfigLoaded();
        for (ModDescriptor d : getMods()) {
            if (d.category != ModCategory.GAMEPLAY) continue;
            boolean want = d.modId.equals(targetModId);
            setEnabled(d.modId, want, server, false);
        }
        saveConfig();
        if (stateBroadcastListener != null) {
            try {
                stateBroadcastListener.run();
            } catch (Throwable ignored) {}
        }
    }

    public static synchronized void setAllGameplay(boolean enabled, MinecraftServer server) {
        ensureConfigLoaded();
        for (ModDescriptor d : getMods()) {
            if (d.category != ModCategory.GAMEPLAY) continue;
            setEnabled(d.modId, enabled, server, false);
        }
        saveConfig();
        if (stateBroadcastListener != null) {
            try {
                stateBroadcastListener.run();
            } catch (Throwable ignored) {}
        }
    }

    public static synchronized void applyRemoteStates(Map<String, Boolean> remoteStates, MinecraftServer localServerIfAny) {
        ensureConfigLoaded();
        for (Map.Entry<String, Boolean> entry : remoteStates.entrySet()) {
            String modId = entry.getKey();
            if (HUB_MOD_ID.equals(modId)) continue;
            ModDescriptor d = MODS.get(modId);
            // Never allow remote server packets to kill utility bridges/sync unless local
            if (d != null && d.category == ModCategory.UTILITY) continue;
            setEnabled(modId, entry.getValue(), localServerIfAny, false);
        }
    }

    public static synchronized Map<String, Boolean> snapshotStates() {
        ensureConfigLoaded();
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (ModDescriptor d : getMods()) {
            out.put(d.modId, isEnabled(d.modId));
        }
        for (Map.Entry<String, Boolean> e : ENABLED_STATES.entrySet()) {
            out.putIfAbsent(e.getKey(), e.getValue());
        }
        return out;
    }

    public static synchronized List<ModDescriptor> getMods() {
        List<ModDescriptor> list = new ArrayList<>(MODS.values());
        list.sort(Comparator.<ModDescriptor>comparingInt(d -> d.category == ModCategory.GAMEPLAY ? 0 : 1)
                .thenComparingInt(d -> d.sortOrder)
                .thenComparing(d -> d.modId));
        return list;
    }

    public static synchronized ModDescriptor getMod(String modId) {
        return MODS.get(modId);
    }

    public static synchronized List<CreativeGroup> getCreativeGroups() {
        synchronized (CREATIVE_GROUPS) {
            return new ArrayList<>(CREATIVE_GROUPS);
        }
    }

    /**
     * Client-safe keybind conflict scanner across all currently enabled mods.
     */
    public static synchronized List<KeyConflict> scanConflicts() {
        Map<String, List<ResolvedKeyInfo>> byToken = new LinkedHashMap<>();
        for (ModDescriptor d : getMods()) {
            if (!isEnabled(d.modId)) continue;
            for (KeyBindRef ref : d.clientKeyBinds) {
                ResolvedKeyInfo info = resolveClientKey(d, ref);
                if (info == null || info.keyToken.isEmpty() || "key.keyboard.unknown".equals(info.keyToken)) continue;
                byToken.computeIfAbsent(info.keyToken, k -> new ArrayList<>()).add(info);
            }
        }
        List<KeyConflict> conflicts = new ArrayList<>();
        for (List<ResolvedKeyInfo> owners : byToken.values()) {
            long distinctMods = owners.stream().map(o -> o.modId).distinct().count();
            if (owners.size() >= 2 && distinctMods >= 2) {
                KeyConflict kc = new KeyConflict(owners.get(0).keyDisplay);
                for (ResolvedKeyInfo o : owners) {
                    o.conflicting = true;
                    kc.owners.add(o);
                }
                conflicts.add(kc);
            }
        }
        return conflicts;
    }

    public static List<ResolvedKeyInfo> resolveModKeysWithConflictFlag(ModDescriptor d) {
        Map<String, Boolean> activeConflictTokens = new HashMap<>();
        for (KeyConflict kc : scanConflicts()) {
            for (ResolvedKeyInfo owner : kc.owners) {
                activeConflictTokens.put(owner.keyToken, Boolean.TRUE);
            }
        }
        List<ResolvedKeyInfo> result = new ArrayList<>();
        for (KeyBindRef ref : d.clientKeyBinds) {
            ResolvedKeyInfo info = resolveClientKey(d, ref);
            if (info != null) {
                info.conflicting = isEnabled(d.modId) && activeConflictTokens.containsKey(info.keyToken);
                result.add(info);
            }
        }
        return result;
    }

    private static ResolvedKeyInfo resolveClientKey(ModDescriptor d, KeyBindRef ref) {
        String token = "glfw_" + ref.defaultGlfwKey;
        String display = formatGlfwKey(ref.defaultGlfwKey);
        if (ref.clientKeySupplier != null) {
            try {
                Object obj = ref.clientKeySupplier.get();
                if (obj instanceof class_304 kb) {
                    if (kb.method_1415()) {
                        return null; // Unbound keys never conflict
                    }
                    String t = kb.method_1428(); // boundKey.getTranslationKey()
                    if (t != null && !t.isEmpty()) token = t;
                    String localized = kb.method_16007().getString();
                    if (localized != null && !localized.isBlank()) display = localized.toUpperCase();
                }
            } catch (Throwable ignored) {}
        }
        return new ResolvedKeyInfo(d.modId, d.displayName, ref.actionLabel, token, display);
    }

    private static String formatGlfwKey(int key) {
        if (key >= 65 && key <= 90) return String.valueOf((char) key);
        if (key >= 290 && key <= 301) return "F" + (key - 289);
        return "KEY_" + key;
    }

    /**
     * Standard safe cleanup helper when a gameplay mod disables or Host clicks cleanup:
     * resets overworld WorldBorder to vanilla defaults and restores Spectator/Adventure players.
     */
    public static void resetWorldCleanup(MinecraftServer server, boolean restorePlayerModes) {
        if (server == null) return;
        try {
            class_3218 overworld = server.method_30002();
            if (overworld != null) {
                class_2784 border = overworld.method_8621();
                if (border != null) {
                    border.method_11978(0.0, 0.0);
                    border.method_11969(5.9999968E7D);
                }
            }
        } catch (Throwable ignored) {}

        if (restorePlayerModes && server.method_3760() != null) {
            class_1934 survival = class_1934.method_8385("survival");
            class_1934 creative = class_1934.method_8385("creative");
            for (class_3222 sp : server.method_3760().method_14571()) {
                try {
                    class_1934 cur = sp.field_13974.method_14257();
                    if (cur != null && ("spectator".equals(cur.method_8381()) || "adventure".equals(cur.method_8381()))) {
                        sp.method_7336(sp.method_5687(2) ? creative : survival);
                    }
                } catch (Throwable ignored) {}
            }
        }
    }
}
