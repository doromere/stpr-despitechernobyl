package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.anomaly.AnomalyEffects;

/**
 * Сервер → клиент: аномалия сработала (трамплин: пыль, листья, обломки и ударная волна; воронка: начало втягивания и разряд; электра: искры
 * заряда и разряд молний; жарка: разогрев и столб пламени; карусель: кручение и бросок со вспышкой). К событию можно приложить два числа: у выброса жарки это сколько тиков столб горит
 * в полную силу и сколько тиков потом угасает (клиент рисует по ним, не зная настроек сервера).
 */
public class PacketAnomalyTrigger implements IMessage {

    /** Что случилось: трамплин подбросил, воронка начала втягивать, воронка разрядилась, электра зарядилась, электра ударила, жарка разогревается, жарка выбросила пламя. */
    public static final int SPRINGBOARD_LAUNCH = 0;
    public static final int VORTEX_CHARGE = 1;
    public static final int VORTEX_DISCHARGE = 2;
    public static final int ELECTRA_CHARGE = 3;
    public static final int ELECTRA_DISCHARGE = 4;
    public static final int FRY_CHARGE = 5;
    public static final int FRY_ERUPT = 6;
    /** Карусель начала затягивать (числа: тики затягивания и тики кручения), швырнула всех наружу (вспышка), все успели убежать (мягкий шар). */
    public static final int WHIRL_PULL = 7;
    public static final int WHIRL_THROW = 8;
    public static final int WHIRL_REST = 9;
    /** Кто-то стоит в киселе: лужа «закипает» (пузыри чаще, жилки ярче) ещё на пару секунд. */
    public static final int KISSEL_STIR = 10;
    /** Кто-то касается жгучего пуха (раз в 5 тиков, пока касается): пух дрожит и чуть теплеет. */
    public static final int FUZZ_TOUCH = 11;
    /** Плазма ударила молнией по тому, кто в зоне (раз в полсекунды, пока кто-то есть): из шара вылетает яркая молния. */
    public static final int PLASMA_ZAP = 12;
    /** Кто-то заряжается в пространственном пузыре (число {@code a}: заряд в процентах 0..100, раз в 2 тика): пузырь белеет и сжимается. */
    public static final int BUBBLE_CHARGE = 13;
    /** Пузырь унёс вошедшего (вспышка шара); в точке выхода в тот же момент идёт {@link #BUBBLE_ARRIVE}. */
    public static final int BUBBLE_DEPART = 14;
    public static final int BUBBLE_ARRIVE = 15;
    /** Волна маятника ударила по кому-то: волна на мгновение ярче. */
    public static final int PENDULUM_HIT = 16;
    /** Пар набирает давление (шипение, дымка у земли) и выбросил струю (числа: тики полной силы и тики ослабления). */
    public static final int STEAM_CHARGE = 17;
    public static final int STEAM_ERUPT = 18;
    /** Карусель схватила тех, кто остался, и начала крутить (число: длительность кручения в тиках); только для звука. */
    public static final int WHIRL_SPIN = 19;

    private long pos;
    private int radius;
    private int event;
    private int a;
    private int b;

    public PacketAnomalyTrigger() {
    }

    public PacketAnomalyTrigger(BlockPos pos, int radius, int event) {
        this(pos, radius, event, 0, 0);
    }

    public PacketAnomalyTrigger(BlockPos pos, int radius, int event, int a, int b) {
        this.pos = pos.toLong();
        this.radius = radius;
        this.event = event;
        this.a = Math.max(0, Math.min(Short.MAX_VALUE, a));
        this.b = Math.max(0, Math.min(Short.MAX_VALUE, b));
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        radius = buf.readInt();
        event = buf.readUnsignedByte();
        a = buf.readUnsignedShort();
        b = buf.readUnsignedShort();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        buf.writeInt(radius);
        buf.writeByte(event);
        buf.writeShort(a);
        buf.writeShort(b);
    }

    public static class Handler implements IMessageHandler<PacketAnomalyTrigger, IMessage> {
        @Override
        public IMessage onMessage(PacketAnomalyTrigger message, MessageContext ctx) {
            AnomalyEffects.trigger(BlockPos.fromLong(message.pos), message.radius, message.event, message.a, message.b);
            return null;
        }
    }
}
