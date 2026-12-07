package ru.despitechernobyl.mc.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.ArtifactResearch;
import ru.despitechernobyl.core.npc.BuybackOffer;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;
import ru.despitechernobyl.core.npc.MedicServiceSpec;
import ru.despitechernobyl.core.npc.TechnicianRepair;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.mc.quest.QuestService;
import ru.despitechernobyl.core.npc.TraderStockState;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.economy.BalanceSync;
import ru.despitechernobyl.mc.economy.PlayerBalance;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.network.PacketNpcSession;
import ru.despitechernobyl.mc.psi.PlayerPsi;
import ru.despitechernobyl.mc.psi.PsiSync;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.radiation.RadiationSync;
import ru.despitechernobyl.mc.thermal.PlayerThermal;
import ru.despitechernobyl.mc.thermal.ThermalSync;
import ru.despitechernobyl.mc.toxic.PlayerToxic;
import ru.despitechernobyl.mc.toxic.ToxicSync;

/**
 * Серверная логика диалога, покупки у торговца, лечения у медика и админ-настройки NPC в мире.
 */
public final class NpcTradeService {

    public static final double MAX_DISTANCE = 8.0;

    private NpcTradeService() {
    }

    /** Проверяет, что сущность принадлежит моду Custom NPCs (без компиляционной привязки к его .jar). */
    public static boolean isCustomNpcEntity(Entity entity) {
        if (entity == null) {
            return false;
        }
        ResourceLocation key = EntityList.getKey(entity);
        if (key != null && CustomNpcCleanupRules.isCustomNpcsDomain(key.getResourceDomain())) {
            String path = key.getResourcePath();
            return !"npccustomprojectile".equals(path) && !"customnpcschairmount".equals(path);
        }
        String cls = entity.getClass().getName();
        return cls.startsWith("noppes.npcs.entity.")
                && !cls.endsWith("EntityChairMount")
                && !cls.endsWith("EntityProjectile");
    }

