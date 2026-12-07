package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.List;
import ru.despitechernobyl.core.artifact.ArtifactBuild;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Всё снаряжение игрока: сетка с лутом, слоты экипировки и вес/перегруз.
 * Операции «из сетки в слот» и «из слота в сетку» атомарны: либо выполнены целиком, либо ничего не изменилось.
 * Это правила (ядро): без Minecraft; сервер вызывает их по запросам клиента.
 */
public final class PlayerInventory {

    /** Число слотов быстрого доступа (F1..F5). Изначально все пустые — назначает сам игрок. */
    public static final int QUICK_SLOT_COUNT = 5;

    private final InventoryGrid grid;
    private final EquipmentLoadout loadout;
    private final EncumbranceSettings settings;
    private final String[] quickSlots = new String[QUICK_SLOT_COUNT];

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
            case SET_QUICK_SLOT:
                return assignQuickSlotFromGrid(action.fromX(), action.fromY(), action.slot());
            case CLEAR_QUICK_SLOT:
                return clearQuickSlot(action.slot());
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

    /**
     * Снимает предмет в сетку. Если в сетке нет места, остаётся надетым (false). Контейнер артефактов снимается вместе с артефактами: сначала они
     * уходят в сетку (ячеек у снятого контейнера нет), и если места не хватает хотя бы для одного, всё остаётся как было.
     */
    public boolean unequipToGrid(SlotKind kind, int slotIndex) {
        ItemSpec spec = loadout.get(kind, slotIndex);
        if (spec == null) {
            return false;
        }
        List<int[]> movedCells = new ArrayList<>(); // куда в сетку ушли артефакты: x, y, номер ячейки
        List<ItemState> movedStates = new ArrayList<>();
        List<ItemSpec> movedSpecs = new ArrayList<>();
        if (kind == SlotKind.BACKPACK && spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER) {
            for (int i = 0; i < loadout.slotCount(SlotKind.ARTIFACT); i++) {
                ItemSpec artifact = loadout.get(SlotKind.ARTIFACT, i);
                if (artifact == null) {
                    continue;
                }
                ItemState state = loadout.getState(SlotKind.ARTIFACT, i);
                Placement place = grid.findSpace(artifact);
                if (place == null || !grid.place(artifact, 1, place.x, place.y, place.rotated, state)) {
                    rollbackArtifacts(movedCells, movedSpecs, movedStates);
                    return false;
                }
                loadout.unequip(SlotKind.ARTIFACT, i);
                movedCells.add(new int[] {place.x, place.y, i});
                movedSpecs.add(artifact);
                movedStates.add(state);
            }
        }
        if (grid.findSpace(spec) == null) {
            rollbackArtifacts(movedCells, movedSpecs, movedStates);
            return false;
        }
        ItemState state = loadout.getState(kind, slotIndex);
        loadout.unequip(kind, slotIndex);
        return grid.add(spec, 1, state) == 0;
    }

    /** Возвращает артефакты из сетки в ячейки, если снять контейнер не удалось. */
    private void rollbackArtifacts(List<int[]> cells, List<ItemSpec> specs, List<ItemState> states) {
        for (int k = cells.size() - 1; k >= 0; k--) {
            int[] c = cells.get(k);
            grid.remove(c[0], c[1], 1);
            loadout.equip(specs.get(k), SlotKind.ARTIFACT, c[2], states.get(k));
        }
    }

    /**
     * Вместимость и выносливость: тело плюс бонусы всей надетой экипировки (рюкзак, модули) плюс артефакты (у них бонус может быть и отрицательным,
     * но вместимость не падает ниже {@link #MIN_CAPACITY}, а выносливость ниже {@link #MIN_STAMINA}).
     */
    public CarryProfile carryProfile() {
        ArtifactBuild artifacts = loadout.artifactBuild();
        double capacity = InventoryDefaults.BASE_CAPACITY + Math.max(0.0, loadout.totalCapacityBonus()) + artifacts.capacityBonus();
        double stamina = InventoryDefaults.BASE_STAMINA + Math.max(0.0, loadout.totalStaminaBonus()) + artifacts.staminaBonus();
        return new CarryProfile(Math.max(MIN_CAPACITY, capacity), Math.max(MIN_STAMINA, stamina));
    }

    /** Меньше этой вместимости (кг) игрока не сделать никакими минусами. */
    public static final double MIN_CAPACITY = 20.0;
    /** Меньше этого запаса выносливости не сделать никакими минусами. */
    public static final double MIN_STAMINA = 20.0;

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

    /** Защита надетой брони от кровотечения в процентах (снижает шанс и силу раны при ударе). */
    public double bleedProtection() {
        return loadout.totalBleedProtection();
    }

    public Encumbrance encumbrance() {
        return Encumbrance.evaluate(totalWeight(), carryProfile(), settings);
    }

    /** ID предмета, назначенного игроком в быстрый слот {@code index} (0..4), или null, если слот пуст. */
    public String getQuickSlot(int index) {
        if (index < 0 || index >= QUICK_SLOT_COUNT) {
            return null;
        }
        return quickSlots[index];
    }

    /** Назначает ID предмета в быстрый слот {@code index} (0..4). Если этот предмет был в другом слоте, переносит его. */
    public boolean setQuickSlot(int index, String itemId) {
        if (index < 0 || index >= QUICK_SLOT_COUNT) {
            return false;
        }
        String clean = (itemId == null || itemId.trim().isEmpty()) ? null : itemId.trim();
        if (clean != null) {
            for (int i = 0; i < QUICK_SLOT_COUNT; i++) {
                if (i != index && clean.equals(quickSlots[i])) {
                    quickSlots[i] = null;
                }
            }
        }
        quickSlots[index] = clean;
        return true;
    }

    /** Очищает быстрый слот {@code index} (0..4). */
    public boolean clearQuickSlot(int index) {
        if (index < 0 || index >= QUICK_SLOT_COUNT || quickSlots[index] == null) {
            return false;
        }
        quickSlots[index] = null;
        return true;
    }

    /** Назначает применяемый предмет из клетки сетки (x, y) в быстрый слот {@code slotIndex} (0..4). */
    public boolean assignQuickSlotFromGrid(int cellX, int cellY, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= QUICK_SLOT_COUNT) {
            return false;
        }
        PlacedItem item = grid.itemAt(cellX, cellY);
        if (item == null || !item.getSpec().isUsable()) {
            return false;
        }
        return setQuickSlot(slotIndex, item.getSpec().getId());
    }

    /** Сколько всего штук предмета {@code itemId} сейчас лежит в рюкзаке игрока. */
    public int countInGrid(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (PlacedItem item : grid.items()) {
            if (itemId.equals(item.getSpec().getId())) {
                total += item.getCount();
            }
        }
        return total;
    }
}
