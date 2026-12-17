package com.cnhub.shell;

import com.cnhub.api.CnHubApi;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1268;
import net.minecraft.class_1271;
import net.minecraft.class_1657;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1937;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2378;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_304;
import net.minecraft.class_3222;
import net.minecraft.class_3675;
import net.minecraft.class_7923;
import net.minecraft.server.MinecraftServer;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Master Hub shell for all CN Game Mods:
 * - Provides unified "西恩游戏模组" (cnhub:cn_games) Creative Tab
 * - Persists and broadcasts gameplay mod ON/OFF switches (S2C)
 * - Triggers cleanup callbacks on disable
 * - Hosts hot-reloadable F9 Pixel Dashboard & keybind conflict scanner
 */
public class CnHubShellMod implements ModInitializer, ClientModInitializer {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static boolean mainInitialized = false;
    private static boolean clientInitialized = false;

    @Override
    public void onInitialize() {
        if (mainInitialized) return;
        mainInitialized = true;

        CnHubApi.ensureConfigLoaded();

        CnHubBridge.HUB_EMBLEM = class_2378.method_10230(
                class_7923.field_41178,
                new class_2960(CnHubBridge.MOD_ID, "hub_emblem"),
                new HubEmblemItem(new class_1792.class_1793().method_7889(1))
        );

        CnHubApi.registerMod(new CnHubApi.ModDescriptor(
                CnHubBridge.MOD_ID,
                "西恩模组总控台",
                "统一开关切换 · 热键冲突检测 · 创造总栏",
                CnHubApi.ModCategory.UTILITY,
                90,
                true,
                null
        ));
        CnHubApi.setClientMenuOpener(CnHubBridge.MOD_ID, () -> CnHubBridge.openDashboardClient(null));

        CnHubApi.registerCreativeItems(
                CnHubBridge.MOD_ID,
                "总控核心",
                0,
                () -> List.of(new class_1799(CnHubBridge.HUB_EMBLEM))
        );

        class_2378.method_10230(
                class_7923.field_44687,
                new class_2960(CnHubBridge.MOD_ID, "cn_games"),
                FabricItemGroup.builder()
                        .method_47321(class_2561.method_43470(CnHubApi.CREATIVE_TAB_TITLE))
                        .method_47320(() -> new class_1799(CnHubBridge.HUB_EMBLEM))
                        .method_47317((ctx, entries) -> {
                            for (CnHubApi.CreativeGroup group : CnHubApi.getCreativeGroups()) {
                                if (group.itemsSupplier == null) continue;
                                try {
                                    List<class_1799> stacks = group.itemsSupplier.get();
                                    if (stacks == null) continue;
                                    for (class_1799 st : stacks) {
                                        if (st != null && !st.method_7960()) {
                                            entries.method_45420(st);
                                        }
                                    }
                                } catch (Throwable t) {
                                    System.err.println("[CnHub] Failed populating creative group " + group.modId + ": " + t.getMessage());
                                }
                            }
                            CnHubApi.refreshItemOriginCache();
                        })
                        .method_47324()
        );

        CnHubApi.setStateBroadcastListener(() -> broadcastStates(CnHubBridge.LAST_SERVER));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> CnHubBridge.LAST_SERVER = server);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (CnHubBridge.LAST_SERVER == server) {
                CnHubBridge.LAST_SERVER = null;
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            CnHubBridge.LAST_SERVER = server;
            String json = GSON.toJson(CnHubApi.snapshotStates());
            CnHubBridge.sendS2CStates(handler.field_14140, json);
        }));

        ServerPlayNetworking.registerGlobalReceiver(CnHubBridge.C2S_ACTION, (server, player, handler, buf, sender) -> {
            String action = buf.method_19772();
            String modId = buf.method_19772();
            boolean flag = buf.readBoolean();
            server.execute(() -> handleServerAction(server, player, action, modId, flag));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, reg, env) -> {
            registerCommand(dispatcher, "cn");
            registerCommand(dispatcher, "cnhub");
        });

        ensureHotEngineLoaded("shell-main-init");
    }

    @Override
    public void onInitializeClient() {
        if (clientInitialized) return;
        clientInitialized = true;

        CnHubBridge.KEY_OPEN_HUB = KeyBindingHelper.registerKeyBinding(new class_304(
                "key.cnhub.open_dashboard",
                class_3675.class_307.field_1668,
                GLFW.GLFW_KEY_F9,
                "key.categories.cnhub"
        ));

        CnHubApi.bindClientKey(CnHubBridge.MOD_ID, "打开总控面板", GLFW.GLFW_KEY_F9, () -> CnHubBridge.KEY_OPEN_HUB);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (CnHubBridge.KEY_OPEN_HUB != null && CnHubBridge.KEY_OPEN_HUB.method_1436()) {
                CnHubBridge.openDashboardClient(client.field_1755);
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(CnHubBridge.S2C_STATES, (client, handler, buf, sender) -> {
            String json = buf.method_19772();
            client.execute(() -> {
                try {
                    Type type = new TypeToken<Map<String, Boolean>>() {}.getType();
                    Map<String, Boolean> map = GSON.fromJson(json, type);
                    if (map != null) {
                        CnHubApi.applyRemoteStates(map, client.method_1576());
                    }
                } catch (Throwable t) {
                    System.err.println("[CnHub] Failed applying S2C state sync: " + t.getMessage());
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(CnHubBridge.S2C_RELOAD, (client, handler, buf, sender) ->
                client.execute(() -> {
                    String path = resolveHotJarPath();
                    if (path != null) {
                        CnHubBridge.loadHotJar(path, "s2c:/cn reload");
                    }
                    CnHubHotEngine eng = CnHubBridge.getEngine();
                    if (eng != null) eng.onClientReloadTextures();
                }));

        ClientPlayNetworking.registerGlobalReceiver(CnHubBridge.S2C_OPEN_UI, (client, handler, buf, sender) ->
                client.execute(() -> CnHubBridge.openDashboardClient(client.field_1755)));

        ItemTooltipCallback.EVENT.register((stack, ctx, lines) -> {
            if (stack == null || stack.method_7960()) return;
            String label = CnHubApi.getItemOriginLabel(stack.method_7909());
            if (label != null && !label.isBlank()) {
                lines.add(class_2561.method_43470("§6[西恩模组 · " + label + "]"));
            }
        });

        ensureHotEngineLoaded("shell-client-init");
    }

    private static void handleServerAction(MinecraftServer server, class_3222 player, String action, String modId, boolean flag) {
        if (server == null || player == null) return;
        boolean allowed = server.method_19466(player.method_7334()) || player.method_5687(2);
        if (!allowed && !player.method_5687(2)) {
            player.method_7353(class_2561.method_43470("§c[西恩总控] 只有房主或管理员才能切换全局模组开关！"), false);
            return;
        }
        CnHubBridge.LAST_SERVER = server;
        switch (action) {
            case "toggle" -> {
                CnHubApi.setEnabled(modId, flag, server, true);
                CnHubApi.ModDescriptor d = CnHubApi.getMod(modId);
                String name = d != null ? d.displayName : modId;
                player.method_7353(class_2561.method_43470("§6[西恩总控] §f" + name + " §7已" + (flag ? "§a开启" : "§c关闭并清理现场")), false);
            }
            case "focus" -> {
                CnHubApi.focusGameplayMod(modId, server);
                CnHubApi.ModDescriptor d = CnHubApi.getMod(modId);
                String name = d != null ? d.displayName : modId;
                player.method_7353(class_2561.method_43470("§6[西恩总控] §e专注模式：§a仅开启 " + name + "§7，其余玩法已自动关闭。"), false);
            }
            case "enable_all" -> {
                CnHubApi.setAllGameplay(true, server);
                player.method_7353(class_2561.method_43470("§6[西恩总控] §a已全部开启所有玩法模组（请注意热键冲突提示）。"), false);
            }
            case "disable_gameplay" -> {
                CnHubApi.setAllGameplay(false, server);
                player.method_7353(class_2561.method_43470("§6[西恩总控] §e已关闭全部玩法模组并重置场地边界与玩家状态。"), false);
            }
            case "cleanup_now" -> {
                for (CnHubApi.ModDescriptor d : CnHubApi.getMods()) {
                    if (d.category == CnHubApi.ModCategory.GAMEPLAY && !CnHubApi.isEnabled(d.modId) && d.toggleCallback != null) {
                        try {
                            d.toggleCallback.onToggle(false, server);
                        } catch (Throwable ignored) {}
                    }
                }
                CnHubApi.resetWorldCleanup(server, true);
                player.method_7353(class_2561.method_43470("§a[西恩总控] 已执行全服边界复位、实体清理与玩家状态还原。"), false);
            }
            default -> {}
        }
    }

    private static void broadcastStates(MinecraftServer server) {
        if (server == null || server.method_3760() == null) return;
        String json = GSON.toJson(CnHubApi.snapshotStates());
        for (class_3222 p : server.method_3760().method_14571()) {
            CnHubBridge.sendS2CStates(p, json);
        }
    }

    private static void registerCommand(CommandDispatcher<class_2168> dispatcher, String rootName) {
        LiteralArgumentBuilder<class_2168> root = class_2170.method_9247(rootName)
                .executes(ctx -> {
                    class_3222 sp = ctx.getSource().method_9207();
                    if (sp != null) CnHubBridge.sendS2COpenUi(sp);
                    return 1;
                })
                .then(class_2170.method_9247("reload").executes(CnHubShellMod::cmdReload))
                .then(class_2170.method_9247("list").executes(CnHubShellMod::cmdList))
                .then(class_2170.method_9247("cleanup").executes(ctx -> {
                    MinecraftServer server = ctx.getSource().method_9211();
                    CnHubApi.resetWorldCleanup(server, true);
                    ctx.getSource().method_9226(() -> class_2561.method_43470("§a[西恩总控] 已强制复位世界边界与选手模式。"), false);
                    return 1;
                }))
                .then(class_2170.method_9247("focus")
                        .then(class_2170.method_9244("modId", StringArgumentType.word()).executes(ctx -> {
                            String modId = StringArgumentType.getString(ctx, "modId");
                            CnHubApi.focusGameplayMod(modId, ctx.getSource().method_9211());
                            ctx.getSource().method_9226(() -> class_2561.method_43470("§e[西恩总控] 已专注单开: " + modId), false);
                            return 1;
                        })))
                .then(class_2170.method_9247("enable")
                        .then(class_2170.method_9244("modId", StringArgumentType.word()).executes(ctx -> {
                            String modId = StringArgumentType.getString(ctx, "modId");
                            CnHubApi.setEnabled(modId, true, ctx.getSource().method_9211(), true);
                            ctx.getSource().method_9226(() -> class_2561.method_43470("§a[西恩总控] 已启用: " + modId), false);
                            return 1;
                        })))
                .then(class_2170.method_9247("disable")
                        .then(class_2170.method_9244("modId", StringArgumentType.word()).executes(ctx -> {
                            String modId = StringArgumentType.getString(ctx, "modId");
                            CnHubApi.setEnabled(modId, false, ctx.getSource().method_9211(), true);
                            ctx.getSource().method_9226(() -> class_2561.method_43470("§c[西恩总控] 已停用并清理: " + modId), false);
                            return 1;
                        })));
        dispatcher.register(root);
    }

    private static int cmdReload(CommandContext<class_2168> ctx) {
        String path = resolveHotJarPath();
        boolean ok = path != null && CnHubBridge.loadHotJar(path, "command:/cn reload");
        MinecraftServer server = ctx.getSource().method_9211();
        if (server != null && server.method_3760() != null) {
            for (class_3222 p : server.method_3760().method_14571()) {
                CnHubBridge.sendS2CReload(p);
            }
        }
        if (ok) {
            ctx.getSource().method_9226(() -> class_2561.method_43470("§a[西恩总控] Hot UI 与像素画贴图已零重启热重载！"), false);
            return 1;
        }
        ctx.getSource().method_9213(class_2561.method_43470("§c[西恩总控] 找不到 mc-cn-hub-hot.jar，请先运行 build-shell.ps1"));
        return 0;
    }

    private static int cmdList(CommandContext<class_2168> ctx) {
        ctx.getSource().method_9226(() -> class_2561.method_43470("§6=== 西恩模组总控列表 ==="), false);
        for (CnHubApi.ModDescriptor d : CnHubApi.getMods()) {
            boolean on = CnHubApi.isEnabled(d.modId);
            String line = (on ? "§a[ON] " : "§c[OFF] ") + "§f" + d.displayName + " §7(" + d.modId + " · " + d.category.displayName + ")";
            ctx.getSource().method_9226(() -> class_2561.method_43470(line), false);
        }
        return 1;
    }

    private static synchronized void ensureHotEngineLoaded(String reason) {
        if (CnHubBridge.getEngine() != null) return;
        String path = resolveHotJarPath();
        if (path != null) CnHubBridge.loadHotJar(path, reason);
    }

    private static String resolveHotJarPath() {
        String existing = CnHubBridge.getLastHotJarPath();
        if (existing != null && new File(existing).isFile()) return existing;
        String devPath = "E:\\cursorProject\\mc-cn-hub\\build\\libs\\mc-cn-hub-hot.jar";
        if (new File(devPath).isFile()) return devPath;
        Path cfgJar = FabricLoader.getInstance().getConfigDir().resolve("cn-hub").resolve("hot.jar");
        if (cfgJar.toFile().isFile()) return cfgJar.toAbsolutePath().toString();
        try (InputStream in = CnHubShellMod.class.getResourceAsStream("/hot-bundle/mc-cn-hub-hot.jar")) {
            if (in != null) {
                Files.createDirectories(cfgJar.getParent());
                Files.copy(in, cfgJar, StandardCopyOption.REPLACE_EXISTING);
                return cfgJar.toAbsolutePath().toString();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static class HubEmblemItem extends class_1792 {
        public HubEmblemItem(class_1793 settings) {
            super(settings);
        }

        @Override
        public class_1271<class_1799> method_7836(class_1937 world, class_1657 user, class_1268 hand) {
            class_1799 stack = user.method_5998(hand);
            if (world.field_9236) {
                CnHubBridge.openDashboardClient(null);
            } else if (user instanceof class_3222 sp) {
                CnHubBridge.sendS2COpenUi(sp);
            }
            return class_1271.method_22427(stack);
        }
    }
}
