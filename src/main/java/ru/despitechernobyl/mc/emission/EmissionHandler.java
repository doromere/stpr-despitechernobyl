package ru.despitechernobyl.mc.emission;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionClock;
import ru.despitechernobyl.core.emission.EmissionDamage;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.core.emission.EmissionSettings;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketEmissionEvent;
import ru.despitechernobyl.mc.network.PacketEmissionState;

/**
 * Выброс на сервере. Раз в тик двигает часы ({@link EmissionClock}), на каждый удар проверяет у игроков укрытие и отнимает
 * здоровье тем, кто на открытом месте ({@link EmissionDamage}), каждую секунду отправляет всем фазу, стадию, таймер и «в укрытии».
 * Сообщения («приближается выброс», «выброс закончился») клиент рисует сам по событиям. Работает только в главном мире,
 * только если выброс включён (`/dc emission on`). Правила в `core/emission/`, проект в docs/30-emission-design.md.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class EmissionHandler {

    private static final double TICK_SECONDS = 1.0 / 20.0;
    private static final int STATE_PERIOD_TICKS = 20;
    private static final int SAVE_PERIOD_TICKS = 100;
    /** Кого в этой волне уже било смертельным ударом третьей стадии: второй такой удар убивает. Не сохраняется (перезапуск сервера прощает). */
    private static final Set<UUID> LETHAL_HIT = new HashSet<>();

    private EmissionHandler() {
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side.isClient() || event.world.provider.getDimension() != 0) {
            return;
        }
        World world = event.world;
        EmissionData data = EmissionData.get(world);
        if (!data.isEnabled()) {
            return;
        }
        EmissionClock clock = data.getClock();
        List<EmissionEvent> events = clock.advance(TICK_SECONDS, Math::random);
        if (!events.isEmpty()) {
            handle(world, events);
            data.markDirty();
        } else if (world.getTotalWorldTime() % SAVE_PERIOD_TICKS == 0) {
            data.markDirty(); // часы ушли вперёд: иногда сохраняем, чтобы перезапуск не терял отсчёт покоя
        }
        if (world.getTotalWorldTime() % STATE_PERIOD_TICKS == 0 && clock.getPhase() != EmissionPhase.CALM) {
            sendStateToAll(world, data);
        }
    }

    /** Применяет события к игрокам: сообщения всем, удары по тем, кто не в укрытии. Вызывается и командами оператора. */
    public static void handle(World world, List<EmissionEvent> events) {
        EmissionData data = EmissionData.get(world);
        MinecraftServer server = world.getMinecraftServer();
        if (server == null) {
            return;
        }
        for (EmissionEvent e : events) {
            if (e.getType() == EmissionEvent.Type.WAVE_START || e.getType() == EmissionEvent.Type.END) {
                LETHAL_HIT.clear();
            }
            if (e.getType() == EmissionEvent.Type.WAVE_START) {
                ru.despitechernobyl.mc.quest.QuestService.onEmissionWaveStarted(server);
            }
            for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                boolean covered = player.dimension != 0 || ShelterCheck.isCovered(player.world, player);
                if (e.getType() == EmissionEvent.Type.PULSE && player.dimension == 0) {
                    hit(data.getClock().getSettings(), player, e.getStage(), covered);
                }
                ModNetwork.CHANNEL.sendTo(new PacketEmissionEvent(e.getType().ordinal(), e.getStage(), covered, (float) durationOf(e, data.getClock().getSettings())), player);
            }
        }
        sendStateToAll(world, data);
        for (EmissionEvent e : events) {
            if (e.getType() == EmissionEvent.Type.END) {
                // выброс закончился: в аномалиях появляются артефакты (только после выброса, см. docs/33-artifacts-design.md)
                ru.despitechernobyl.mc.artifact.ArtifactSpawner.onEmissionEnd(world);
                ru.despitechernobyl.mc.npc.NpcTraderWorldData.onEmissionEnd(world);
            }
        }
    }

    /** Сколько секунд длится этап, который начало событие (для окна сообщения на клиенте); у удара и конца 0. */
    static double durationOf(EmissionEvent e, EmissionSettings settings) {
        switch (e.getType()) {
            case WARNING_1:
                return settings.getWarning1Seconds();
            case WARNING_2:
                return settings.getWarning2Seconds();
            case WAVE_START:
            case STAGE:
                return settings.stageSeconds(e.getStage());
            default:
                return 0.0;
        }
    }

    /** Один удар по игроку: творческий режим и наблюдатели не страдают (если не включено в настройках), в укрытии урона нет. */
    private static void hit(EmissionSettings settings, EntityPlayerMP player, int stage, boolean covered) {
        if (covered || player.isDead || player.getHealth() <= 0.0F || player.isSpectator()
                || (player.capabilities.disableDamage && !GameplayConfig.emission.affectCreative)) {
            return;
        }
        double health = player.getHealth();
        double max = player.getMaxHealth();
        boolean lethalBefore = LETHAL_HIT.contains(player.getUniqueID());
        boolean kill = EmissionDamage.kills(settings, stage, health, max, lethalBefore);
        player.hurtResistantTime = 0;
        if (kill) {
            player.attackEntityFrom(EmissionDamageSource.SOURCE, Float.MAX_VALUE);
        } else {
            if (stage >= EmissionSettings.STAGES) {
                LETHAL_HIT.add(player.getUniqueID());
            }
            player.attackEntityFrom(EmissionDamageSource.SOURCE, (float) EmissionDamage.pulseDamage(settings, stage, health, max, lethalBefore));
        }
    }

    /** Погибший игрок после возрождения начинает с чистого листа: смертельный удар снова оставит ему немного здоровья. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) {
            LETHAL_HIT.remove(event.getEntityLiving().getUniqueID());
        }
    }

    /** Состояние для клиента: фаза, стадия, секунды до следующего этапа и укрытие (у каждого игрока своё). */
    public static void sendStateToAll(World world, EmissionData data) {
        MinecraftServer server = world.getMinecraftServer();
        if (server == null) {
            return;
        }
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            sendState(player, data);
        }
    }

    public static void sendState(EntityPlayerMP player, EmissionData data) {
        EmissionClock clock = data.getClock();
        EmissionPhase phase = data.isEnabled() ? clock.getPhase() : EmissionPhase.CALM;
        double seconds = clock.secondsToNextPhase();
        if (phase == EmissionPhase.WARNING_1) {
            seconds += clock.getSettings().getWarning2Seconds(); // показываем время до начала волны, а не до следующего предупреждения
        }
        boolean covered = phase == EmissionPhase.CALM || player.dimension != 0 || ShelterCheck.isCovered(player.world, player);
        ModNetwork.CHANNEL.sendTo(new PacketEmissionState(phase.ordinal(), clock.getStage(), (float) seconds, covered), player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            sendState((EntityPlayerMP) event.player, EmissionData.get(event.player.world));
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            sendState((EntityPlayerMP) event.player, EmissionData.get(event.player.world));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            sendState((EntityPlayerMP) event.player, EmissionData.get(event.player.world));
        }
    }

    /** Нужен ли игроку выброс сейчас (для проверок): фаза не покой. */
    public static boolean isActive(EntityPlayer player) {
        EmissionData data = EmissionData.get(player.world);
        return data.isEnabled() && data.getClock().getPhase() != EmissionPhase.CALM;
    }
}
