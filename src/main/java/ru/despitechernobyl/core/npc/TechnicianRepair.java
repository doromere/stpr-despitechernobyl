package ru.despitechernobyl.core.npc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;

/**
 * Правила ремонта снаряжения у НПС-техника за рубли (без зависимостей от Minecraft):
 * мгновенное восстановление до 100% в надетой экипировке или в сетке рюкзака с сохранением ступени и модификаций.
 */
public final class TechnicianRepair {

    public enum Status {
        OK,
        NO_TARGET,
        ALREADY_FULL,
        NO_FUNDS
    }

    public static final class Result {
        private final Status status;
        private final int repairedCount;
        private final long totalCost;
        private final ItemSpec repairedSpec;

        private Result(Status status, int repairedCount, long totalCost, ItemSpec repairedSpec) {
            this.status = status;
            this.repairedCount = repairedCount;
            this.totalCost = totalCost;
            this.repairedSpec = repairedSpec;
        }

        public Status getStatus() {
            return status;
        }

        public int getRepairedCount() {
            return repairedCount;
        }

        public long getTotalCost() {
            return totalCost;
        }

        public ItemSpec getRepairedSpec() {
            return repairedSpec;
        }
    }

    private TechnicianRepair() {
    }

    /** Все предметы игрока, которые может обслуживать техник (сначала повреждённые, самые изношенные выше; целые ниже). */
    public static List<Repair.Candidate> candidates(PlayerInventory inv) {
        if (inv == null) {
            return Collections.emptyList();
        }
        List<Repair.Candidate> list = new ArrayList<>();
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec spec = loadout.get(kind, i);
                if (Repair.isTechnicianRepairable(spec)) {
                    list.add(new Repair.Candidate(Repair.Target.equipped(kind, i), spec, loadout.getState(kind, i)));
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (Repair.isTechnicianRepairable(item.getSpec())) {
                list.add(new Repair.Candidate(Repair.Target.grid(item.getX(), item.getY()), item.getSpec(), item.getState()));
            }
        }
        Collections.sort(list, new Comparator<Repair.Candidate>() {
            @Override
            public int compare(Repair.Candidate a, Repair.Candidate b) {
                boolean fa = a.getCondition() >= Condition.MAX;
                boolean fb = b.getCondition() >= Condition.MAX;
                if (fa != fb) {
                    return fa ? 1 : -1;
                }
                int cmp = Float.compare(a.getCondition(), b.getCondition());
                if (cmp != 0) {
                    return cmp;
                }
                if (a.getTarget().isEquipped() != b.getTarget().isEquipped()) {
                    return a.getTarget().isEquipped() ? -1 : 1;
                }
                return a.getSpec().getId().compareTo(b.getSpec().getId());
            }
        });
        return list;
    }

    public static int countDamaged(PlayerInventory inv, RepairServiceSpec service) {
        if (inv == null || service == null) {
            return 0;
        }
        int damaged = 0;
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec s = loadout.get(kind, i);
                if (service.canRepairItem(s) && loadout.getCondition(kind, i) < Condition.MAX) {
                    damaged++;
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (service.canRepairItem(item.getSpec()) && item.getCondition() < Condition.MAX) {
                damaged++;
            }
        }
        return damaged;
    }

    public static long totalRepairCost(PlayerInventory inv, RepairServiceSpec service) {
        if (inv == null || service == null) {
            return 0L;
        }
        long sum = 0L;
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec s = loadout.get(kind, i);
                if (service.canRepairItem(s)) {
                    sum = RepairServiceSpec.addCost(sum, service.repairCost(s, loadout.getCondition(kind, i), 1));
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (service.canRepairItem(item.getSpec())) {
                sum = RepairServiceSpec.addCost(sum, service.repairCost(item.getSpec(), item.getCondition(), item.getCount()));
            }
        }
        return sum;
    }

