package ru.despitechernobyl.core.inventory;

import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Всё снаряжение игрока: сетка с лутом, слоты экипировки и вес/перегруз.
 * Операции «из сетки в слот» и «из слота в сетку» атомарны: либо выполнены целиком, либо ничего не изменилось.
 * Это правила (ядро): без Minecraft; сервер вызывает их по запросам клиента.
 */
public final class PlayerInventory {

    private final InventoryGrid grid;
    private final EquipmentLoadout loadout;
    private final EncumbranceSettings settings;

    public PlayerInventory() {
        this(new InventoryGrid(InventoryDefaults.GRID_WIDTH, InventoryDefaults.GRID_HEIGHT, InventoryDefaults.ALLOW_ROTATION),
                new EquipmentLoadout(), EncumbranceSettings.defaults());
    }

    public PlayerInventory(InventoryGrid grid, EquipmentLoadout loadout, EncumbranceSettings settings) {
        this.grid = grid;
        this.loadout = loadout;
        this.settings = settings;
    }

    public InventoryGrid getGrid() {
        return grid;
    }

    public EquipmentLoadout getLoadout() {
        return loadout;
    }

    /** Выполняет запрос клиента. true, если что-то изменилось; иначе инвентарь остался как был. */
    public boolean apply(InventoryAction action) {
        switch (action.getType()) {
            case MOVE: {
                MoveResult r = grid.moveCount(action.fromX(), action.fromY(), action.toX(), action.toY(), action.isRotated(), action.getCount());
                return r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
            }
            case ROTATE:
                return grid.rotate(action.fromX(), action.fromY()) == MoveResult.MOVED;
            case SORT:
                return GridSorter.sort(grid);
            case EQUIP:
                return equipFromGrid(action.fromX(), action.fromY(), action.kind(), action.slot());
            case UNEQUIP:
                return unequipToGrid(action.kind(), action.slot());
            default: // DROP выполняет слой Minecraft (предмет нужно создать в мире), см. takeStack
                return false;
        }
    }

    /** Забирает стопку целиком из клетки (x, y) и возвращает её (или null, если там пусто). Для выбрасывания в мир. */
    public PlacedItem takeStack(int x, int y) {
        PlacedItem item = grid.itemAt(x, y);
        if (item == null) {
            return null;
        }
        grid.remove(x, y, item.getCount());
        return item;
    }

    /**
     * Забирает из стопки в клетке (x, y) {@code count} штук (меньше 1 или больше, чем есть: всю стопку).
     * Возвращает забранное (положение в сетке в результате прежнее) или null, если клетка пуста.
     */
    public PlacedItem takeStack(int x, int y, int count) {
        PlacedItem item = grid.itemAt(x, y);
        if (item == null) {
            return null;
        }
        int n = count < 1 || count >= item.getCount() ? item.getCount() : count;
        grid.remove(x, y, n);
        return new PlacedItem(item.getSpec(), n, item.getX(), item.getY(), item.isRotated(), item.getState());
    }

    /** Расходует одну штуку предмета {@code id} из первой найденной стопки. false, если такого предмета в сетке нет. */
    public boolean consumeOne(String id) {
        for (PlacedItem item : grid.items()) {
            if (item.getSpec().getId().equals(id)) {
                grid.remove(item.getX(), item.getY(), 1);
                return true;
            }
        }
        return false;
    }

    /** Надевает предмет из клетки сетки в слот. Надеть можно только одиночный предмет. */
    public boolean equipFromGrid(int cellX, int cellY, SlotKind kind, int slotIndex) {
        PlacedItem placed = grid.itemAt(cellX, cellY);
        if (placed == null || placed.getCount() != 1 || !loadout.canEquip(placed.getSpec(), kind, slotIndex)) {
            return false;
        }
        grid.remove(cellX, cellY, 1);
        return loadout.equip(placed.getSpec(), kind, slotIndex, placed.getState());
    }

    /** Снимает предмет в сетку. Если в сетке нет места, остаётся надетым (false). */
    public boolean unequipToGrid(SlotKind kind, int slotIndex) {
        ItemSpec spec = loadout.get(kind, slotIndex);
        if (spec == null || grid.findSpace(spec) == null) {
            return false;
        }
        ItemState state = loadout.getState(kind, slotIndex);
        loadout.unequip(kind, slotIndex);
        return grid.add(spec, 1, state) == 0;
    }

    /** Вместимость и выносливость: тело плюс бонусы всей надетой экипировки (рюкзак, модули). */
    public CarryProfile carryProfile() {
        return CarryProfile.of(InventoryDefaults.BASE_CAPACITY, InventoryDefaults.BASE_STAMINA,
                loadout.totalCapacityBonus(), loadout.totalStaminaBonus());
    }

    /** Вес сетки и надетого. */
    public double totalWeight() {
        return grid.totalWeight() + loadout.totalWeight();
    }

    /** Предел веса, при котором идти нельзя (вместимость плюс буфер перегруза). */
    public double hardLimit() {
        return settings.hardLimit(carryProfile().getCapacity());
    }

    /** Рейтинг защиты от опасности со всей экипировки. */
    public double protectionRating(HazardType type) {
        return loadout.totalProtection(type);
    }

    /** Пулестойкость всей надетой брони в процентах (снижение урона от пуль и снарядов). */
    public double bulletResistance() {
        return loadout.totalBulletResistance();
    }

    public Encumbrance encumbrance() {
        return Encumbrance.evaluate(totalWeight(), carryProfile(), settings);
    }
}
