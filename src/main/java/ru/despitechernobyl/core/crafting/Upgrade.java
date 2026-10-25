package ru.despitechernobyl.core.crafting;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.upgrade.UpgradeRules;

/**
 * Улучшение брони на верстаке: ступени (+1…+10) и модификации. Как ремонт: в начале предмет и всё нужное (набор класса и материалы
 * или предмет-модификация) забираются, по таймеру предмет возвращается улучшенным. Условия: предмет целый (сначала чиним, потом улучшаем),
 * хватает материалов, для модификации есть свободный слот и нет другой из той же группы.
 *
 * Ступень это попытка: она может сорваться (шанс растёт со ступенью), тогда набор и материалы пропадают, а ступень падает на 1.
 * Модификация ставится без риска. Отмена возвращает всё как было. Это правила (ядро): без Minecraft.
 */
public final class Upgrade {

    public enum Failure {
        NO_TARGET, // нет такого предмета или его нельзя улучшать
        NEEDS_REPAIR, // предмет не целый: сначала починить
        MAX_GRADE, // уже максимальная ступень
        NO_MATERIALS, // не хватает набора, материалов или предмета-модификации
        NO_SLOT, // все слоты модификаций заняты
        DUPLICATE, // такая модификация (или из той же группы) уже стоит
        NOT_ALLOWED // модификация не подходит этому классу
    }

    public enum Kind {
        GRADE, MOD
    }

    /** Предмет, забранный у игрока на время работы (набор, материал, модификация). */
    public static final class Taken {
        private final ItemSpec spec;
        private final int count;

        Taken(ItemSpec spec, int count) {
            this.spec = spec;
            this.count = count;
        }

        public ItemSpec getSpec() {
            return spec;
        }

        public int getCount() {
            return count;
        }
    }

    /** Идущее улучшение: что забрано и что будет сделано. */
    public static final class Ticket {
        private final Repair.Target target;
        private final ItemSpec gear;
        private final ItemState state;
        private final Kind kind;
        private final int targetGrade;
        private final String modId;
        private final List<Taken> taken;
        private final double seconds;
        private final double failChance;
        private double elapsed;

        Ticket(Repair.Target target, ItemSpec gear, ItemState state, Kind kind, int targetGrade, String modId, List<Taken> taken,
               double seconds, double failChance) {
            this.target = target;
            this.gear = gear;
            this.state = state;
            this.kind = kind;
            this.targetGrade = targetGrade;
            this.modId = modId;
            this.taken = taken;
            this.seconds = seconds;
            this.failChance = failChance;
        }

        public ItemSpec getGear() {
            return gear;
        }

        public Kind getKind() {
            return kind;
        }

        public int getTargetGrade() {
            return targetGrade;
        }

        public String getModId() {
            return modId;
        }

        public double getSeconds() {
            return seconds;
        }

        public double getFailChance() {
            return failChance;
        }

        /** Проходит время. true, когда пора вызывать {@link Upgrade#finish} (ровно один раз). */
        public boolean advance(double dt) {
            if (dt > 0.0) {
                elapsed += dt;
            }
            return elapsed >= seconds;
        }

        public double progress() {
            return seconds <= 0.0 ? 1.0 : Math.min(1.0, elapsed / seconds);
        }
    }

    /** Итог: удалось ли, новое состояние предмета и то, что не поместилось при возврате. */
    public static final class Result {
        private final Kind kind;
        private final boolean success;
        private final ItemState state;
        private final List<Repair.Leftover> leftovers;

        Result(Kind kind, boolean success, ItemState state, List<Repair.Leftover> leftovers) {
            this.kind = kind;
            this.success = success;
            this.state = state;
            this.leftovers = leftovers;
        }

        public Kind getKind() {
            return kind;
        }

        public boolean isSuccess() {
            return success;
        }

        public ItemState getState() {
            return state;
        }

        public List<Repair.Leftover> getLeftovers() {
            return leftovers;
        }
    }

    private Upgrade() {
    }

    // ---------------------------------------------------------------- вопросы для окна