    public static void openDialog(EntityPlayerMP player, Entity npc) {
        facePlayer(npc, player);
        sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "", false);
    }

    public static void openDialogAtNode(EntityPlayerMP player, Entity npc, String nodeId) {
        facePlayer(npc, player);
        sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "", false, nodeId);
    }

    /** Поворачивает NPC лицом к собеседнику на сервере (если это живое существо и не в бою). */
    private static void facePlayer(Entity npc, EntityPlayerMP player) {
        if (!(npc instanceof net.minecraft.entity.EntityLivingBase)) {
            return;
        }
        net.minecraft.entity.EntityLivingBase living = (net.minecraft.entity.EntityLivingBase) npc;
        if (living instanceof net.minecraft.entity.EntityLiving) {
            net.minecraft.entity.EntityLiving mob = (net.minecraft.entity.EntityLiving) living;
            if (mob.getAttackTarget() != null) {
                return;
            }
            mob.getLookHelper().setLookPositionWithEntity(player, 45.0F, 35.0F);
        }
        float yaw = ru.despitechernobyl.core.npc.DialogCameraMath.faceYaw(npc.posX, npc.posZ, player.posX, player.posZ);
        living.rotationYaw = yaw;
        living.rotationYawHead = yaw;
        living.renderYawOffset = yaw;
    }

    public static void openAdmin(EntityPlayerMP player, Entity npc) {
        if (!player.canUseCommand(2, "")) {
            return;
        }
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
        if (entry == null || entry.resolveProfile() == null) {
            TraderProfile fallback = new TraderProfile.Builder("custom")
                    .displayName(npc.getName())
                    .roleLabel("Торговец")
                    .build();
            data.setCustomProfile(npc.getUniqueID(), fallback, player.world.getTotalWorldTime(), true);
        }
        sendSession(player, npc, PacketNpcSession.MODE_ADMIN, "", false);
    }

    public static void handleAction(EntityPlayerMP player, int entityId, int action,
                                    int arg1, int arg2, int arg3, String text, TraderProfile submittedProfile) {
        Entity npc = player.world.getEntityByID(entityId);
        if (npc == null || !isCustomNpcEntity(npc) || player.isDead
                || player.getDistanceSq(npc) > MAX_DISTANCE * MAX_DISTANCE) {
            ModNetwork.CHANNEL.sendTo(new PacketNpcSession(
                    PacketNpcSession.MODE_CLOSE, entityId, "", null, null,
                    "Собеседник слишком далеко", true, false, null), player);
            return;
        }

        switch (action) {
            case PacketNpcAction.OPEN_DIALOG:
                sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "", false);
                return;
            case PacketNpcAction.OPEN_TRADE: {
                TraderProfile p = resolveNpcProfile(player, npc);
                if (p != null && !p.canSellGoods()) {
                    sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не продаёт товары", true);
                    return;
                }
                sendSession(player, npc, PacketNpcSession.MODE_TRADE, "", false);
                return;
            }
            case PacketNpcAction.OPEN_BUYBACK: {
                TraderProfile p = resolveNpcProfile(player, npc);
                if (p == null || !p.canBuyFromPlayer()) {
                    sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается скупкой", true);
                    return;
                }
                sendSession(player, npc, PacketNpcSession.MODE_BUYBACK, "", false);
                return;
            }
            case PacketNpcAction.OPEN_REPAIR: {
                TraderProfile p = resolveNpcProfile(player, npc);
                if (p == null || !p.canRepair()) {
                    sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается ремонтом", true);
                    return;
                }
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR, "", false);
                return;
            }
            case PacketNpcAction.OPEN_RESEARCH: {
                TraderProfile p = resolveNpcProfile(player, npc);
                if (p == null || !p.canResearchArtifacts()) {
                    sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается изучением артефактов", true);
                    return;
                }
                sendSession(player, npc, PacketNpcSession.MODE_RESEARCH, "", false);
                return;
            }
            case PacketNpcAction.OPEN_ADMIN:
                openAdmin(player, npc);
                return;
            case PacketNpcAction.MEDIC_HEAL:
                handleMedicHeal(player, npc);
                return;
            case PacketNpcAction.BUY:
                handleBuy(player, npc, arg1, arg2);
                return;
            case PacketNpcAction.SELL:
                handleSell(player, npc, arg1, arg2, arg3, text);
                return;
            case PacketNpcAction.REPAIR_ITEM:
                handleRepairItem(player, npc, arg1 != 0, arg2, arg3, text);
                return;
            case PacketNpcAction.REPAIR_ALL:
                handleRepairAll(player, npc);
                return;
            case PacketNpcAction.RESEARCH_ARTIFACT:
                handleResearchArtifact(player, npc, arg1 != 0, arg2, arg3, text);
                return;
            case PacketNpcAction.DIALOG_CHOICE:
                handleDialogChoice(player, npc, text);
                return;
            case PacketNpcAction.DIALOG_ROOT:
                sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "", false, "");
                return;
            case PacketNpcAction.OPEN_QUEST_EDITOR:
                if (player.canUseCommand(2, "")) {
                    String target = text == null ? "" : text.trim();
                    if (target.isEmpty()) {
                        TraderProfile p = resolveNpcProfile(player, npc);
                        if (p != null) {
                            target = p.getDialogId();
                        }
                    }
                    QuestService.openEditorFor(player, target);
                }
                return;
            case PacketNpcAction.ADMIN_ASSIGN:
                if (player.canUseCommand(2, "")) {
                    NpcTraderWorldData.get(player.world).assignProfile(
                            npc.getUniqueID(), text, player.world.getTotalWorldTime());
                    sendSession(player, npc, PacketNpcSession.MODE_ADMIN,
                            "Назначен шаблон: " + text, false);
                }
                return;
            case PacketNpcAction.ADMIN_RESTOCK:
                if (player.canUseCommand(2, "")) {
                    NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
                    NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
                    if (entry != null && entry.resolveProfile() != null) {
                        entry.getStock().forceRestock(entry.resolveProfile(),
                                player.world.getTotalWorldTime(), data.getEmissionCount());
                        data.markDirty();
                        sendSession(player, npc, PacketNpcSession.MODE_ADMIN, "Остатки обновлены", false);
                    }
                }
                return;
            case PacketNpcAction.ADMIN_SAVE:
                if (player.canUseCommand(2, "") && submittedProfile != null) {
                    NpcTraderWorldData.get(player.world).setCustomProfile(
                            npc.getUniqueID(), submittedProfile, player.world.getTotalWorldTime(), arg1 != 0);
                    sendSession(player, npc, PacketNpcSession.MODE_ADMIN, "Настройки сохранены в мире", false);
                }
                return;
            case PacketNpcAction.ADMIN_CLEAR:
                if (player.canUseCommand(2, "")) {
                    NpcTraderWorldData.get(player.world).removeEntry(npc.getUniqueID());
                    ModNetwork.CHANNEL.sendTo(new PacketNpcSession(
                            PacketNpcSession.MODE_CLOSE, entityId, "", null, null, "", false, false, null), player);
                }
                return;
            default:
                break;
        }
    }

    private static void handleMedicHeal(EntityPlayerMP player, Entity npc) {
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
        TraderProfile profile = entry == null ? null : entry.resolveProfile();
        if (profile == null || !profile.getMedic().isEnabled()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не оказывает медпомощь", true);
            return;
        }
        MedicServiceSpec medic = profile.getMedic();
        if (!needsHealing(player, medic)) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Вы уже полностью здоровы", false);
            return;
        }
        MoneyBalance balance = PlayerBalance.of(player);
        if (balance == null || (medic.getPrice() > 0L && !balance.canAfford(medic.getPrice()))) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG,
                    "Недостаточно средств: нужно " + MoneyBalance.format(medic.getPrice()), true);
            return;
        }
        if (medic.getPrice() > 0L) {
            balance.spend(medic.getPrice());
            BalanceSync.send(player);
        }
        if (medic.isHealHealth() && player.getHealth() < player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        clearHazard(medic.isClearRadiation(), PlayerRadiation.of(player), () -> RadiationSync.send(player));
        clearHazard(medic.isClearToxic(), PlayerToxic.of(player), () -> ToxicSync.send(player));
        clearHazard(medic.isClearPsi(), PlayerPsi.of(player), () -> PsiSync.send(player));
        clearHazard(medic.isClearThermal(), PlayerThermal.of(player), () -> ThermalSync.send(player));
        String msg = medic.getPrice() > 0L
                ? "Лечение проведено (-" + MoneyBalance.format(medic.getPrice()) + ")"
                : "Лечение проведено";
        sendSession(player, npc, PacketNpcSession.MODE_DIALOG, msg, false);
    }

    private static boolean needsHealing(EntityPlayerMP player, MedicServiceSpec m) {
        if (m.isHealHealth() && player.getHealth() < player.getMaxHealth() - 0.01F) {
            return true;
        }
        return (m.isClearRadiation() && doseOf(PlayerRadiation.of(player)) > 0.01)
                || (m.isClearToxic() && doseOf(PlayerToxic.of(player)) > 0.01)
                || (m.isClearPsi() && doseOf(PlayerPsi.of(player)) > 0.01)
                || (m.isClearThermal() && doseOf(PlayerThermal.of(player)) > 0.01);
    }

    private static double doseOf(RadiationState state) {
        return state == null ? 0.0 : state.getDose();
    }

    private static void clearHazard(boolean enabled, RadiationState state, Runnable sync) {
        if (enabled && state != null && state.getDose() > 0.0) {
            state.setDose(0.0);
            sync.run();
        }
    }

    private static void handleBuy(EntityPlayerMP player, Entity npc, int offerIndex, int rawQuantity) {
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
        TraderProfile profile = entry == null ? null : entry.resolveProfile();
        if (profile == null || !profile.canSellGoods()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не продаёт товары", true);
            return;
        }
        if (entry.getStock().restockIfNeeded(profile, player.world.getTotalWorldTime(), data.getEmissionCount())) {
            data.markDirty();
        }
        int quantity = Math.max(1, Math.min(64, rawQuantity));
        List<TraderOffer> offers = profile.getOffers();
        if (offerIndex < 0 || offerIndex >= offers.size()) {
            sendSession(player, npc, PacketNpcSession.MODE_TRADE, "Товар не найден", true);
            return;
        }
        TraderOffer offer = offers.get(offerIndex);
        if (!entry.getStock().canBuy(offerIndex, offer, quantity)) {
            sendSession(player, npc, PacketNpcSession.MODE_TRADE, "Недостаточно товара в остатке", true);
            return;
        }
        if (!ModItemCatalog.get().contains(offer.getItemId())) {
            sendSession(player, npc, PacketNpcSession.MODE_TRADE, "Предмет не найден в каталоге", true);
            return;
        }
        ItemSpec spec = ModItemCatalog.get().get(offer.getItemId());
        MoneyBalance balance = PlayerBalance.of(player);
        long totalPrice = offer.totalPrice(profile, quantity);
        if (balance == null || !balance.canAfford(totalPrice)) {
            sendSession(player, npc, PacketNpcSession.MODE_TRADE,
                    "Недостаточно средств: нужно " + MoneyBalance.format(totalPrice), true);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null) {
            return;
        }
        int totalItems = offer.getCount() * quantity;
        // Проверяем на копии сетки, чтобы при нехватке места не списать деньги и не положить часть покупки.
        PlayerInventory copy = InventoryCodec.decode(InventoryCodec.encode(inv), ModItemCatalog.get()).getInventory();
        if (copy.getGrid().add(spec, totalItems) != 0) {
            sendSession(player, npc, PacketNpcSession.MODE_TRADE, "В рюкзаке недостаточно места", true);
            return;
        }
        balance.spend(totalPrice);
        entry.getStock().consume(offerIndex, offer, quantity);
        inv.getGrid().add(spec, totalItems);
        data.markDirty();
        ModNetwork.syncInventory(player);
        BalanceSync.send(player);

        String itemName = russianItemName(spec);
        sendSession(player, npc, PacketNpcSession.MODE_TRADE,
                "Куплено: " + itemName + " ×" + totalItems + " (-" + MoneyBalance.format(totalPrice) + ")", false);
    }

    private static void handleSell(EntityPlayerMP player, Entity npc,
                                   int gridX, int gridY, int rawQuantity, String expectedItemId) {
        TraderProfile profile = resolveNpcProfile(player, npc);
        if (profile == null || !profile.canBuyFromPlayer()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается скупкой", true);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        MoneyBalance balance = PlayerBalance.of(player);
        if (inv == null || balance == null) {
            return;
        }
        PlacedItem target = inv.getGrid().itemAt(gridX, gridY);
        if (target == null || (expectedItemId != null && !expectedItemId.isEmpty()
                && !target.getSpec().getId().equals(expectedItemId))) {
            sendSession(player, npc, PacketNpcSession.MODE_BUYBACK, "Предмет не найден в выбранной ячейке", true);
            return;
        }
        BuybackOffer buyOffer = profile.findBuyback(target.getSpec().getId());
        if (buyOffer == null) {
            sendSession(player, npc, PacketNpcSession.MODE_BUYBACK, "Скупщик не принимает этот предмет", true);
            return;
        }
        int wantCount = Math.max(1, Math.min(target.getCount(), rawQuantity));
        long unitPrice = buyOffer.unitPriceFor(target);
        int removed = inv.getGrid().remove(target.getX(), target.getY(), wantCount);
        if (removed <= 0) {
            sendSession(player, npc, PacketNpcSession.MODE_BUYBACK, "Не удалось забрать предмет из рюкзака", true);
            return;
        }
        long payout = BuybackOffer.totalPrice(unitPrice, removed);
        balance.add(payout);
        ModNetwork.syncInventory(player);
        BalanceSync.send(player);

        String itemName = russianItemName(target.getSpec());
        sendSession(player, npc, PacketNpcSession.MODE_BUYBACK,
                "Продано: " + itemName + " ×" + removed + " (+" + MoneyBalance.format(payout) + ")", false);
    }

    private static void handleRepairItem(EntityPlayerMP player, Entity npc,
                                         boolean equipped, int argA, int argB, String expectedItemId) {
        TraderProfile profile = resolveNpcProfile(player, npc);
        if (profile == null || !profile.canRepair()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается ремонтом", true);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        MoneyBalance balance = PlayerBalance.of(player);
        if (inv == null || balance == null) {
            return;
        }
        Repair.Target target;
        if (equipped) {
            SlotKind[] kinds = SlotKind.values();
            if (argA < 0 || argA >= kinds.length) {
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR, "Предмет не найден в экипировке", true);
                return;
            }
            target = Repair.Target.equipped(kinds[argA], argB);
        } else {
            target = Repair.Target.grid(argA, argB);
        }
        applyRepairResult(player, npc, TechnicianRepair.repairOne(inv, target, expectedItemId, profile.getRepair(), balance), false);
    }

    private static void handleRepairAll(EntityPlayerMP player, Entity npc) {
        TraderProfile profile = resolveNpcProfile(player, npc);
        if (profile == null || !profile.canRepair()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается ремонтом", true);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        MoneyBalance balance = PlayerBalance.of(player);
        if (inv == null || balance == null) {
            return;
        }
        applyRepairResult(player, npc, TechnicianRepair.repairAll(inv, profile.getRepair(), balance), true);
    }

    private static void applyRepairResult(EntityPlayerMP player, Entity npc, TechnicianRepair.Result result, boolean allMode) {
        switch (result.getStatus()) {
            case OK:
                ModNetwork.syncInventory(player);
                BalanceSync.send(player);
                String okText = result.getRepairedCount() == 1 && result.getRepairedSpec() != null
                        ? "Отремонтировано: " + russianItemName(result.getRepairedSpec())
                                + " (-" + MoneyBalance.format(result.getTotalCost()) + ")"
                        : "Отремонтировано предметов: " + result.getRepairedCount()
                                + " (-" + MoneyBalance.format(result.getTotalCost()) + ")";
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR, okText, false);
                return;
            case ALREADY_FULL:
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR,
                        allMode ? "Всё снаряжение уже в отличном состоянии" : "Предмет уже целый (100%)", false);
                return;
            case NO_FUNDS:
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR,
                        "Недостаточно средств: нужно " + MoneyBalance.format(result.getTotalCost()), true);
                return;
            case NO_TARGET:
            default:
                sendSession(player, npc, PacketNpcSession.MODE_REPAIR, "Предмет не найден или не подлежит ремонту", true);
        }
    }

    private static void handleResearchArtifact(EntityPlayerMP player, Entity npc,
                                               boolean equipped, int argA, int argB, String expectedItemId) {
        TraderProfile profile = resolveNpcProfile(player, npc);
        if (profile == null || !profile.canResearchArtifacts()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, "Этот NPC не занимается изучением артефактов", true);
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        MoneyBalance balance = PlayerBalance.of(player);
        if (inv == null || balance == null) {
            return;
        }
        ArtifactResearch.Target target = equipped
                ? ArtifactResearch.Target.equipped(argA)
                : ArtifactResearch.Target.grid(argA, argB);
        ArtifactResearch.Result result = ArtifactResearch.study(
                inv, target, expectedItemId, profile.getResearch(), balance, player.getRNG());
        switch (result.getStatus()) {
            case OK:
                ModNetwork.syncInventory(player);
                BalanceSync.send(player);
                QuestService.onArtifactStudied(player, result.getSpec().getId());
                int eff = Math.round(result.getResultState().getEfficiency());
                sendSession(player, npc, PacketNpcSession.MODE_RESEARCH,
                        "Изучено: " + russianItemName(result.getSpec())
                                + " (эффект. " + eff + "%, -" + MoneyBalance.format(result.getCost()) + ")",
                        false);
                return;
            case ALREADY_STUDIED:
                sendSession(player, npc, PacketNpcSession.MODE_RESEARCH, "Этот артефакт уже изучен", false);
                return;
            case NO_FUNDS:
                sendSession(player, npc, PacketNpcSession.MODE_RESEARCH,
                        "Недостаточно средств: нужно " + MoneyBalance.format(result.getCost()), true);
                return;
            case NO_TARGET:
            default:
                sendSession(player, npc, PacketNpcSession.MODE_RESEARCH, "Артефакт не найден", true);
        }
    }

    private static void handleDialogChoice(EntityPlayerMP player, Entity npc, String packed) {
        TraderProfile profile = resolveNpcProfile(player, npc);
        if (profile == null) {
            return;
        }
        String[] parts = packed == null ? new String[0] : packed.split("\n", 2);
        String nodeId = parts.length >= 1 ? parts[0] : "";
        String choiceId = parts.length >= 2 ? parts[1] : "";
        QuestEngine.ChoiceOutcome out = QuestService.handleDialogChoice(player, profile, nodeId, choiceId);
        if (!out.isApplied()) {
            sendSession(player, npc, PacketNpcSession.MODE_DIALOG, out.getNotice(), true, nodeId);
            return;
        }
        String act = out.getServiceAction();
        if ("open_trade".equals(act)) {
            handleAction(player, npc.getEntityId(), PacketNpcAction.OPEN_TRADE, 0, 0, 0, "", null);
            return;
        }
        if ("open_buyback".equals(act)) {
            handleAction(player, npc.getEntityId(), PacketNpcAction.OPEN_BUYBACK, 0, 0, 0, "", null);
            return;
        }
        if ("open_repair".equals(act)) {
            handleAction(player, npc.getEntityId(), PacketNpcAction.OPEN_REPAIR, 0, 0, 0, "", null);
            return;
        }
        if ("open_research".equals(act)) {
            handleAction(player, npc.getEntityId(), PacketNpcAction.OPEN_RESEARCH, 0, 0, 0, "", null);
            return;
        }
        if ("medic_heal".equals(act)) {
            handleMedicHeal(player, npc);
            return;
        }
        String sceneId = out.getPlaySceneId();
        boolean closeAfter = "close".equals(act) || "close".equals(out.getNextNodeId());
        if (sceneId != null && !sceneId.isEmpty()) {
            ru.despitechernobyl.core.scene.SceneDefinition sc = QuestCatalog.current().scene(sceneId);
            if (sc != null && !sc.getShots().isEmpty()) {
                if (sc.getMode() == ru.despitechernobyl.core.scene.SceneMode.IN_DIALOG && !closeAfter) {
                    sendSession(player, npc, PacketNpcSession.MODE_DIALOG, out.getNotice(), false, out.getNextNodeId());
                } else if (closeAfter) {
                    ModNetwork.CHANNEL.sendTo(new PacketNpcSession(
                            PacketNpcSession.MODE_CLOSE, npc.getEntityId(), "", null, null, "", false, false, null), player);
                }
                ru.despitechernobyl.mc.scene.SceneServerService.startScene(
                        player, sceneId, npc.getEntityId(), closeAfter ? "close" : out.getNextNodeId());
                return;
            }
        }
        if (closeAfter) {
            ModNetwork.CHANNEL.sendTo(new PacketNpcSession(
                    PacketNpcSession.MODE_CLOSE, npc.getEntityId(), "", null, null, "", false, false, null), player);
            return;
        }
        sendSession(player, npc, PacketNpcSession.MODE_DIALOG, out.getNotice(), false, out.getNextNodeId());
    }

    private static TraderProfile resolveNpcProfile(EntityPlayerMP player, Entity npc) {
        NpcTraderWorldData.Entry entry = NpcTraderWorldData.get(player.world).getEntry(npc.getUniqueID());
        return entry == null ? null : entry.resolveProfile();
    }

    private static String russianItemName(ItemSpec spec) {
        String name = ItemNames.lookup(spec.getId(), "ru_ru");
        return name == null || name.isEmpty() ? spec.getId() : name;
    }

    private static void sendSession(EntityPlayerMP player, Entity npc, int mode, String notice, boolean noticeError) {
        sendSession(player, npc, mode, notice, noticeError, "");
    }

    private static void sendSession(EntityPlayerMP player, Entity npc, int mode, String notice, boolean noticeError, String dialogNodeId) {
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
        TraderProfile profile = entry == null ? null : entry.resolveProfile();
        if (profile == null) {
            return;
        }
        TraderStockState stock = entry.getStock();
        if (stock.restockIfNeeded(profile, player.world.getTotalWorldTime(), data.getEmissionCount())) {
            data.markDirty();
        }
        List<TraderOffer> offers = profile.getOffers();
        int[] stockArray = new int[offers.size()];
        for (int i = 0; i < offers.size(); i++) {
            stockArray[i] = stock.remaining(i, offers.get(i));
        }
        boolean canEdit = player.canUseCommand(2, "");
        List<String> profileIds = canEdit ? new ArrayList<>(TraderCatalog.current().ids()) : null;
        List<String> dialogIds = canEdit ? QuestCatalog.current().dialogIds() : null;
        DialogView dialogView = mode == PacketNpcSession.MODE_DIALOG
                ? QuestService.buildDialogView(player, profile, dialogNodeId)
                : null;
        ModNetwork.CHANNEL.sendTo(new PacketNpcSession(
                mode, npc.getEntityId(), npc.getName(), profile, stockArray,
                notice, noticeError, canEdit, profileIds, dialogView, dialogIds), player);
    }
}
