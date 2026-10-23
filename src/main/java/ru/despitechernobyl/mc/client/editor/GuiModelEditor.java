package ru.despitechernobyl.mc.client.editor;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.client.config.GuiSlider;
import ru.despitechernobyl.core.props.ObjectTransform;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketModelEdit;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Окно редактора объектов: размер по трём осям (можно связать в один), поворот в любой угол, наклон, крен и смещение.
 * Изменения сразу уходят на сервер (не чаще раза в 3 тика) и видны в мире за окном. Только для творческого режима и операторов.
 */
public class GuiModelEditor extends GuiScreen implements GuiSlider.ISlider {

    private static final int ID_LINK = 100;
    private static final int ID_RESET = 101;
    private static final int ID_DONE = 102;

    // порядок как в ObjectTransform.toArray(): размер x, y, z; поворот, наклон, крен; смещение x, y, z
    private static final double[] MIN = {ObjectTransform.MIN_SCALE, ObjectTransform.MIN_SCALE, ObjectTransform.MIN_SCALE, -180, -180, -180, -1, -1, -1};
    private static final double[] MAX = {ObjectTransform.MAX_SCALE, ObjectTransform.MAX_SCALE, ObjectTransform.MAX_SCALE, 180, 180, 180, 1, 1, 1};
    private static final String[] KEYS = {"scale_x", "scale_y", "scale_z", "yaw", "pitch", "roll", "offset_x", "offset_y", "offset_z"};
    private static final String[] SUFFIX = {"", "", "", "°", "°", "°", "", "", ""};

    private final BlockPos pos;
    private final double[] values;
    private final GuiSlider[] sliders = new GuiSlider[9];
    private boolean linkScale = true;
    private GuiButton linkButton;
    private boolean dirty;
    private int sendCooldown;
    private boolean updating;

    public GuiModelEditor(BlockPos pos) {
        this.pos = pos;
        TileEntity tile = net.minecraft.client.Minecraft.getMinecraft().world.getTileEntity(pos);
        values = tile instanceof TileEntityLootContainer ? ((TileEntityLootContainer) tile).getTransform().toArray()
                : ObjectTransform.IDENTITY.toArray();
        linkScale = Math.abs(values[0] - values[1]) < 1.0e-3 && Math.abs(values[1] - values[2]) < 1.0e-3;
    }

    @Override
    public void initGui() {
        int col = 150;
        int cx = width / 2;
        int left = cx - col - 6;
        int right = cx + 6;
        int top = height / 2 - 96;
        // слева размер и смещение, справа вращение
        int[][] layout = {{0, 0}, {1, 0}, {2, 0}, {6, 0}, {7, 0}, {8, 0}, {3, 1}, {4, 1}, {5, 1}};
        int[] row = {0, 0};
        for (int[] item : layout) {
            int i = item[0];
            int gx = item[1] == 0 ? left : right;
            int gy = top + 22 + row[item[1]] * 24 + (i >= 6 && item[1] == 0 ? 6 : 0);
            row[item[1]]++;
            GuiSlider s = new GuiSlider(i, gx, gy, col, 20, I18n.format("ui.despitechernobyl.editor." + KEYS[i]) + ": ", SUFFIX[i],
                    MIN[i], MAX[i], round(values[i], i), true, true, this);
            s.precision = i >= 3 && i < 6 ? 1 : 2; // углы с десятой долей градуса, размер и смещение с сотыми
            updating = true; // updateSlider() вызывает обработчик: при создании окна он не должен ничего менять
            s.updateSlider();
            updating = false;
            sliders[i] = s;
            buttonList.add(s);
        }
        linkButton = new GuiButton(ID_LINK, right, top + 22 + 3 * 24 + 6, col, 20, linkLabel());
        buttonList.add(linkButton);
        buttonList.add(new GuiButton(ID_RESET, left, height / 2 + 82, 100, 20, I18n.format("ui.despitechernobyl.editor.reset")));
        buttonList.add(new GuiButton(ID_DONE, cx + 56, height / 2 + 82, 100, 20, I18n.format("gui.done")));
    }

    private static double round(double v, int index) {
        double k = index >= 3 && index < 6 ? 10.0 : 100.0;
        return Math.round(v * k) / k;
    }

    private String linkLabel() {
        return I18n.format(linkScale ? "ui.despitechernobyl.editor.link_on" : "ui.despitechernobyl.editor.link_off");
    }

    @Override
    public void onChangeSliderValue(GuiSlider slider) {
        if (updating) {
            return;
        }
        values[slider.id] = slider.getValue();
        if (linkScale && slider.id < 3) {
            updating = true;
            for (int i = 0; i < 3; i++) {
                values[i] = slider.getValue();
                if (i != slider.id) {
                    sliders[i].setValue(slider.getValue());
                    sliders[i].updateSlider();
                }
            }
            updating = false;
        }
        dirty = true;
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_DONE) {
            send();
            mc.displayGuiScreen(null);
        } else if (button.id == ID_LINK) {
            linkScale = !linkScale;
            linkButton.displayString = linkLabel();
        } else if (button.id == ID_RESET) {
            double[] identity = ObjectTransform.IDENTITY.toArray();
            updating = true;
            for (int i = 0; i < 9; i++) {
                values[i] = identity[i];
                sliders[i].setValue(identity[i]);
                sliders[i].updateSlider();
            }
            updating = false;
            dirty = true;
        }
    }

    private void send() {
        ModNetwork.CHANNEL.sendToServer(new PacketModelEdit(pos, ObjectTransform.fromArray(values)));
        dirty = false;
    }

    @Override
    public void updateScreen() {
        if (sendCooldown > 0) {
            sendCooldown--;
        }
        if (dirty && sendCooldown == 0) {
            send();
            sendCooldown = 3;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // фон не затемняем, чтобы видеть объект
        int cx = width / 2;
        int top = height / 2 - 96;
        drawRect(cx - 164, top - 6, cx + 164, height / 2 + 108, 0xA0101010);
        drawCenteredString(fontRenderer, I18n.format("ui.despitechernobyl.editor.title"), cx, top - 3, 0xFFFFFF);
        drawString(fontRenderer, I18n.format("ui.despitechernobyl.editor.col_size"), cx - 156, top + 11, 0xAAAAAA);
        drawString(fontRenderer, I18n.format("ui.despitechernobyl.editor.col_rotation"), cx + 6, top + 11, 0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
