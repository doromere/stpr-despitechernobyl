package ru.despitechernobyl.core.ui;

/**
 * Что сейчас скрыто на экране для скриншота: интерфейс (клавиша F1) и рука с оружием (клавиша «Скрыть руку», по умолчанию Insert).
 * Правила: F1 включает и выключает интерфейс, и при каждом нажатии рука возвращается; клавиша руки работает только пока интерфейс скрыт.
 * Это правила (ядро): без Minecraft.
 */
public final class HudToggle {

    private boolean hudHidden;
    private boolean handHidden;

    /** Нажали F1. */
    public void pressHudKey() {
        hudHidden = !hudHidden;
        handHidden = false;
    }

    /** Нажали клавишу руки (Insert). Пока интерфейс виден, ничего не делает: сначала F1. */
    public void pressHandKey() {
        if (hudHidden) {
            handHidden = !handHidden;
        }
    }

    /** Выход из мира: всё снова видно. */
    public void reset() {
        hudHidden = false;
        handHidden = false;
    }

    public boolean isHudHidden() {
        return hudHidden;
    }

    public boolean isHandHidden() {
        return handHidden;
    }
}
