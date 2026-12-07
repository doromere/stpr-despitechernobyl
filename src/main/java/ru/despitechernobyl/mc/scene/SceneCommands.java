package ru.despitechernobyl.mc.scene;

import java.util.Collection;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.mc.quest.QuestService;

/**
 * Админские подкоманды /dc scene ...:
 *   /dc scene editor [id]   открыть редактор сразу на вкладке «3. Скриптовые сцены»
 *   /dc scene play <id>     проиграть сцену на себе прямо сейчас
 *   /dc scene list          список всех скриптовых сцен в каталоге
 */
public final class SceneCommands {

    private static final String USAGE = "/dc scene [editor [id] | play <id> | list]";

    private SceneCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        String sub = args.length >= 2 ? args[1] : "editor";
        switch (sub) {
            case "editor": {
                String targetId = args.length >= 3 ? ("scene:" + args[2]) : "scene:";
                QuestService.openEditorFor(player, targetId);
                return;
            }
            case "play": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                String id = args[2];
                if (!SceneServerService.startScene(player, id, -1, "")) {
                    throw new CommandException("Сцена не найдена или не содержит кадров: " + id);
                }
                return;
            }
            case "list": {
                Collection<SceneDefinition> all = QuestCatalog.current().allScenes();
                if (all.isEmpty()) {
                    player.sendMessage(new TextComponentString("Скриптовых сцен пока нет. Откройте /dc scene editor"));
                    return;
                }
                player.sendMessage(new TextComponentString("Скриптовые сцены (" + all.size() + "):"));
                for (SceneDefinition s : all) {
                    player.sendMessage(new TextComponentString("  " + s.getId() + " [" + s.getMode().getLabelRu()
                            + "] — " + s.getTitle() + " (кадров: " + s.getShots().size()
                            + ", " + String.format(java.util.Locale.ROOT, "%.1f", s.totalDurationSeconds()) + " с)"));
                }
                return;
            }
            default:
                throw new WrongUsageException(USAGE);
        }
    }
}
