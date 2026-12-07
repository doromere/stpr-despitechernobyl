package ru.despitechernobyl.mc.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.HudToggle;

/**
 * Скрыть интерфейс для скриншота. F1 прячет только окна: панель здоровья, окна заражений, сообщения, ленту подбора, ванильный интерфейс
 * (хотбар, прицел, чат), подпись над игроками и рамку на блоке. Эффекты (виньетка и шум заражений, красный мир и вспышки выброса, шейдеры,
 * аномалии), небо и рука остаются как есть. Клавиша «Скрыть руку» (по умолчанию Insert) убирает ещё и руку с оружием, пока интерфейс скрыт.
 *
 * <p>Почему не ванильный F1: он ставит {@code gameSettings.hideGUI}, а при нём игра вообще не рассылает событий отрисовки интерфейса, и вместе
 * с окнами пропадают наши эффекты заражений (они рисуются в этом же событии), а также рука. Поэтому мы свою настройку ведём сами, а ванильную
 * в конце каждого тика сбрасываем. Окна проверяют {@link #isHidden()}. Правила переключения: {@link HudToggle}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class HudVisibility {

    public static final KeyBinding HIDE_HAND = new KeyBinding("key.despitechernobyl.hide_hand", KeyConflictContext.IN_GAME, Keyboard.KEY_INSERT,
            "key.categories.despitechernobyl");

    private static final HudToggle TOGGLE = new HudToggle();

    private HudVisibility() {
    }

    /** Вызывается при запуске клиента (ClientProxy.init). */
    public static void init() {
        ClientRegistry.registerKeyBinding(HIDE_HAND);
    }

    /** Скрыты ли окна интерфейса (нажали F1 или открыт диалог с NPC). Окна мода проверяют это вместо ванильного hideGUI. */
    public static boolean isHidden() {
        return TOGGLE.isHudHidden()
                || ru.despitechernobyl.mc.client.npc.NpcDialogCamera.isDialogueOpen()
                || ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isActive();
    }

    /** Скрыта ли рука с оружием (F1 + Insert, открыт диалог с NPC или идёт скриптовая сцена). */
    public static boolean isHandHidden() {
        return TOGGLE.isHandHidden()
                || ru.despitechernobyl.mc.client.npc.NpcDialogCamera.isDialogueOpen()
                || ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isActive();
    }

    /** Нажатие F1. Вынесено в метод, чтобы его можно было проверить без клавиатуры. */
    public static void pressHudKey() {
        TOGGLE.pressHudKey();
    }

    public static void pressHandKey() {
        TOGGLE.pressHandKey();
    }

    // ---------------------------------------------------------------- клавиши

    /**
     * Скрытие HUD: если F1 занят быстрыми слотами, скрытие HUD работает по Alt+F1;
     * если игрок переназначил быстрые слоты с F1 — по обычному F1.
     */
    @SubscribeEvent
    public static void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null && Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent() && Keyboard.getEventKey() == Keyboard.KEY_F1) {
            boolean alt = Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
            if (!QuickSlotsHud.isKeyBound(Keyboard.KEY_F1) || alt) {
                TOGGLE.pressHudKey();
            }
        }
        while (HIDE_HAND.isPressed()) {
            TOGGLE.pressHandKey();
        }
    }

    /** Ванильный F1 в конце тика откатываем: пока hideGUI включён, игра не рисует слой интерфейса вместе с нашими эффектами и скрывает руку. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.gameSettings.hideGUI) {
                mc.gameSettings.hideGUI = false;
            }
        }
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        TOGGLE.reset();
    }

    // ---------------------------------------------------------------- что прячем

    /**
     * Ванильный интерфейс: прячем всё, кроме общего события (в нём рисуются эффекты заражений и выброса) и картинок на весь экран,
     * которые являются эффектами (тыква на голове, портал, виньетка границы мира).
     */
    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (!isHidden()) {
            return;
        }
        switch (event.getType()) {
            case ALL:
            case HELMET:
            case PORTAL:
            case VIGNETTE:
                return;
            default:
                event.setCanceled(true);
        }
    }

    /** Подпись с именем над игроками и мобами (в ванильном F1 она тоже пропадает). */
    @SubscribeEvent
    @SuppressWarnings("rawtypes")
    public static void onNameTag(RenderLivingEvent.Specials.Pre event) {
        if (isHidden()) {
            event.setCanceled(true);
        }
    }

    /** Чёрная рамка на блоке, на который смотрит игрок. */
    @SubscribeEvent
    public static void onBlockOutline(DrawBlockHighlightEvent event) {
        if (isHidden()) {
            event.setCanceled(true);
        }
    }

    /**
     * Рука и всё, что мод рисует вместо неё (ПДА, оружие). Обработчик идёт первым и отменяет событие: остальные обработчики отменённое не получают.
     * Анимация ПДА при скрытой руке стоит на месте и продолжится, когда руку вернут.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (isHandHidden()) {
            event.setCanceled(true);
        }
    }
}
