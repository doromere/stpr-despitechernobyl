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

    /** Скрыты ли окна интерфейса (нажали F1). Окна мода проверяют это вместо ванильного hideGUI. */
    public static boolean isHidden() {
        return TOGGLE.isHudHidden();
    }

    /** Скрыта ли рука с оружием (F1, потом клавиша «Скрыть руку»). */
    public static boolean isHandHidden() {
        return TOGGLE.isHandHidden();
    }

    /** Нажатие F1. Вынесено в метод, чтобы его можно было проверить без клавиатуры. */
    public static void pressHudKey() {
        TOGGLE.pressHudKey();
    }

    public static void pressHandKey() {
        TOGGLE.pressHandKey();
    }

    // ---------------------------------------------------------------- клавиши

    /** F1 ловим сами: ванильное нажатие тоже сработает, но мы сбросим его следом (см. {@link #onClientTick}). */
    @SubscribeEvent
    public static void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null && Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent() && Keyboard.getEventKey() == Keyboard.KEY_F1) {
            TOGGLE.pressHudKey();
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
        if (!TOGGLE.isHudHidden()) {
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
        if (TOGGLE.isHudHidden()) {
            event.setCanceled(true);
        }
    }

    /** Чёрная рамка на блоке, на который смотрит игрок. */
    @SubscribeEvent
    public static void onBlockOutline(DrawBlockHighlightEvent event) {
        if (TOGGLE.isHudHidden()) {
            event.setCanceled(true);
        }
    }

    /**
     * Рука и всё, что мод рисует вместо неё (ПДА, оружие). Обработчик идёт первым и отменяет событие: остальные обработчики отменённое не получают.
     * Анимация ПДА при скрытой руке стоит на месте и продолжится, когда руку вернут.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (TOGGLE.isHandHidden()) {
            event.setCanceled(true);
        }
    }
}
