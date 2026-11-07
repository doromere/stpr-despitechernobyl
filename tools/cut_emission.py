#!/usr/bin/env python3
"""Режет общую запись выброса (art/audio/source/emission_full.ogg, 168 секунд) на звуки игры.

Запуск из корня проекта:
    python tools/cut_emission.py        (нужен ffmpeg)
    python tools/prepare_sound.py       (превращает куски в звуки игры и собирает sounds.json)

Куски кладутся в art/audio/ под именами событий. Границы правятся в таблице CLIPS ниже (секунды в исходной записи):
послушайте результат в игре, сдвиньте начало или конец, запустите оба скрипта ещё раз.
  начало, конец    откуда и докуда резать (секунды от начала общей записи)
  вход, выход      плавное нарастание в начале и затухание в конце куска (секунды); у петли оба 0, шов сводит prepare_sound.py
"""
import os
import subprocess
import sys

SRC = "art/audio/source/emission_full.ogg"
DST = "art/audio"

# (имя события, начало, конец, вход, выход, пояснение)
CLIPS = [
    ("emission_intro", 0.0, 26.2, 0.0, 0.15, "нарастание перед ударом: играет в конце предупреждения 2, заканчивается на начале волны"),
    ("emission_hit", 26.2, 30.7, 0.0, 1.5, "резкий удар: на начале волны и на каждом ударе выброса (каждые 15 секунд)"),
    ("emission_wave", 96.5, 118.0, 0.0, 0.0, "ровный гул: петля на всю волну (шов 1.5 с делает prepare_sound.py); участок 96.5..118 самый ровный по громкости"),
    ("emission_thunder", 49.5, 55.0, 0.12, 2.0, "гром, вариант 1 (в записи треск на 50.0 и 52.8)"),
    ("emission_thunder_2", 93.5, 99.0, 0.12, 2.0, "гром, вариант 2 (в записи всплеск на 94.0)"),
    ("emission_thunder_3", 153.0, 158.0, 0.12, 1.5, "гром, вариант 3 (в записи треск на 153.9 и 157.3)"),
]


def cut(name, start, end, fade_in, fade_out):
    length = end - start
    filters = []
    if fade_in > 0:
        filters.append("afade=t=in:st=0:d=%.3f" % fade_in)
    if fade_out > 0:
        filters.append("afade=t=out:st=%.3f:d=%.3f" % (length - fade_out, fade_out))
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-ss", "%.3f" % start, "-i", SRC, "-t", "%.3f" % length, "-vn"]
    if filters:
        cmd += ["-af", ",".join(filters)]
    out = os.path.join(DST, name + ".ogg")
    # ogg-файл ниже качеством не станет: берём высокое качество, чтобы не терять лишнего при двойной перекодировке
    subprocess.run(cmd + ["-c:a", "libvorbis", "-q:a", "7", out], check=True)
    print("OK %-20s %6.1f..%-6.1f (%.1f с) -> %s" % (name, start, end, length, out))


def main():
    if not os.path.exists(SRC):
        sys.exit("нет исходника " + SRC)
    for name, start, end, fade_in, fade_out, _note in CLIPS:
        cut(name, start, end, fade_in, fade_out)


if __name__ == "__main__":
    main()
