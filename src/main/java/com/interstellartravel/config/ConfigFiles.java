package com.interstellartravel.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.fml.common.Loader;

public final class ConfigFiles {
    private ConfigFiles() {}

    public static File file(String name, String legacyName) {
        Path root = Loader.instance().getConfigDir().toPath();
        Path dest = root.resolve("interstellartravel").resolve(name);
        try {
            Files.createDirectories(dest.getParent());
            if (legacyName != null && !Files.exists(dest) && Files.isRegularFile(root.resolve(legacyName))) {
                Files.move(root.resolve(legacyName), dest);
            }
            return dest.toFile();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare " + dest, e);
        }
    }
}
