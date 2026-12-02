package ru.despitechernobyl.core.inventory;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Запись состояния предмета в байты: износ, ступень, модификации, изучение и эффективность артефакта. Общая для сетки и снаряжения. */
final class StateCodec {

    private StateCodec() {
    }

    static void write(DataOutputStream out, ItemState state) throws IOException {
        out.writeFloat(state.getCondition());
        out.writeByte(state.getGrade());
        out.writeByte(state.getMods().size());
        for (String mod : state.getMods()) {
            out.writeUTF(mod);
        }
        out.writeBoolean(state.isStudied());
        out.writeFloat(state.getEfficiency());
    }

    /** Читает состояние: v1 без износа, v2 только износ, v3 +улучшения, v4 +изучение и эффективность артефакта. */
    static ItemState read(DataInputStream in, int version) throws IOException {
        if (version < 2) {
            return ItemState.NEW;
        }
        float condition = in.readFloat();
        if (version < 3) {
            return ItemState.of(condition);
        }
        int grade = in.readUnsignedByte();
        int n = in.readUnsignedByte();
        if (n > ItemState.MAX_MODS) {
            throw new IllegalArgumentException("too many mods: " + n);
        }
        List<String> mods = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            mods.add(in.readUTF());
        }
        if (version < 4) {
            return new ItemState(condition, grade, mods);
        }
        boolean studied = in.readBoolean();
        float efficiency = in.readFloat();
        return new ItemState(condition, grade, mods, studied, efficiency);
    }
}
