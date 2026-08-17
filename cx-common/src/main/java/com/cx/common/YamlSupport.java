package com.cx.common;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;

import java.nio.file.Path;

public final class YamlSupport {
    private YamlSupport() {
    }

    public static <T> void write(Path file, T value) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        options.setAllowUnicode(true);
        FileSupport.writeString(file, new Yaml(options).dump(value));
    }

    public static <T> T read(Path file, Class<T> type) {
        return new Yaml(new Constructor(type)).load(FileSupport.readString(file));
    }
}
