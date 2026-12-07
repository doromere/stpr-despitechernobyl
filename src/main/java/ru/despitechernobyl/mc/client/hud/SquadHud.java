package ru.despitechernobyl.mc.client.hud;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Панель отряда HUD v3 по макету автора (art/ui/new_otryad.png + new_VIEW.png, 1920x1080):
 * - Слева под трекером заданий (x=48, y=169), ширина 236 px.
 * - Шапка «| ОТРЯД» и счётчик «N / 5».
 * - Карточки участников (до 5): цветная боковая полоса и силуэт, ник, 4-секционная полоса здоровья,
 *   индикатор микрофона (говорит / молчит / выключен).
 * - В обычной игре скрыт, пока игрок не в отряде; в /dchud preview показывает 5 участников из макета.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class SquadHud {

    /** Максимум напарников на HUD отряда (не считая самого игрока). */
    public static final int MAX_MEMBERS = 3;
    private static final double QUEST_TOP_Y = 22.0;
    private static final double OFFSET_BELOW_QUEST = 147.0; // на 1080p даёт ровно y = 169
    private static final float CARD_W = 236.0F;
    private static final float CARD_H = 36.0F;
    private static final float CARD_STEP = 42.0F;

    /** Точные 5 цветов меток участников отряда из art/ui/new_otryad.png. */
    private static final int[] MEMBER_COLORS = {
            0xFF6F9E68, // зелёный
            0xFFBE9450, // охра / жёлтый
            0xFF598BA3, // стальной синий
            0xFF9276AA, // сиреневый
            0xFF599E94  // бирюзовый
    };

    public enum VoiceState {
        IDLE,
        SPEAKING,
        MUTED
    }

    public static final class Member {
        public final String name;
        public final double healthShare;
        public final VoiceState voice;
        public final int colorIndex;

        public Member(String name, double healthShare, VoiceState voice, int colorIndex) {
            this.name = name == null ? "" : name;
            this.healthShare = Math.max(0.0, Math.min(1.0, healthShare));
            this.voice = voice == null ? VoiceState.IDLE : voice;
            this.colorIndex = Math.max(0, colorIndex) % MEMBER_COLORS.length;
        }
    }

    private static final List<Member> DEMO_MEMBERS = Collections.unmodifiableList(Arrays.asList(
            new Member("Madwayer3000", 0.92, VoiceState.SPEAKING, 0),
            new Member("Tropes", 0.76, VoiceState.IDLE, 1),
            new Member("Kron", 1.00, VoiceState.MUTED, 2)
    ));

    private static List<Member> liveMembers = Collections.emptyList();

    private SquadHud() {
    }

    /** Устанавливает текущий список участников отряда (для подключения сетевой системы отрядов). */
    public static void setMembers(List<Member> members) {
        if (members == null || members.isEmpty()) {
            liveMembers = Collections.emptyList();
        } else {
            int n = Math.min(MAX_MEMBERS, members.size());
            liveMembers = Collections.unmodifiableList(new ArrayList<>(members.subList(0, n)));
        }
    }

    public static void clear() {
        liveMembers = Collections.emptyList();
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clear();
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.player.isSpectator()
                || !ModConfig.ui.showSquadHud || HudVisibility.isHidden()) {
            return;
        }
        boolean preview = HudPreviewState.isActive();
        List<Member> members = preview ? DEMO_MEMBERS : liveMembers;
        if (members.isEmpty()) {
            return;
        }

        boolean ru = mc.gameSettings.language == null
                || mc.gameSettings.language.toLowerCase(Locale.ROOT).startsWith("ru");

        HudLayout.Frame hud = HudScreen.begin(mc);
        GlStateManager.translate((float) hud.leftX(), (float) (hud.topY(QUEST_TOP_Y) + OFFSET_BELOW_QUEST), 0.0F);

        UiFont regular = UiFont.regular();
        UiFont bold = UiFont.bold();

        // 1. Шапка: | ОТРЯД   5 / 5
        Gui.drawRect(0, 1, 2, 12, 0xFF9E9E9E);
        String header = ru ? "ОТРЯД" : "SQUAD";
        regular.draw(header, 8.0F, 1.0F, 10.5F, 0xFFCECECE, 0.5F);
        String counter = members.size() + " / " + MAX_MEMBERS;
        float cw = regular.width(counter, 10.5F, 0.2F);
        regular.draw(counter, CARD_W - cw, 1.0F, 10.5F, 0xFFB0B0B0, 0.2F);

        // 2. Карточки участников
        for (int i = 0; i < members.size(); i++) {
            Member m = members.get(i);
            float cy = 20.0F + i * CARD_STEP;
            drawMemberCard(m, cy, bold);
        }

        HudScreen.end();
    }

    private static void drawMemberCard(Member m, float y, UiFont nameFont) {
        int accent = MEMBER_COLORS[m.colorIndex];
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, y, 0.0F);

        // Корпус карточки со скосом правого верхнего и левого нижнего углов
        HudV3Draw.drawNotificationFrame(CARD_W, CARD_H, 1.0);

        // Цветная вертикальная метка участника слева (точно в границах скоса)
        Gui.drawRect(0, 1, 3, (int) CARD_H - 6, accent);

        // Силуэт игрока того же цвета
        HudV3Draw.drawIcon(HudV3Draw.ICON_SQUAD_PERSON, 10.0F, 9.0F, 16.0F, 18.0F, accent);

        // Никнейм (обрезаем аккуратно до иконки микрофона)
        String label = m.name;
        float maxNameW = 166.0F;
        if (nameFont.width(label, 12.0F, 0.1F) > maxNameW) {
            while (label.length() > 1 && nameFont.width(label + "…", 12.0F, 0.1F) > maxNameW) {
                label = label.substring(0, label.length() - 1);
            }
            label = label + "…";
        }
        nameFont.draw(label, 34.0F, 6.5F, 12.0F, HudV3Draw.C_TEXT, 0.1F);

        // 4-секционная красная полоса здоровья
        HudV3Draw.drawQuadBar(34, 26, 190, 4, m.healthShare, m.healthShare, 1.0,
                HudV3Draw.C_HEALTH, HudV3Draw.C_HEALTH_TRAIL, 1.0);

        // Иконка микрофона справа
        ResourceLocation micTex;
        int micColor;
        if (m.voice == VoiceState.SPEAKING) {
            micTex = HudV3Draw.ICON_SQUAD_MIC_SPEAKING;
            micColor = 0xFFEAEAEA;
        } else if (m.voice == VoiceState.MUTED) {
            micTex = HudV3Draw.ICON_SQUAD_MIC_MUTED;
            micColor = 0xFFFFFFFF; // сохраняем красный цвет перечёркивания
        } else {
            micTex = HudV3Draw.ICON_SQUAD_MIC_IDLE;
            micColor = 0xFF707070;
        }
        HudV3Draw.drawIcon(micTex, 211.0F, 5.0F, 17.0F, 17.0F, micColor);

        GlStateManager.popMatrix();
    }
}
