package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.QuickUse;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.mc.inventory.ItemUseHandler;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;

/**
 * Клиент → сервер: быстрое применение без открытия инвентаря. Режим «лечение» (короткое нажатие C): сервер сам выбирает подходящий
 * лечащий предмет. Режим «предмет» (выбор в круговом меню): применить предмет с таким именем. Все проверки на сервере:
 * предмет должен лежать в рюкзаке и быть нужен (не тратим бинт при полном здоровье).
 */
public class PacketQuickUse implements IMessage {

    public static final int MODE_HEAL = 0;
    public static final int MODE_ITEM = 1;

    private int mode;
    private String itemId = "";

    public PacketQuickUse() {
    }

    public PacketQuickUse(int mode, String itemId) {
        this.mode = mode;
        this.itemId = itemId == null ? "" : itemId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        mode = buf.readUnsignedByte();
        itemId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(mode);
        ByteBufUtils.writeUTF8String(buf, itemId);
    }

    public static class Handler implements IMessageHandler<PacketQuickUse, IMessage> {
        @Override
        public IMessage onMessage(PacketQuickUse message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final int mode = message.mode;
            final String id = message.itemId;
            player.getServerWorld().addScheduledTask(() -> handle(player, mode, id));
            return null;
        }

        private static void handle(EntityPlayerMP player, int mode, String id) {
            PlayerInventory inv = PlayerInventoryHolder.of(player);
            if (inv == null) {
                return;
            }
            ItemSpec spec = null;
            if (mode == MODE_HEAL) {
                if (ItemUseHandler.isUsing(player)) {
                    return; // уже что-то применяется
                }
                ru.despitechernobyl.core.inventory.PlayerNeeds needs = ItemUseHandler.needsOf(player);
                double missing = needs.missingHealth();
                boolean bleeding = needs.isBleeding();
                if (missing <= 1.0e-6 && !bleeding) {
                    say(player, "msg.despitechernobyl.heal.full");
                    return;
                }
                spec = QuickUse.chooseQuickHeal(QuickUse.healingItems(inv.getGrid()), missing, bleeding);
                if (spec == null) {
                    say(player, missing <= 1.0e-6 ? "msg.despitechernobyl.heal.full" : "msg.despitechernobyl.heal.none");
                    return;
                }
            } else if (mode == MODE_ITEM) {
                for (PlacedItem placed : inv.getGrid().items()) {
                    if (placed.getSpec().getId().equals(id)) {
                        spec = placed.getSpec();
                        break;
                    }
                }
            }
            if (spec == null) {
                return;
            }
            if (spec.getHeal() > 0.0 && spec.getBleedCure() <= 0.0 && spec.getRadiationCure() <= 0.0 && spec.getUse().getFoodHunger() <= 0.0 && healingBlocked(player)) {
                say(player, "msg.despitechernobyl.heal.blocked"); // не тратим предмет впустую
                return;
            }
            ItemUseHandler.startFor(player, spec);
        }

        /** Смертельная доза радиации, яда, пси-излучения или жара: здоровье не восстанавливается, пока не принят антирад, антидот, пси-блокатор или охлаждающий гель. */
        private static boolean healingBlocked(EntityPlayerMP player) {
            net.minecraft.entity.player.EntityPlayer p = player;
            ru.despitechernobyl.core.radiation.RadiationState state = PlayerRadiation.of(p);
            ru.despitechernobyl.core.radiation.RadiationState toxic = ru.despitechernobyl.mc.toxic.PlayerToxic.of(p);
            ru.despitechernobyl.core.radiation.RadiationState psi = ru.despitechernobyl.mc.psi.PlayerPsi.of(p);
            ru.despitechernobyl.core.radiation.RadiationState thermal = ru.despitechernobyl.mc.thermal.PlayerThermal.of(p);
            return (state != null && RadiationEffects.at(PlayerRadiation.SETTINGS, state.getDose()).blocksHealing())
                    || (toxic != null && ru.despitechernobyl.core.radiation.ToxicEffects.at(ru.despitechernobyl.core.radiation.ToxicEffects.settings(), toxic.getDose()).blocksHealing())
                    || (psi != null && ru.despitechernobyl.core.radiation.PsiEffects.at(ru.despitechernobyl.core.radiation.PsiEffects.settings(), psi.getDose()).blocksHealing())
                    || (thermal != null && ru.despitechernobyl.core.radiation.ThermalEffects.at(ru.despitechernobyl.core.radiation.ThermalEffects.settings(), thermal.getDose()).blocksHealing());
        }

        private static void say(EntityPlayerMP player, String key) {
            player.sendStatusMessage(new TextComponentTranslation(key), true); // строка над панелью предметов
        }
    }
}
