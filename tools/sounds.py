"""Rebuild the game sounds, sounds.json and docs/SOUND_CREDITS.md from CC0 recordings.

Needs soundfile, numpy and imageio-ffmpeg. Originals are cached outside the project,
in <temp>/siliconics_sounds/originals or $SILICONICS_SOUND_CACHE, and downloaded when absent.
"""
import json
import os
import subprocess
import tempfile
import urllib.request
from pathlib import Path

import imageio_ffmpeg
import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "common/src/main/resources/assets/siliconics"
CREDITS = ROOT / "docs/SOUND_CREDITS.md"
CACHE = Path(os.environ.get("SILICONICS_SOUND_CACHE",
                            Path(tempfile.gettempdir()) / "siliconics_sounds/originals"))
CHECKED = "2026-12-19"
RATE = 44100
# How loud each group is to the ear, see heard_db. Every sound of a group is equally loud: what runs all day lies lowest,
# then the small sounds beside it, then what answers something the player did.
LOOP_DB = -44.0
DETAIL_DB = -38.0
SHOT_DB = -29.0
# How far a finished file may lie from its group.
SPREAD_DB = 1.0
PEAK = 10 ** (-1.5 / 20)
# Past this much limiting a click loses its snap, so it is left quieter instead.
MAX_LIMIT_DB = 9.0
CROSSFADE = 1.0

# Freesound id: (uploader id in the preview URL, author, title). Each page states CC0.
SOURCES = {
    329546: (3474310, "ivolipa", "Computer_Tower_Fan_Front.wav"),
    349689: (2205380, "thaighaudio", "070916 Machine room server rack fans 3.wav"),
    321503: (2633921, "viertelnachvier", "hard disk drive (Seagate, 1999)"),
    584035: (10105137, "Distracked", "Background Noise - Air Purifier"),
    477409: (9990460, "01me0w", "dry_scroll_pump .wav"),
    516759: (3874107, "jameswrowles", "Small Diesel Generator"),
    453445: (612689, "kyles", "hum electric transformer in large room2.flac"),
    182366: (2015227, "Klerrp", "Maxtor Atlas 10K V - 10000rpm - FDB"),
    493891: (3544425, "Crinkem", "Vintage Hard Drive Read and Idle"),
    155882: (2015227, "Klerrp", "Conner CFS420a - 3600rpm - BB"),
    569970: (6819822, "conath", "Broken iPod 1.8\" Hard Drive tries to spin up, clicking noises, whirring"),
    378913: (2273054, "EverydaySounds", "Failing Hard Drive"),
    845461: (16236894, "LukaCafuka", "S-VHS VTR tape insert & eject"),
    614362: (1149179, "squashy555", "CNC Stepper Motors.wav"),
    384701: (1067129, "bassmosphere", "Relay and loud click"),
    867783: (19181807, "cb9382", "Pc Power Button"),
    167848: (71257, "qubodup", "Mainboard Error Code"),
    817703: (12024110, "chungus43A", "[200th sound] Lenovo desktop RAM error beep"),
    159696: (71257, "qubodup", "USB Cable Connect And Disconnect (Plug)"),
    466344: (9862237, "valli39", "1 (9)_plug in_out USB.wav"),
    432906: (2731617, "Maajora", "Unplug"),
    499078: (10821747, "16FPanskaVyskocil_Tom", "USB, plugged out.wav"),
    725319: (5287430, "Sadiquecat", "Mini ratchet Wera Tool-check-Plus ACW"),
    609534: (1629501, "5ro4", "Keyboard single key presses.wav"),
    349140: (2792951, "Yoyodaman234", "Tilt Train Door Open 2B"),
    723999: (15639698, "D31V228", "Servo motor working"),
    262509: (3719168, "OBXJohn", "Gym Lights Powering Up"),
}

