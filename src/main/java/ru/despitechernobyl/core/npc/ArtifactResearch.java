package ru.despitechernobyl.core.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.economy.MoneyBalance;

/**
 * Правила мгновенного изучения артефактов у НПС-учёного.
 * При изучении игрок платит цену по редкости артефакта, а предмет получает случайную
 * эффективность 0..100% и становится личным (не выпадает при смерти).
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactResearch {

    private ArtifactResearch() {
    }

    public static final class Target {
        private final boolean equipped;
        private final int argA;
        private final int argB;

        private Target(boolean equipped, int argA, int argB) {
            this.equipped = equipped;
            this.argA = argA;
            this.argB = argB;
        }

        /** Артефакт в ячейке контейнера на поясе ({@code SlotKind.ARTIFACT}). */
        public static Target equipped(int slotIndex) {
            return new Target(true, slotIndex, 0);
        }

        /** Артефакт в клетке рюкзака (x, y). */
        public static Target grid(int x, int y) {
            return new Target(false, x, y);
        }

        public boolean isEquipped() {
            return equipped;
        }

        public int getArgA() {
            return argA;
        }

        public int getArgB() {
            return argB;
        }
    }

    public static final class Candidate {
        private final Target target;
        private final ItemSpec spec;
        private final ArtifactSpec artifact;
        private final ItemState state;
        private final long price;

        Candidate(Target target, ItemSpec spec, ArtifactSpec artifact, ItemState state, long price) {
            this.target = target;
            this.spec = spec;
            this.artifact = artifact;
            this.state = state;
            this.price = price;
        }

        public Target getTarget() {
            return target;
        }

        public ItemSpec getSpec() {
            return spec;
        }

        public ArtifactSpec getArtifact() {
            return artifact;
        }

        public ItemState getState() {
            return state;
        }

        public long getPrice() {
            return price;
        }

        public boolean isEquipped() {
            return target.isEquipped();
        }

        public boolean isStudied() {
            return state.isStudied();
        }
    }

    public enum Status {
        OK,
        ALREADY_STUDIED,
        NO_FUNDS,
        NO_TARGET
    }

    public static final class Result {
        private final Status status;
        private final ItemSpec spec;
        private final ItemState resultState;
        private final long cost;

        private Result(Status status, ItemSpec spec, ItemState resultState, long cost) {
            this.status = status;
            this.spec = spec;
            this.resultState = resultState;
            this.cost = cost;
        }

        static Result ok(ItemSpec spec, ItemState resultState, long cost) {
            return new Result(Status.OK, spec, resultState, cost);
        }

        static Result alreadyStudied(ItemSpec spec, ItemState state) {
            return new Result(Status.ALREADY_STUDIED, spec, state, 0L);
        }

        static Result noFunds(long needed) {
            return new Result(Status.NO_FUNDS, null, ItemState.NEW, needed);
        }

        static Result noTarget() {
            return new Result(Status.NO_TARGET, null, ItemState.NEW, 0L);
        }

        public Status getStatus() {
            return status;
        }

        public ItemSpec getSpec() {
            return spec;
        }

        public ItemState getResultState() {
            return resultState;
        }

        public long getCost() {
            return cost;
        }
    }

    /** Собирает все артефакты игрока (сначала на поясе в контейнере, затем в рюкзаке). */
    public static List<Candidate> candidates(PlayerInventory inv, ResearchServiceSpec service) {
        List<Candidate> out = new ArrayList<>();
        if (inv == null) {
            return out;
        }
        ResearchServiceSpec specService = service != null ? service : ResearchServiceSpec.DEFAULT;
        ArtifactCatalog catalog = ArtifactCatalog.current();
        EquipmentLoadout loadout = inv.getLoadout();
        int active = loadout.activeArtifactSlots();
        for (int i = 0; i < active; i++) {
            ItemSpec item = loadout.get(SlotKind.ARTIFACT, i);
            ArtifactSpec art = item != null && item.isArtifact() ? catalog.get(item.getId()) : null;
            if (art != null) {
                ItemState st = loadout.getState(SlotKind.ARTIFACT, i);
                out.add(new Candidate(Target.equipped(i), item, art, st, specService.priceFor(art)));
            }
        }
        for (PlacedItem placed : inv.getGrid().items()) {
            ItemSpec item = placed.getSpec();
            ArtifactSpec art = item.isArtifact() ? catalog.get(item.getId()) : null;
            if (art != null) {
                out.add(new Candidate(Target.grid(placed.getX(), placed.getY()), item, art, placed.getState(), specService.priceFor(art)));
            }
        }
        return out;
    }

    /**
     * Мгновенно изучает выбранный артефакт, списывая деньги по его редкости и задавая
     * случайный параметр эффективности от 0 до 100 включительно.
     */
    public static Result study(PlayerInventory inv, Target target, String expectedItemId,
                               ResearchServiceSpec service, MoneyBalance balance, Random random) {
        if (inv == null || target == null) {
            return Result.noTarget();
        }
        ResearchServiceSpec specService = service != null ? service : ResearchServiceSpec.DEFAULT;
        EquipmentLoadout loadout = inv.getLoadout();
        ItemSpec spec;
        ItemState state;
        PlacedItem placed = null;

        if (target.equipped) {
            int idx = target.argA;
            if (idx < 0 || idx >= loadout.activeArtifactSlots()) {
                return Result.noTarget();
            }
            spec = loadout.get(SlotKind.ARTIFACT, idx);
            state = loadout.getState(SlotKind.ARTIFACT, idx);
        } else {
            placed = inv.getGrid().itemAt(target.argA, target.argB);
            if (placed == null) {
                return Result.noTarget();
            }
            spec = placed.getSpec();
            state = placed.getState();
        }

        if (spec == null || !spec.isArtifact()) {
            return Result.noTarget();
        }
        if (expectedItemId != null && !expectedItemId.isEmpty() && !spec.getId().equals(expectedItemId)) {
            return Result.noTarget();
        }
        ArtifactSpec artifact = ArtifactCatalog.current().get(spec.getId());
        if (artifact == null) {
            return Result.noTarget();
        }
        if (state.isStudied()) {
            return Result.alreadyStudied(spec, state);
        }
        long price = specService.priceFor(artifact);
        if (balance == null || !balance.canAfford(price)) {
            return Result.noFunds(price);
        }
        int efficiency = (random != null ? random : new Random()).nextInt(101);
        if (!balance.spend(price)) {
            return Result.noFunds(price);
        }
        ItemState nextState = state.withStudied(efficiency).normalizedFor(spec);
        if (target.equipped) {
            loadout.setState(SlotKind.ARTIFACT, target.argA, nextState);
        } else if (placed.getCount() <= 1) {
            inv.getGrid().setState(placed.getX(), placed.getY(), nextState);
        } else {
            inv.getGrid().remove(placed.getX(), placed.getY(), 1);
            inv.getGrid().add(spec, 1, nextState);
        }
        return Result.ok(spec, nextState, price);
    }
}
