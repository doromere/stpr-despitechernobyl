package ru.despitechernobyl.mc.client.weapon;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.weapon.AttachmentSet;
import ru.despitechernobyl.core.weapon.BreathCycle;
import ru.despitechernobyl.core.weapon.WeaponAnimator;
import ru.despitechernobyl.core.weapon.WeaponModelData;
import ru.despitechernobyl.core.weapon.WeaponSpec;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.pda.PdaHandler;
import ru.despitechernobyl.mc.weapon.WeaponCatalog;

/**
 * Оружие в руках от первого лица: клавиша 2 достаёт основное оружие из слота экипировки, левая кнопка мыши стреляет,
 * R перезаряжает, Y осматривает. Пока это показ и анимации (патроны считаются только на клиенте, урона и звука нет:
 * стрельба вместе с сервером будет следующим шагом, docs/38-weapon-animation-hk416.md).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class WeaponHandler {

    public static final KeyBinding DRAW = new KeyBinding("key.despitechernobyl.weapon_primary", KeyConflictContext.IN_GAME,
            Keyboard.KEY_2, "key.categories.despitechernobyl");
    public static final KeyBinding RELOAD = new KeyBinding("key.despitechernobyl.weapon_reload", KeyConflictContext.IN_GAME,
            Keyboard.KEY_R, "key.categories.despitechernobyl");
    public static final KeyBinding INSPECT = new KeyBinding("key.despitechernobyl.weapon_inspect", KeyConflictContext.IN_GAME,
            Keyboard.KEY_Y, "key.categories.despitechernobyl");

    /** Фоновая яркость сцены оружия (как у теста оружия). */
    private static final double AMBIENT = 0.8;

    /** Одно оружие со своим состоянием: обвесы, патроны, анимация. Живёт, пока клиент запущен. */
    public static final class Instance {
        public final WeaponSpec spec;
        public final WeaponModelData model;
        public final AttachmentSet attachments;
        public final WeaponAnimator animator;

        Instance(WeaponSpec spec, WeaponModelData model) {
            this.spec = spec;
            this.model = model;
            this.attachments = new AttachmentSet(spec.layout);
            int capacity = attachments.magazineCapacity("magazine");
            this.animator = new WeaponAnimator(model.clips, spec.rpm, spec.reloadSeconds, spec.auto, capacity);
        }

        /** Ёмкость магазина могла измениться после смены обвесов. */
        public void syncCapacity() {
            animator.setCapacity(attachments.magazineCapacity("magazine"));
        }
    }

    private static final Map<String, Instance> INSTANCES = new HashMap<>();
    private static Instance drawn;
    /** Достано командой, а не из слота экипировки (тогда предмета в слоте не требуется). */
    private static boolean forced;
    private static boolean virtualTrigger;
    private static boolean hotbarKeyFreed;
    private static double frozenFrame = Double.NaN;
    private static double breathTime;
    private static long lastNanos = -1L;

    public static void init() {
        ClientRegistry.registerKeyBinding(DRAW);
        ClientRegistry.registerKeyBinding(RELOAD);
        ClientRegistry.registerKeyBinding(INSPECT);
    }

    // --- доступ для команды и проверок ---

    /** Состояние оружия по имени (создаётся при первом обращении), или null, если нет настроек или модели. */
    public static Instance instance(String weaponId) {
        Instance inst = INSTANCES.get(weaponId);
        if (inst == null) {
            WeaponSpec spec = WeaponCatalog.byId(weaponId);
            if (spec == null) {
                return null;
            }
            WeaponModelData model = WeaponModelLoader.load(weaponId);
            if (model == null) {
                return null;
            }
            inst = new Instance(spec, model);
            INSTANCES.put(weaponId, inst);
        }
        return inst;
    }

    public static Instance drawn() {
        return drawn;
    }

    /** Достаёт оружие. {@code force}: не требовать предмет в слоте. */
    public static boolean draw(String weaponId, boolean force) {
        Instance inst = instance(weaponId);
        if (inst == null) {
            return false;
        }
        if (drawn != null && drawn != inst) {
            drawn.animator.holster();
        }
        drawn = inst;
        forced = force;
        breathTime = 0;
        return true;
    }

    public static void holster() {
        if (drawn != null) {
            drawn.animator.holster();
        }
        drawn = null;
        forced = false;
        virtualTrigger = false;
    }

    public static void setVirtualTrigger(boolean down) {
        virtualTrigger = down;
    }

    public static void setFrozenFrame(double frame) {
        frozenFrame = frame;
    }

    // --- события ---

    /**
     * Клавиша 2 отдана оружию: ванильная клавиша выбора второй ячейки хотбара на неё же отнимала бы нажатие (две привязки на одну
     * клавишу, срабатывает одна). Хотбар в этом моде не нужен (предметы лежат в сетке, оружие выбирают клавиши 1 и 2),
     * поэтому его вторая клавиша снимается, если игрок её не менял. Так же нужно будет поступить с клавишей 1 вместе с пистолетом.
     */
    private static void freeHotbarKey(Minecraft mc) {
        if (mc.gameSettings == null || mc.gameSettings.keyBindsHotbar.length < 2) {
            return;
        }
        KeyBinding hotbar = mc.gameSettings.keyBindsHotbar[1];
        if (hotbar.getKeyCode() == DRAW.getKeyCode() && hotbar.getKeyCode() == Keyboard.KEY_2) {
            hotbar.setKeyCode(Keyboard.KEY_NONE);
            KeyBinding.resetKeyBindingArrayAndHash();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!hotbarKeyFreed) {
            hotbarKeyFreed = true;
            freeHotbarKey(mc);
        }
        while (DRAW.isPressed()) {
            toggleDraw(mc);
        }
        while (RELOAD.isPressed()) {
            if (drawn != null) {
                drawn.animator.reload();
            }
        }
        while (INSPECT.isPressed()) {
            if (drawn != null) {
                drawn.animator.inspect();
            }
        }
        if (drawn != null) {
            boolean gone = mc.player == null || mc.world == null || !mc.player.isEntityAlive();
            if (!gone && !forced) {
                ItemSpec held = ClientInventoryState.get().getLoadout().get(SlotKind.PRIMARY_WEAPON, 0);
                gone = held == null || !held.getId().equals(drawn.spec.itemId);
            }
            if (!gone && PdaHandler.getPlayback() != null && PdaHandler.getPlayback().isVisible()) {
                gone = true; // достали ПДА: оружие убираем
            }
            if (gone) {
                holster();
            }
        }
    }

    /** Достать оружие из слота основного оружия или убрать (то же, что нажатие клавиши). */
    public static void toggleDraw(Minecraft mc) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        if (drawn != null) {
            holster();
            return;
        }
        ItemSpec held = ClientInventoryState.get().getLoadout().get(SlotKind.PRIMARY_WEAPON, 0);
        WeaponSpec spec = held == null ? null : WeaponCatalog.byItem(held.getId());
        if (spec == null || !draw(spec.id, false)) {
            mc.player.sendStatusMessage(new TextComponentString("Нет оружия в слоте основного оружия"), true);
        }
    }

    /** Пока оружие в руках, левая и правая кнопки мыши не бьют и не ставят блоки (в игре, не в окне). */
    @SubscribeEvent
    public static void onMouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (drawn != null && mc.currentScreen == null && mc.inGameHasFocus && (event.getButton() == 0 || event.getButton() == 1)) {
            event.setCanceled(true);
        }
    }

    /** Каждый кадр: спуск, время анимации. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        Minecraft mc = Minecraft.getMinecraft();
        if (drawn == null || mc.isGamePaused()) {
            return;
        }
        boolean inGame = mc.currentScreen == null && mc.inGameHasFocus;
        drawn.animator.setTrigger(virtualTrigger || (inGame && Mouse.isButtonDown(0)));
        drawn.animator.update(dt);
        breathTime += dt;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (drawn == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        event.setCanceled(true); // ванильную руку не рисуем: вместо неё оружие
        WeaponRenderer.Pose pose = new WeaponRenderer.Pose();
        WeaponAnimator a = drawn.animator;
        if (Double.isNaN(frozenFrame)) {
            pose.main = a.mainFrame();
            pose.bolt = a.boltFrame();
            pose.casing = a.casingFrame();
            pose.breathWeight = a.breathWeight();
        } else {
            pose.main = frozenFrame;
            pose.bolt = frozenFrame;
            pose.casing = frozenFrame;
        }
        pose.breathFrame = BreathCycle.frame(breathTime, Math.max(2, drawn.model.breathFrames), drawn.model.clips.fps);
        WeaponRenderer.render(drawn.model, drawn.attachments, pose, mc, 0.0, AMBIENT);
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        holster();
    }

    private WeaponHandler() {
    }
}