# (event, file, source, start s, end s, high-pass Hz)
# Each loop is the longest steady stretch of its recording, so that nothing in it marks the repeat.
# The cryostat's is a whole number of its 0.817 s pump strokes after the crossfade, which keeps the beat across the seam.
LOOPS = [
    ("fan_loop", "fan_loop", 329546, 4.4, 16.4, 30),
    ("server_loop", "server_loop", 349689, 9.5, 40.2, 30),
    ("drive_loop", "drive_loop", 321503, 94.0, 125.0, 30),
    ("cleanroom_loop", "cleanroom_loop", 584035, 0.2, 10.0, 40),
    ("cryostat_loop", "cryostat_loop", 477409, 225.0, 255.41, 30),
    ("generator_loop", "generator_loop", 516759, 129.5, 160.5, 30),
    ("matter_loop", "matter_loop", 453445, 0.3, 28.5, 30),
]
SHOTS = [
    ("drive_seek", "drive_seek_1", 182366, 4.15, 4.95, 200),
    ("drive_seek", "drive_seek_2", 182366, 5.95, 6.70, 200),
    ("drive_seek", "drive_seek_3", 182366, 11.52, 12.35, 200),
    ("drive_seek", "drive_seek_4", 493891, 0.34, 0.86, 200),
    ("drive_seek", "drive_seek_5", 493891, 5.10, 5.40, 200),
    ("drive_seek", "drive_seek_6", 155882, 4.22, 5.50, 150),
    ("drive_fail", "drive_fail_1", 569970, 9.50, 11.95, 200),
    ("drive_fail", "drive_fail_2", 569970, 13.95, 16.55, 200),
    ("drive_fail", "drive_fail_3", 378913, 0.22, 2.05, 300),
    ("drive_spin_up", "drive_spin_up", 155882, 0.05, 3.00, 60),
    ("drive_spin_down", "drive_spin_down", 155882, 11.88, 14.85, 60),
    ("tape", "tape", 845461, 15.18, 18.10, 80),
    ("lithography", "lithography", 614362, 24.15, 27.10, 80),
    ("power_on", "power_on", 384701, 0.02, 0.56, 60),
    ("power_off", "power_off", 867783, 0.08, 0.56, 60),
    ("boot", "boot", 167848, 1.49, 2.53, 300),
    ("alert", "alert", 817703, 0.00, 1.20, 100),
    ("plug", "plug_1", 159696, 2.83, 3.10, 150),
    ("plug", "plug_2", 466344, 7.64, 7.92, 150),
    ("unplug", "unplug_1", 432906, 2.14, 2.45, 100),
    ("unplug", "unplug_2", 499078, 0.18, 0.47, 100),
    ("crimp", "crimp", 725319, 3.00, 3.75, 100),
    ("type", "type_1", 609534, 1.05, 1.48, 40),
    ("type", "type_2", 609534, 4.12, 4.62, 40),
    ("type", "type_3", 609534, 5.02, 5.50, 40),
    ("type", "type_4", 609534, 8.13, 8.65, 40),
    ("type", "type_5", 609534, 11.04, 11.50, 40),
    ("type", "type_6", 609534, 23.08, 23.42, 40),
    ("door", "door", 349140, 0.58, 2.95, 40),
    ("dish", "dish", 723999, 11.55, 12.50, 80),
    ("quantum_link", "quantum_link", 262509, 7.10, 9.60, 30),
    # The small sounds a humming block makes now and then.
    ("detail_drive", "detail_drive_1", 182366, 1.07, 1.40, 200),
    ("detail_drive", "detail_drive_2", 182366, 3.22, 3.50, 200),
    ("detail_drive", "detail_drive_3", 182366, 20.22, 20.52, 200),
    ("detail_relay", "detail_relay_1", 384701, 0.03, 0.16, 100),
    ("detail_relay", "detail_relay_2", 867783, 0.09, 0.17, 100),
    ("detail_relay", "detail_relay_3", 845461, 5.07, 5.18, 100),
    ("detail_coil", "detail_coil_1", 453445, 3.00, 3.70, 80),
    ("detail_coil", "detail_coil_2", 453445, 14.40, 14.95, 80),
    ("detail_coil", "detail_coil_3", 453445, 22.10, 22.90, 80),
]

# Seconds of fade-out for cuts taken from a sound that carries on, so they die away
# instead of stopping dead.
RELEASE = {"drive_spin_up": 0.3, "drive_spin_down": 1.2, "quantum_link": 0.8,
           "detail_coil_1": 0.35, "detail_coil_2": 0.3, "detail_coil_3": 0.4}
# Seconds of fade-in, for a swell of hum that must not start with a click.
ATTACK = {"detail_coil_1": 0.2, "detail_coil_2": 0.15, "detail_coil_3": 0.25}

# Where a loop is dulled, in Hz. A scroll pump squeals at every stroke, and only the throb under it may be heard all day.
DULL = {"cryostat_loop": 400}

# Blocks of audible range; drives and desktop fans stay local, big plant carries.
ATTENUATION = {
    "fan_loop": 8, "server_loop": 16, "drive_loop": 8, "cleanroom_loop": 16, "cryostat_loop": 16,
    "generator_loop": 8, "matter_loop": 16, "drive_seek": 8, "drive_fail": 8, "drive_spin_up": 8,
    "drive_spin_down": 8, "tape": 8, "lithography": 8, "power_on": 8, "power_off": 8, "boot": 8,
    "alert": 16, "plug": 8, "unplug": 8, "crimp": 8, "type": 8, "door": 16, "dish": 16,
    "quantum_link": 16, "detail_drive": 8, "detail_relay": 8, "detail_coil": 8,
}


