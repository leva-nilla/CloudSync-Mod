package com.example.cloudsync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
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
    // 今開いているワールドが「共有ワールド」かどうかを判定するフラグ
    private static boolean isCurrentWorldShared = false;

    public CloudSync() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CloudSyncConfig.SPEC);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::setup);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void setup(final FMLClientSetupEvent event) {
        event.enqueueWork(this::syncFromCloud);
    }

    // ① 起動時は「ダウンロード」と「ロック確認」だけ行う（ここではロックを作らない）
    private void syncFromCloud() {
        LOGGER.info("CloudSync: 起動時の同期チェックを開始します...");

        String configPathStr = CloudSyncConfig.CONFIG.cloudPath.get();
        String configWorldName = CloudSyncConfig.CONFIG.worldName.get();
        String zipName = configWorldName + ".zip";

        Path cloudPath = Paths.get(configPathStr);
        Path savesDir = Paths.get(Minecraft.getInstance().gameDirectory.getAbsolutePath(), "saves");
        Path worldDir = savesDir.resolve(configWorldName);
        Path cloudZip = cloudPath.resolve(zipName);
        Path lockPath = cloudPath.resolve(LOCK_FILE);

        if (Files.exists(lockPath)) {
            isLockedByOther = true;
            LOGGER.error("!!! クラウド上でロックされています !!!");
            // 誰かがプレイ中なので、古い自分のデータで上書きしないようにダウンロードはスキップ
        } else {
            isLockedByOther = false;
            if (Files.exists(cloudZip)) {
                try {
                    LOGGER.info("CloudSync: 最新のワールドを展開中...");
                    ZipUtils.unzip(cloudZip, worldDir);
                    LOGGER.info("CloudSync: 展開完了。");
                } catch (IOException e) {
                    LOGGER.error("CloudSync: 展開エラー: " + e.getMessage());
                }
            }
        }
    }

    // ② ワールドを読み込んだ瞬間に、共有ワールドならロックを作成する
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        String configWorldName = CloudSyncConfig.CONFIG.worldName.get();


        // ★修正：toAbsolutePath().normalize() を挟むことで、末尾の「.」を取り除いて正確なフォルダ名を取得する
        String currentWorldName = event.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
        // ★追加：MODが認識している「フォルダ名」と「Configの設定名」を両方表示させる
        LOGGER.info("CloudSync デバッグ: 現在のフォルダ名=[" + currentWorldName + "], Config設定名=[" + configWorldName + "]");

        if (currentWorldName.equals(configWorldName)) {
            isCurrentWorldShared = true;
            LOGGER.info("CloudSync: 共有ワールドの起動を検知しました。");

            Path cloudPath = Paths.get(CloudSyncConfig.CONFIG.cloudPath.get());
            Path lockPath = cloudPath.resolve(LOCK_FILE);

            if (Files.exists(lockPath)) {
                isLockedByOther = true;
            } else {
                isLockedByOther = false;
                try {
                    if (!Files.exists(cloudPath)) Files.createDirectories(cloudPath);
                    Files.createFile(lockPath);
                    LOGGER.info("CloudSync: ロックファイルを作成しました。");
                } catch (IOException e) {
                    LOGGER.error("CloudSync: ロック作成エラー: " + e.getMessage());
                }
            }
        } else {
            isCurrentWorldShared = false;
            LOGGER.info("CloudSync: 通常のワールドのため、ロックは行いません。");
        }
    }

    // ③ もし警告を無視して共有ワールドに入ってしまった場合、チャット欄に赤字で警告
    @SubscribeEvent
    public void onPlayerLogin(PlayerLoggedInEvent event) {
        if (isCurrentWorldShared && isLockedByOther) {
            event.getEntity().sendSystemMessage(Component.literal("§c【警告】この共有ワールドは現在他の人がプレイ中です！"));
            event.getEntity().sendSystemMessage(Component.literal("§cデータが破損するため、すぐにタイトル画面に戻ってください。"));
        }
    }

    // ④ 共有ワールドを閉じた時だけ、アップロードとロック解除を行う
    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        if (!isCurrentWorldShared) return;

        LOGGER.info("CloudSync: 共有ワールドを閉じます。バックアップ処理を開始...");

        String configPathStr = CloudSyncConfig.CONFIG.cloudPath.get();
        String configWorldName = CloudSyncConfig.CONFIG.worldName.get();
        String zipName = configWorldName + ".zip";

        Path cloudPath = Paths.get(configPathStr);
        Path savesDir = Paths.get(Minecraft.getInstance().gameDirectory.getAbsolutePath(), "saves");
        Path worldDir = savesDir.resolve(configWorldName);
        Path cloudZip = cloudPath.resolve(zipName);
        Path lockPath = cloudPath.resolve(LOCK_FILE);

        if (isLockedByOther) {
            LOGGER.info("CloudSync: このPCはゲストモードだったため、アップロードを行いません。");
            return;
        }

        // ★修正：Zip化でエラーが起きても、絶対にロックは解除するように「try-finally」を使用
        try {
            ZipUtils.zip(worldDir, cloudZip);
            LOGGER.info("CloudSync: アップロード完了。");
        } catch (IOException e) {
            LOGGER.error("CloudSync: バックアップエラー: " + e.getMessage());
        } finally {
            try {
                Files.deleteIfExists(lockPath);
                LOGGER.info("CloudSync: ロックファイルを解除しました。");
            } catch (IOException e) {
                LOGGER.error("CloudSync: ロック解除エラー: " + e.getMessage());
            }
        }
    }

    // ⑤ タイトル画面の警告
    @SubscribeEvent
    public void onScreenRender(ScreenEvent.Render.Post event) {
        if (isLockedByOther && event.getScreen() instanceof TitleScreen) {
            Font font = Minecraft.getInstance().font;
            String worldName = CloudSyncConfig.CONFIG.worldName.get();
            String warn = "⚠ 共有ワールド [" + worldName + "] は現在他の人がプレイ中です";
            event.getGuiGraphics().drawString(font, warn, 5, 5, 0xFF5555, true);
        }
    }
}