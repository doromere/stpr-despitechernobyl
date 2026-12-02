package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ru.despitechernobyl.core.upgrade.ArmorStats;

/**
 * Инвентарь-сетка: предмет занимает прямоугольник клеток (ширина × высота), стопки одинаковых предметов объединяются.
 * Это правила (ядро): без Minecraft. Все операции проверяют границы и занятость, поэтому сервер может доверять
 * только результату этих методов, а не координатам от клиента.
 *
 * Не потокобезопасен: используется из главного потока игры.
 */
public final class InventoryGrid {

    private static final double WEIGHT_EPS = 1e-6;

    private final int width;
    private final int height;
    private final boolean allowRotation;
    private final double maxWeight; // <= 0: без ограничения веса (рюкзак и обычные ящики)
    private final PlacedItem[][] cells; // [x][y], ссылка на стопку, занимающую клетку
    private final List<PlacedItem> items = new ArrayList<>();

    public InventoryGrid(int width, int height, boolean allowRotation) {
        this(width, height, allowRotation, 0.0);
    }

    public InventoryGrid(int width, int height, boolean allowRotation, double maxWeight) {
        if (width < 1 || height < 1 || width > 64 || height > 64) {
            throw new IllegalArgumentException("grid size must be 1..64: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.allowRotation = allowRotation;
        this.maxWeight = maxWeight > 0.0 && !Double.isNaN(maxWeight) ? maxWeight : 0.0;
        this.cells = new PlacedItem[width][height];
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isRotationAllowed() {
        return allowRotation;
    }

    /** Предельный вес сетки в кг (0 или меньше = ограничения нет). */
    public double getMaxWeight() {
        return maxWeight;
    }

    public boolean hasWeightLimit() {
        return maxWeight > 0.0;
    }

    public double remainingWeight() {
        return maxWeight <= 0.0 ? Double.POSITIVE_INFINITY : Math.max(0.0, maxWeight - totalWeight());
    }

    /** Вес 1 шт. предмета с учётом модификаций веса (например, облегчения брони). */
    public static double unitWeight(ItemSpec spec, ItemState state) {
        if (spec == null) {
            return 0.0;
        }
        ItemState safe = state == null ? ItemState.NEW : state.normalizedFor(spec);
        return Math.max(0.0, spec.getWeight() * ArmorStats.weightFactor(spec, safe));
    }

    public boolean canFitWeight(ItemSpec spec, int count, ItemState state) {
        if (maxWeight <= 0.0 || count <= 0) {
            return true;
        }
        return totalWeight() + unitWeight(spec, state) * count <= maxWeight + WEIGHT_EPS;
    }

    public int maxFitByWeight(ItemSpec spec, ItemState state, int maxCount) {
        if (maxCount <= 0) {
            return 0;
        }
        if (maxWeight <= 0.0) {
            return maxCount;
        }
        double unit = unitWeight(spec, state);
        if (unit <= 0.0) {
            return maxCount;
        }
        double room = Math.max(0.0, maxWeight - totalWeight() + WEIGHT_EPS);
        return Math.min(maxCount, (int) Math.floor(room / unit));
    }

    /** Копия сетки с тем же размером, пределом веса и содержимым (без повторной проверки веса). */
    public InventoryGrid copy() {
        InventoryGrid clone = new InventoryGrid(width, height, allowRotation, maxWeight);
        for (PlacedItem item : items) {
            clone.insert(item);
        }
        return clone;
    }

    /** Стопка, занимающая клетку (x, y), или null (в том числе за пределами сетки). */
    public PlacedItem itemAt(int x, int y) {
        return inBounds(x, y) ? cells[x][y] : null;
    }

    /** Копия списка стопок в порядке добавления. */
    public List<PlacedItem> items() {
        return Collections.unmodifiableList(new ArrayList<>(items));
    }

    public int freeCells() {
        int free = 0;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (cells[x][y] == null) {
                    free++;
                }
            }
        }
        return free;
    }

    /** Помещается ли предмет с левым верхним углом (x, y): внутри сетки и все клетки свободны. */
    public boolean canPlace(ItemSpec spec, int x, int y, boolean rotated) {
        return canPlaceIgnoring(spec, x, y, rotated, null);
    }

    /** Кладёт стопку в точное место (новый предмет, состояние 100%). false, если не помещается или данные неверны. */
    public boolean place(ItemSpec spec, int count, int x, int y, boolean rotated) {
        return place(spec, count, x, y, rotated, Condition.MAX);
    }

    /** То же с состоянием в процентах (у предметов без износа оно игнорируется). */
    public boolean place(ItemSpec spec, int count, int x, int y, boolean rotated, float condition) {
        return place(spec, count, x, y, rotated, ItemState.of(condition));
    }

    /** То же с полным состоянием (износ, ступень, модификации). */
    public boolean place(ItemSpec spec, int count, int x, int y, boolean rotated, ItemState state) {
        return placeInternal(spec, count, x, y, rotated, state, true);
    }

    /** Размещение при загрузке сохранения (игнорирует возможное уменьшение maxWeight в настройках). */
    boolean placeLoaded(ItemSpec spec, int count, int x, int y, boolean rotated, ItemState state) {
        return placeInternal(spec, count, x, y, rotated, state, false);
    }

    private boolean placeInternal(ItemSpec spec, int count, int x, int y, boolean rotated, ItemState state, boolean checkWeight) {
        if (spec == null || count < 1 || count > spec.getMaxStack() || !rotationValid(spec, rotated)) {
            return false;
        }
        if (!canPlace(spec, x, y, rotated)) {
            return false;
        }
        if (checkWeight && !canFitWeight(spec, count, state)) {
            return false;
        }
        insert(new PlacedItem(spec, count, x, y, rotated, state));
        return true;
    }

    /**
     * Первое подходящее место (слева направо, сверху вниз). Сначала без поворота, потом с поворотом,
     * если поворот разрешён и предмет поворачиваемый. Возвращает null, если места нет.
     */
    public Placement findSpace(ItemSpec spec) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (canPlace(spec, x, y, false)) {
                    return new Placement(x, y, false);
                }
                if (canRotate(spec) && spec.getWidth() != spec.getHeight() && canPlace(spec, x, y, true)) {
                    return new Placement(x, y, true);
                }
            }
        }
        return null;
    }

    /**
     * Добавляет предметы автоматически: сначала доливает неполные стопки того же предмета, потом создаёт новые стопки
     * в свободных местах. Возвращает, сколько НЕ поместилось (0 = всё добавлено).
     */
    public int add(ItemSpec spec, int count) {
        return add(spec, count, Condition.MAX);
    }

    /**
     * То же с состоянием в процентах: доливаются только стопки того же предмета с тем же состоянием
     * (предметы с износом одиночные, поэтому на деле каждый занимает своё место).
     */
    public int add(ItemSpec spec, int count, float condition) {
        return add(spec, count, ItemState.of(condition));
    }

    /** То же с полным состоянием предмета. */
    public int add(ItemSpec spec, int count, ItemState state) {
        return addInternal(spec, count, state, true);
    }

    /** Автодобавление при загрузке сохранения (без обрезки по новому maxWeight). */
    int addLoaded(ItemSpec spec, int count, ItemState state) {
        return addInternal(spec, count, state, false);
    }

    private int addInternal(ItemSpec spec, int count, ItemState state, boolean checkWeight) {
        if (spec == null || count < 1) {
            return Math.max(count, 0);
        }
        int fit = checkWeight ? maxFitByWeight(spec, state, count) : count;
        int left = fit;
        for (PlacedItem item : new ArrayList<>(items)) {
            if (left == 0) {
                break;
            }
            if (sameItem(item, spec, state) && item.getCount() < spec.getMaxStack()) {
                int add = Math.min(left, spec.getMaxStack() - item.getCount());
                replace(item, item.withCount(item.getCount() + add));
                left -= add;
            }
        }
        while (left > 0) {
            Placement p = findSpace(spec);
            if (p == null) {
                break;
            }
            int put = Math.min(left, spec.getMaxStack());
            insert(new PlacedItem(spec, put, p.x, p.y, p.rotated, state));
            left -= put;
        }
        return count - (fit - left);
    }

    /** Забирает до {@code count} предметов из стопки в клетке (x, y). Возвращает, сколько забрано. */
    public int remove(int x, int y, int count) {
        PlacedItem item = itemAt(x, y);
        if (item == null || count < 1) {
            return 0;
        }
        int taken = Math.min(count, item.getCount());
        if (taken == item.getCount()) {
            erase(item);
        } else {
            replace(item, item.withCount(item.getCount() - taken));
        }
        return taken;
    }

    /**
     * Переносит стопку, лежащую в клетке (fromX, fromY), так, чтобы её левый верхний угол оказался в (toX, toY).
     * Если в целевой клетке лежит стопка того же предмета, стопки сливаются (до предела стопки).
     * Обмен местами с другим предметом не поддерживается (BLOCKED).
     */
    public MoveResult move(int fromX, int fromY, int toX, int toY, boolean rotated) {
        PlacedItem item = itemAt(fromX, fromY);
        if (item == null || !inBounds(toX, toY) || !rotationValid(item.getSpec(), rotated)) {
            return MoveResult.INVALID;
        }
        PlacedItem target = cells[toX][toY];
        if (target != null && target != item) {
            if (sameItem(target, item.getSpec(), item.getState()) && target.getCount() < item.getSpec().getMaxStack()) {
                int room = item.getSpec().getMaxStack() - target.getCount();
                int moved = Math.min(room, item.getCount());
                replace(target, target.withCount(target.getCount() + moved));
                if (moved == item.getCount()) {
                    erase(item);
                    return MoveResult.MERGED;
                }
                replace(item, item.withCount(item.getCount() - moved));
                return MoveResult.PARTIAL;
            }
            return MoveResult.BLOCKED;
        }
        if (!canPlaceIgnoring(item.getSpec(), toX, toY, rotated, item)) {
            return MoveResult.BLOCKED;
        }
        replace(item, item.movedTo(toX, toY, rotated));
        return MoveResult.MOVED;
    }

    /**
     * Переносит только {@code count} штук из стопки в клетке (fromX, fromY): в пустое место (новая стопка) или в стопку того же предмета.
     * Если {@code count} не меньше размера стопки, это обычный перенос {@link #move}. Остаток остаётся на старом месте.
     * Результат: MOVED (новая стопка), PARTIAL (долито в существующую), BLOCKED (нет места), INVALID (неверные данные).
     */
    public MoveResult moveCount(int fromX, int fromY, int toX, int toY, boolean rotated, int count) {
        PlacedItem item = itemAt(fromX, fromY);
        if (item == null || !inBounds(toX, toY) || !rotationValid(item.getSpec(), rotated)) {
            return MoveResult.INVALID;
        }
        if (count < 1 || count >= item.getCount()) {
            return move(fromX, fromY, toX, toY, rotated);
        }
        PlacedItem target = cells[toX][toY];
        if (target == item) {
            return MoveResult.BLOCKED;
        }
        if (target != null) {
            if (!sameItem(target, item.getSpec(), item.getState()) || target.getCount() >= item.getSpec().getMaxStack()) {
                return MoveResult.BLOCKED;
            }
            int moved = Math.min(count, item.getSpec().getMaxStack() - target.getCount());
            replace(target, target.withCount(target.getCount() + moved));
            replace(item, item.withCount(item.getCount() - moved));
            return MoveResult.PARTIAL;
        }
        if (!canPlace(item.getSpec(), toX, toY, rotated)) {
            return MoveResult.BLOCKED;
        }
        replace(item, item.withCount(item.getCount() - count));
        insert(new PlacedItem(item.getSpec(), count, toX, toY, rotated, item.getState()));
        return MoveResult.MOVED;
    }

    /** Заменяет всё содержимое содержимым другой сетки того же размера (для сортировки: готовый результат подставляется целиком). */
    void replaceWith(InventoryGrid other) {
        if (other.width != width || other.height != height) {
            throw new IllegalArgumentException("grid sizes differ");
        }
        for (PlacedItem item : new ArrayList<>(items)) {
            erase(item);
        }
        for (PlacedItem item : other.items) {
            insert(item);
        }
    }

    /** Поворачивает стопку на месте (левый верхний угол остаётся). BLOCKED, если повёрнутой не хватает места. */
    public MoveResult rotate(int x, int y) {
        PlacedItem item = itemAt(x, y);
        if (item == null || !canRotate(item.getSpec())) {
            return MoveResult.INVALID;
        }
        boolean flipped = !item.isRotated();
        if (!canPlaceIgnoring(item.getSpec(), item.getX(), item.getY(), flipped, item)) {
            return MoveResult.BLOCKED;
        }
        replace(item, item.movedTo(item.getX(), item.getY(), flipped));
        return MoveResult.MOVED;
    }

    /** Меняет состояние предмета в клетке (x, y), например при ремонте. false, если там пусто или у предмета нет износа. */
    public boolean setCondition(int x, int y, float condition) {
        PlacedItem item = itemAt(x, y);
        if (item == null || !item.getSpec().hasCondition()) {
            return false;
        }
        replace(item, item.withState(item.getState().withCondition(condition)));
        return true;
    }

    /** Заменяет состояние предмета в клетке (x, y) целиком (износ, ступень, модификации). false, если там пусто. */
    public boolean setState(int x, int y, ItemState state) {
        PlacedItem item = itemAt(x, y);
        if (item == null) {
            return false;
        }
        replace(item, item.withState(state));
        return true;
    }

    /** Суммарный вес (вес предмета × количество). */
    public double totalWeight() {
        double sum = 0.0;
        for (PlacedItem item : items) {
            sum += item.getSpec().getWeight() * item.getCount() * ArmorStats.weightFactor(item.getSpec(), item.getState());
        }
        return sum;
    }

    /** Сколько всего предметов с таким id. */
    public int totalCount(String id) {
        int sum = 0;
        for (PlacedItem item : items) {
            if (item.getSpec().getId().equals(id)) {
                sum += item.getCount();
            }
        }
        return sum;
    }

    /**
     * Полностью заменяет содержимое сетки элементами из {@code source}.
     * Нужно для атомарных операций (например, сдача квеста с проверкой переполнения схрона).
     */
    public void replaceAllFrom(InventoryGrid source) {
        if (source == null || source == this || source.width != width || source.height != height) {
            return;
        }
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                cells[x][y] = null;
            }
        }
        items.clear();
        for (PlacedItem item : source.items) {
            insert(item);
        }
    }

    // ---------------------------------------------------------------- внутреннее

    private boolean canRotate(ItemSpec spec) {
        return allowRotation && spec.isRotatable();
    }

    private boolean rotationValid(ItemSpec spec, boolean rotated) {
        return !rotated || canRotate(spec);
    }

    private boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    private static boolean sameItem(PlacedItem item, ItemSpec spec, ItemState state) {
        return item.getSpec().getId().equals(spec.getId()) && item.getState().equals(state.normalizedFor(spec));
    }

    private boolean canPlaceIgnoring(ItemSpec spec, int x, int y, boolean rotated, PlacedItem ignore) {
        if (spec == null || !rotationValid(spec, rotated)) {
            return false;
        }
        int w = rotated ? spec.getHeight() : spec.getWidth();
        int h = rotated ? spec.getWidth() : spec.getHeight();
        if (x < 0 || y < 0 || x + w > width || y + h > height) {
            return false;
        }
        for (int cx = x; cx < x + w; cx++) {
            for (int cy = y; cy < y + h; cy++) {
                PlacedItem occupant = cells[cx][cy];
                if (occupant != null && occupant != ignore) {
                    return false;
                }
            }
        }
        return true;
    }

    private void insert(PlacedItem item) {
        items.add(item);
        fill(item, item);
    }

    private void erase(PlacedItem item) {
        items.remove(item);
        fill(item, null);
    }

    private void replace(PlacedItem old, PlacedItem updated) {
        fill(old, null);
        items.set(items.indexOf(old), updated);
        fill(updated, updated);
    }

    private void fill(PlacedItem area, PlacedItem value) {
        for (int cx = area.getX(); cx < area.getX() + area.getWidth(); cx++) {
            for (int cy = area.getY(); cy < area.getY() + area.getHeight(); cy++) {
                cells[cx][cy] = value;
            }
        }
    }
}
