package ru.despitechernobyl.mc.client.crafting;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.crafting.Recipe;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.crafting.CraftingService;
import ru.despitechernobyl.mc.crafting.ModRecipeCatalog;
import ru.despitechernobyl.mc.sound.ModSounds;

/** Что сервер сообщил окну верстака: изученные рецепты, идущий крафт и результат последнего действия. Только для показа. */
@SideOnly(Side.CLIENT)
public final class ClientCraftingState {

    private static volatile Set<String> learned = Collections.emptySet();
    private static volatile String jobRecipe = "";
    private static volatile int jobKind;
    private static volatile float jobSeconds;
    private static volatile float progress;
    private static volatile int notice;
    private static volatile long noticeAtNanos;
    // плавная полоска: сервер шлёт долю раз в 4 тика, между пакетами клиент досчитывает её сам по времени рецепта
    private static volatile long baseAtNanos;
    private static double shown;
    private static long shownAtNanos;
    private static volatile long doneAtNanos;
    /** Сколько секунд после окончания крафта полоска остаётся полной с надписью «Готово». */
    public static final double DONE_FLASH_SECONDS = 1.6;

    private ClientCraftingState() {
    }

    public static void receive(final List<String> newLearned, final int newKind, final String newJob, final float newSeconds, final float newProgress, final int newNotice) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            long now = System.nanoTime();
            boolean newCraft = jobRecipe.isEmpty() || !jobRecipe.equals(newJob) || jobKind != newKind;
            learned = new HashSet<>(newLearned);
            jobRecipe = newJob;
            jobKind = newKind;
            jobSeconds = newSeconds;
            progress = newProgress;
            baseAtNanos = now;
            if (newCraft) {
                shown = newProgress;
                shownAtNanos = now;
            }
            if (newNotice != 0) {
                notice = newNotice;
                noticeAtNanos = now;
                playFor(newNotice, now);
            }
        });
    }

    /** Звук по ответу сервера: играет и при закрытом окне (крафт идёт, пока игрок рядом). */
    private static void playFor(int code, long now) {
        switch (code) {
            case CraftingService.NOTICE_STARTED:
            case CraftingService.NOTICE_REPAIR_STARTED:
            case CraftingService.NOTICE_UPGRADE_STARTED:
                UiSounds.play(ModSounds.WORKBENCH_CRAFT_START);
                break;
            case CraftingService.NOTICE_DONE:
            case CraftingService.NOTICE_DROPPED:
                doneAtNanos = now;
                UiSounds.play(ModSounds.WORKBENCH_CRAFT_DONE);
                break;
            case CraftingService.NOTICE_REPAIR_DONE:
                doneAtNanos = now;
                UiSounds.play(ModSounds.WORKBENCH_REPAIR);
                break;
            case CraftingService.NOTICE_UPGRADE_OK:
            case CraftingService.NOTICE_MOD_DONE:
                doneAtNanos = now;
                UiSounds.play(ModSounds.WORKBENCH_UPGRADE);
                break;
            case CraftingService.NOTICE_UPGRADE_FAIL:
                UiSounds.play(ModSounds.WORKBENCH_UPGRADE_FAIL);
                break;
            case CraftingService.NOTICE_LEARNED:
                UiSounds.play(ModSounds.WORKBENCH_LEARN);
                break;
            default:
                break;
        }
    }

    /**
     * Доля готовности для полоски 0..1: последнее значение сервера плюс время с тех пор (рецепт идёт ровно секунд, сколько в нём записано),
     * дальше мягкое подтягивание к этому значению, чтобы поправки от сервера не дёргали полоску.
     */
    public static float smoothProgress() {
        if (jobRecipe.isEmpty()) {
            return 0.0F;
        }
        long now = System.nanoTime();
        double target = progress;
        if (jobSeconds > 0.0F) {
            target = Math.min(1.0, progress + (now - baseAtNanos) / 1.0e9 / jobSeconds);
        }
        double dt = Math.min(0.25, (now - shownAtNanos) / 1.0e9);
        shownAtNanos = now;
        shown += (target - shown) * (1.0 - Math.exp(-dt * 12.0));
        shown = Math.max(0.0, Math.min(1.0, shown));
        return (float) shown;
    }

    /** Только что закончили крафт: полоска ещё показывает «Готово». */
    public static boolean justFinished() {
        return doneAtNanos != 0L && (System.nanoTime() - doneAtNanos) / 1.0e9 < DONE_FLASH_SECONDS;
    }

    public static boolean knows(Recipe recipe) {
        return recipe.isStarter() || learned.contains(recipe.getId());
    }

    /** Идёт ли сейчас крафт (рецепт {@code id} или любой, если id пустой). */
    public static boolean isCrafting(String id) {
        return !jobRecipe.isEmpty() && (id == null || id.isEmpty() || jobRecipe.equals(id));
    }

    /** Что идёт сейчас: {@link CraftingService#JOB_CRAFT}, {@link CraftingService#JOB_REPAIR} или {@link CraftingService#JOB_NONE}. */
    public static int jobKind() {
        return jobKind;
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
