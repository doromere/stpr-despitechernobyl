package ru.despitechernobyl.core.quest;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Бинарная сериализация состояния квестов игрока для NBT и сетевой синхронизации.
 */
public final class QuestCodec {

    private static final int VERSION = 1;

    private QuestCodec() {
    }

    public static byte[] encode(PlayerQuestData data) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeByte(VERSION);
            if (data == null) {
                out.writeUTF("");
                out.writeInt(0);
                out.writeInt(0);
                out.writeInt(0);
                return baos.toByteArray();
            }
            out.writeUTF(data.getTrackedQuestId());

            Set<String> flags = data.getFlags();
            out.writeInt(flags.size());
            for (String f : flags) {
                out.writeUTF(f);
            }

            Map<String, Long> completed = data.getCompletedAtEpochSec();
            out.writeInt(completed.size());
            for (Map.Entry<String, Long> e : completed.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeLong(e.getValue());
            }

            Map<String, QuestProgress> active = data.getActive();
            out.writeInt(active.size());
            for (QuestProgress p : active.values()) {
                out.writeUTF(p.getQuestId());
                out.writeInt(p.getStageIndex());
                out.writeLong(p.getStartedEpochSec());
                out.writeLong(p.getStageDeadlineEpochSec());
                int n = p.getObjectiveArraySize();
                out.writeInt(n);
                for (int i = 0; i < n; i++) {
                    out.writeInt(p.getCount(i));
                    out.writeBoolean(p.getFlag(i));
                }
            }
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode PlayerQuestData", e);
        }
    }

    public static PlayerQuestData decode(byte[] raw) {
        PlayerQuestData data = new PlayerQuestData();
        if (raw == null || raw.length == 0) {
            return data;
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
            int version = in.readUnsignedByte();
            if (version != VERSION) {
                return data;
            }
            String tracked = in.readUTF();

            int flagCount = Math.max(0, in.readInt());
            for (int i = 0; i < flagCount; i++) {
                data.setFlag(in.readUTF());
            }

            int completedCount = Math.max(0, in.readInt());
            for (int i = 0; i < completedCount; i++) {
                String qId = in.readUTF();
                long when = in.readLong();
                data.markCompleted(qId, when);
            }

            int activeCount = Math.max(0, in.readInt());
            for (int i = 0; i < activeCount; i++) {
                String qId = in.readUTF();
                int stageIdx = in.readInt();
                long started = in.readLong();
                long deadline = in.readLong();
                int n = Math.max(0, in.readInt());
                int[] counts = new int[n];
                boolean[] objFlags = new boolean[n];
                for (int j = 0; j < n; j++) {
                    counts[j] = in.readInt();
                    objFlags[j] = in.readBoolean();
                }
                data.putActive(new QuestProgress(qId, stageIdx, counts, objFlags, started, deadline));
            }
            data.setTrackedQuestId(tracked);
            return data;
        } catch (IOException e) {
            return new PlayerQuestData();
        }
    }
}
