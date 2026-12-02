package ru.despitechernobyl.mc.crafting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.crafting.CraftJob;
import ru.despitechernobyl.core.crafting.Crafting;
import ru.despitechernobyl.core.crafting.Recipe;
import ru.despitechernobyl.core.crafting.RecipeBook;
import ru.despitechernobyl.core.crafting.RecipeCatalog;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.crafting.Upgrade;
import ru.despitechernobyl.core.upgrade.UpgradeRules;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.init.ModBlocks;
import ru.despitechernobyl.mc.inventory.ItemCondition;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketWorkbenchState;

/**
 * Крафт на сервере: принимает запросы окна верстака, держит идущий крафт каждого игрока и выдаёт результат.
 * Компоненты списываются в начале; крафт отменяется (компоненты возвращаются), если игрок отошёл от верстака, умер, вышел или отменил.
 * Все проверки здесь, на сервере: окно только просит и показывает, что ему прислали.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class CraftingService {

    /** Ответы окну (код в пакете состояния). */
    public static final int NOTICE_NONE = 0;
    public static final int NOTICE_MISSING = 1;
    public static final int NOTICE_UNKNOWN = 2;
    public static final int NOTICE_FAR = 3;
    public static final int NOTICE_BUSY = 4;
    public static final int NOTICE_DROPPED = 5;
    public static final int NOTICE_LEARNED = 6;
    public static final int NOTICE_CANCELLED = 7;
    /** Эти два клиент превращает в звук и в «готово» на полоске; сообщения в окне не показываются. */
    public static final int NOTICE_STARTED = 8;
    public static final int NOTICE_DONE = 9;
    public static final int NOTICE_NO_KIT = 10; // для предмета нет подходящего ремнабора
    public static final int NOTICE_NO_TARGET = 11; // предмета, который хотели чинить, уже нет на месте или его нельзя чинить
    public static final int NOTICE_FULL = 12; // предмет целый, чинить нечего
    public static final int NOTICE_REPAIR_STARTED = 13;
    public static final int NOTICE_REPAIR_DONE = 14;
    public static final int NOTICE_NO_MATERIALS = 15; // не хватает набора улучшения, материалов или предмета-модификации
    public static final int NOTICE_NEEDS_REPAIR = 16; // предмет не целый: сначала починить
    public static final int NOTICE_MAX_GRADE = 17; // уже максимальная ступень
    public static final int NOTICE_NO_SLOT = 18; // все слоты модификаций заняты
    public static final int NOTICE_DUPLICATE = 19; // такая модификация (или из той же группы) уже стоит
    public static final int NOTICE_NOT_ALLOWED = 20; // модификация не подходит классу костюма
    public static final int NOTICE_UPGRADE_STARTED = 21;
    public static final int NOTICE_UPGRADE_OK = 22;
    public static final int NOTICE_UPGRADE_FAIL = 23; // попытка сорвалась: ступень упала, набор и материалы пропали
    public static final int NOTICE_MOD_DONE = 24;

    /** Виды идущей работы в пакете состояния. */
    public static final int JOB_NONE = 0;
    public static final int JOB_CRAFT = 1;
    public static final int JOB_REPAIR = 2;
    public static final int JOB_UPGRADE = 3;
    public static final int JOB_MOD = 4;

    /** Дальше этого от верстака крафт отменяется (в блоках). */
    private static final double MAX_DISTANCE = 8.0;
    /** Дальше этого окно не может запросить крафт у верстака. */
    private static final double MAX_START_DISTANCE = 6.5;

    /** Идущая работа игрока: крафт рецепта или ремонт предмета (одно за раз). */
    private static final class Session {
        final Recipe recipe; // null при ремонте
        final CraftJob job; // null при ремонте
        final Repair.Ticket repair; // null при крафте
        final Upgrade.Ticket upgrade; // ступень или модификация, иначе null
        final BlockPos station; // null: крафт без верстака

        Session(Recipe recipe, BlockPos station) {
            this.recipe = recipe;
            this.job = new CraftJob(recipe);
            this.repair = null;
            this.upgrade = null;
            this.station = station;
        }

        Session(Repair.Ticket repair, BlockPos station) {
            this.recipe = null;
            this.job = null;
            this.repair = repair;
            this.upgrade = null;
            this.station = station;
        }

        Session(Upgrade.Ticket upgrade, BlockPos station) {
            this.recipe = null;
            this.job = null;
            this.repair = null;
            this.upgrade = upgrade;
            this.station = station;
        }

        boolean advance(double seconds) {
            return repair != null ? repair.advance(seconds) : upgrade != null ? upgrade.advance(seconds) : job.advance(seconds);
        }

        double progress() {
            return repair != null ? repair.progress() : upgrade != null ? upgrade.progress() : job.progress();
        }

        int kind() {
            return repair != null ? JOB_REPAIR : upgrade != null ? (upgrade.getKind() == Upgrade.Kind.MOD ? JOB_MOD : JOB_UPGRADE) : JOB_CRAFT;
        }

        String id() {
            return repair != null ? repair.getGear().getId() : upgrade != null ? upgrade.getGear().getId() : recipe.getId();
        }

        float seconds() {
            return repair != null ? (float) repair.getSeconds() : upgrade != null ? (float) upgrade.getSeconds() : (float) recipe.getSeconds();
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private CraftingService() {
    }

    private static RecipeCatalog catalog() {
        return ModRecipeCatalog.get();
    }

    public static boolean isCrafting(EntityPlayerMP player) {
        return SESSIONS.containsKey(player.getUniqueID());
    }

    /** Окно просит актуальное состояние (знания игрока и идущий крафт). */
    public static void refresh(EntityPlayerMP player) {
        sendState(player, NOTICE_NONE);
    }

    /** Начать крафт. {@code station}: блок верстака, у которого стоит игрок, или null для простого рецепта без верстака. */
    public static void start(EntityPlayerMP player, String recipeId, BlockPos station) {
        if (SESSIONS.containsKey(player.getUniqueID())) {
            sendState(player, NOTICE_BUSY);
            return;
        }
        Recipe recipe = catalog().get(recipeId);
        RecipeBook book = PlayerRecipes.of(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (recipe == null || book == null || inv == null || !book.knows(recipe)) {
            sendState(player, NOTICE_UNKNOWN);
            return;
        }
        if (station != null) {
            if (!nearWorkbench(player, station, MAX_START_DISTANCE)) {
                sendState(player, NOTICE_FAR);
                return;
            }
        } else if (!recipe.isSimple()) {
            sendState(player, NOTICE_FAR); // рецепт требует верстака
            return;
        }
        if (!Crafting.takeIngredients(inv.getGrid(), recipe)) {
            sendState(player, NOTICE_MISSING);
            return;
        }
        ModNetwork.syncInventory(player);
        Session session = new Session(recipe, station);
        SESSIONS.put(player.getUniqueID(), session);
        if (session.advance(0.0)) { // мгновенный рецепт
            finish(player, session);
            return;
        }
        sendState(player, NOTICE_STARTED);
    }

    /**
     * Начать ремонт предмета ремнабором. {@code target}: "g:x:y" (клетка рюкзака) или "e:СЛОТ:номер" (надетое). Нужен верстак рядом.
     * Предмет и ремнабор забираются на время ремонта и возвращаются по таймеру; отмена возвращает всё как было.
     */
    public static void startRepair(EntityPlayerMP player, String target, BlockPos station) {
        if (SESSIONS.containsKey(player.getUniqueID())) {
            sendState(player, NOTICE_BUSY);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        Repair.Target parsed = parseTarget(target);
        if (inv == null || parsed == null) {
            sendState(player, NOTICE_NO_TARGET);
            return;
        }
        if (station == null || !nearWorkbench(player, station, MAX_START_DISTANCE)) {
            sendState(player, NOTICE_FAR);
            return;
        }
        Repair.Failure[] why = new Repair.Failure[1];
        Repair.Ticket ticket = Repair.begin(inv, parsed, why);
        if (ticket == null) {
            sendState(player, why[0] == Repair.Failure.NO_KIT ? NOTICE_NO_KIT : why[0] == Repair.Failure.FULL ? NOTICE_FULL : NOTICE_NO_TARGET);
            return;
        }
        ModNetwork.syncInventory(player);
        Session session = new Session(ticket, station);
        SESSIONS.put(player.getUniqueID(), session);
        if (session.advance(0.0)) {
            finish(player, session);
            return;
        }
        sendState(player, NOTICE_REPAIR_STARTED);
    }

    /** Начать попытку поднять ступень улучшения брони (цель как у ремонта). Нужен верстак рядом. */
    public static void startUpgrade(EntityPlayerMP player, String target, BlockPos station) {
        startUpgradeJob(player, target, null, station);
    }

    /** Начать установку модификации {@code modId} на броню. Нужен верстак рядом. */
    public static void startMod(EntityPlayerMP player, String target, String modId, BlockPos station) {
        startUpgradeJob(player, target, modId == null ? "" : modId, station);
    }

    private static void startUpgradeJob(EntityPlayerMP player, String target, String modId, BlockPos station) {
        if (SESSIONS.containsKey(player.getUniqueID())) {
            sendState(player, NOTICE_BUSY);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        Repair.Target parsed = parseTarget(target);
        if (inv == null || parsed == null) {
            sendState(player, NOTICE_NO_TARGET);
            return;
        }
        if (station == null || !nearWorkbench(player, station, MAX_START_DISTANCE)) {
            sendState(player, NOTICE_FAR);
            return;
        }
        UpgradeRules rules = UpgradeRules.current();
        Upgrade.Failure[] why = new Upgrade.Failure[1];
        Upgrade.Ticket ticket = modId == null ? Upgrade.beginGrade(inv, parsed, ModItemCatalog.get(), rules, why)
                : Upgrade.beginMod(inv, parsed, modId, ModItemCatalog.get(), rules, why);
        if (ticket == null) {
            sendState(player, noticeFor(why[0]));
            return;
        }
        ModNetwork.syncInventory(player);
        SESSIONS.put(player.getUniqueID(), new Session(ticket, station));
        sendState(player, NOTICE_UPGRADE_STARTED);
    }

    private static int noticeFor(Upgrade.Failure failure) {
        switch (failure) {
            case NEEDS_REPAIR:
                return NOTICE_NEEDS_REPAIR;
            case MAX_GRADE:
                return NOTICE_MAX_GRADE;
            case NO_MATERIALS:
                return NOTICE_NO_MATERIALS;
            case NO_SLOT:
                return NOTICE_NO_SLOT;
            case DUPLICATE:
                return NOTICE_DUPLICATE;
            case NOT_ALLOWED:
                return NOTICE_NOT_ALLOWED;
            default:
                return NOTICE_NO_TARGET;
        }
    }

    private static Repair.Target parseTarget(String text) {
        try {
            String[] p = text.split(":");
            if (p.length == 3 && p[0].equals("g")) {
                return Repair.Target.grid(Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            }
            if (p.length == 3 && p[0].equals("e")) {
                return Repair.Target.equipped(SlotKind.valueOf(p[1]), Integer.parseInt(p[2]));
            }
        } catch (RuntimeException e) {
            // мусор от клиента: ниже вернём null
        }
        return null;
    }

    /** Отменить идущий крафт: компоненты возвращаются. */
    public static void cancel(EntityPlayerMP player, int notice) {
        Session session = SESSIONS.remove(player.getUniqueID());
        if (session == null) {
            sendState(player, notice);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (session.upgrade != null) {
            if (inv != null) {
                dropLeftovers(player, Upgrade.cancel(inv, session.upgrade, ModItemCatalog.get()));
                ModNetwork.syncInventory(player);
            }
            sendState(player, notice);
            return;
        }
        if (session.repair != null) {
            if (inv != null) {
                dropLeftovers(player, Repair.cancel(inv, session.repair));
                ModNetwork.syncInventory(player);
            }
            sendState(player, notice);
            return;
        }
        if (inv != null) {
            // возвращаем компоненты: что не влезло, выбросится рядом
            for (ru.despitechernobyl.core.crafting.Ingredient in : session.recipe.getIngredients()) {
                int left = inv.getGrid().add(ModItemCatalog.get().get(in.getItemId()), in.getCount());
                dropStack(player, in.getItemId(), left);
            }
            ModNetwork.syncInventory(player);
        }
        sendState(player, notice);
    }

    /** Изучить чертёж: расходуется один предмет-чертёж из рюкзака, рецепт навсегда в книге игрока. */
    public static void learn(EntityPlayerMP player, String recipeId) {
        Recipe recipe = catalog().get(recipeId);
        RecipeBook book = PlayerRecipes.of(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (recipe == null || book == null || inv == null || recipe.isStarter() || book.knows(recipe)) {
            sendState(player, NOTICE_UNKNOWN);
            return;
        }
        if (!inv.consumeOne(recipe.getBlueprint())) {
            sendState(player, NOTICE_MISSING);
            return;
        }
        book.learn(recipe.getId());
        ModNetwork.syncInventory(player);
        sendState(player, NOTICE_LEARNED);
    }

    private static boolean nearWorkbench(EntityPlayerMP player, BlockPos pos, double distance) {
        World world = player.world;
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        net.minecraft.block.Block block = world.getBlockState(pos).getBlock();
        if (block != ModBlocks.WORKBENCH && block != ModBlocks.WORKBENCH_PART) {
            return false;
        }
        return player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= distance * distance;
    }

    private static void finish(EntityPlayerMP player, Session session) {
        SESSIONS.remove(player.getUniqueID());
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (session.upgrade != null) {
            int result = NOTICE_UPGRADE_OK;
            if (inv != null) {
                Upgrade.Result done = Upgrade.finish(inv, session.upgrade, player.getRNG());
                result = done.getKind() == Upgrade.Kind.MOD ? NOTICE_MOD_DONE : done.isSuccess() ? NOTICE_UPGRADE_OK : NOTICE_UPGRADE_FAIL;
                dropLeftovers(player, done.getLeftovers());
                ModNetwork.syncInventory(player);
            }
            sendState(player, result);
            return;
        }
        if (session.repair != null) {
            int result = NOTICE_REPAIR_DONE;
            if (inv != null) {
                java.util.List<Repair.Leftover> left = Repair.finish(inv, session.repair);
                if (!left.isEmpty()) {
                    dropLeftovers(player, left);
                    result = NOTICE_DROPPED;
                }
                ModNetwork.syncInventory(player);
            }
            sendState(player, result);
            return;
        }
        int notice = NOTICE_DONE;
        if (inv != null) {
            int left = Crafting.deliver(inv.getGrid(), session.recipe, ModItemCatalog.get());
            if (left > 0) {
                dropStack(player, session.recipe.getResult().getItemId(), left);
                notice = NOTICE_DROPPED;
            }
            ModNetwork.syncInventory(player);
            ru.despitechernobyl.mc.quest.QuestService.onItemCrafted(
                    player,
                    session.recipe.getResult().getItemId(),
                    session.recipe.getResult().getCount()
            );
        }
        sendState(player, notice);
    }

    /** Выбрасывает у ног игрока то, что не поместилось при возврате предмета после ремонта. */
    private static void dropLeftovers(EntityPlayerMP player, java.util.List<Repair.Leftover> left) {
        for (Repair.Leftover l : left) {
            Item item = Item.REGISTRY.getObject(new ResourceLocation(l.getSpec().getId()));
            if (item == null) {
                continue;
            }
            EntityItem drop = player.dropItem(ItemCondition.writeState(new ItemStack(item, 1), l.getState()), false);
            if (drop != null) {
                drop.setPickupDelay(20);
            }
        }
    }

    /** Выбрасывает предмет у ног игрока (когда в рюкзаке нет места). */
    private static void dropStack(EntityPlayerMP player, String itemId, int count) {
        if (count < 1) {
            return;
        }
        Item item = Item.REGISTRY.getObject(new ResourceLocation(itemId));
        if (item == null) {
            return;
        }
        ItemStack stack = new ItemStack(item, count);
        EntityItem drop = player.dropItem(stack, false);
        if (drop != null) {
            drop.setPickupDelay(20);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null) {
            return;
        }
        if (player.isDead || player.getHealth() <= 0.0F) {
            cancel(player, NOTICE_CANCELLED);
            return;
        }
        if (session.station != null && !nearWorkbench(player, session.station, MAX_DISTANCE)) {
            cancel(player, NOTICE_FAR);
            return;
        }
        if (session.advance(1.0 / 20.0)) {
            finish(player, session);
        } else if (player.ticksExisted % 4 == 0) {
            sendState(player, NOTICE_NONE);
        }
    }

    /** Игрок вышел из игры во время крафта: возвращаем компоненты, чтобы они не пропали. */
    @SubscribeEvent
    public static void onLogout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP && SESSIONS.containsKey(event.player.getUniqueID())) {
            cancel((EntityPlayerMP) event.player, NOTICE_CANCELLED);
        }
    }

    /** Рецепты не пропадают после смерти. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        PlayerRecipes from = PlayerRecipes.holder(event.getOriginal());
        PlayerRecipes to = PlayerRecipes.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setBook(new RecipeBook(from.getBook().learnedIds()));
        }
    }

    @SubscribeEvent
    public static void attach(net.minecraftforge.event.AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(new ResourceLocation(Reference.MOD_ID, "player_recipes"), new PlayerRecipes());
        }
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            sendState(((EntityPlayerMP) event.player), NOTICE_NONE);
        }
    }

    private static void sendState(EntityPlayerMP player, int notice) {
        RecipeBook book = PlayerRecipes.of(player);
        Session session = SESSIONS.get(player.getUniqueID());
        int kind = session == null ? JOB_NONE : session.kind();
        String jobId = session == null ? "" : session.id();
        float seconds = session == null ? 0.0F : session.seconds();
        ModNetwork.CHANNEL.sendTo(new PacketWorkbenchState(book == null ? new java.util.ArrayList<String>() : new java.util.ArrayList<>(book.learnedIds()),
                kind, jobId, seconds, session == null ? 0.0F : (float) session.progress(), notice), player);
    }
}