def page_url(sid):
    return f"https://freesound.org/people/{SOURCES[sid][1]}/sounds/{sid}/"


def preview_url(sid):
    return f"https://cdn.freesound.org/previews/{sid // 1000}/{sid}_{SOURCES[sid][0]}-hq.ogg"


def load(sid):
    """Mono float samples at RATE, downloading the original first if it is not cached."""
    path = CACHE / f"{sid}.ogg"
    if not path.exists():
        CACHE.mkdir(parents=True, exist_ok=True)
        request = urllib.request.Request(preview_url(sid), headers={"User-Agent": "sound-build"})
        with urllib.request.urlopen(request, timeout=120) as response:
            path.write_bytes(response.read())
    raw = subprocess.run(
        [imageio_ffmpeg.get_ffmpeg_exe(), "-v", "error", "-i", str(path),
         "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"],
        check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype=np.float32).astype(np.float64)


def highpass(x, hz):
    pad = RATE // 2
    padded = np.pad(x, pad, mode="reflect")
    f = np.fft.rfftfreq(len(padded), 1 / RATE)
    ramp = np.clip((f - hz / 2) / (hz / 2), 0, 1)
    out = np.fft.irfft(np.fft.rfft(padded) * (0.5 - 0.5 * np.cos(np.pi * ramp)), len(padded))
    return out[pad:-pad]


def lowpass(x, hz):
    pad = RATE // 2
    padded = np.pad(x, pad, mode="reflect")
    f = np.fft.rfftfreq(len(padded), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(padded) / np.sqrt(1 + (f / hz) ** 8), len(padded))[pad:-pad]


def cut(source, start, end, hz):
    # Filtering a margin either side keeps the filter's edge effects out of the cut.
    a, b = int(start * RATE), int(end * RATE)
    lo, hi = max(0, a - RATE), min(len(source), b + RATE)
    return highpass(source[lo:hi], hz)[a - lo:b - lo]


def weigh(x):
    """The A curve: what is left of a sound once the pitches the ear is dull to are turned down."""
    n = len(x) + RATE
    f2 = np.fft.rfftfreq(n, 1 / RATE) ** 2
    curve = 12194 ** 2 * f2 ** 2 / ((f2 + 20.6 ** 2) * np.sqrt((f2 + 107.7 ** 2) * (f2 + 737.9 ** 2)) * (f2 + 12194 ** 2))
    return np.fft.irfft(np.fft.rfft(x, n) * curve * 10 ** (2 / 20), n)[:len(x)]


def heard_db(x, looped):
    """Loudness to the ear: of a loop as a whole, of any other sound in its loudest eighth of a second, which is about
    as long as the ear takes to judge one."""
    y = weigh(x)
    if looped:
        return 10 * np.log10(np.mean(y ** 2) + 1e-12)
    n = RATE // 8
    energy = np.concatenate(([0.0], np.cumsum(np.pad(y, n) ** 2)))
    return 10 * np.log10(np.max(energy[n:] - energy[:-n]) / n + 1e-12)


def level(x, target, looped):
    """Brings a sound to its loudness. Holding back a peak takes some away again, so it goes round a few times."""
    most = 20 * np.log10(PEAK / np.abs(x).max()) + MAX_LIMIT_DB
    gain = 0.0
    for _ in range(8):
        y = limit(x * 10 ** (min(gain, most) / 20))
        gain += target - heard_db(y, looped)
    return y


def limit(x):
    """Turn peaks down smoothly over a few milliseconds instead of clipping them."""
    need = np.minimum(1.0, PEAK / np.maximum(np.abs(x), 1e-12))
    if need.min() == 1.0:
        return x
    span = RATE // 500
    windows = np.lib.stride_tricks.sliding_window_view(np.pad(need, span * 2, mode="edge"), span * 2 + 1)
    held = windows.min(axis=1)
    gain = np.convolve(held, np.ones(span * 2 + 1) / (span * 2 + 1), mode="same")[span:span + len(x)]
    return x * gain


def make_shot(source, start, end, target, hz, release=0.0, attack=0.0):
    x = cut(source, start, end, hz)
    heard = np.nonzero(np.abs(x) > np.abs(x).max() * 10 ** (-45 / 20))[0]
    margin = RATE // 200
    x = x[max(0, heard[0] - margin):heard[-1] + margin + 1]
    head = max(margin, int(attack * RATE))
    x[:head] *= np.linspace(0, 1, head)
    tail = max(margin, int(release * RATE))
    x[-tail:] *= np.linspace(1, 0, tail)
    return level(x, target, False)


