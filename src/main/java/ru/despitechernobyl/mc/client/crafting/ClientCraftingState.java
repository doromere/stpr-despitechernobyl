package ru.despitechernobyl.mc.client.crafting;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.crafting.Recipe;

/** Что сервер сообщил окну верстака: изученные рецепты, идущий крафт и результат последнего действия. Только для показа. */
@SideOnly(Side.CLIENT)
public final class ClientCraftingState {

    private static volatile Set<String> learned = Collections.emptySet();
    private static volatile String jobRecipe = "";
    private static volatile float progress;
    private static volatile int notice;
    private static volatile long noticeAtNanos;

    private ClientCraftingState() {
    }

    public static void receive(final List<String> newLearned, final String newJob, final float newProgress, final int newNotice) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            learned = new HashSet<>(newLearned);
            jobRecipe = newJob;
            progress = newProgress;
            if (newNotice != 0) {
                notice = newNotice;
                noticeAtNanos = System.nanoTime();
            }
        });
    }

    public static boolean knows(Recipe recipe) {
        return recipe.isStarter() || learned.contains(recipe.getId());
    }

    /** Идёт ли сейчас крафт (рецепт {@code id} или любой, если id пустой). */
    public static boolean isCrafting(String id) {
        return !jobRecipe.isEmpty() && (id == null || id.isEmpty() || jobRecipe.equals(id));
    }

    public static String jobRecipe() {
        return jobRecipe;
    }

    public static float progress() {
        return progress;
    }

    /** Последнее сообщение сервера (код) или 0, если оно старше {@code seconds} секунд. */
    public static int recentNotice(double seconds) {
        return (System.nanoTime() - noticeAtNanos) / 1.0e9 <= seconds ? notice : 0;
    }
}
