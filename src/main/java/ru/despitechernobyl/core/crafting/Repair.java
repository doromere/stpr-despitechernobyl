package ru.despitechernobyl.core.crafting;

import java.util.ArrayList;
import java.util.List;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;

/**
 * Ремонт на верстаке ремнаборами. Каждый предмет с износом чинится только ремнабором своего класса
 * (броня: лёгкая, средняя, тяжёлая; оружие: пистолеты, автоматы, пулемёты, винтовки). В ремнаборе несколько использований
 * (по умолчанию 4), одно использование возвращает {@code 100 / использований} процентов состояния (25%).
 *
 * Как крафт: в начале ремонта предмет и ремнабор забираются у игрока в {@link Ticket}, по таймеру предмет возвращается починенным,
 * а ремнабор с одним использованием меньше (пустой исчезает). Отмена возвращает всё как было. Это правила (ядро): без Minecraft.
 */
public final class Repair {

    /** Почему ремонт не начался. */
    public enum Failure {
        NO_TARGET, // нет такого предмета на этом месте или его нельзя чинить
        FULL, // предмет целый
        NO_KIT // в рюкзаке нет подходящего ремнабора
    }

    /** Предмет, который хотят починить: клетка рюкзака или слот экипировки. */
    public static final class Target {
        private final boolean equipped;
        private final int x;
        private final int y;
        private final SlotKind kind;
        private final int index;

        private Target(boolean equipped, int x, int y, SlotKind kind, int index) {
            this.equipped = equipped;
            this.x = x;
            this.y = y;
            this.kind = kind;
            this.index = index;
        }

        public static Target grid(int x, int y) {
            return new Target(false, x, y, null, 0);
        }

        public static Target equipped(SlotKind kind, int index) {
            return new Target(true, 0, 0, kind, index);
        }

        public boolean isEquipped() {
            return equipped;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public SlotKind getKind() {
            return kind;
        }

        public int getIndex() {
            return index;
        }
    }

    /** Предмет, который сейчас можно чинить (для списка в окне). */
    public static final class Candidate {
        private final Target target;
        private final ItemSpec spec;
        private final ItemState state;

        public Candidate(Target target, ItemSpec spec, ItemState state) {
            this.target = target;
            this.spec = spec;
            this.state = state;
        }

        public Target getTarget() {
            return target;
        }

        public ItemSpec getSpec() {
            return spec;
        }

        public float getCondition() {
            return state.getCondition();
        }

        public ItemState getState() {
            return state;
        }
    }

    /** Забранные у игрока предмет и ремнабор на время ремонта. */
    public static final class Ticket {
        private final Target target;
        private final ItemSpec gear;
        private final ItemState gearState;
        private final ItemSpec kit;
        private final ItemState kitState;
        private final int kitX;
        private final int kitY;
        private double elapsed;

        Ticket(Target target, ItemSpec gear, ItemState gearState, ItemSpec kit, ItemState kitState, int kitX, int kitY) {
            this.target = target;
            this.gear = gear;
            this.gearState = gearState;
            this.kit = kit;
            this.kitState = kitState;
            this.kitX = kitX;
            this.kitY = kitY;
        }

        public ItemSpec getGear() {
            return gear;
        }

        public ItemSpec getKit() {
            return kit;
        }

        public Target getTarget() {
            return target;
        }

        public double getSeconds() {
            return kit.getRepairSeconds();
        }

        /** Проходит время. true, когда ремонт закончен (вызывающий должен вызвать {@link #finish} ровно один раз). */
        public boolean advance(double seconds) {
            if (seconds > 0.0) {
                elapsed += seconds;
            }
            return elapsed >= getSeconds();
        }

        /** Доля выполненного 0..1 (для полоски). */
        public double progress() {
            return getSeconds() <= 0.0 ? 1.0 : Math.min(1.0, elapsed / getSeconds());
        }

        /** Износ предмета после ремонта в процентах. */
        public float repairedCondition() {
            return Condition.repaired(gearState.getCondition(), amountPerUse(kit));
        }

        /** Состояние предмета после ремонта: ступень и модификации сохраняются. */
        ItemState repairedState() {
            return gearState.withCondition(repairedCondition());
        }

        /** Состояние ремнабора после одного использования (0: израсходован). */
        public float kitAfter() {
            return remainingAfterUse(kitState.getCondition(), kit);
        }
    }

    /** Предмет, который не поместился при возврате и должен быть выброшен у игрока. */
    public static final class Leftover {
        private final ItemSpec spec;
        private final ItemState state;

        public Leftover(ItemSpec spec, ItemState state) {
            this.spec = spec;
            this.state = state;
        }

        public ItemSpec getSpec() {
            return spec;
        }

        public float getCondition() {
            return state.getCondition();
        }

        public ItemState getState() {
            return state;
        }
    }

    private Repair() {
    }

    /** Подходит ли ремнабор к предмету: предмет подлежит ремонту, ремнабор того же класса. */
    public static boolean kitFits(ItemSpec gear, ItemSpec kit) {
        return gear != null && kit != null && gear.isRepairable() && kit.isRepairKit() && gear.getRepairClass().equals(kit.getRepairClass());
    }

    /** Можно ли починить предмет у НПС-техника: предмет изнашивается и сам не является ремнабором. */
    public static boolean isTechnicianRepairable(ItemSpec spec) {
        return spec != null && spec.isDurable() && !spec.isRepairKit();
    }

