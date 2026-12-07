#!/usr/bin/env python3
"""Делает простые временные звуки (заглушки), чтобы система звука работала, пока нет ваших файлов.
Имена с __ph: как только вы добавите свои файлы для события и запустите prepare_sound.py, заглушки отключатся.
Запуск из корня репозитория: python tools/gen_placeholder_sounds.py  (нужны numpy и soundfile)
"""
import os
import sys

import numpy as np
import soundfile as sf

sys.path.insert(0, os.path.dirname(__file__))
from sound_events import EVENTS, LOOPS  # noqa: E402

DST = "src/main/resources/assets/despitechernobyl/sounds"
SR = 44100
rng = np.random.RandomState(7)


def t(sec):
    return np.linspace(0, sec, int(SR * sec), endpoint=False)


def env(x, attack=0.002, decay=30.0):
    tt = t(len(x) / SR)
    a = np.minimum(1.0, tt / attack) if attack > 0 else 1.0
    return x * a * np.exp(-tt * decay)


def lowpass(x, k):
    out = np.copy(x)
    for i in range(1, len(x)):
        out[i] = out[i - 1] + (x[i] - out[i - 1]) * k
    return out


def click(seed, tone):
    r = np.random.RandomState(seed)
    n = r.randn(int(SR * 0.03))
    x = env(n * 0.9, 0.0005, 160.0) + env(np.sin(2 * np.pi * tone * t(0.03)), 0.0003, 200.0) * 0.4
    return x


def beep(freq, sec, vol=0.5):
    return env(np.sin(2 * np.pi * freq * t(sec)) * vol, 0.01, 10.0 / sec * 0.6)


def sweep(f0, f1, sec, vol=0.4):
    tt = t(sec)
    f = f0 + (f1 - f0) * tt / sec
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * vol * np.hanning(len(tt))


def rustle(sec):
    n = lowpass(rng.randn(int(SR * sec)), 0.6) * 0.5
    return n * np.hanning(len(n)) * (0.6 + 0.4 * np.sin(2 * np.pi * 18 * t(sec)))


def thud(sec, f=90.0, vol=0.7):
    return env(np.sin(2 * np.pi * f * t(sec)) * vol, 0.002, 18.0) + env(lowpass(rng.randn(int(SR * sec)), 0.15) * 0.3, 0.001, 30.0)


def metal(seed):
    r = np.random.RandomState(seed)
    x = np.zeros(int(SR * 0.18))
    for k, (f, d, v) in enumerate(((2300, 40, 0.5), (3700, 60, 0.35), (900, 25, 0.3))):
        x += env(np.sin(2 * np.pi * (f + r.randint(-60, 60)) * t(0.18)), 0.0005, d) * v
    return x


def pad(x, sec):
    out = np.zeros(int(SR * sec))
    out[:len(x)] = x[:len(out)]
    return out


def heartbeat():
    """«Тук-тук»: два низких удара, второй чуть слабее и через 0.24 с (по этому интервалу рисуется пульс на экране)."""
    out = np.zeros(int(SR * 0.5))
    for start, vol in ((0.0, 1.0), (0.24, 0.65)):
        beat = env(np.sin(2 * np.pi * 52 * t(0.2)), 0.004, 20.0) * vol + env(lowpass(rng.randn(int(SR * 0.2)), 0.05) * 0.5, 0.003, 28.0) * vol
        i = int(SR * start)
        out[i:i + len(beat)] += beat
    return out


def bell():
    """Звонок «готово»: две ноты и тихий металлический призвук поверх."""
    x = np.concatenate([beep(988, 0.09, 0.6), np.zeros(int(SR * 0.03)), beep(1319, 0.35, 0.7)])
    m = metal(7) * 0.3
    x[:len(m)] += m
    return x