    public static Result repairOne(PlayerInventory inv, Repair.Target target, String expectedItemId,
                                   RepairServiceSpec service, MoneyBalance balance) {
        if (inv == null || target == null || service == null) {
            return new Result(Status.NO_TARGET, 0, 0L, null);
        }
        ItemSpec gear;
        float condition;
        int count;
        int gridX = target.getX();
        int gridY = target.getY();
        if (target.isEquipped()) {
            gear = inv.getLoadout().get(target.getKind(), target.getIndex());
            condition = inv.getLoadout().getCondition(target.getKind(), target.getIndex());
            count = 1;
        } else {
            PlacedItem placed = inv.getGrid().itemAt(gridX, gridY);
            if (placed == null) {
                return new Result(Status.NO_TARGET, 0, 0L, null);
            }
            gear = placed.getSpec();
            condition = placed.getCondition();
            count = placed.getCount();
            gridX = placed.getX();
            gridY = placed.getY();
        }
        if (gear == null || !service.canRepairItem(gear)) {
            return new Result(Status.NO_TARGET, 0, 0L, null);
        }
        if (expectedItemId != null && !expectedItemId.isEmpty() && !gear.getId().equals(expectedItemId)) {
            return new Result(Status.NO_TARGET, 0, 0L, null);
        }
        if (condition >= Condition.MAX) {
            return new Result(Status.ALREADY_FULL, 0, 0L, gear);
        }
        long cost = service.repairCost(gear, condition, count);
        if (balance == null || (cost > 0L && !balance.canAfford(cost))) {
            return new Result(Status.NO_FUNDS, 0, cost, gear);
        }
        if (cost > 0L && !balance.spend(cost)) {
            return new Result(Status.NO_FUNDS, 0, cost, gear);
        }
        boolean applied = target.isEquipped()
                ? inv.getLoadout().setCondition(target.getKind(), target.getIndex(), Condition.MAX)
                : inv.getGrid().setCondition(gridX, gridY, Condition.MAX);
        if (!applied) {
            if (cost > 0L) {
                balance.add(cost);
            }
            return new Result(Status.NO_TARGET, 0, 0L, null);
        }
        return new Result(Status.OK, 1, cost, gear);
    }

    public static Result repairAll(PlayerInventory inv, RepairServiceSpec service, MoneyBalance balance) {
        if (inv == null || service == null) {
            return new Result(Status.ALREADY_FULL, 0, 0L, null);
        }
        List<Repair.Candidate> damaged = new ArrayList<>();
        long totalCost = 0L;
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec spec = loadout.get(kind, i);
                if (service.canRepairItem(spec)) {
                    float cond = loadout.getCondition(kind, i);
                    if (cond < Condition.MAX) {
                        damaged.add(new Repair.Candidate(Repair.Target.equipped(kind, i), spec, loadout.getState(kind, i)));
                        totalCost = RepairServiceSpec.addCost(totalCost, service.repairCost(spec, cond, 1));
                    }
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (service.canRepairItem(item.getSpec()) && item.getCondition() < Condition.MAX) {
                damaged.add(new Repair.Candidate(Repair.Target.grid(item.getX(), item.getY()), item.getSpec(), item.getState()));
                totalCost = RepairServiceSpec.addCost(totalCost, service.repairCost(item.getSpec(), item.getCondition(), item.getCount()));
            }
        }
        if (damaged.isEmpty()) {
            return new Result(Status.ALREADY_FULL, 0, 0L, null);
        }
        if (balance == null || (totalCost > 0L && !balance.canAfford(totalCost))) {
            return new Result(Status.NO_FUNDS, 0, totalCost, null);
        }
        if (totalCost > 0L && !balance.spend(totalCost)) {
            return new Result(Status.NO_FUNDS, 0, totalCost, null);
        }
        int repaired = 0;
        for (Repair.Candidate c : damaged) {
            Repair.Target t = c.getTarget();
            boolean ok = t.isEquipped()
                    ? loadout.setCondition(t.getKind(), t.getIndex(), Condition.MAX)
                    : inv.getGrid().setCondition(t.getX(), t.getY(), Condition.MAX);
            if (ok) {
                repaired++;
            }
        }
        return new Result(Status.OK, repaired, totalCost, damaged.get(0).getSpec());
    }
}
