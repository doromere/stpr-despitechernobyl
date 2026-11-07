package ru.despitechernobyl.core.emission;

/**
 * Длина звукового файла OGG Vorbis в секундах без декодирования: частота из заголовка Vorbis, число отсчётов из последней страницы файла.
 * Нужна, чтобы вступление выброса само узнавало свою длину и заканчивалось ровно на начале волны, какой бы файл ни положил автор.
 * Это правила (ядро): без Minecraft.
 */
public final class OggDuration {

    private static final byte[] VORBIS_ID = {1, 'v', 'o', 'r', 'b', 'i', 's'};

    private OggDuration() {
    }

    /** Длина в секундах или -1, если это не OGG Vorbis (или файл повреждён). */
    public static double seconds(byte[] ogg) {
        if (ogg == null || ogg.length < 64) {
            return -1.0;
        }
        int rate = -1;
        int limit = Math.min(ogg.length - 16, 512);
        for (int i = 0; i < limit && rate < 0; i++) {
            boolean match = true;
            for (int k = 0; k < VORBIS_ID.length; k++) {
                if (ogg[i + k] != VORBIS_ID[k]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                rate = (int) readLe(ogg, i + 12, 4); // 7 байт метки, 4 версия, 1 число каналов, потом частота
            }
        }
        long samples = -1L;
        for (int i = ogg.length - 14; i >= 0; i--) {
            if (ogg[i] == 'O' && ogg[i + 1] == 'g' && ogg[i + 2] == 'g' && ogg[i + 3] == 'S' && ogg[i + 4] == 0) {
                samples = readLe(ogg, i + 6, 8); // позиция последней страницы в отсчётах
                break;
            }
        }
        if (rate <= 0 || samples <= 0L) {
            return -1.0;
        }
        return samples / (double) rate;
    }

    private static long readLe(byte[] b, int at, int count) {
        long v = 0L;
        for (int i = count - 1; i >= 0; i--) {
            v = (v << 8) | (b[at + i] & 0xFFL);
        }
        return v;
    }
}
