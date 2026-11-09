package ru.despitechernobyl.core.weapon;

/**
 * Состояние оружия в руках и то, какие кадры анимации показать: бездействие, выстрелы, перезарядка, осмотр.
 *
 * Анимация одна общая дорожка, а затвор и гильза двигаются по своему времени (иначе их не оторвать от общей позы):
 *  - основной кадр {@link #mainFrame()}: оружие, руки, магазин, спуск;
 *  - кадр затвора {@link #boltFrame()}: после последнего патрона затвор остаётся отодвинутым;
 *  - кадр гильзы {@link #casingFrame()}: гильза вылетает после каждого выстрела.
 * Каждый выстрел это один такт записи (покой, отдача, покой), при быстрой стрельбе он проигрывается быстрее.
 * Перезарядка пустого оружия идёт по записи (затвор отпускается в конце); перезарядка с патроном в стволе
 * (тактическая) пока та же запись, но затвор держится вперёд.
 * Это правила (ядро): без Minecraft; время передаёт вызывающий.
 */
public final class WeaponAnimator {

    public enum State {
        IDLE, FIRING, RELOADING, INSPECTING
    }

    /** За сколько секунд дыхание включается и выключается. */
    private static final double BREATH_IN = 0.25;
    private static final double BREATH_OUT = 0.08;

    private final WeaponClips clips;
    private final double shotInterval;
    private final double reloadSeconds;
    private final boolean auto;

    private State state = State.IDLE;
    private int capacity;
    private int ammo;
    private boolean boltBack;
    private boolean triggerDown;
    private boolean pressPending;
    private double cooldown;
    private double cycle = Double.POSITIVE_INFINITY; // секунд с начала такта стрельбы
    private double cycleSeconds;
    private double sinceShot = Double.POSITIVE_INFINITY;
    private double stateTime;                         // секунд в перезарядке или осмотре
    private double stateSeconds;
    private boolean tactical;
    private double breath;
    private int shotsFired;
    private int dryFires;
    private int reloadsDone;

    /**
     * @param rpm выстрелов в минуту
     * @param reloadSeconds длительность перезарядки (0 или меньше: как в записи)
     * @param auto true: очередью, пока спуск зажат; false: по одному на нажатие
     */
    public WeaponAnimator(WeaponClips clips, double rpm, double reloadSeconds, boolean auto, int capacity) {
        if (rpm <= 0) {
            throw new IllegalArgumentException("rpm must be positive");
        }
        this.clips = clips;
        this.shotInterval = 60.0 / rpm;
        this.reloadSeconds = reloadSeconds > 0 ? reloadSeconds : clips.reloadSeconds();
        this.auto = auto;
        this.capacity = Math.max(0, capacity);
        this.ammo = this.capacity;
    }

    // --- управление ---

    public void setTrigger(boolean down) {
        if (down && !triggerDown) {
            pressPending = true;
        }
        triggerDown = down;
    }

    /** Начать перезарядку. false, если она не нужна (полный магазин, затвор вперёд) или идёт другое действие. */
    public boolean reload() {
        if ((state != State.IDLE && state != State.FIRING) || (ammo >= capacity && !boltBack)) {
            return false;
        }
        tactical = !boltBack;
        state = State.RELOADING;
        stateTime = 0;
        stateSeconds = reloadSeconds;
        return true;
    }

    /** Осмотр оружия. false, если идёт другое действие. */
    public boolean inspect() {
        if (state != State.IDLE) {
            return false;
        }
        state = State.INSPECTING;
        stateTime = 0;
        stateSeconds = clips.inspectSeconds();
        return true;
    }

    /** Убрать оружие: всё прерывается, затвор остаётся как был. */
    public void holster() {
        state = State.IDLE;
        triggerDown = false;
        pressPending = false;
        cycle = Double.POSITIVE_INFINITY;
        breath = 0;
    }

    /** Меняет ёмкость магазина (поставили магазин другого размера): лишние патроны пропадают. */
    public void setCapacity(int newCapacity) {
        capacity = Math.max(0, newCapacity);
        if (ammo > capacity) {
            ammo = capacity;
        }
    }

