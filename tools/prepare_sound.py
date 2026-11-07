#!/usr/bin/env python3
"""Превращает ваши звуки в формат игры и собирает sounds.json.

Как пользоваться:
  1. Положите звуки в папку art/audio/ (WAV, MP3, FLAC, OGG, M4A). Имя файла = имя события, см. tools/sound_events.py.
     Несколько вариантов: item_move.wav, item_move_2.wav, item_move_3.wav (игра выберет случайный).
  2. Запустите из корня репозитория:  python tools/prepare_sound.py
  (ключ --force пересобирает всё заново)
  3. Файлы появятся в src/main/resources/assets/despitechernobyl/sounds/ в формате OGG Vorbis (нужен ffmpeg),
     а sounds.json соберётся сам. Для событий, где вы дали свои файлы, заглушки (имена с __ph) отключаются.
"""
import json
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(__file__))
from sound_events import EVENTS, LOOPS, GAIN_DB, PEAK_TARGET_DB, LOOP_FADE_SECONDS  # noqa: E402

SRC = "art/audio"
DST = "src/main/resources/assets/despitechernobyl/sounds"
JSON_OUT = "src/main/resources/assets/despitechernobyl/sounds.json"
EXT = (".wav", ".mp3", ".flac", ".ogg", ".m4a", ".aac", ".aiff")


def event_of(stem):
    """item_move_2 -> item_move (вариант); radiation_level_1 -> radiation_level_1 (точное имя события важнее номера)."""
    base = stem.replace("__ph", "") if "__ph" in stem else stem
    ph = stem.split("__ph")[0]
    if ph in EVENTS:
        return ph
    if base in EVENTS:
        return base
    m = re.match(r"^(.*?)(?:_\d+)?$", base)
    return m.group(1)


def measure_peak_db(src):
    """Самый громкий момент записи в дБ (через ffmpeg volumedetect)."""
    out = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", src, "-af", "volumedetect", "-f", "null", "-"],
                         stderr=subprocess.PIPE, universal_newlines=True).stderr
    m = re.search(r"max_volume:\s*(-?[\d.]+) dB", out)
    return float(m.group(1)) if m else 0.0


def audio_filter(event, src):
    """Сначала громкость (ручное усиление GAIN_DB или выравнивание пика PEAK_TARGET_DB, с ограничителем от перегруза),
    потом обрезка тишины в начале. Порядок важен: тихое нарастание в начале не должно считаться тишиной."""
    gain = GAIN_DB.get(event, 0.0)
    if event in PEAK_TARGET_DB:
        gain = PEAK_TARGET_DB[event] - measure_peak_db(src)
    parts = []
    if gain:
        parts.append("volume=%.2fdB" % gain)
        parts.append("alimiter=limit=0.97")
    parts.append("silenceremove=start_periods=1:start_threshold=-55dB")
    return ",".join(parts)


def convert_one_shot(src, out, mono, event):
    """Короткий звук: громкость и обрезка тишины в начале (audio_filter), потом плавное затухание в самом конце,
    чтобы звук не обрывался щелчком. Обычная запись получает 20 мс; если конец записи громкий (звук оборван), затухание длиннее."""
    import numpy as np
    import soundfile as sf
    tmp = out + ".tmp.wav"
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-vn", "-af", audio_filter(event, src), "-ar", "44100"]
    if mono:
        cmd += ["-ac", "1"]  # звуки в мире только моно; остальные оставляем как записаны
    subprocess.run(cmd + [tmp], check=True)
    x, sr = sf.read(tmp, always_2d=True)
    os.remove(tmp)
    peak = float(np.max(np.abs(x))) + 1e-9
    k = max(1, int(sr * 0.05))
    tail = np.sqrt(np.mean(x[-k:] ** 2)) + 1e-9
    abrupt = 20.0 * np.log10(tail / peak) > -35.0  # последние 50 мс всего на 35 дБ тише пика: звук оборван
    fade = min(0.25, 0.35 * len(x) / sr) if abrupt else 0.02
    f = max(2, int(fade * sr))
    ramp = 0.5 * (1.0 + np.cos(np.pi * np.arange(f) / f))  # половина косинуса: от 1 к 0
    x[-f:] *= ramp[:, None]
    sf.write(out, x.astype("float32"), sr, format="OGG", subtype="VORBIS")
    return f / float(sr)


