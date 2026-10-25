package ru.despitechernobyl.core.inventory;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Запись состояния предмета в байты: износ (float), ступень (byte), модификации (число и имена). Общая для сетки и снаряжения. */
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
    }

    /** Читает состояние: версия 1 без износа (100%), версия 2 только износ, версия 3 полное. */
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
        return new ItemState(condition, grade, mods);
    }
}
