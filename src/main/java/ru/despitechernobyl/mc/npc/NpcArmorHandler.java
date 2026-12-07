package ru.despitechernobyl.mc.npc;

import java.util.Iterator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;
import ru.despitechernobyl.core.npc.NpcArmorProfile;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/**
 * Серверный обработчик глубокой очистки Custom NPCs и привязки NPC к нашей системе брони и здоровья:
 * - блокирует спавн всех вырезанных фэнтезийных сущностей Custom NPCs (эльфы, гномы, орки, драконы, пони и т.п.);
 * - санитизирует обычных NPC при входе в мир (только человеческие модели, без старых ролей/работ Custom NPCs);
 * - пересчитывает урон по NPC через {@link NpcArmorProfile} и {@code ArmorStats} (броня NPC НЕ изнашивается);
 * - гарантирует, что при смерти NPC броня НЕ выпадает игрокам.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class NpcArmorHandler {

    private NpcArmorHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoinWorld(EntityJoinWorldEvent event) {
        Entity entity = event.getEntity();
        if (entity == null || event.getWorld() == null) {
            return;
        }
        ResourceLocation key = EntityList.getKey(entity);
        if (key != null && CustomNpcCleanupRules.isForbiddenEntity(key.toString())) {
            event.setCanceled(true);
            if (!event.getWorld().isRemote) {
                entity.setDead();
            }
            return;
        }
        if (!event.getWorld().isRemote && NpcTradeService.isCustomNpcEntity(entity)) {
            CustomNpcReflect.sanitizeNpc(entity);
            NpcTraderWorldData.Entry entry = NpcTraderWorldData.get(event.getWorld()).getEntry(entity.getUniqueID());
            if (entry != null && entry.getArmorProfile() != null) {
                CustomNpcReflect.applyHealthAndArmorMeta(entity, entry.getArmorProfile());
            }
        }
    }

    /** Применяет защиту брони NPC (без износа) и бессмертие из {@link NpcArmorProfile}. */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onNpcHurt(LivingHurtEvent event) {
        EntityLivingBase target = event.getEntityLiving();
        if (target == null || target.world.isRemote || event.isCanceled() || !NpcTradeService.isCustomNpcEntity(target)) {
            return;
        }
        NpcTraderWorldData.Entry entry = NpcTraderWorldData.get(target.world).getEntry(target.getUniqueID());
        if (entry == null || entry.getArmorProfile() == null) {
            return;
        }
        NpcArmorProfile profile = entry.getArmorProfile();
        if (profile.isInvulnerable()) {
            event.setCanceled(true);
            return;
        }
        ItemSpec armorSpec = resolveArmorSpec(profile);
        NpcArmorProfile.DamageKind kind = classifyDamage(event.getSource());
        float reduced = profile.reduceDamage(event.getAmount(), kind, armorSpec);
        if (reduced <= 0.0F) {
            event.setCanceled(true);
        } else {
            event.setAmount(reduced);
        }
    }

    /**
     * Запрещает выпадение брони при смерти NPC (решение автора 2026-12-02:
     * броня NPC не изнашивается и не выпадает при смерти).
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onNpcDrops(LivingDropsEvent event) {
        EntityLivingBase target = event.getEntityLiving();
        if (target == null || target.world.isRemote || !NpcTradeService.isCustomNpcEntity(target)) {
            return;
        }
        Iterator<EntityItem> it = event.getDrops().iterator();
        while (it.hasNext()) {
            EntityItem drop = it.next();
            if (drop == null || drop.getItem().isEmpty()) {
                continue;
            }
            ItemStack stack = drop.getItem();
            ResourceLocation id = stack.getItem().getRegistryName();
            if (id == null) {
                continue;
            }
            ItemSpec spec = ModItemCatalog.get().get(id.toString());
            if (spec.getSlotKind() == SlotKind.ARMOR) {
                it.remove();
            }
        }
    }

    /** Отмечает мёртвых NPC с режимом возрождения «После выброса». */
    @SubscribeEvent
    public static void onNpcDeath(LivingDeathEvent event) {
        EntityLivingBase target = event.getEntityLiving();
        if (target == null || target.world.isRemote || !NpcTradeService.isCustomNpcEntity(target)) {
            return;
        }
        NpcTraderWorldData data = NpcTraderWorldData.get(target.world);
        NpcTraderWorldData.Entry entry = data.getEntry(target.getUniqueID());
        if (entry != null && entry.getArmorProfile() != null
                && entry.getArmorProfile().getRespawnMode() == NpcArmorProfile.RESPAWN_AFTER_EMISSION) {
            data.markWaitingEmissionRespawn(target.getUniqueID(), true);
        }
    }

    /** Синхронизирует правила видимости NPC при входе игрока на сервер. */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            NpcStudioService.syncVisibilityToPlayer((EntityPlayerMP) event.player);
        }
    }

    /** Для будущих пуль/аномалий: позволяет явно применить защиту брони NPC к урону заданного вида. */
    public static float reduceNpcDamage(EntityLivingBase npc, float amount, NpcArmorProfile.DamageKind kind) {
        if (npc == null || npc.world == null || npc.world.isRemote || amount <= 0.0F) {
            return amount;
        }
        NpcTraderWorldData.Entry entry = NpcTraderWorldData.get(npc.world).getEntry(npc.getUniqueID());
        if (entry == null || entry.getArmorProfile() == null) {
            return amount;
        }
        NpcArmorProfile profile = entry.getArmorProfile();
        return profile.reduceDamage(amount, kind, resolveArmorSpec(profile));
    }

    private static ItemSpec resolveArmorSpec(NpcArmorProfile profile) {
        String id = profile.getArmorItemId();
        if (id == null || id.isEmpty() || !ModItemCatalog.get().contains(id)) {
            return null;
        }
        return ModItemCatalog.get().get(id);
    }

    static NpcArmorProfile.DamageKind classifyDamage(DamageSource source) {
        if (source == null) {
            return NpcArmorProfile.DamageKind.GENERIC;
        }
        String type = source.getDamageType() == null ? "" : source.getDamageType().toLowerCase();
        if (source.isProjectile() || type.contains("bullet") || type.contains("arrow") || type.contains("shot")) {
            return NpcArmorProfile.DamageKind.BULLET;
        }
        if (type.contains("rad")) {
            return NpcArmorProfile.DamageKind.RADIATION;
        }
        if (type.contains("chem") || type.contains("tox") || type.contains("acid") || type.contains("kissel")) {
            return NpcArmorProfile.DamageKind.CHEMICAL;
        }
        if (type.contains("psi")) {
            return NpcArmorProfile.DamageKind.PSIONIC;
        }
        if (source.isFireDamage() || type.contains("therm") || type.contains("fry") || type.contains("steam")) {
            return NpcArmorProfile.DamageKind.THERMAL;
        }
        if (type.contains("lightning") || type.contains("electr") || type.contains("plasma")) {
            return NpcArmorProfile.DamageKind.ELECTRIC;
        }
        if (!source.isExplosion() && !source.isMagicDamage()
                && (source.getTrueSource() instanceof EntityLiving || "mob".equals(type) || "player".equals(type))) {
            return NpcArmorProfile.DamageKind.MELEE_RUPTURE;
        }
        return NpcArmorProfile.DamageKind.GENERIC;
    }
}