    public void setAmmo(int value) {
        ammo = Math.max(0, Math.min(capacity, value));
        boltBack = ammo == 0; // пустое оружие: затвор остаётся отодвинутым
    }

    // --- время ---

    public void update(double seconds) {
        if (seconds <= 0 || Double.isNaN(seconds)) {
            return;
        }
        cooldown = Math.max(cooldown - seconds, -seconds);
        if (cycle < Double.POSITIVE_INFINITY) {
            cycle += seconds;
        }
        if (sinceShot < Double.POSITIVE_INFINITY) {
            sinceShot += seconds;
        }
        if (state == State.RELOADING || state == State.INSPECTING) {
            stateTime += seconds;
            if (stateTime >= stateSeconds) {
                if (state == State.RELOADING) {
                    ammo = capacity;
                    boltBack = false;
                    reloadsDone++;
                }
                state = State.IDLE;
            }
        } else {
            if (state == State.FIRING && cycle >= cycleSeconds) {
                state = State.IDLE;
            }
            boolean want = auto ? triggerDown : pressPending;
            if (want && cooldown <= 0) {
                if (ammo > 0) {
                    shoot();
                } else {
                    dryFires++;
                    cooldown = shotInterval;
                }
            }
        }
        pressPending = false;
        double target = state == State.IDLE ? 1.0 : 0.0;
        double rate = state == State.IDLE ? 1.0 / BREATH_IN : 1.0 / BREATH_OUT;
        breath = target > breath ? Math.min(target, breath + rate * seconds) : Math.max(target, breath - rate * seconds);
    }

    private void shoot() {
        ammo--;
        shotsFired++;
        if (ammo == 0) {
            boltBack = true;
        }
        cooldown += shotInterval;
        cycle = 0;
        cycleSeconds = Math.min(clips.shotSeconds(), shotInterval);
        sinceShot = 0;
        state = State.FIRING;
    }

    // --- что показывать ---

    public State getState() {
        return state;
    }

    /** Кадр общей дорожки для оружия, рук, магазина и спуска. */
    public double mainFrame() {
        switch (state) {
            case FIRING:
                return clips.shotStart + Math.min(1.0, cycle / cycleSeconds) * (clips.shotEnd - clips.shotStart);
            case RELOADING:
                return clips.reloadStart + Math.min(1.0, stateTime / stateSeconds) * (clips.reloadEnd - clips.reloadStart);
            case INSPECTING:
                return clips.inspectStart + Math.min(1.0, stateTime / stateSeconds) * (clips.inspectEnd - clips.inspectStart);
            default:
                return clips.idleFrame;
        }
    }

    /** Кадр, по которому двигается затвор. */
    public double boltFrame() {
        if (state == State.RELOADING) {
            return tactical ? clips.idleFrame : mainFrame();
        }
        if (boltBack) {
            if (state == State.FIRING && cycle < cycleSeconds * 0.5) {
                return mainFrame(); // последний выстрел: затвор ещё едет назад
            }
            return clips.boltBackFrame;
        }
        return state == State.IDLE ? clips.idleFrame : mainFrame();
    }

    /** Кадр, по которому вылетает гильза: после выстрела летит, потом лежит на месте (в патроннике, не видна). */
    public double casingFrame() {
        if (sinceShot < clips.casingSeconds()) {
            return clips.casingStart + sinceShot * clips.fps;
        }
        return clips.idleFrame;
    }

    /** Насколько показывать дыхание (0..1): только в бездействии, плавно. */
    public double breathWeight() {
        return breath;
    }

    public int getAmmo() {
        return ammo;
    }

    public int getCapacity() {
        return capacity;
    }

    public boolean isBoltBack() {
        return boltBack;
    }

    public boolean isTacticalReload() {
        return state == State.RELOADING && tactical;
    }

    public int getShotsFired() {
        return shotsFired;
    }

    public int getDryFires() {
        return dryFires;
    }

    public int getReloadsDone() {
        return reloadsDone;
    }
}