    /** Все улучшаемые предметы (надетое, потом рюкзак). */
    public static List<Repair.Candidate> candidates(PlayerInventory inv) {
        List<Repair.Candidate> result = new ArrayList<>();
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec spec = loadout.get(kind, i);
                if (spec != null && spec.isUpgradable()) {
                    result.add(new Repair.Candidate(Repair.Target.equipped(kind, i), spec, loadout.getState(kind, i)));
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (item.getSpec().isUpgradable()) {
                result.add(new Repair.Candidate(Repair.Target.grid(item.getX(), item.getY()), item.getSpec(), item.getState()));
            }
        }
        return result;
    }

    /** Что мешает поднять ступень (null: можно). */
    public static Failure gradeProblem(PlayerInventory inv, ItemSpec gear, ItemState state, UpgradeRules rules) {
        Failure basic = basicProblem(gear, state, rules);
        if (basic != null) {
            return basic;
        }
        if (state.getGrade() >= rules.getMaxGrade()) {
            return Failure.MAX_GRADE;
        }
        if (!hasAll(inv.getGrid(), rules.gradeCost(gear.getRepairClass(), state.getGrade() + 1))) {
            return Failure.NO_MATERIALS;
        }
        return null;
    }

    /** Что мешает поставить модификацию (null: можно). */
    public static Failure modProblem(PlayerInventory inv, ItemSpec gear, ItemState state, UpgradeRules.ModDef mod, UpgradeRules rules) {
        Failure basic = basicProblem(gear, state, rules);
        if (basic != null) {
            return basic;
        }
        String armorClass = gear.getRepairClass();
        if (mod == null || !mod.allowedFor(armorClass)) {
            return Failure.NOT_ALLOWED;
        }
        for (String installed : state.getMods()) {
            UpgradeRules.ModDef other = rules.mod(installed);
            if (installed.equals(mod.getId()) || (other != null && other.getGroup().equals(mod.getGroup()))) {
                return Failure.DUPLICATE;
            }
        }
        if (state.getMods().size() >= rules.classDef(armorClass).getSlots()) {
            return Failure.NO_SLOT;
        }
        if (inv.getGrid().totalCount(mod.getItemId()) < 1) {
            return Failure.NO_MATERIALS;
        }
        return null;
    }

    private static Failure basicProblem(ItemSpec gear, ItemState state, UpgradeRules rules) {
        if (gear == null || !gear.isUpgradable() || rules.classDef(gear.getRepairClass()) == null) {
            return Failure.NO_TARGET;
        }
        if (state.getCondition() < Condition.MAX) {
            return Failure.NEEDS_REPAIR;
        }
        return null;
    }

