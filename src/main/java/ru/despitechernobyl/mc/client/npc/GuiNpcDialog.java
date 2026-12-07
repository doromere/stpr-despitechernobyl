package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.npc.MedicServiceSpec;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogChoiceView;
import ru.despitechernobyl.core.quest.DialogHighlight;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно диалога с NPC (STALCRAFT + Anomaly стиль, холст 1920×1080):
 * - слева в кадре живой NPC (камера приближена и сдвинута, фон за NPC размыт), сверху слева — роль, линия и имя;
 * - справа без общей серой коробки: полупрозрачный блок реплики NPC со скроллом и кнопки ответов с уголковыми
 *   скобками и тегами действий ([Торговать], [Лечение], [Уйти]). Баланс рублей в диалоге не показывается.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcDialog extends GuiCanvasScreen {

    private static final int RIGHT_X0 = 1040;
    private static final int RIGHT_X1 = 1856;

    private static final int[] GREETING_BOX = {RIGHT_X0, 270, RIGHT_X1, 556};
    private static final int GREETING_PAD_X = 24;
    private static final int GREETING_PAD_Y = 20;
    private static final int GREETING_LINE_H = 26;

    private static final int OPT_Y0 = 594;
    private static final int OPT_H = 52;
    private static final int OPT_GAP = 10;
    private static final int OPT_VIEW_BOTTOM = 928;
    private static final int OPT_VISIBLE = 5;

    private static final int[] BTN_ADMIN = {1656, 944, RIGHT_X1, 984};

    private static final int C_CARD_TRANS = 0xB814161A;
    private static final int C_CARD_BORDER = 0x9934383E;
    private static final int C_OPT_FILL = 0xAA16181C;
    private static final int C_OPT_HOVER = 0xD824282E;
    private static final int C_TAG_ACTION = 0xFFD99B4E;
    private static final int C_TAG_EXIT = 0xFF8A8E96;
    private static final int C_STORY = 0xFFE8B84A;
    private static final int C_SIDE = 0xFFF2F2F2;
    private static final int C_OK = 0xFF7FB77E;
    private static final int C_ERR = 0xFFE5645A;

    private static final class DialogOption {
        final int keyNumber;
        final String label;
        final String tag;
        final int labelColor;
        final int tagColor;
        final int stripeColor;
        final Runnable action;

        DialogOption(int keyNumber, String label, String tag, int tagColor, Runnable action) {
            this(keyNumber, label, tag, C_TEXT, tagColor, 0, action);
        }

        DialogOption(int keyNumber, String label, String tag, int labelColor, int tagColor, int stripeColor, Runnable action) {
            this.keyNumber = keyNumber;
            this.label = label;
            this.tag = tag;
            this.labelColor = labelColor;
            this.tagColor = tagColor;
            this.stripeColor = stripeColor;
            this.action = action;
        }
    }

    private final SmoothScroll greetingScroll = new SmoothScroll();
    private final SmoothScroll optionScroll = new SmoothScroll();
    private int lastRevision = -1;
    private String lastNodeId = "";
    private int selectedIndex = 0;
    private int hoveredOption = -1;
    private boolean hoveredAdmin;

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        if (!NpcDialogBlur.wasAppliedThisFrame()) {
            // Запасное затемнение правой половины, если пост-шейдер недоступен
            drawGradientRect(width / 3, 0, width, height, 0x3308090B, 0xCC08090B);
        }

        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null) {
            mc.displayGuiScreen(null);
            return;
        }

        if (ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isInDialogActive()) {
            // Режим «Внутри диалога»: скрываем кнопки ответа, показываем только аккуратную реплику внизу
            GlStateManager.pushMatrix();
            GlStateManager.translate(offX, offY, 0.0);
            GlStateManager.scale(cs, cs, 1.0);
            String spk = ru.despitechernobyl.mc.client.scene.ClientScenePlayer.getCurrentSpeaker();
            String sub = ru.despitechernobyl.mc.client.scene.ClientScenePlayer.getCurrentSubtitle();
            if (spk.isEmpty()) {
                spk = ClientNpcState.getTitleName();
            }
            if (sub.isEmpty()) {
                DialogView dv = ClientNpcState.getDialogView();
                sub = (dv != null && !dv.getNpcText().isEmpty()) ? dv.getNpcText() : profile.getGreeting();
            }
            List<String> subLines = wrapPlain(sub, 1140, 18);
            int boxH = 34 + subLines.size() * 28 + 24;
            int y1 = 1030;
            int y0 = y1 - boxH;
            box(340, y0, 1580, y1, C_CARD_TRANS, C_CARD_BORDER);
            drawRect(340, y0, 1580, y0 + 2, C_ACCENT);
            textCentered(spk, 960.0F, y0 + 12, 16.0F, C_ACCENT, 0.4F, true, 1120);
            for (int i = 0; i < subLines.size(); i++) {
                textCentered(subLines.get(i), 960.0F, y0 + 44 + i * 28, 17.5F, C_TEXT, 0.1F, false, 1160);
            }
            GlStateManager.popMatrix();
            return;
        }

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        DialogView view = ClientNpcState.getDialogView();
        String curNodeId = view == null ? "" : view.getNodeId();
        if (ClientNpcState.getRevision() != lastRevision || !curNodeId.equals(lastNodeId)) {
            if (!curNodeId.equals(lastNodeId)) {
                greetingScroll.jumpTo(0, 0);
                optionScroll.jumpTo(0, 0);
                selectedIndex = 0;
            }
            lastRevision = ClientNpcState.getRevision();
            lastNodeId = curNodeId;
        }
        List<DialogOption> options = buildOptions(profile, view);
        if (selectedIndex >= options.size()) {
            selectedIndex = Math.max(0, options.size() - 1);
        }
        int optStep = OPT_H + OPT_GAP;
        int maxOptScroll = Math.max(0, options.size() - OPT_VISIBLE);
        optionScroll.tick(maxOptScroll);
        updateHover(dmx, dmy, options);

        int textMaxW = GREETING_BOX[2] - GREETING_BOX[0] - GREETING_PAD_X * 2 - 12;
        String npcSpeech = (view != null && !view.getNpcText().isEmpty()) ? view.getNpcText() : profile.getGreeting();
        List<String> lines = wrapPlain(npcSpeech, textMaxW, 16);
        int visibleLines = Math.max(1, (GREETING_BOX[3] - GREETING_BOX[1] - GREETING_PAD_Y * 2) / GREETING_LINE_H);
        int maxScroll = Math.max(0, lines.size() - visibleLines);
        greetingScroll.tick(maxScroll);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        // Левый верхний заголовок собеседника (как STALCRAFT): роль, тонкая линия, имя
        drawRect(60, 48, 70, 58, C_ACCENT);
        text(profile.getRoleLabel(), 82, 43, 14.5F, C_TEXT, 0.3F, false, 340);
        drawRect(60, 72, 360, 74, 0xCCFFFFFF);
        text(ClientNpcState.getTitleName(), 60, 86, 22.0F, C_TEXT, 0.2F, true, 420);

        // Справа сверху: полупрозрачный блок реплики без общей серой коробки вокруг экрана
        box(GREETING_BOX[0], GREETING_BOX[1], GREETING_BOX[2], GREETING_BOX[3], C_CARD_TRANS, C_CARD_BORDER);
        int gx0 = GREETING_BOX[0] + GREETING_PAD_X;
        int gy0 = GREETING_BOX[1] + GREETING_PAD_Y;
        int gy1 = GREETING_BOX[3] - GREETING_PAD_Y;
        scissor(GREETING_BOX[0] + 4, gy0 - 4, GREETING_BOX[2] - 4, gy1 + 4);
        int shift = greetingScroll.pixels(GREETING_LINE_H);
        for (int i = 0; i < lines.size(); i++) {
            float ty = gy0 + i * GREETING_LINE_H - shift;
            if (ty + GREETING_LINE_H < gy0 - 4 || ty > gy1 + 4) {
                continue;
            }
            text(lines.get(i), gx0, ty, 16, C_TEXT, 0.0F, false, 0.0F);
        }
        endScissor();
        if (maxScroll > 0) {
            int sbX = GREETING_BOX[2] - 10;
            int sbH = gy1 - gy0;
            drawRect(sbX, gy0, sbX + 4, gy1, 0x66222222);
            int thumb = Math.max(20, sbH * visibleLines / lines.size());
            int thumbY = gy0 + (int) Math.round((sbH - thumb) * greetingScroll.offset() / maxScroll);
            drawRect(sbX, thumbY, sbX + 4, thumbY + thumb, 0xAA8A8A8A);
        }

        // Уведомление от ответа/действия (например, после лечения медиком)
        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text("> " + notice, RIGHT_X0 + 4, GREETING_BOX[3] + 12, 14,
                    ClientNpcState.isNoticeError() ? C_ERR : C_OK, 0.0F, false, RIGHT_X1 - RIGHT_X0 - 8);
        }

        // Варианты ответа игрока (уголковые скобки STALCRAFT + нумерация и теги Anomaly)
        scissor(RIGHT_X0 - 2, OPT_Y0 - 2, RIGHT_X1 + 2, OPT_VIEW_BOTTOM);
        int optShift = optionScroll.pixels(optStep);
        for (int i = 0; i < options.size(); i++) {
            DialogOption opt = options.get(i);
            int y0 = OPT_Y0 + i * optStep - optShift;
            int y1 = y0 + OPT_H;
            if (y1 < OPT_Y0 - 2 || y0 > OPT_VIEW_BOTTOM) {
                continue;
            }
            boolean active = hoveredOption == i || (hoveredOption < 0 && selectedIndex == i);

            drawRect(RIGHT_X0, y0, RIGHT_X1, y1, active ? C_OPT_HOVER : C_OPT_FILL);
            int frameColor = active ? (opt.stripeColor != 0 ? opt.stripeColor : C_ACCENT)
                    : (opt.stripeColor != 0 ? opt.stripeColor : 0xFF6B7078);
            brackets(RIGHT_X0, y0, RIGHT_X1, y1, frameColor);
            if (active || opt.stripeColor != 0) {
                drawRect(RIGHT_X0, y0 + 6, RIGHT_X0 + 3, y1 - 6, opt.stripeColor != 0 ? opt.stripeColor : C_ACCENT);
            }

            float midY = (y0 + y1) / 2.0F;
            String num = opt.keyNumber + ".";
            textMiddleLeft(num, RIGHT_X0 + 18, midY, 14.5F, active ? C_ACCENT : C_LABEL, 0.0F, active, 40);

            float tagW = opt.tag.isEmpty() ? 0.0F : textWidth(opt.tag, 13.5F, 0.2F, false) + 28.0F;
            float labelMax = (RIGHT_X1 - RIGHT_X0) - 68.0F - tagW;
            textMiddleLeft(opt.label, RIGHT_X0 + 50, midY, 15.0F,
                    active ? C_ACCENT : opt.labelColor, 0.1F, active, labelMax);
            if (!opt.tag.isEmpty()) {
                textMiddleRight(opt.tag, RIGHT_X1 - 18, midY, 13.5F, opt.tagColor, 0.2F, false, 260);
            }
        }
        endScissor();
        if (maxOptScroll > 0) {
            int sbX = RIGHT_X1 + 8;
            int sbH = OPT_VIEW_BOTTOM - OPT_Y0;
            drawRect(sbX, OPT_Y0, sbX + 4, OPT_VIEW_BOTTOM, 0x66222222);
            int thumb = Math.max(24, sbH * OPT_VISIBLE / options.size());
            int thumbY = OPT_Y0 + (int) Math.round((sbH - thumb) * optionScroll.offset() / maxOptScroll);
            drawRect(sbX, thumbY, sbX + 4, thumbY + thumb, 0xAA8A8A8A);
        }

        if (ClientNpcState.canEdit()) {
            drawSmallButton(BTN_ADMIN, "Настроить", hoveredAdmin);
        }

        String hintPrefix = options.size() > 1 ? ("1.." + options.size()) : "1";
        drawKeyHintsText(hintPrefix + " — выбрать · Enter — подтвердить · Esc — уйти", 1020, RIGHT_X0);
        GlStateManager.popMatrix();
    }

    private List<DialogOption> buildOptions(TraderProfile profile, DialogView view) {
        List<DialogOption> list = new ArrayList<>();
        int idx = 1;
        if (view != null) {
            final String nodeId = view.getNodeId();
            for (final DialogChoiceView ch : view.getChoices()) {
                int labelColor = ch.getHighlight() == DialogHighlight.MAIN_QUEST ? C_STORY
                        : ch.getHighlight() == DialogHighlight.SIDE_QUEST ? C_SIDE : C_TEXT;
                int tagColor = ch.getHighlight() == DialogHighlight.MAIN_QUEST ? C_STORY
                        : ch.getHighlight() == DialogHighlight.SIDE_QUEST ? C_SIDE : C_TAG_ACTION;
                int stripe = ch.getHighlight() == DialogHighlight.MAIN_QUEST ? C_STORY
                        : ch.getHighlight() == DialogHighlight.SIDE_QUEST ? C_SIDE : 0;
                list.add(new DialogOption(idx++, ch.getText(), ch.getTag(), labelColor, tagColor, stripe, () -> {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    ModNetwork.CHANNEL.sendToServer(PacketNpcAction.dialogChoice(
                            ClientNpcState.getEntityId(), nodeId, ch.getChoiceId()));
                }));
            }
        }
        boolean showServices = view == null || view.isShowServiceButtons();
        if (showServices) {
            if (profile.canBuyFromPlayer()) {
                list.add(new DialogOption(idx++, "Есть вещи на продажу", "[Продать]", C_TAG_ACTION, () -> {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_BUYBACK));
                }));
            } else if (profile.canResearchArtifacts()) {
                list.add(new DialogOption(idx++, "Нужно изучить артефакты", "[Изучение]", C_TAG_ACTION, () -> {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_RESEARCH));
                }));
            } else {
                if (profile.canRepair()) {
                    list.add(new DialogOption(idx++, "Нужно починить снаряжение", "[Ремонт]", C_TAG_ACTION, () -> {
                        UiSounds.play(ModSounds.ITEM_MOVE);
                        ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_REPAIR));
                    }));
                }
                if (profile.canSellGoods()) {
                    String tradeLabel = profile.isTechnician()
                            ? "Что есть для ремонта и крафта?"
                            : "Покажи, что у тебя есть";
                    list.add(new DialogOption(idx++, tradeLabel, "[Торговать]", C_TAG_ACTION, () -> {
                        UiSounds.play(ModSounds.ITEM_MOVE);
                        ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_TRADE));
                    }));
                }
            }
            MedicServiceSpec medic = profile.getMedic();
            if (medic.isEnabled()) {
                String priceTag = medic.getPrice() > 0L
                        ? "[Лечение - " + MoneyBalance.format(medic.getPrice()) + "]"
                        : "[Лечение - бесплатно]";
                list.add(new DialogOption(idx++, "Нужна медицинская помощь", priceTag, C_TAG_ACTION, () -> {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.MEDIC_HEAL));
                }));
            }
        }
        list.add(new DialogOption(idx, "До встречи", "[Уйти]", C_TAG_EXIT, () -> mc.displayGuiScreen(null)));
        return list;
    }

    private void updateHover(double dx, double dy, List<DialogOption> options) {
        hoveredOption = -1;
        int optStep = OPT_H + OPT_GAP;
        int optShift = optionScroll.pixels(optStep);
        if (dx >= RIGHT_X0 && dx < RIGHT_X1 && dy >= OPT_Y0 && dy < OPT_VIEW_BOTTOM) {
            for (int i = 0; i < options.size(); i++) {
                int y0 = OPT_Y0 + i * optStep - optShift;
                if (dy >= y0 && dy < y0 + OPT_H) {
                    hoveredOption = i;
                    selectedIndex = i;
                    break;
                }
            }
        }
        hoveredAdmin = ClientNpcState.canEdit()
                && dx >= BTN_ADMIN[0] && dx < BTN_ADMIN[2]
                && dy >= BTN_ADMIN[1] && dy < BTN_ADMIN[3];
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isInDialogActive()) {
            return; // во время сцены внутри диалога ввод заблокирован
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        updateCanvas();
        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null) {
            return;
        }
        List<DialogOption> options = buildOptions(profile, ClientNpcState.getDialogView());
        updateHover(toDesignX(mouseX), toDesignY(mouseY), options);
        if (hoveredOption >= 0 && hoveredOption < options.size()) {
            options.get(hoveredOption).action.run();
            return;
        }
        if (hoveredAdmin) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_ADMIN));
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        TraderProfile profile = ClientNpcState.getProfile();
        if (wheel != 0 && profile != null) {
            updateCanvas();
            double dy = toDesignY(height - Mouse.getEventY() * height / mc.displayHeight);
            int delta = wheel > 0 ? -1 : 1;
            DialogView view = ClientNpcState.getDialogView();
            if (dy >= OPT_Y0) {
                List<DialogOption> options = buildOptions(profile, view);
                optionScroll.by(delta, Math.max(0, options.size() - OPT_VISIBLE));
            } else {
                int textMaxW = GREETING_BOX[2] - GREETING_BOX[0] - GREETING_PAD_X * 2 - 12;
                String npcSpeech = (view != null && !view.getNpcText().isEmpty()) ? view.getNpcText() : profile.getGreeting();
                List<String> lines = wrapPlain(npcSpeech, textMaxW, 16);
                int visibleLines = Math.max(1, (GREETING_BOX[3] - GREETING_BOX[1] - GREETING_PAD_Y * 2) / GREETING_LINE_H);
                int maxScroll = Math.max(0, lines.size() - visibleLines);
                greetingScroll.by(delta, maxScroll);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isInDialogActive()) {
            return; // сцену нельзя пропустить
        }
        TraderProfile profile = ClientNpcState.getProfile();
        if (profile != null) {
            List<DialogOption> options = buildOptions(profile, ClientNpcState.getDialogView());
            if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_9) {
                int num = keyCode - Keyboard.KEY_1;
                if (num < options.size()) {
                    options.get(num).action.run();
                    return;
                }
            }
            if ((keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_W) && !options.isEmpty()) {
                selectedIndex = (selectedIndex - 1 + options.size()) % options.size();
                keepSelectedVisible(options.size());
                return;
            }
            if ((keyCode == Keyboard.KEY_DOWN || keyCode == Keyboard.KEY_S) && !options.isEmpty()) {
                selectedIndex = (selectedIndex + 1) % options.size();
                keepSelectedVisible(options.size());
                return;
            }
            if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER)
                    && selectedIndex >= 0 && selectedIndex < options.size()) {
                options.get(selectedIndex).action.run();
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void keepSelectedVisible(int total) {
        int max = Math.max(0, total - OPT_VISIBLE);
        int cur = (int) Math.floor(optionScroll.offset());
        if (selectedIndex < cur) {
            optionScroll.jumpTo(selectedIndex, max);
        } else if (selectedIndex >= cur + OPT_VISIBLE) {
            optionScroll.jumpTo(selectedIndex - OPT_VISIBLE + 1, max);
        }
    }

    private List<String> wrapPlain(String raw, float maxWidth, float size) {
        List<String> out = new ArrayList<>();
        String text = raw == null ? "" : raw;
        for (String paragraph : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && textWidth(candidate, size, 0.0F, false) > maxWidth) {
                    out.add(line.toString());
                    line.setLength(0);
                    appendBreakingWord(out, line, word, maxWidth, size);
                } else if (line.length() == 0 && textWidth(word, size, 0.0F, false) > maxWidth) {
                    appendBreakingWord(out, line, word, maxWidth, size);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    private void appendBreakingWord(List<String> out, StringBuilder line, String word, float maxWidth, float size) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            String candidate = line.toString() + c;
            if (line.length() > 0 && textWidth(candidate, size, 0.0F, false) > maxWidth) {
                out.add(line.toString());
                line.setLength(0);
            }
            line.append(c);
        }
    }
}
