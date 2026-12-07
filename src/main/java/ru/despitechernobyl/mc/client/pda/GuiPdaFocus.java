package ru.despitechernobyl.mc.client.pda;

import java.io.IOException;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.pda.PdaScreenMath;

/**
 * Прозрачный экран фокуса в режиме приближения ПДА (ПКМ):
 * освобождает курсор мыши для кликов, прокрутки колеса и ввода поиска прямо на 3D-экране ПДА,
 * не затемняя мир и не ставя игру на паузу.
 */
public final class GuiPdaFocus extends GuiScreen {

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (!PdaHandler.isZoomedOrZoomingIn()) {
            mc.displayGuiScreen(null);
            return;
        }
        PdaScreenMath.Hit hit = raycastCurrentMouse();
        PdaScreenUi.setHover(hit.inside, hit.u, hit.v);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            PdaScreenUi.handleScroll(wheel);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 1) {
            // ПКМ — плавно отдалить ПДА от глаз и вернуть управление камерой
            PdaHandler.exitZoom();
            mc.displayGuiScreen(null);
            return;
        }
        if (mouseButton == 0) {
            PdaScreenMath.Hit hit = raycastCurrentMouse();
            if (hit.inside) {
                PdaScreenUi.ClickAction act = PdaScreenUi.handleClick(hit.u, hit.v, mc);
                if (act == PdaScreenUi.ClickAction.TAB_NEXT) {
                    PdaHandler.triggerTabAnim();
                } else if (act == PdaScreenUi.ClickAction.TAB_PREV) {
                    PdaHandler.triggerTabPrevAnim();
                } else if (act == PdaScreenUi.ClickAction.MAP_CLICKED) {
                    PdaHandler.triggerMapClickAnim();
                }
            } else {
                PdaScreenUi.clearTextFocus();
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        // Если в фокусе строка поиска Справочника — сначала отдаём клавиши ей
        if (PdaScreenUi.isTextInputFocused()) {
            PdaScreenUi.handleKeyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (PdaScreenUi.isModalOpen()) {
                PdaScreenUi.closeModal();
                return;
            }
            PdaHandler.exitZoom();
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == PdaHandler.TOGGLE.getKeyCode()) {
            PdaHandler.togglePda();
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            if (isShiftKeyDown()) {
                PdaScreenUi.prevTab();
                PdaHandler.triggerTabPrevAnim();
            } else {
                PdaScreenUi.nextTab();
                PdaHandler.triggerTabAnim();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_E) {
            PdaScreenUi.nextTab();
            PdaHandler.triggerTabAnim();
            return;
        }
        if (keyCode == Keyboard.KEY_Q) {
            PdaScreenUi.prevTab();
            PdaHandler.triggerTabPrevAnim();
            return;
        }
        int targetTab = -1;
        if (keyCode == Keyboard.KEY_1) targetTab = PdaScreenUi.TAB_PROFILE;
        else if (keyCode == Keyboard.KEY_2) targetTab = PdaScreenUi.TAB_MAP;
        else if (keyCode == Keyboard.KEY_3) targetTab = PdaScreenUi.TAB_QUESTS;
        else if (keyCode == Keyboard.KEY_4) targetTab = PdaScreenUi.TAB_GUIDE;
        else if (keyCode == Keyboard.KEY_5) targetTab = PdaScreenUi.TAB_MAIL;
        else if (keyCode == Keyboard.KEY_6) targetTab = PdaScreenUi.TAB_AUCTION;
        if (targetTab >= 0 && targetTab != PdaScreenUi.getActiveTab()) {
            boolean forward = targetTab > PdaScreenUi.getActiveTab();
            PdaScreenUi.setTab(targetTab);
            if (forward) {
                PdaHandler.triggerTabAnim();
            } else {
                PdaHandler.triggerTabPrevAnim();
            }
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        PdaScreenUi.clearHover();
    }

    private PdaScreenMath.Hit raycastCurrentMouse() {
        int dw = Math.max(1, mc.displayWidth);
        int dh = Math.max(1, mc.displayHeight);
        double ndcX = (Mouse.getX() / (double) dw) * 2.0 - 1.0;
        double ndcY = (Mouse.getY() / (double) dh) * 2.0 - 1.0;
        return PdaRenderer.raycastScreen(ndcX, ndcY);
    }
}