    /** Модификации, которые лежат в рюкзаке (по предметам), независимо от того, подойдут ли они предмету. */
    public static List<UpgradeRules.ModDef> modsInPack(PlayerInventory inv, UpgradeRules rules) {
        List<UpgradeRules.ModDef> result = new ArrayList<>();
        for (UpgradeRules.ModDef mod : rules.allMods()) {
            if (inv.getGrid().totalCount(mod.getItemId()) > 0) {
                result.add(mod);
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- работа

    /** Начинает попытку поднять ступень. Если не вышло, возвращает null (причина в {@code why[0]}), ничего не меняется. */
    public static Ticket beginGrade(PlayerInventory inv, Repair.Target target, ItemCatalog items, UpgradeRules rules, Failure[] why) {
        ItemSpec gear = specAt(inv, target);
        ItemState state = stateAt(inv, target);
        Failure problem = gradeProblem(inv, gear, state, rules);
        if (problem != null) {
            return fail(why, problem);
        }
        int next = state.getGrade() + 1;
        List<Taken> taken = take(inv.getGrid(), rules.gradeCost(gear.getRepairClass(), next), items);
        removeGear(inv, target);
        return new Ticket(target, gear, state, Kind.GRADE, next, null, taken, rules.getGradeSeconds(), rules.failChance(next));
    }

    /** Начинает установку модификации. Если не вышло, null (причина в {@code why[0]}). */
    public static Ticket beginMod(PlayerInventory inv, Repair.Target target, String modId, ItemCatalog items, UpgradeRules rules, Failure[] why) {
        ItemSpec gear = specAt(inv, target);
        ItemState state = stateAt(inv, target);
        UpgradeRules.ModDef mod = rules.mod(modId);
        Failure problem = modProblem(inv, gear, state, mod, rules);
        if (problem != null) {
            return fail(why, problem);
        }
        List<Ingredient> cost = new ArrayList<>();
        cost.add(new Ingredient(mod.getItemId(), 1));
        List<Taken> taken = take(inv.getGrid(), cost, items);
        removeGear(inv, target);
        return new Ticket(target, gear, state, Kind.MOD, state.getGrade(), mod.getId(), taken, rules.getModSeconds(), 0.0);
    }

    /** Заканчивает работу: бросок удачи для ступени, предмет возвращается на место с новым состоянием. */
    public static Result finish(PlayerInventory inv, Ticket ticket, Random random) {
        boolean success = true;
        ItemState result;
        if (ticket.kind == Kind.GRADE) {
            success = !(random.nextDouble() < ticket.failChance);
            result = ticket.state.withGrade(success ? ticket.targetGrade : Math.max(0, ticket.state.getGrade() - 1));
        } else {
            result = ticket.state.withMod(ticket.modId);
        }
        List<Repair.Leftover> left = new ArrayList<>();
        returnGear(inv, ticket, result, left);
        return new Result(ticket.kind, success, result, left);
    }

    /** Отменяет работу: предмет и всё забранное возвращаются как были. */
    public static List<Repair.Leftover> cancel(PlayerInventory inv, Ticket ticket, ItemCatalog items) {
        List<Repair.Leftover> left = new ArrayList<>();
        returnGear(inv, ticket, ticket.state, left);
        for (Taken t : ticket.taken) {
            int notPlaced = inv.getGrid().add(items.get(t.spec.getId()), t.count);
            for (int i = 0; i < notPlaced; i++) {
                left.add(new Repair.Leftover(t.spec, ItemState.NEW));
            }
        }
        return left;
    }

    // ---------------------------------------------------------------- внутреннее

    private static Ticket fail(Failure[] out, Failure reason) {
        if (out != null && out.length > 0) {
            out[0] = reason;
        }
        return null;
    }

    private static ItemSpec specAt(PlayerInventory inv, Repair.Target t) {
        if (t.isEquipped()) {
            return inv.getLoadout().get(t.getKind(), t.getIndex());
        }
        PlacedItem p = inv.getGrid().itemAt(t.getX(), t.getY());
        return p == null ? null : p.getSpec();
    }

    private static ItemState stateAt(PlayerInventory inv, Repair.Target t) {
        if (t.isEquipped()) {
            return inv.getLoadout().getState(t.getKind(), t.getIndex());
        }
        PlacedItem p = inv.getGrid().itemAt(t.getX(), t.getY());
        return p == null ? ItemState.NEW : p.getState();
    }

    private static void removeGear(PlayerInventory inv, Repair.Target t) {
        if (t.isEquipped()) {
            inv.getLoadout().unequip(t.getKind(), t.getIndex());
        } else {
            inv.getGrid().remove(t.getX(), t.getY(), 1);
        }
    }

    private static void returnGear(PlayerInventory inv, Ticket ticket, ItemState state, List<Repair.Leftover> left) {
        Repair.Target t = ticket.target;
        if (t.isEquipped() && inv.getLoadout().equip(ticket.gear, t.getKind(), t.getIndex(), state)) {
            return;
        }
        boolean placed = !t.isEquipped() && inv.getGrid().place(ticket.gear, 1, t.getX(), t.getY(), false, state);
        if (!placed && inv.getGrid().add(ticket.gear, 1, state) > 0) {
            left.add(new Repair.Leftover(ticket.gear, state));
        }
    }

    private static boolean hasAll(InventoryGrid grid, List<Ingredient> cost) {
        for (Ingredient in : cost) {
            if (grid.totalCount(in.getItemId()) < in.getCount()) {
                return false;
            }
        }
        return true;
    }

    /** Забирает всё из списка (проверено заранее) и запоминает, что забрано. */
    private static List<Taken> take(InventoryGrid grid, List<Ingredient> cost, ItemCatalog items) {
        List<Taken> taken = new ArrayList<>();
        for (Ingredient in : cost) {
            int left = in.getCount();
            for (PlacedItem item : grid.items()) {
                if (left == 0) {
                    break;
                }
                if (item.getSpec().getId().equals(in.getItemId())) {
                    left -= grid.remove(item.getX(), item.getY(), left);
                }
            }
            taken.add(new Taken(items.get(in.getItemId()), in.getCount()));
        }
        return taken;
    }
}
