package ru.despitechernobyl.mc.client.npc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.network.PacketNpcSession;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Текущее клиентское состояние диалога, торговли или админ-настройки NPC, присланное сервером.
 */
@SideOnly(Side.CLIENT)
public final class ClientNpcState {

    private static int entityId;
    private static String npcEntityName = "";
    private static TraderProfile profile;
    private static int[] remainingStock = new int[0];
    private static String notice = "";
    private static boolean noticeError;
    private static boolean canEdit;
    private static List<String> availableProfiles = Collections.emptyList();
    private static DialogView dialogView;
    private static List<String> availableDialogs = Collections.emptyList();
    private static int revision;

    private ClientNpcState() {
    }

    public static void receive(final int mode, final int newEntityId, final String newNpcName,
                               final TraderProfile newProfile, final int[] newStock,
                               final String newNotice, final boolean newNoticeError,
                               final boolean newCanEdit, final List<String> newProfiles,
                               final DialogView newDialogView, final List<String> newDialogs) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mode == PacketNpcSession.MODE_CLOSE) {
                if (isNpcScreen(mc.currentScreen)) {
                    mc.displayGuiScreen(null);
                }
                return;
            }
            entityId = newEntityId;
            npcEntityName = newNpcName == null ? "" : newNpcName;
            profile = newProfile;
            remainingStock = newStock == null ? new int[0] : newStock;
            notice = newNotice == null ? "" : newNotice;
            noticeError = newNoticeError;
            canEdit = newCanEdit;
            availableProfiles = newProfiles == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(newProfiles));
            dialogView = newDialogView;
            availableDialogs = newDialogs == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(newDialogs));
            revision++;

            if (mode == PacketNpcSession.MODE_REPAIR && !noticeError && notice.startsWith("Отремонтировано")) {
                UiSounds.play(ModSounds.WORKBENCH_REPAIR);
            } else if (mode == PacketNpcSession.MODE_RESEARCH && !noticeError && notice.startsWith("Изучено")) {
                UiSounds.play(ModSounds.WORKBENCH_LEARN);
            }

            if (mode == PacketNpcSession.MODE_DIALOG && !(mc.currentScreen instanceof GuiNpcDialog)) {
                mc.displayGuiScreen(new GuiNpcDialog());
            } else if (mode == PacketNpcSession.MODE_TRADE && !(mc.currentScreen instanceof GuiNpcTrade)) {
                mc.displayGuiScreen(new GuiNpcTrade());
            } else if (mode == PacketNpcSession.MODE_BUYBACK && !(mc.currentScreen instanceof GuiNpcBuyback)) {
                mc.displayGuiScreen(new GuiNpcBuyback());
            } else if (mode == PacketNpcSession.MODE_REPAIR && !(mc.currentScreen instanceof GuiNpcRepair)) {
                mc.displayGuiScreen(new GuiNpcRepair());
            } else if (mode == PacketNpcSession.MODE_RESEARCH && !(mc.currentScreen instanceof GuiNpcResearch)) {
                mc.displayGuiScreen(new GuiNpcResearch());
            } else if (mode == PacketNpcSession.MODE_ADMIN) {
                if (mc.currentScreen instanceof GuiNpcTraderAdmin) {
                    ((GuiNpcTraderAdmin) mc.currentScreen).onProfileUpdated();
                } else {
                    mc.displayGuiScreen(new GuiNpcTraderAdmin());
                }
            }
        });
    }

    private static boolean isNpcScreen(GuiScreen screen) {
        return screen instanceof GuiNpcDialog
                || screen instanceof GuiNpcTrade
                || screen instanceof GuiNpcBuyback
                || screen instanceof GuiNpcRepair
                || screen instanceof GuiNpcResearch
                || screen instanceof GuiNpcTraderAdmin;
    }

    public static int getEntityId() {
        return entityId;
    }

    public static String getNpcEntityName() {
        return npcEntityName;
    }

    public static TraderProfile getProfile() {
        return profile;
    }

    public static String getTitleName() {
        if (profile != null && profile.getDisplayName() != null && !profile.getDisplayName().trim().isEmpty()) {
            return profile.getDisplayName();
        }
        return npcEntityName;
    }

    public static int remaining(int index) {
        if (index < 0 || index >= remainingStock.length) {
            return TraderOffer.UNLIMITED_STOCK;
        }
        return remainingStock[index];
    }

    public static String getNotice() {
        return notice;
    }

    public static boolean isNoticeError() {
        return noticeError;
    }

    public static boolean canEdit() {
        return canEdit;
    }

    public static List<String> getAvailableProfiles() {
        return availableProfiles;
    }

    public static DialogView getDialogView() {
        return dialogView;
    }

    public static List<String> getAvailableDialogs() {
        return availableDialogs;
    }

    public static int getRevision() {
        return revision;
    }
}
