package ru.despitechernobyl.core.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Очередь уведомлений для окна сообщений (обмен, друзья, отряды, выброс, предупреждения): сколько показывается каждое, как плавно
 * появляется и гаснет, что делать, если пришло слишком много сразу. Сам текст и рисование это дело клиента ({@code NotificationHud}),
 * здесь только правила и время. Это правила (ядро): без Minecraft.
 *
 * Новое уведомление встаёт наверх. Показывается не больше {@code maxVisible} штук: если пришло больше, самое старое сразу начинает гаснуть.
 * Уведомление с тем же ключом ({@code key}) заменяет прежнее на месте (например, повторное «повышенный фон» не плодит копии, а
 * обновляет текст и начинает отсчёт заново). Шкала внизу окна показывает, сколько времени осталось.
 */
public final class NotificationQueue {

    /** Секунд на плавное появление. */
    public static final double FADE_IN_SECONDS = 0.30;
    /** Секунд на плавное гашение. */
    public static final double FADE_OUT_SECONDS = 0.45;

    /** Одно уведомление: готовые тексты и время жизни. */
    public static final class Entry {
        private final long id;
        private final String key;
        private NotificationKind kind;
        private String header;
        private String label;
        private String title;
        private String body;
        private String time;
        private double lifetime;
        private double age;

        private Entry(long id, String key) {
            this.id = id;
            this.key = key;
        }

        public long getId() {
            return id;
        }

        /** Ключ для замены (может быть null: тогда не заменяется). */
        public String getKey() {
            return key;
        }

        public NotificationKind getKind() {
            return kind;
        }

        /** Шапка над заголовком («Внимание · КПК»). */
        public String getHeader() {
            return header;
        }

        /** Подпись под значком («Опасно»). */
        public String getLabel() {
            return label;
        }

        public String getTitle() {
            return title;
        }

        public String getBody() {
            return body;
        }

        /** Время в углу окна («14:32»), как задал клиент при получении. */
        public String getTime() {
            return time;
        }

        /** Сколько секунд окно держится (без плавного гашения). */
        public double getLifetime() {
            return lifetime;
        }

        /** Сколько секунд прошло с появления. */
        public double getAge() {
            return age;
        }

        /** Прозрачность окна 0..1: плавно проявляется и гаснет. */
        public double alpha() {
            double in = Math.min(1.0, age / FADE_IN_SECONDS);
            double out = age <= lifetime ? 1.0 : Math.max(0.0, 1.0 - (age - lifetime) / FADE_OUT_SECONDS);
            return in * out;
        }

        /** Сколько времени осталось, 1 в начале и 0 в конце: длина шкалы внизу окна. */
        public double remaining() {
            return lifetime <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, 1.0 - age / lifetime));
        }

        /** Насколько окно ещё «выезжает» при появлении: 1 в начале, 0 когда выехало (для сдвига). */
        public double slideIn() {
            double t = Math.min(1.0, age / FADE_IN_SECONDS);
            double inv = 1.0 - t;
            return inv * inv;
        }

        private boolean finished() {
            return age >= lifetime + FADE_OUT_SECONDS;
        }
    }

    private final int maxVisible;
    private final List<Entry> entries = new ArrayList<>(); // новые в начале
    private long nextId = 1;

    public NotificationQueue(int maxVisible) {
        if (maxVisible < 1) {
            throw new IllegalArgumentException("нужно показывать хотя бы одно уведомление");
        }
        this.maxVisible = maxVisible;
    }

    public int getMaxVisible() {
        return maxVisible;
    }

    /**
     * Добавляет уведомление. Если {@code key} не null и такое уже есть, оно обновляется на месте (текст, вид, отсчёт заново).
     * @param lifetimeSeconds сколько секунд держится окно (не меньше 1)
     */
    public Entry add(String key, NotificationKind kind, String header, String label, String title, String body, String time, double lifetimeSeconds) {
        Entry entry = null;
        if (key != null) {
            for (Entry e : entries) {
                if (key.equals(e.key) && !isGoing(e)) {
                    entry = e;
                    break;
                }
            }
        }
        boolean fresh = entry == null;
        if (fresh) {
            entry = new Entry(nextId++, key);
        }
        entry.kind = kind == null ? NotificationKind.INFO : kind;
        entry.header = header == null ? "" : header;
        entry.label = label == null ? "" : label;
        entry.title = title == null ? "" : title;
        entry.body = body == null ? "" : body;
        entry.time = time == null ? "" : time;
        entry.lifetime = Math.max(1.0, Double.isNaN(lifetimeSeconds) ? 6.0 : lifetimeSeconds);
        if (fresh) {
            entries.add(0, entry);
            trim();
        } else {
            entry.age = FADE_IN_SECONDS; // обновление не «проявляется» заново (уже видно), только отсчёт идёт сначала
        }
        return entry;
    }

    /** Лишние уведомления (старее {@code maxVisible} по порядку) сразу начинают гаснуть. */
    private void trim() {
        int alive = 0;
        for (Entry e : entries) {
            if (isGoing(e)) {
                continue;
            }
            alive++;
            if (alive > maxVisible) {
                e.age = Math.max(e.age, e.lifetime);
            }
        }
    }

    private static boolean isGoing(Entry e) {
        return e.age >= e.lifetime;
    }

    /** Время идёт: растёт возраст, закончившиеся убираются. */
    public void update(double seconds) {
        if (!(seconds > 0.0) || Double.isInfinite(seconds)) {
            return;
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            e.age += seconds;
            if (e.finished()) {
                entries.remove(i);
            }
        }
    }

    /** Что показывать сейчас: новые сверху. Список только для чтения. */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Убирает уведомление сразу (начинает гасить). */
    public void dismiss(long id) {
        for (Entry e : entries) {
            if (e.id == id && !isGoing(e)) {
                e.age = e.lifetime;
            }
        }
    }

    /** Убирает всё мгновенно (выход из мира). */
    public void clear() {
        entries.clear();
    }
}