SOUNDS = {
    "radiation_pulse__ph1": (heartbeat(), 2),
    "rad_level_up__ph1": (np.concatenate([beep(880, 0.12), np.zeros(int(SR * 0.05)), beep(1175, 0.16)]), 2),
    "ui_open__ph1": (sweep(500, 900, 0.12), 2),
    "ui_close__ph1": (sweep(900, 450, 0.12), 2),
    "item_pickup__ph1": (rustle(0.16), 1),
    "item_move__ph1": (thud(0.09, 160, 0.5), 2),
    "item_equip__ph1": (np.concatenate([metal(4), thud(0.1, 120, 0.4)]), 2),
    "item_unequip__ph1": (np.concatenate([thud(0.08, 140, 0.35), metal(5) * 0.7]), 2),
    "item_drop__ph1": (thud(0.22, 80, 0.8), 2),
    # верстак: открыть (шорох бумаги и глухой стук), старт (два щелчка), готово (звонок), чертёж (шорох и нота),
    # ремонт (три удара молотка), улучшение (трещотка вверх и звонкий щелчок)
    "workbench_open__ph1": (np.concatenate([rustle(0.12) * 0.7, thud(0.1, 110, 0.55)]), 2),
    "workbench_craft_start__ph1": (np.concatenate([click(1, 1800), np.zeros(int(SR * 0.05)), click(2, 2400)]), 2),
    "workbench_craft_done__ph1": (bell(), 2),
    "workbench_learn__ph1": (np.concatenate([rustle(0.14) * 0.7, beep(1047, 0.2, 0.5)]), 2),
    "workbench_repair__ph1": (np.concatenate([metal(10), thud(0.05, 140, 0.4), np.zeros(int(SR * 0.08)),
                                              metal(11), thud(0.05, 140, 0.4), np.zeros(int(SR * 0.08)), metal(12), thud(0.08, 120, 0.5)]), 2),
    "workbench_upgrade__ph1": (np.concatenate([sweep(250, 1300, 0.28, 0.4) * (0.6 + 0.4 * np.sign(np.sin(2 * np.pi * 40 * t(0.28)))),
                                               metal(20), beep(1760, 0.18, 0.4)]), 2),
    # срыв улучшения: хруст и падающий тон
    "workbench_upgrade_fail__ph1": (np.concatenate([metal(30) * 0.9, thud(0.06, 90, 0.6), sweep(520, 140, 0.35, 0.45)]), 2),
    # 3D-ПДА: доставание (шорох + мягкий двухтоновый пик включения), убирание (пик вниз + шорох),
    # приближение/отдаление (короткий шорох), вкладка (тактильный щелчок кнопки + тон), клик (мягкий щелчок)
    "pda_draw__ph1": (np.concatenate([rustle(0.18) * 0.55, beep(920, 0.06, 0.35), np.zeros(int(SR * 0.02)), beep(1320, 0.09, 0.4)]), 2),
    "pda_holster__ph1": (np.concatenate([beep(1080, 0.05, 0.3), beep(680, 0.08, 0.35), rustle(0.20) * 0.5]), 2),
    "pda_zoom_in__ph1": (rustle(0.14) * 0.45, 2),
    "pda_zoom_out__ph1": (rustle(0.12) * 0.38, 2),
    "pda_tab__ph1": (np.concatenate([click(41, 2100) * 0.85, beep(1480, 0.045, 0.25)]), 2),
    "pda_click__ph1": (pad(click(42, 2600) * 0.75, 0.07), 2),
    # звуков выброса здесь больше нет: они нарезаны из записи автора (tools/cut_emission.py), сирена и конец без звука по решению автора
}


def main():
    os.makedirs(DST, exist_ok=True)
    for name, (data, channels) in SOUNDS.items():
        event = name.split("__")[0]
        assert event in EVENTS, event
        peak = max(1e-6, float(np.max(np.abs(data))))
        data = (data / peak * 0.8).astype("float32")
        if event not in LOOPS:  # у зацикленного звука конец сведён с началом, затухание в конце разорвало бы петлю
            f = int(SR * 0.035)  # плавное затухание в конце: звук не обрывается щелчком
            data[-f:] *= (0.5 * (1.0 + np.cos(np.pi * np.arange(f) / f))).astype("float32")
        if channels == 2:
            data = np.stack([data, data], axis=1)
        sf.write(os.path.join(DST, name + ".ogg"), data, SR, format="OGG", subtype="VORBIS")
    print("OK: %d заглушек" % len(SOUNDS))


if __name__ == "__main__":
    main()
