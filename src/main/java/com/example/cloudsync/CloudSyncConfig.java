package com.example.cloudsync;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public class CloudSyncConfig {
    public static final ForgeConfigSpec SPEC;
    public static final Config CONFIG;

    static {
        final Pair<Config, ForgeConfigSpec> specPair = new ForgeConfigSpec.Builder().configure(Config::new);
        SPEC = specPair.getRight();
        CONFIG = specPair.getLeft();
    }

    public static class Config {
        public final ForgeConfigSpec.ConfigValue<String> cloudPath;
        public final ForgeConfigSpec.ConfigValue<String> worldName;

        public Config(ForgeConfigSpec.Builder builder) {
            builder.push("General_Settings"); // 設定ファイル内のカテゴリ名

            cloudPath = builder
                    .comment("クラウドストレージの同期フォルダのパスを指定してください。",
                            "例: C:/Users/ユーザー名/Google Drive/Minecraft_Sync",
                            "※区切り文字は「/」または「\\\\」を使用してください。")
                    .define("cloudPath", System.getProperty("user.home") + "/Google Drive/Minecraft_Sync");

            worldName = builder
                    .comment("同期するワールドのフォルダ名（saves内の名前）を指定してください。")
                    .define("worldName", "SharedWorld");

            builder.pop();
        }
    }
}