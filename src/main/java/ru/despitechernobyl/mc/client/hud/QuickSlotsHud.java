package ru.despitechernobyl.mc.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.ScreenshotEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuickUse;

/**
 * Панель быстрого доступа (5 октагонов 56x56 в левом нижнем углу) по макету art/ui/new_dostup.png + new_VIEW.png.
 * <p>Изначально все 5 слотов пусты — игрок сам назначает туда предметы в инвентаре.
 * По умолчанию привязаны клавиши F1..F5; ванильные функции F1 (скрыть HUD), F2 (скриншот),
 * F3 (отладка / FPS) и F5 (вид от 3-го лица) срабатывают с зажатым Alt (например, Alt+F3 для FPS).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class QuickSlotsHud {

    public static final int SLOT_SIZE = 56;
    public static final int SLOT_GAP = 8;
    public static final int UVED_GAP = 20;

    private static final KeyBinding[] KEYS = {
            new KeyBinding("key.despitechernobyl.quick_slot_1", KeyConflictContext.IN_GAME, Keyboard.KEY_F1, "key.categories.despitechernobyl"),
            new KeyBinding("key.despitechernobyl.quick_slot_2", KeyConflictContext.IN_GAME, Keyboard.KEY_F2, "key.categories.despitechernobyl"),
            new KeyBinding("key.despitechernobyl.quick_slot_3", KeyConflictContext.IN_GAME, Keyboard.KEY_F3, "key.categories.despitechernobyl"),
            new KeyBinding("key.despitechernobyl.quick_slot_4", KeyConflictContext.IN_GAME, Keyboard.KEY_F4, "key.categories.despitechernobyl"),
            new KeyBinding("key.despitechernobyl.quick_slot_5", KeyConflictContext.IN_GAME, Keyboard.KEY_F5, "key.categories.despitechernobyl")
    };

    private static final String[] DEMO_IDS = {
            "despitechernobyl:medkit",
            "despitechernobyl:bandage",
            "despitechernobyl:anti_rad",
            "despitechernobyl:psi_blocker",
            "despitechernobyl:canned_food"
    };
    private static final int[] DEMO_COUNTS = {2, 4, 1, 3, 2};

    // Защита ванильных F3 (FPS) и F5 (камера): чистые F3/F5 работают как быстрые слоты, с Alt — как ваниль
    private static boolean savedShowDebugInfo = false;
    private static boolean f3HeldWithAlt = false;
    private static boolean f3SuppressPending = false;
    private static int savedThirdPersonView = 0;
    private static boolean f5SuppressThisTick = false;

    private QuickSlotsHud() {
    }

    public static void init() {
        for (KeyBinding key : KEYS) {
            ClientRegistry.registerKeyBinding(key);
        }
    }

    public static boolean isKeyBound(int lwjglKeyCode) {
        if (!ModConfig.ui.showQuickSlots || lwjglKeyCode == 0) {
            return false;
        }
        for (KeyBinding k : KEYS) {
            if (k.getKeyCode() == lwjglKeyCode) {
                return true;
            }
        }
        return false;
    }

    public static String slotKeyLabel(int index) {
        if (index < 0 || index >= KEYS.length) {
            return "-";
        }
        return shortKeyName(KEYS[index]);
    }

    /** Нижняя Y-граница стека уведомлений в дизайн-единицах кадра (ровно 956 на 1080p при scale=1). */
    public static double notificationsBottomY(HudLayout.Frame hud) {
        double barH = ModConfig.ui.showQuickSlots ? (SLOT_SIZE + UVED_GAP) : 0.0;
        return hud.bottomY() - barH;
    }

    private static boolean isAltDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
    }

    private static boolean isFunctionKey(int code) {
        return code == Keyboard.KEY_F1 || code == Keyboard.KEY_F2 || code == Keyboard.KEY_F3
                || code == Keyboard.KEY_F4 || code == Keyboard.KEY_F5;
    }

    /** Блокируем ванильный скриншот по чистому F2, но пропускаем Alt+F2. */
    @SubscribeEvent
    public static void onScreenshot(ScreenshotEvent event) {
        if (isKeyBound(Keyboard.KEY_F2) && !isAltDown()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || !ModConfig.ui.showQuickSlots) {
            return;
        }
        int key = Keyboard.getEventKey();
        boolean down = Keyboard.getEventKeyState();
        boolean repeat = Keyboard.isRepeatEvent();
        boolean alt = isAltDown();

        // F3 в Minecraft переключает showDebugInfo при отпускании: запоминаем, был ли Alt при нажатии
        if (key == Keyboard.KEY_F3 && isKeyBound(Keyboard.KEY_F3)) {
            if (down && !repeat) {
                f3HeldWithAlt = alt;
                f3SuppressPending = !alt;
            } else if (!down && f3SuppressPending) {
                mc.gameSettings.showDebugInfo = savedShowDebugInfo;
                f3SuppressPending = false;
            }
        }

        // F5 переключает вид от 3-го лица: если без Alt — откатываем камеру обратно
        if (key == Keyboard.KEY_F5 && down && !repeat && isKeyBound(Keyboard.KEY_F5) && !alt) {
            mc.gameSettings.thirdPersonView = savedThirdPersonView;
            f5SuppressThisTick = true;
        }

        if (mc.currentScreen != null || !down || repeat) {
            return;
        }

        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].getKeyCode() != key) {
                continue;
            }
            // Если клавиша F1..F5 и зажат Alt — это ванильная команда (Alt+F1, Alt+F2, Alt+F3, Alt+F5)
            if (isFunctionKey(key) && alt) {
                continue;
            }
            triggerSlot(i);
            break;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            if (!f3SuppressPending) {
                savedShowDebugInfo = mc.gameSettings.showDebugInfo;
            }
            savedThirdPersonView = mc.gameSettings.thirdPersonView;
            f5SuppressThisTick = false;
            return;
        }
        if (f5SuppressThisTick) {
            mc.gameSettings.thirdPersonView = savedThirdPersonView;
            f5SuppressThisTick = false;
        }
        // Сбрасываем буфер нажатий KeyBinding, чтобы не накапливались
        for (KeyBinding kb : KEYS) {
            while (kb.isPressed()) {
                // обработано в onKeyInput
            }
        }
    }

    private static void triggerSlot(int slotIndex) {
        PlayerInventory inv = ClientInventoryState.get();
        String itemId = inv.getQuickSlot(slotIndex);
        if (itemId == null || itemId.isEmpty()) {
            return;
        }
        if (inv.countInGrid(itemId) <= 0) {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new PacketQuickUse(PacketQuickUse.MODE_ITEM, itemId));
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.player.isSpectator()
                || !ModConfig.ui.showQuickSlots || HudVisibility.isHidden()) {
            return;
        }

        HudLayout.Frame hud = HudScreen.begin(mc);
        GlStateManager.translate((float) hud.leftX(), (float) (hud.bottomY() - SLOT_SIZE), 0.0F);

        PlayerInventory inv = ClientInventoryState.get();
        UiFont regular = UiFont.regular();
        boolean preview = HudPreviewState.isActive();

        for (int i = 0; i < KEYS.length; i++) {
            float sx = i * (SLOT_SIZE + SLOT_GAP);
            String itemId = preview ? DEMO_IDS[i] : inv.getQuickSlot(i);
            boolean assigned = itemId != null && !itemId.isEmpty();
            int count = preview ? DEMO_COUNTS[i] : (assigned ? inv.countInGrid(itemId) : 0);
            boolean active = assigned && count > 0;

            HudV3Draw.drawTileFrame(sx, 0.0F, SLOT_SIZE, active ? 1.0 : 0.78);

            // Подпись клавиши в левом верхнем углу (F1..F5)
            String keyLabel = shortKeyName(KEYS[i]);
            regular.draw(keyLabel, sx + 6.0F, 5.0F, 9.0F, active ? 0xFFA4A4A4 : 0xFF6E6E6E, 0.2F);

            // Без заглушек: если слот пустой (не назначен игроком), рисуется только пустой октагон с F1..F5
            if (assigned) {
                drawAssignedItemIcon(mc, itemId, sx + 10.0F, 10.0F, 36.0F, active);
                UiFont bold = UiFont.bold();
                String cnt = String.valueOf(count);
                float cw = bold.width(cnt, 10.5F, 0.0F);
                float cx = sx + SLOT_SIZE - 5.5F - cw;
                float cy = SLOT_SIZE - 15.0F;
                bold.draw(cnt, cx + 0.8F, cy + 0.8F, 10.5F, 0xCC000000, 0.0F);
                bold.draw(cnt, cx, cy, 10.5F, active ? HudV3Draw.C_TEXT : HudV3Draw.C_DIM, 0.0F);
            }
        }

        HudScreen.end();
    }

    private static final java.util.Map<String, ResourceLocation> ITEM_ICON_CACHE = new java.util.HashMap<>();

    private static ResourceLocation guiItemIcon(Minecraft mc, String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return null;
        }
        if (ITEM_ICON_CACHE.containsKey(itemId)) {
            return ITEM_ICON_CACHE.get(itemId);
        }
        ResourceLocation itemLoc = new ResourceLocation(itemId);
        ResourceLocation tex = new ResourceLocation(itemLoc.getResourceDomain(), "textures/gui/icons/" + itemLoc.getResourcePath() + ".png");
        ResourceLocation found = null;
        try {
            mc.getResourceManager().getResource(tex).close();
            found = tex;
        } catch (java.io.IOException e) {
            // нет PNG в textures/gui/icons/ — используем RenderItem ниже
        }
        ITEM_ICON_CACHE.put(itemId, found);
        return found;
    }

    /**
     * Рисует настоящую иконку назначенного предмета: сначала чистый PNG с прозрачностью из textures/gui/icons/
     * (без тёмного квадрата подложки, точно как в инвентаре), иначе модель предмета Minecraft.
     */
    public static void drawAssignedItemIcon(Minecraft mc, String itemId, float x, float y, float size, boolean active) {
        ResourceLocation png = guiItemIcon(mc, itemId);
        if (png != null) {
            HudV3Draw.drawIcon(png, x, y, size, size, active ? 0xFFFFFFFF : 0x59FFFFFF);
            return;
        }
        Item item = itemId != null ? Item.REGISTRY.getObject(new ResourceLocation(itemId)) : null;
        if (item != null) {
            ItemStack stack = new ItemStack(item, 1);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, 0.0F);
            float s = size / 16.0F;
            GlStateManager.scale(s, s, 1.0F);
            if (!active) {
                GlStateManager.color(1.0F, 1.0F, 1.0F, 0.35F);
            }
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.popMatrix();
            return;
        }
        ResourceLocation hudIcon = hudIconFor(itemId);
        if (hudIcon != null) {
            boolean preserveColor = hudIcon == HudV3Draw.ICON_SLOT_MEDKIT;
            int col = active
                    ? (preserveColor ? 0xFFFFFFFF : 0xFFEAEAEA)
                    : (preserveColor ? 0x59FFFFFF : 0x59EAEAEA);
            HudV3Draw.drawIcon(hudIcon, x, y, size, size, col);
        }
    }

    private static ResourceLocation hudIconFor(String itemId) {
        if (itemId == null) {
            return null;
        }
        if (itemId.contains("medkit")) {
            return HudV3Draw.ICON_SLOT_MEDKIT;
        }
        if (itemId.contains("bandage")) {
            return HudV3Draw.ICON_SLOT_BANDAGE;
        }
        if (itemId.contains("anti_rad") || itemId.contains("antirad")) {
            return HudV3Draw.ICON_SLOT_ANTIRAD;
        }
        if (itemId.contains("psi_blocker") || itemId.contains("antidote") || itemId.contains("cooling_gel") || itemId.contains("stim")) {
            return HudV3Draw.ICON_SLOT_STIM;
        }
        if (itemId.contains("food") || itemId.contains("bread") || itemId.contains("canned") || itemId.contains("ration")) {
            return HudV3Draw.ICON_SLOT_FOOD;
        }
        return null;
    }

    private static String shortKeyName(KeyBinding key) {
        int code = key.getKeyCode();
        if (code == 0) {
            return "-";
        }
        String raw = GameSettings.getKeyDisplayString(code);
        return raw.length() > 3 ? raw.substring(0, 3) : raw;
    }
}
