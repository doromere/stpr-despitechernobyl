package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Быстрое применение предметов: какой предмет взять по короткому нажатию «аптечка» и что показывать в круговом меню.
 * Это правила (ядро): без Minecraft.
 */
public final class QuickUse {

    private QuickUse() {
    }

    /**
     * Выбирает лечащий предмет для короткого нажатия. Берётся самый экономный: из тех, что закрывают недостающее здоровье целиком,
     * самый слабый; если ни один не закрывает, самый сильный. Если здоровье полное или лечащих предметов нет, возвращает null.
     */
    public static ItemSpec chooseHealing(Collection<ItemSpec> candidates, double missingHealth) {
        if (!(missingHealth > 1.0e-6)) {
            return null;
        }
        ItemSpec enough = null;
        ItemSpec strongest = null;
        for (ItemSpec spec : candidates) {
            if (spec.getHeal() <= 0.0) {
                continue;
            }
            if (spec.getHeal() >= missingHealth - 1.0e-9 && (enough == null || better(spec, enough, true))) {
                enough = spec;
            }
            if (strongest == null || better(spec, strongest, false)) {
                strongest = spec;
            }
        }
        return enough != null ? enough : strongest;
    }

    /**
     * Выбор предмета для короткого нажатия C (решение автора 2026-12-04):
     * сначала выбираются аптечки (не бинты), и только если аптечки закончились — в ход идёт бинт.
     * Бинтом считается предмет, который в основном останавливает кровотечение ({@code bleedCure >= 50}).
     */
    public static ItemSpec chooseQuickHeal(Collection<ItemSpec> candidates, double missingHealth, boolean bleeding) {
        if (!(missingHealth > 1.0e-6) && !bleeding) {
            return null;
        }
        List<ItemSpec> medkits = new ArrayList<>();
        List<ItemSpec> bandages = new ArrayList<>();
        for (ItemSpec spec : candidates) {
            if (spec.getHeal() <= 0.0 && spec.getBleedCure() <= 0.0) {
                continue;
            }
            if (isBandage(spec)) {
                bandages.add(spec);
            } else if (spec.getHeal() > 0.0) {
                medkits.add(spec);
            }
        }
        if (missingHealth > 1.0e-6 && !medkits.isEmpty()) {
            return chooseHealing(medkits, missingHealth);
        }
        if (missingHealth > 1.0e-6 && !bandages.isEmpty()) {
            return chooseHealing(bandages, missingHealth);
        }
        if (bleeding && !medkits.isEmpty()) {
            // при полном HP и наличии аптечки: по правилу автора на C бинт не применяется, пока не кончится аптечка
            return null;
        }
        if (bleeding && !bandages.isEmpty()) {
            ItemSpec best = null;
            for (ItemSpec b : bandages) {
                if (best == null || b.getBleedCure() > best.getBleedCure()) {
                    best = b;
                }
            }
            return best;
        }
        return null;
    }

    /** Предмет в первую очередь от кровотечения (бинт), а не основная аптечка. */
    public static boolean isBandage(ItemSpec spec) {
        return spec != null && spec.getBleedCure() >= 50.0;
    }

    /** Лучше ли {@code a}, чем {@code b}: меньше лечит (для «самого слабого») или больше (для «самого сильного»); при равенстве по имени. */
    private static boolean better(ItemSpec a, ItemSpec b, boolean weakest) {
        int c = Double.compare(a.getHeal(), b.getHeal());
        if (c == 0) {
            return a.getId().compareTo(b.getId()) < 0;
        }
        return weakest ? c < 0 : c > 0;
    }

    /** Сначала лечащие, потом лечащие радиацию, потом антидоты, потом пси-блокаторы, потом охлаждающие гели, потом еда. */
    static int category(ItemSpec spec) {
        if (spec.getHeal() > 0.0) {
            return 0;
        }
        if (spec.getRadiationCure() > 0.0) {
            return 1;
        }
        if (spec.getToxicCure() > 0.0) {
            return 2;
        }
        if (spec.getPsiCure() > 0.0) {
            return 3;
        }
        if (spec.getThermalCure() > 0.0) {
            return 4;
        }
        return 5;
    }

    /**
     * Предметы для кругового меню: разные применяемые предметы из рюкзака (каждый вид один раз), не больше {@code maxItems}.
     * Порядок постоянный (лечащие от слабых к сильным, потом антирад, потом еда, внутри по названию), чтобы предмет всегда
     * оказывался в одном и том же месте круга.
     */
    public static List<ItemSpec> wheelItems(InventoryGrid grid, int maxItems) {
        List<ItemSpec> specs = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PlacedItem item : grid.items()) {
            if (item.getSpec().isUsable() && seen.add(item.getSpec().getId())) {
                specs.add(item.getSpec());
            }
        }
        Collections.sort(specs, new Comparator<ItemSpec>() {
            @Override
            public int compare(ItemSpec a, ItemSpec b) {
                int c = Integer.compare(category(a), category(b));
                if (c == 0 && category(a) == 0) {
                    c = Double.compare(a.getHeal(), b.getHeal());
                }
                return c != 0 ? c : a.getId().compareTo(b.getId());
            }
        });
        return specs.size() > maxItems ? new ArrayList<>(specs.subList(0, Math.max(0, maxItems))) : specs;
    }

    /** Лечащие предметы, которые сейчас лежат в рюкзаке (каждый вид один раз). */
    public static List<ItemSpec> healingItems(InventoryGrid grid) {
        List<ItemSpec> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PlacedItem item : grid.items()) {
            if ((item.getSpec().getHeal() > 0.0 || item.getSpec().getBleedCure() > 0.0) && seen.add(item.getSpec().getId())) {
                result.add(item.getSpec());
            }
        }
        return result;
    }
}
