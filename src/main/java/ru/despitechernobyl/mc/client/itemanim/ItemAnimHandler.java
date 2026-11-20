package ru.despitechernobyl.mc.client.itemanim;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.itemanim.CameraMotion;
import ru.despitechernobyl.core.itemanim.ItemAnimData;
import ru.despitechernobyl.mc.client.item.ClientItemUse;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Ролик применения предмета: пока сервер говорит «идёт применение» (ClientItemUse), вместо руки рисуется ролик из
 * item_anims/&lt;имя предмета&gt;/anim.json, растянутый на время применения, и вид игрока качается так, как камера в ролике.
 * Оружие на это время не рисуется (обработчик идёт раньше и отменяет событие руки). Нет файла ролика: всё как раньше.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ItemAnimHandler {

    private static final Map<String, ItemAnimData> CACHE = new HashMap<>();
    private static final float[] MOTION = new float[16];

    /** Просмотр без применения (команда /dcanim): имя ролика, начало и длительность, или застывший кадр. */
    private static String previewId;
    private static long previewStart;
    private static double previewSeconds;
    private static double previewFrame = Double.NaN;

    /** Модель ролика по короткому имени предмета (anti_rad) или null. */
    public static ItemAnimData model(String id) {
        if (!CACHE.containsKey(id)) {
            CACHE.put(id, ItemAnimLoader.load(id));
        }
        return CACHE.get(id);
    }

    static void preview(String id, double seconds) {
        previewId = id;
        previewSeconds = seconds;
        previewStart = System.nanoTime();
        previewFrame = Double.NaN;
    }

    static void freeze(String id, double frame) {
        previewId = id;
        previewFrame = frame;
    }

    static void stopPreview() {
        previewId = null;
        previewFrame = Double.NaN;
    }

    /** Что показывать сейчас: модель и кадр, или null. */
    private static Object[] current() {
        if (!ModConfig.itemAnim.enabled) {
            return null;
        }
        if (previewId != null) {
            ItemAnimData m = model(previewId);
            if (m == null) {
                return null;
            }
            if (!Double.isNaN(previewFrame)) {
                return new Object[] {m, previewFrame};
            }
            double p = (System.nanoTime() - previewStart) / 1.0e9 / previewSeconds;
            if (p >= 1.0) {
                previewId = null;
                return null;
            }
            return new Object[] {m, m.clip.frameAt(p)};
        }
        if (!ClientItemUse.isActive()) {
            return null;
        }
        String full = ClientItemUse.getItemId();
        String id = full.contains(":") ? full.substring(full.indexOf(':') + 1) : full;
        ItemAnimData m = model(id);
        if (m == null) {
            return null;
        }
        return new Object[] {m, m.clip.frameAt(ClientItemUse.progress())};
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        Object[] now = current();
        if (now == null) {
            return;
        }
        event.setCanceled(true); // ни ванильной руки, ни оружия: в руках предмет
        ItemAnimRenderer.render((ItemAnimData) now[0], (Double) now[1], mc);
    }

    /** Движение камеры из ролика: поворачиваем мир обратно повороту камеры (только картинка, прицел не меняется). */
    @SubscribeEvent
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.thirdPersonView != 0 || ModConfig.itemAnim.cameraMotion <= 0.0) {
            return;
        }
        Object[] now = current();
        if (now == null) {
            return;
        }
        ItemAnimData m = (ItemAnimData) now[0];
        if (m.cameraMotion == null) {
            return;
        }
        m.cameraMotion.sampleMatrix((Double) now[1], MOTION);
        // кватернион из матрицы поворота (дорожка хранит поворот и сдвиг в осях камеры)
        double[] q = CameraMotion.quaternion(MOTION);
        CameraMotion.AxisAngle a = CameraMotion.worldRotation(q[0], q[1], q[2], q[3], ModConfig.itemAnim.cameraMotion);
        if (a.degrees != 0.0) {
            GlStateManager.rotate((float) a.degrees, (float) a.x, (float) a.y, (float) a.z);
        }
        double k = ModConfig.itemAnim.cameraMotion;
        if (MOTION[12] != 0f || MOTION[13] != 0f || MOTION[14] != 0f) {
            GlStateManager.translate(-MOTION[12] * k, -MOTION[13] * k, -MOTION[14] * k);
        }
    }

    private ItemAnimHandler() {
    }
}
