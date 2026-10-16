package ru.despitechernobyl.core;

import static org.junit.Assert.assertFalse;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/** Страж границы: в core не должно быть ничего от Minecraft и Forge. */
public class CoreIsolationTest {

    @Test
    public void coreHasNoMinecraftOrForgeImports() throws Exception {
        File dir = new File("src/main/java/ru/despitechernobyl/core");
        File[] files = dir.listFiles((d, name) -> name.endsWith(".java"));
        assertFalse("core sources not found at " + dir.getAbsolutePath(), files == null || files.length == 0);
        for (File file : files) {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                if (line.startsWith("import ")) {
                    assertFalse(file.getName() + ": " + line,
                            line.contains("net.minecraft") || line.contains("net.minecraftforge")
                                    || line.contains("ru.despitechernobyl.mc"));
                }
            }
        }
    }
}