    /** Сколько процентов возвращает одно использование ремнабора. */
    public static float amountPerUse(ItemSpec kit) {
        return kit.getRepairUses() <= 0 ? 0.0F : Condition.MAX / kit.getRepairUses();
    }

    /** Сколько использований осталось в ремнаборе с таким состоянием. */
    public static int usesLeft(ItemSpec kit, float condition) {
        if (kit.getRepairUses() <= 0) {
            return 0;
        }
        return Math.round(Condition.clamp(condition) / Condition.MAX * kit.getRepairUses());
    }

    private static float remainingAfterUse(float condition, ItemSpec kit) {
        float left = Condition.worn(condition, amountPerUse(kit));
        return left < amountPerUse(kit) / 2.0F ? 0.0F : left; // остаток меньше половины использования это погрешность
    }

    /** Все предметы, которые сейчас можно чинить: сначала надетое, потом рюкзак. Целые тоже (в окне их можно показать серыми). */
    public static List<Candidate> candidates(PlayerInventory inv) {
        List<Candidate> result = new ArrayList<>();
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < loadout.slotCount(kind); i++) {
                ItemSpec spec = loadout.get(kind, i);
                if (spec != null && spec.isRepairable()) {
                    result.add(new Candidate(Target.equipped(kind, i), spec, loadout.getState(kind, i)));
                }
            }
        }
        for (PlacedItem item : inv.getGrid().items()) {
            if (item.getSpec().isRepairable()) {
                result.add(new Candidate(Target.grid(item.getX(), item.getY()), item.getSpec(), item.getState()));
            }
        }
        return result;
    }

    /** Подходящий ремнабор в рюкзаке (с наименьшим остатком, чтобы сначала дорабатывать начатые) или null. */
    public static PlacedItem findKit(PlayerInventory inv, ItemSpec gear) {
        PlacedItem best = null;
        for (PlacedItem item : inv.getGrid().items()) {
            if (kitFits(gear, item.getSpec()) && item.getCondition() > 0.0F && (best == null || item.getCondition() < best.getCondition())) {
                best = item;
            }
        }
        return best;
    }

    /** Есть ли для предмета подходящий ремнабор. */
    public static boolean hasKit(PlayerInventory inv, ItemSpec gear) {
        return findKit(inv, gear) != null;
    }

    /**
     * Начинает ремонт: забирает предмет и ремнабор. Возвращает {@link Ticket} или null (причина в {@code failure[0]}, если массив не null).
     * Если не вышло, у игрока ничего не изменилось.
     */
    public static Ticket begin(PlayerInventory inv, Target target, Failure[] failure) {
        ItemSpec gear;
        ItemState state;
        if (target.isEquipped()) {
            gear = inv.getLoadout().get(target.getKind(), target.getIndex());
            state = inv.getLoadout().getState(target.getKind(), target.getIndex());
        } else {
            PlacedItem placed = inv.getGrid().itemAt(target.getX(), target.getY());
            gear = placed == null ? null : placed.getSpec();
            state = placed == null ? ItemState.NEW : placed.getState();
        }
        if (gear == null || !gear.isRepairable()) {
            return fail(failure, Failure.NO_TARGET);
        }
        if (state.getCondition() >= Condition.MAX) {
            return fail(failure, Failure.FULL);
        }
        PlacedItem kitItem = findKit(inv, gear);
        if (kitItem == null) {
            return fail(failure, Failure.NO_KIT);
        }
        Ticket ticket = new Ticket(target, gear, state, kitItem.getSpec(), kitItem.getState(), kitItem.getX(), kitItem.getY());
        inv.getGrid().remove(kitItem.getX(), kitItem.getY(), 1);
        if (target.isEquipped()) {
            inv.getLoadout().unequip(target.getKind(), target.getIndex());
        } else {
            inv.getGrid().remove(target.getX(), target.getY(), 1);
        }
        return ticket;
    }

    private static Ticket fail(Failure[] out, Failure reason) {
        if (out != null && out.length > 0) {
            out[0] = reason;
        }
        return null;
    }

    /** Заканчивает ремонт: возвращает предмет починенным и ремнабор с одним использованием меньше. Что не поместилось, в списке. */
    public static List<Leftover> finish(PlayerInventory inv, Ticket ticket) {
        return give(inv, ticket, ticket.repairedState(), ticket.kitState.withCondition(ticket.kitAfter()));
    }

    /** Отменяет ремонт: предмет и ремнабор возвращаются как были. */
    public static List<Leftover> cancel(PlayerInventory inv, Ticket ticket) {
        return give(inv, ticket, ticket.gearState, ticket.kitState);
    }

    private static List<Leftover> give(PlayerInventory inv, Ticket ticket, ItemState gearState, ItemState kitState) {
        List<Leftover> left = new ArrayList<>();
        InventoryGrid grid = inv.getGrid();
        boolean back = ticket.target.isEquipped()
                && inv.getLoadout().equip(ticket.gear, ticket.target.getKind(), ticket.target.getIndex(), gearState);
        if (!back) {
            boolean placed = !ticket.target.isEquipped()
                    && grid.place(ticket.gear, 1, ticket.target.getX(), ticket.target.getY(), false, gearState);
            if (!placed && grid.add(ticket.gear, 1, gearState) > 0) {
                left.add(new Leftover(ticket.gear, gearState));
            }
        }
        if (kitState.getCondition() > 0.0F && !grid.place(ticket.kit, 1, ticket.kitX, ticket.kitY, false, kitState)
                && grid.add(ticket.kit, 1, kitState) > 0) {
            left.add(new Leftover(ticket.kit, kitState));
        }
        return left;
    }
}