def make_loop(source, start, end, target, hz, dull=None):
    """Blend the last second into the first, so the file's end runs on into its beginning."""
    x = cut(source, start, end, hz)
    if dull:
        x = lowpass(x, dull)
    n = int(CROSSFADE * RATE)
    head, tail = x[:n], x[-n:]
    t = np.linspace(0, np.pi / 2, n)
    up, down = np.sin(t), np.cos(t)
    # Steady hum is partly in phase with itself, which a plain equal-power fade would make swell.
    r = np.clip(np.dot(head, tail) / (np.linalg.norm(head) * np.linalg.norm(tail) + 1e-12), -0.9, 0.9)
    norm = np.sqrt(up ** 2 + down ** 2 + 2 * r * up * down)
    y = x[n:].copy()
    y[-n:] = (tail * down + head * up) / norm
    return level(y, target, True)


def write_ogg(path, x):
    with sf.SoundFile(path, "w", RATE, 1, format="OGG", subtype="VORBIS", compression_level=0.6) as f:
        # libsndfile's Vorbis encoder can overflow its stack on one large write.
        for i in range(0, len(x), 4096):
            f.write(x[i:i + 4096])


def seam(x):
    """Step across the loop point and the 99th percentile step inside the file."""
    return abs(x[0] - x[-1]), np.percentile(np.abs(np.diff(x)), 99)


def write_text(path, text):
    path.write_text(text, encoding="utf-8", newline="\n")


def main():
    out = ASSETS / "sounds"
    out.mkdir(parents=True, exist_ok=True)
    CREDITS.parent.mkdir(parents=True, exist_ok=True)
    cache, events, rows, failures = {}, {}, [], []
    jobs = [(make_loop, True, row) for row in LOOPS] + [(make_shot, False, row) for row in SHOTS]
    for make, looped, (event, name, sid, start, end, hz) in jobs:
        target = LOOP_DB if looped else DETAIL_DB if event.startswith("detail") else SHOT_DB
        if sid not in cache:
            cache[sid] = load(sid)
        path = out / f"{name}.ogg"
        options = {key: table[name] for key, table in (("release", RELEASE), ("attack", ATTACK), ("dull", DULL)) if name in table}
        write_ogg(path, make(cache[sid], start, end, target, hz, **options))
        y, rate = sf.read(path)
        line = (f"{name:18s} {len(y) / rate:5.2f} s {path.stat().st_size / 1024:6.1f} KB  "
                f"heard {heard_db(y, looped):6.1f} dB  "
                f"peak {20 * np.log10(np.abs(y).max()):5.1f} dB")
        if np.abs(y).max() >= 0.999:
            failures.append(f"{name} clips")
        if abs(heard_db(y, looped) - target) > SPREAD_DB:
            failures.append(f"{name} is {heard_db(y, looped) - target:+.1f} dB from its group")
        if looped:
            step, typical = seam(y)
            line += f"  seam {step:.5f} <= {typical:.5f}"
            if step > typical:
                failures.append(f"{name} seam {step:.5f} above {typical:.5f}")
        print(line)
        events.setdefault(event, []).append(
            {"name": f"siliconics:{name}", "stream": False, "attenuation_distance": ATTENUATION[event]})
        rows.append(f"| `{name}` | {SOURCES[sid][2]} | {SOURCES[sid][1]} | {page_url(sid)} "
                    f"| Creative Commons 0 | {CHECKED} |")

    write_text(ASSETS / "sounds.json", json.dumps(
        {event: {"subtitle": f"siliconics.subtitle.{event}", "sounds": sounds}
         for event, sounds in events.items()}, indent=2) + "\n")
    write_text(CREDITS, "\n".join([
        "# Sound credits", "",
        "Every sound is cut from a recording published on freesound.org under Creative Commons 0",
        "(https://creativecommons.org/publicdomain/zero/1.0/). The files were made from the public",
        "HQ previews, which are the same work under the same licence. Generated by `tools/sounds.py`.", "",
        "| id | title | author | page | licence | checked |",
        "|---|---|---|---|---|---|", *rows, ""]))
    total = sum(p.stat().st_size for p in out.glob("*.ogg"))
    print(f"{len(rows)} files, {total / 1024:.0f} KB")
    if total > 3 * 1024 * 1024:
        failures.append("sounds folder over 3 MB")
    if failures:
        raise SystemExit("\n".join(failures))


if __name__ == "__main__":
    main()
