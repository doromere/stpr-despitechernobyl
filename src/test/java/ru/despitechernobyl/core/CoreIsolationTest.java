package ru.despitechernobyl.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/** Страж границы: в core (включая подпапки) не должно быть ничего от Minecraft и Forge. */
public class CoreIsolationTest {

    @Test
    public void coreHasNoMinecraftOrForgeImports() throws IOException {
        Path dir = Paths.get("src/main/java/ru/despitechernobyl/core");
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files = walk.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
        assertTrue("core sources not found at " + dir.toAbsolutePath(), files.size() >= 4);
        for (Path file : files) {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                if (line.startsWith("import ")) {
                    assertFalse(file.getFileName() + ": " + line,
                            line.contains("net.minecraft") || line.contains("net.minecraftforge")
                                    || line.contains("org.lwjgl") || line.contains("ru.despitechernobyl.mc"));
                }
            }
        }
    }

    @Test
    public void guardCoversNestedPackages() throws IOException {
        Path nested = Paths.get("src/main/java/ru/despitechernobyl/core/camera");
        try (Stream<Path> walk = Files.walk(nested)) {
            assertTrue("camera package must be inside the guarded tree",
                    walk.anyMatch(p -> p.toString().endsWith("HeadMotionModel.java")));
        }
    }
}
