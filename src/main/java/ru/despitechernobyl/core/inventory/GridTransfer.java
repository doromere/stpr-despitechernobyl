package ru.despitechernobyl.core.inventory;

/**
 * Перенос стопок между двумя сетками (контейнер и рюкзак). Правила те же, что внутри одной сетки: границы, занятость,
 * слияние одинаковых стопок до предела. Все проверки здесь, поэтому сервер может доверять только результату.
 */
public final class GridTransfer {

    /** Вместо координаты назначения: положить автоматически (в первое подходящее место, доливая неполные стопки). */
    public static final int AUTO = -1;

    private GridTransfer() {
    }

    /**
     * Переносит стопку из клетки (fromX, fromY) сетки {@code from} в {@code to}: левым верхним углом в (toX, toY) или автоматически.
     * Результат: MOVED (всё перенесено), MERGED (влилось в стопку), PARTIAL (перенесена часть), BLOCKED (не вышло, ничего не изменилось),
     * INVALID (нет такого предмета или координаты неверны).
     */
    public static MoveResult transfer(InventoryGrid from, int fromX, int fromY, InventoryGrid to, int toX, int toY) {
        PlacedItem item = from.itemAt(fromX, fromY);
        if (item == null || from == to) {
            return MoveResult.INVALID;
        }
        ItemSpec spec = item.getSpec();
        int count = item.getCount();
        if (toX == AUTO || toY == AUTO) {
            int left = to.add(spec, count);
            int moved = count - left;
            if (moved == 0) {
                return MoveResult.BLOCKED;
            }
            from.remove(item.getX(), item.getY(), moved);
            return left == 0 ? MoveResult.MOVED : MoveResult.PARTIAL;
        }
        if (toX < 0 || toY < 0 || toX >= to.getWidth() || toY >= to.getHeight()) {
            return MoveResult.INVALID;
        }
        PlacedItem target = to.itemAt(toX, toY);
        if (target != null) {
            if (!target.getSpec().getId().equals(spec.getId()) || target.getCount() >= spec.getMaxStack()) {
                return MoveResult.BLOCKED;
            }
            int moved = Math.min(spec.getMaxStack() - target.getCount(), count);
            // доливаем через add: он сам найдёт неполную стопку этого предмета
            int left = to.add(spec, moved);
            moved -= left;
            if (moved == 0) {
                return MoveResult.BLOCKED;
            }
            from.remove(item.getX(), item.getY(), moved);
            return moved == count ? MoveResult.MERGED : MoveResult.PARTIAL;
        }
        if (!to.place(spec, count, toX, toY, item.isRotated())) {
            return MoveResult.BLOCKED;
        }
        from.remove(item.getX(), item.getY(), count);
        return MoveResult.MOVED;
    }

    /** Переносит всё, что поместится, из {@code from} в {@code to}. Возвращает, сколько стопок удалось перенести хотя бы частично. */
    public static int transferAll(InventoryGrid from, InventoryGrid to) {
        int touched = 0;
        for (PlacedItem item : from.items()) {
            MoveResult r = transfer(from, item.getX(), item.getY(), to, AUTO, AUTO);
            if (r == MoveResult.MOVED || r == MoveResult.PARTIAL || r == MoveResult.MERGED) {
                touched++;
            }
        }
        return touched;
    }
}
