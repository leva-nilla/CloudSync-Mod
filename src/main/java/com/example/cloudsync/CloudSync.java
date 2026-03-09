package com.example.cloudsync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.*;

@Mod(CloudSync.MOD_ID)
public class CloudSync {
    public static final String MOD_ID = "cloudsync";
    private static final Logger LOGGER = LogManager.getLogger();
    private static final String LOCK_FILE = "playing.lock";

    public static boolean isLockedByOther = false;
    private static boolean isCurrentWorldShared = false;

    private static Path lastWorldDir = null;
    private static Path lastCloudZip = null;
    private static Path lastLockPath = null;

    // ★修正：警告を消し、かつクラッシュも防ぐ「二段構え」のコンストラクタ
    public CloudSync() {
        this(FMLJavaModLoadingContext.get(), ModLoadingContext.get());
    }

    @SuppressWarnings("removal") // 1.20.1特有の警告を非表示にする
    public CloudSync(FMLJavaModLoadingContext context, ModLoadingContext modContext) {
        IEventBus modEventBus = context.getModEventBus();
        modContext.registerConfig(ModConfig.Type.COMMON, CloudSyncConfig.SPEC);

        modEventBus.addListener(this::setup);
        MinecraftForge.EVENT_BUS.register(this);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (isCurrentWorldShared && !isLockedByOther && lastWorldDir != null) {
                performSync(lastWorldDir, lastCloudZip, lastLockPath);
            }
        }));
    }

    private void setup(final FMLClientSetupEvent event) {
        event.enqueueWork(this::syncFromCloud);
    }

    private void syncFromCloud() {
        Thread syncThread = new Thread(() -> {
            // 1. 同期開始の宣言
            LOGGER.info("================ [CloudSync: INITIAL SYNC START] ================");

            String configPathStr = CloudSyncConfig.CONFIG.cloudPath.get();
            String configWorldName = CloudSyncConfig.CONFIG.worldName.get();

            Path cloudPath = Paths.get(configPathStr);
            Path savesDir = Paths.get(Minecraft.getInstance().gameDirectory.getAbsolutePath(), "saves");
            Path worldDir = savesDir.resolve(configWorldName);
            Path cloudZip = cloudPath.resolve(configWorldName + ".zip");
            Path lockPath = cloudPath.resolve(LOCK_FILE);

            // 2. パス情報の詳細出力（設定ミスがないか確認するため）
            LOGGER.info("Target World : {}", configWorldName);
            LOGGER.info("Cloud Path   : {}", cloudPath.toAbsolutePath());
            LOGGER.info("Local Saves  : {}", savesDir.toAbsolutePath());
            LOGGER.info("Cloud ZIP    : {}", cloudZip.toAbsolutePath());

            // 3. ロックファイルの確認
            if (Files.exists(lockPath)) {
                isLockedByOther = true;
                LOGGER.warn("CloudSync: [ABORT] Cloud world is currently LOCKED by another player.");
            } else {
                isLockedByOther = false;
                // 4. ZIPファイルの存在確認
                if (Files.exists(cloudZip)) {
                    LOGGER.info("CloudSync: Found cloud ZIP. Initializing download/unzip...");
                    try {
                        ZipUtils.unzip(cloudZip, worldDir);
                        LOGGER.info("CloudSync: [SUCCESS] World synchronization finished.");
                    } catch (IOException e) {
                        LOGGER.error("CloudSync: [ERROR] Unzip failed: {}", e.getMessage());
                    }
                } else {
                    LOGGER.info("CloudSync: [SKIP] No cloud ZIP found. This might be the first run.");
                }
            }
            LOGGER.info("================ [CloudSync: INITIAL SYNC END] ==================");
        });
        syncThread.setName("CloudSync-Downloader");
        syncThread.start();
    }
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // 同期中は入らせない
        if (ZipUtils.unzipProgress > 0 && ZipUtils.unzipProgress < 1.0f) {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new TitleScreen()));
            event.getServer().halt(false);
            return;
        }

        String configWorldName = CloudSyncConfig.CONFIG.worldName.get();
        String currentWorldName = event.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();

        if (currentWorldName.equals(configWorldName)) {
            isCurrentWorldShared = true;
            Path cloudPath = Paths.get(CloudSyncConfig.CONFIG.cloudPath.get());

            // パスのキャッシュ（終了時/クラッシュ時用）
            lastWorldDir = Paths.get(Minecraft.getInstance().gameDirectory.getAbsolutePath(), "saves").resolve(configWorldName);
            lastCloudZip = cloudPath.resolve(configWorldName + ".zip");
            lastLockPath = cloudPath.resolve(LOCK_FILE);

            if (Files.exists(lastLockPath)) {
                isLockedByOther = true;
            } else {
                isLockedByOther = false;
                try {
                    if (!Files.exists(cloudPath)) Files.createDirectories(cloudPath);
                    Files.createFile(lastLockPath);
                } catch (IOException e) {
                    LOGGER.error("CloudSync: Lock file creation failed.");
                }
            }
        } else {
            isCurrentWorldShared = false;
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        if (!isCurrentWorldShared || isLockedByOther) return;
        performSync(lastWorldDir, lastCloudZip, lastLockPath);
        isCurrentWorldShared = false; // 二重実行防止
    }

    private static void performSync(Path worldDir, Path cloudZip, Path lockPath) {
        try {
            ZipUtils.zip(worldDir, cloudZip);
            Files.deleteIfExists(lockPath);
            LOGGER.info("CloudSync: Sync operation completed.");
        } catch (IOException e) {
            LOGGER.error("CloudSync: Sync error: " + e.getMessage());
        }
    }

    @SubscribeEvent
    public void onScreenRender(ScreenEvent.Render.Post event) {
        var screen = event.getScreen();
        Font font = Minecraft.getInstance().font;
        int width = event.getGuiGraphics().guiWidth();
        int height = event.getGuiGraphics().guiHeight();

        // --- 1. 「ワールドを保存中」画面での進捗表示 ---
        if (screen instanceof GenericDirtMessageScreen) {
            if (ZipUtils.zipProgress > 0 && ZipUtils.zipProgress < 1.0f) {
                renderCenteredProgressBar(event, font, width, height, ZipUtils.zipProgress, "Uploading: ");
            }
        }

        // --- 2. タイトル画面での表示 ---
        if (screen instanceof TitleScreen) {
            int y = 5;
            if (isLockedByOther) {
                event.getGuiGraphics().drawString(font, "⚠ Shared world is locked", 5, y, 0xFF5555, true);
                y += 12;
            }
            if (ZipUtils.unzipProgress > 0 && ZipUtils.unzipProgress < 1.0f) {
                String status = String.format("Syncing (Down): %d%%", (int)(ZipUtils.unzipProgress * 100));
                event.getGuiGraphics().drawString(font, status, 5, y, 0xFFFFFF, true);
                event.getGuiGraphics().drawString(font, "§7" + ZipUtils.currentStatus, 5, y + 10, 0xAAAAAA, false);
            }
        }
    }

    private void renderCenteredProgressBar(ScreenEvent.Render.Post event, Font font, int w, int h, float progress, String prefix) {
        int barW = 180;
        int x = w / 2 - barW / 2;
        int y = h / 2 + 20;

        event.getGuiGraphics().fill(x - 1, y - 1, x + barW + 1, y + 11, 0xFF000000);
        event.getGuiGraphics().fill(x, y, x + barW, y + 10, 0x44FFFFFF);
        event.getGuiGraphics().fill(x, y, x + (int)(barW * progress), y + 10, 0xFF55FF55);

        String text = prefix + (int)(progress * 100) + "%";
        event.getGuiGraphics().drawCenteredString(font, text, w / 2, y + 12, 0xFFFFFF);
        event.getGuiGraphics().drawCenteredString(font, "§7" + ZipUtils.currentStatus, w / 2, y + 25, 0xAAAAAA);
    }

    @SubscribeEvent
    public void onGuiInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen) {
            int w = event.getScreen().width;
            int h = event.getScreen().height;

            // 設定ボタン (☁)
            event.addListener(Button.builder(Component.literal("☁"), b -> openConfig(event.getScreen()))
                    .bounds(w / 2 - 124, h / 4 + 48, 20, 20)
                    .tooltip(Tooltip.create(Component.literal("CloudSync Settings")))
                    .build());

            // 強制解除ボタン (🔓)
            event.addListener(Button.builder(Component.literal("🔓"), b -> {
                        Minecraft.getInstance().setScreen(new ConfirmScreen(confirm -> {
                            if (confirm) forceUnlock();
                            Minecraft.getInstance().setScreen(event.getScreen());
                        }, Component.literal("§c§lForce Unlock?"), Component.literal("本当にロックを解除しますか？")));
                    })
                    .bounds(w / 2 - 146, h / 4 + 48, 20, 20)
                    .tooltip(Tooltip.create(Component.literal("Force Unlock (Emergency)")))
                    .build());
        }
    }

    private void openConfig(net.minecraft.client.gui.screens.Screen parent) {
        ModList.get().getModContainerById(MOD_ID).ifPresent(container -> {
            container.getCustomExtension(ConfigScreenHandler.ConfigScreenFactory.class).ifPresent(factory -> {
                Minecraft.getInstance().setScreen(factory.screenFunction().apply(Minecraft.getInstance(), parent));
            });
        });
        if (!ModList.get().isLoaded("configured")) {
            Minecraft.getInstance().setScreen(new GenericDirtMessageScreen(Component.literal("§fPlease install 'Configured' mod.\n\n§7Path: " + CloudSyncConfig.CONFIG.cloudPath.get())));
        }
    }

    private void forceUnlock() {
        try {
            Path lockPath = Paths.get(CloudSyncConfig.CONFIG.cloudPath.get()).resolve(LOCK_FILE);
            Files.deleteIfExists(lockPath);
            isLockedByOther = false;
        } catch (IOException e) {
            LOGGER.error("CloudSync: Unlock error.");
        }
    }
}