def make_loop(src, out, mono, fade_seconds=0.15, tail_floor_db=-50.0):
    """Делает бесшовную петлю: срезает тишину и затухание в конце, потом плавно сводит конец с началом.
    Подходит для треска и шума (щелчки случайные, поэтому шов не слышен). Нужны numpy и soundfile."""
    import numpy as np
    import soundfile as sf
    tmp = out + ".tmp.wav"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-vn", "-ac", "1" if mono else "2", "-ar", "44100", tmp], check=True)
    x, sr = sf.read(tmp, always_2d=True)
    os.remove(tmp)
    mag = np.max(np.abs(x), axis=1)
    win = int(sr * 0.05)
    floor = 10 ** (tail_floor_db / 20.0)
    # конец: последнее окно 50 мс, где громкость выше порога
    end = len(mag)
    while end - win > 0 and np.sqrt(np.mean(mag[end - win:end] ** 2)) < floor:
        end -= win
    # затухание в хвосте: отрезаем окна, пока громкость окна сильно ниже средней по файлу
    mean_rms = np.sqrt(np.mean(mag[:end] ** 2))
    while end - win > 0 and np.sqrt(np.mean(mag[end - win:end] ** 2)) < mean_rms * 0.35:
        end -= win
    start = 0
    while start + win < end and np.sqrt(np.mean(mag[start:start + win] ** 2)) < floor:
        start += win
    x = x[start:end]
    n = int(sr * fade_seconds)
    if len(x) < 4 * n:
        raise SystemExit("файл слишком короткий для петли: " + src)
    t = np.linspace(0.0, np.pi / 2.0, n)[:, None]
    head, tail = x[:n].copy(), x[-n:].copy()
    # равномерная по мощности перекрёстная склейка: начало плавно входит, конец плавно уходит
    x[:n] = head * np.sin(t) + tail * np.cos(t)
    x = x[:-n]
    sf.write(out, x.astype("float32"), sr, format="OGG", subtype="VORBIS")


def convert():
    done = []
    os.makedirs(DST, exist_ok=True)
    if not os.path.isdir(SRC):
        return done
    for name in sorted(os.listdir(SRC)):
        stem, ext = os.path.splitext(name)
        if ext.lower() not in EXT:
            continue
        event = event_of(stem)
        if event not in EVENTS:
            print("ПРОПУЩЕН (нет такого события): %s. Допустимые: %s" % (name, ", ".join(sorted(EVENTS))))
            continue
        mono = EVENTS[event][1]
        out = os.path.join(DST, stem + ".ogg")
        # не пересобираем то, что уже готово и новее исходника и списка событий (иначе в git лишние изменения из-за случайных номеров в ogg)
        newest_input = max(os.path.getmtime(os.path.join(SRC, name)), os.path.getmtime(os.path.join(os.path.dirname(__file__), "sound_events.py")),
                           os.path.getmtime(__file__))
        if "--force" not in sys.argv and os.path.exists(out) and os.path.getmtime(out) >= newest_input:
            print("без изменений: %s" % name)
            done.append(stem)
            continue
        src = os.path.join(SRC, name)
        if event in LOOPS:
            make_loop(src, out, mono, fade_seconds=LOOP_FADE_SECONDS.get(event, 0.15))
            print("OK %s -> %s (петля, %s)" % (name, out, "моно" if mono else "стерео"))
            done.append(stem)
            continue
        fade = convert_one_shot(src, out, mono, event)
        print("OK %s -> %s (%s, затухание в конце %d мс)" % (name, out, "моно" if mono else "как записано", round(fade * 1000)))
        done.append(stem)
    return done


def build_json():
    files = sorted(f[:-4] for f in os.listdir(DST) if f.endswith(".ogg"))
    data = {}
    for event, (category, _mono) in EVENTS.items():
        mine = [f for f in files if event_of(f.replace("__ph", "")) == event or f.startswith(event + "__ph")]
        own = [f for f in mine if "__ph" not in f]
        chosen = own if own else mine  # свои файлы важнее заглушек
        if not chosen:
            print("пока без звука (файла нет, в игре тишина): %s" % event)
            continue
        data[event] = {"category": category, "sounds": ["despitechernobyl:" + f for f in chosen]}
    with open(JSON_OUT, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    print("sounds.json: %d событий" % len(data))


if __name__ == "__main__":
    convert()
    build_json()
