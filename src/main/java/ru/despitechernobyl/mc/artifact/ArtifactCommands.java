package ru.despitechernobyl.mc.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.artifact.ArtifactBuild;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;
import ru.despitechernobyl.core.artifact.ArtifactText;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Проверка артефактов (подкоманды /dc artifact ...):
 *   /dc artifact                  список артефактов: редкость, свойства, где появляются
 *   /dc artifact build            что даёт сборка в контейнере артефактов, надетом сейчас
 *   /dc artifact spawn [шанс]     сразу раздать артефакты по загруженным аномалиям (шанс 0..1, по умолчанию 1, как после выброса)
 *   /dc artifact clear            убрать неподобранные артефакты выброса
 * Свой артефакт в сетку: /dc inv give porcupine. Проект и правила: docs/33-artifacts-design.md.
 */
public final class ArtifactCommands {

    private ArtifactCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        String sub = args.length >= 2 ? args[1] : "list";
        switch (sub) {
            case "list":
                list(player);
                return;
            case "build":
                build(player);
                return;
            case "spawn":
                spawn(player, args);
                return;
            case "clear":
                say(player, "Убрано неподобранных артефактов: " + ArtifactSpawner.clearUnclaimed(player.world));
                return;
            default:
                throw new WrongUsageException("/dc artifact [list | build | spawn [шанс] | clear]");
        }
    }

    private static void list(EntityPlayerMP player) {
        ArtifactCatalog catalog = ArtifactCatalog.current();
        List<ArtifactSpec> specs = new ArrayList<>(catalog.all());
        Collections.sort(specs, new Comparator<ArtifactSpec>() {
            @Override
            public int compare(ArtifactSpec a, ArtifactSpec b) {
                return a.getId().compareTo(b.getId());
            }
        });
        say(player, "--- Артефакты: " + specs.size() + ". Неподобранных в мире: " + ArtifactSpawner.countUnclaimed(player.world));
        for (ArtifactSpec spec : specs) {
            StringBuilder sb = new StringBuilder("  ").append(spec.getId()).append(" [").append(spec.getRarity()).append("]");
            for (ArtifactText.Line line : ArtifactText.lines(spec, true)) {
                sb.append(line.isGood() ? "; +" : "; -").append(line.getText());
            }
            sb.append(" | появляется:");
            for (ArtifactSpec.SpawnRule rule : spec.getSpawn()) {
                sb.append(' ').append(rule.getAnomaly()).append('=').append(rule.getWeight());
            }
            say(player, sb.toString());
        }
        say(player, "Контейнеры (ячеек): " + containersLine(catalog));
    }

    private static String containersLine(ArtifactCatalog catalog) {
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.item.Item item : net.minecraft.item.Item.REGISTRY) {
            String id = item.getRegistryName() == null ? "" : item.getRegistryName().toString();
            int n = catalog.containerSlots(id);
            if (n > 0) {
                sb.append(sb.length() > 0 ? ", " : "").append(id).append('=').append(n);
            }
        }
        return sb.length() == 0 ? "нет" : sb.toString();
    }

    private static void build(EntityPlayerMP player) throws CommandException {
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null) {
            throw new CommandException("Инвентарь игрока не найден");
        }
        int cells = inv.getLoadout().activeArtifactSlots();
        if (cells == 0) {
            say(player, "Контейнер артефактов не надет: ячеек нет. Наденьте его в слот рюкзака (/dc inv give artifact_container, затем в окне инвентаря).");
            return;
        }
        StringBuilder worn = new StringBuilder();
        for (int i = 0; i < cells; i++) {
            ru.despitechernobyl.core.inventory.ItemSpec spec = inv.getLoadout().get(SlotKind.ARTIFACT, i);
            worn.append(i > 0 ? ", " : "").append(spec == null ? "пусто" : spec.getId());
        }
        say(player, "Ячеек: " + cells + " (" + worn + ")");
        ArtifactBuild b = inv.getLoadout().artifactBuild();
        if (b.isEmpty()) {
            say(player, "Свойств нет: в ячейках нет артефактов.");
            return;
        }
        for (ArtifactStat stat : ArtifactStat.values()) {
            double v = b.get(stat);
            if (v != 0.0) {
                say(player, "  " + ArtifactText.label(stat, true) + ": " + ArtifactText.value(stat, v, true));
            }
        }
        say(player, String.format("Итог: переносимый вес %+.1f кг, выносливость %+.1f, скорость x%.2f, пулестойкость %.0f%%, регенерация %.2f/с, вывод радиации %.2f/с, здоровье %+.1f",
                b.capacityBonus(), b.staminaBonus(), b.speedMultiplier(), b.bulletResist(), b.regenPerSecond(), b.radiationRemovalPerSecond(), b.maxHealthBonus()));
        StringBuilder prot = new StringBuilder();
        for (HazardType type : HazardType.values()) {
            if (b.protection(type) != 0.0) {
                prot.append(prot.length() > 0 ? ", " : "").append(type).append(' ').append(Math.round(b.protection(type)));
            }
        }
        if (prot.length() > 0) {
            say(player, "Защита от артефактов: " + prot);
        }
    }

    private static void spawn(EntityPlayerMP player, String[] args) throws CommandException {
        double chance = 1.0;
        if (args.length >= 3) {
            try {
                chance = Double.parseDouble(args[2]);
            } catch (NumberFormatException e) {
                throw new CommandException("Не число: " + args[2]);
            }
            if (chance < 0.0 || chance > 1.0) {
                throw new CommandException("Шанс от 0 до 1: " + args[2]);
            }
        }
        int loaded = 0;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(player.world)) {
            if (!a.isInvalid() && a.getKind() != TileEntityAnomaly.Kind.BUBBLE_EXIT) {
                loaded++;
            }
        }
        ArtifactSpawner.Result r = ArtifactSpawner.spawnAll(player.world, chance, GameplayConfig.artifacts.maxPerEmission, new Random());
        say(player, "Загруженных аномалий: " + loaded + ", убрано старых: " + r.removed + ", появилось артефактов: " + r.placed.size()
                + (r.placed.isEmpty() ? "" : " " + r.placed));
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
