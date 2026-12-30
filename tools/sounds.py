"""Rebuild the game sounds, sounds.json and docs/SOUND_CREDITS.md. Each sound is cut from CC0 recordings, or made by this script.

Run with no names to write every file, or name files (without .ogg) to write only those. sounds.json and the credits always
cover all of them, so the other files must be there already.

Needs soundfile, numpy and imageio-ffmpeg. Originals are cached outside the project,
in <temp>/siliconics_sounds/originals or $SILICONICS_SOUND_CACHE, and downloaded when absent.
"""
import json
import os
import subprocess
import sys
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
# The machines of a server room stand everywhere, so what they say lies under everything else.
BACK_DB = -47.0
BLEEP_DB = -44.0
DETAIL_DB = -38.0
SHOT_DB = -29.0
# Loops that are mostly silence, with blips or tones between, are levelled by their loudest eighth of a second.
COMPUTE_DB = -43.0
QUBIT_DB = -42.0
# A machine at work does one thing after another, such as a sweep or a weld, and is levelled the same way.
WORK_DB = -41.0
# A press works so low that small speakers and the ear lose most of it.
PRESS_DB = -34.0
# A dish that searches is only just there.
RADIO_DB = -46.0
# The made answers to an order are under the other answers, as a tone carries further than a click.
NOTE_DB = SHOT_DB - 6
# How far a finished file may lie from its group.
SPREAD_DB = 1.0
PEAK = 10 ** (-1.5 / 20)
# What the script makes is stored this much louder, and sounds.json has the game turn it down again. An encoder drops what it
# takes to be too soft to hear, and in a file as quiet as these that is most of the detail.
LIFT = 4
# Cut loops that lie elsewhere than LOOP_DB, and those that are mostly gaps and are levelled by their loudest eighth of a second.
STEADY = {"library_loop": BACK_DB, "laser_loop": -49.0}
BURSTS = {"compute_loop": COMPUTE_DB, "replicator_loop": WORK_DB, "condenser_loop": PRESS_DB, "sensor_loop": WORK_DB}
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
    715176: (11084783, "Suhuy", "Spaceship Interior Midflight Engine Pumping Background"),
    677736: (14767014, "logant547", "Transformer buzz"),
    264827: (1038806, "unfa", "MIG Welding"),
    729390: (14953219, "Funky_Audio", "SCICmpt_Retro Scifi Computer Room_Funky Audio_Sonic Spices"),
    493162: (9159316, "Breviceps", "Submarine Sonar"),
    734566: (14078153, "horraceradishh", "Soft Mechanical Whirring from Tape Player Motor"),
    866648: (17409132, "Andriejus", "Hydraulic press working and shut down"),
    521298: (3562198, "gecop", "scanner epson V600"),
    545962: (10403690, "Cloud-10", "Radio Static 2"),
    610405: (12024110, "chungus43A", "sci-fi machine 6 (transporter).wav"),
    385995: (3474310, "ivolipa", "Welding_3_continious.wav"),
    384121: (6184330, "afnan808", "washing machine rinse .wav"),
}
# When the licence of a page was read, where it was after the others.
CHECKED_ON = dict.fromkeys((715176, 677736, 264827, 729390, 493162, 734566, 866648), "2026-12-26") | dict.fromkeys((521298, 545962, 610405, 385995, 384121), "2026-12-27")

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
    ("quantum_loop", "quantum_loop", 715176, 4.0, 29.0, 34),
    ("power_loop", "power_loop", 677736, 4.0, 29.0, 40),
    ("library_loop", "library_loop", 734566, 3.0, 15.5, 30),
    ("compute_loop", "compute_loop", 729390, 40.0, 73.0, 80),
    ("replicator_loop", "replicator_loop", 264827, 1.0, 10.2, 110),
    ("condenser_loop", "condenser_loop", 866648, 1.0, 14.4, 30),
    ("sensor_loop", "sensor_loop", 493162, 0.0, 9.4, 200),
    ("laser_loop", "laser_loop", 610405, 0.0, 1.94, 30),
    ("fabricator_loop", "fabricator_loop", 385995, 22.0, 52.4, 40),
    ("bench_loop", "bench_loop", 384121, 0.0, 10.0, 30),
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
    # A card or module going into a slot.
    ("seat", "seat_1", 159696, 4.182, 4.206, 150),
    ("seat", "seat_2", 466344, 0.876, 0.912, 150),
]
# Small one-shots that answer nothing a player does, or so little that they must lie under what does.
QUIET = {"detail_drive", "detail_relay", "detail_coil", "seat"}

# Seconds of fade-out for cuts taken from a sound that carries on, so they die away
# instead of stopping dead.
RELEASE = {"drive_spin_up": 0.3, "drive_spin_down": 1.2, "quantum_link": 0.8,
           "detail_coil_1": 0.35, "detail_coil_2": 0.3, "detail_coil_3": 0.4}
# Seconds of fade-in, for a swell of hum that must not start with a click.
ATTACK = {"detail_coil_1": 0.2, "detail_coil_2": 0.15, "detail_coil_3": 0.25}

# Where a loop is dulled, in Hz. A scroll pump squeals at every stroke, and only the throb under it may be heard all day.
DULL = {"cryostat_loop": 400, "power_loop": 700, "library_loop": 900, "compute_loop": 1100, "replicator_loop": 2200, "condenser_loop": 900}
# How many times slower than recorded a loop runs, which lowers it as much.
SLOW = {"sensor_loop": 1.6}
# Seconds of blending for a recording too short for the usual one.
FADE = {"laser_loop": 0.25}

# Blocks of audible range; drives and desktop fans stay local, big plant carries.
ATTENUATION = {
    "fan_loop": 8, "server_loop": 16, "drive_loop": 8, "cleanroom_loop": 16, "cryostat_loop": 16,
    "generator_loop": 8, "drive_seek": 8, "drive_fail": 8, "drive_spin_up": 8,
    "drive_spin_down": 8, "tape": 8, "lithography": 8, "power_on": 8, "power_off": 8, "boot": 8,
    "alert": 16, "plug": 8, "unplug": 8, "crimp": 8, "type": 8, "door": 16, "dish": 16,
    "quantum_link": 16, "detail_drive": 8, "detail_relay": 8, "detail_coil": 8, "quantum_loop": 16, "compute_loop": 8,
    "qubit_loop": 16, "power_loop": 8, "seat": 8, "beep": 8, "boop": 8, "chime": 8,
    "capacitor_loop": 8, "laser_loop": 8, "scanner_loop": 8, "replicator_loop": 8, "condenser_loop": 8, "fabricator_loop": 8,
    "reader_loop": 8, "bench_loop": 8, "loader_loop": 16, "sensor_loop": 16, "link_loop": 8, "antenna_loop": 8, "library_loop": 8,
    "switch_loop": 8, "nas_loop": 8, "radio_loop": 8,
    "reactor_loop": 16, "reactor_start": 16, "reactor_stop": 16,
    "tunnel_loop": 16, "tunnel_start": 16, "tunnel_stop": 16,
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


def make_loop(source, start, end, target, hz, dull=None, slow=1.0, whole=True, over=None, fade=CROSSFADE):
    """Blend the last moment into the first, so the file's end runs on into its beginning."""
    x = cut(source, start, end, hz)
    if slow != 1:
        x = np.interp(np.arange(int(len(x) * slow)) / slow, np.arange(len(x)), x)
    if dull:
        x = lowpass(x, dull)
    n = int(fade * RATE)
    head, tail = x[:n], x[-n:]
    t = np.linspace(0, np.pi / 2, n)
    up, down = np.sin(t), np.cos(t)
    # Steady hum is partly in phase with itself, which a plain equal-power fade would make swell.
    r = np.clip(np.dot(head, tail) / (np.linalg.norm(head) * np.linalg.norm(tail) + 1e-12), -0.9, 0.9)
    norm = np.sqrt(up ** 2 + down ** 2 + 2 * r * up * down)
    y = x[n:].copy()
    y[-n:] = (tail * down + head * up) / norm
    return level(over(y) if over else y, target, whole)


def shaped_noise(n, rng, lo, hi, slope, knee=None, steep=0.0):
    """Noise that repeats exactly after n samples, because it is built from whole cycles."""
    f = np.fft.rfftfreq(n, 1 / RATE)
    mag = np.zeros_like(f)
    band = (f >= lo) & (f <= hi)
    mag[band] = f[band] ** -slope
    if knee:
        over = band & (f > knee)
        mag[over] *= (knee / f[over]) ** steep
    spec = mag * rng.rayleigh(1.0, len(f)) * np.exp(2j * np.pi * rng.random(len(f)))
    x = np.fft.irfft(spec, n)
    return x / np.sqrt(np.mean(x ** 2))


def swell(t):
    return 1 + 0.06 * np.sin(2 * np.pi * 0.05 * t) + 0.04 * np.sin(2 * np.pi * 0.2 * t + 1.0)


def room(x, seconds, decay, mix, cutoff, rng):
    """A room around a loop, wrapped over the loop point so that the tail of the last sound runs into the start."""
    n = len(x)
    tail = np.arange(int(seconds * RATE)) / RATE
    echo = np.zeros(n)
    echo[:len(tail)] = rng.standard_normal(len(tail)) * np.exp(-tail / decay)
    echo /= np.sqrt(np.sum(echo ** 2))
    wet = np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(echo), n)
    f = np.fft.rfftfreq(n, 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x + mix * wet) / np.sqrt(1 + (f / cutoff) ** 8), n)


def put(x, at, piece, gain=1.0):
    """Adds a piece at a time in seconds. What runs past the end goes on at the start."""
    x[(int(at * RATE) + np.arange(len(piece))) % len(x)] += gain * piece


def ping(freq, decay=0.9):
    """A soft ping, as from an instrument in the next room."""
    seconds = 3.2 * decay
    t = np.arange(int(seconds * RATE)) / RATE
    x = sum(a * np.sin(2 * np.pi * freq * k * t) * np.exp(-t * (1 + 0.8 * i) / decay) for i, (k, a) in enumerate([(1, 1.0), (2, 0.22), (3.01, 0.06)]))
    return x * rise(seconds, 0.015, 0.4)


def telemetry(rng, base, count, gap):
    """A line of readings: even beeps on two or three pitches, each one rounded."""
    scale = base * 2 ** (rng.permutation([0, 3, 5, 7, 10])[:3] / 12)
    x = np.zeros(int((count * gap + 0.3) * RATE))
    for i in range(count):
        length = 0.6 * gap
        put(x, i * gap, glide([scale[rng.integers(0, 3)]] * 2, length, (1.0, 0.12)) * rise(length, 0.25 * length, 0.6 * length), rng.uniform(0.6, 1.0))
    return x


def chirp(base, steps, length=0.085, gap=0.1):
    """A panel that answers a touch: a few clean notes, each leaning up a little into its pitch."""
    x = np.zeros(int((len(steps) * gap + 0.2) * RATE))
    for i, step in enumerate(steps):
        f = base * 2 ** (step / 12)
        put(x, i * gap, glide([f * 0.96, f, f], length, (1.0, 0.18, 0.04)) * rise(length, 0.012, 0.05), 1.0 if i == 0 else 0.8)
    return x


def murmur(seconds, rng, low, high, rate):
    """An old computer that thinks: low tones that step about at random, each sliding into the next."""
    n = int(seconds * RATE)
    steps = np.exp(rng.uniform(np.log(low), np.log(high), int(seconds * rate) + 2))
    at = np.arange(n) / RATE * rate
    k = at.astype(int)
    way = np.clip((at - k) / 0.3, 0, 1)
    freq = steps[k] + (steps[k + 1] - steps[k]) * (0.5 - 0.5 * np.cos(np.pi * way))
    phase = 2 * np.pi * np.cumsum(freq) / RATE
    pulse = 0.55 + 0.45 * np.sin(np.pi * (at - k)) ** 2
    return (np.sin(phase) + 0.3 * np.sin(2 * phase) + 0.1 * np.sin(3 * phase)) * pulse * rise(seconds, 0.2, 0.35)


def echoes(x, rng, seconds=2.6, decay=0.6, mix=0.7, cutoff=1800):
    return room(x, seconds, decay, mix, cutoff, rng)


def glass(freq, seconds):
    t = np.arange(int(seconds * RATE)) / RATE
    env = np.minimum(t / 0.08, 1) * np.exp(-np.maximum(t - 0.08, 0) / 0.5) * np.minimum((seconds - t) / 0.1, 1)
    # A vibrato of 5 Hz that moves the pitch by 0.4 %, written as the phase it adds up to.
    phase = 2 * np.pi * freq * (t - 0.004 * np.cos(2 * np.pi * 5 * t) / (2 * np.pi * 5))
    return env * (np.sin(phase) + 0.15 * np.sin(2 * phase))


def qubits(seconds=28, seed=5):
    """A quantum computer that calculates: slow glassy tones in a long room."""
    rng = np.random.default_rng(seed)
    x = np.zeros(seconds * RATE)
    at = 0.5
    # The last tone starts early enough that the gap over the loop point is no longer than the others.
    while at < seconds - 1.5:
        step = rng.choice([0, 3, 5, 7, 10, 12, 15])
        length = rng.uniform(0.6, 1.4)
        gain = rng.uniform(0.6, 1.0)
        put(x, at, glass(220 * 2 ** (step / 12), length), gain)
        if rng.random() < 0.2:
            put(x, at, glass(220 * 2 ** ((step + 7) / 12), length), gain * 0.7)
        at += rng.uniform(1.5, 4.0)
    return room(x, 1.2, 0.35, 0.5, 3000, rng)


def hum(seconds, tones, rng):
    """Steady tones, each moved to the nearest pitch that fits the loop a whole number of times."""
    t = np.arange(seconds * RATE) / RATE
    return sum(a * np.sin(2 * np.pi * round(f * seconds) / seconds * t + rng.random() * 2 * np.pi) for f, a in tones)


def rise(seconds, attack, release):
    """The outline of a sound that comes and goes softly, so that nothing in it clicks."""
    t = np.arange(int(seconds * RATE)) / RATE
    return np.sin(np.pi / 2 * np.clip(t / attack, 0, 1)) ** 2 * np.sin(np.pi / 2 * np.clip((seconds - t) / release, 0, 1)) ** 2


def glide(freqs, seconds, partials=(1.0,)):
    """A tone that slides through these pitches, evenly in time."""
    t = np.arange(int(seconds * RATE)) / RATE
    freq = np.exp(np.interp(t, np.linspace(0, seconds, len(freqs)), np.log(freqs)))
    phase = 2 * np.pi * np.cumsum(freq) / RATE
    return sum(a * np.sin((i + 1) * phase) for i, a in enumerate(partials))


def breath(seconds, rng, lo, hi, slope=0.5):
    return shaped_noise(int(seconds * RATE), rng, lo, hi, slope)


def warble(seconds, rng, low, high, rate):
    """Data as a tone that jumps between two pitches, rounded off so that the jumps do not click."""
    n = int(seconds * RATE)
    bits = rng.integers(0, 2, int(seconds * rate) + 1)
    steps = bits[np.minimum((np.arange(n) / RATE * rate).astype(int), len(bits) - 1)].astype(float)
    k = RATE // 300
    steps = np.convolve(np.pad(steps, k, mode="edge"), np.ones(k) / k, mode="same")[k:-k]
    return np.sin(2 * np.pi * np.cumsum(low + (high - low) * steps) / RATE)


def charge(seconds=20, seed=21):
    """A capacitor: a higher hum, and the whine of a charge that climbs."""
    rng = np.random.default_rng(seed)
    x = hum(seconds, [(200, 0.8), (400, 0.6), (400.2, 0.3), (800, 0.25), (1200, 0.08)], rng)
    for at in (1.0, 11.0):
        put(x, at, glide([300, 520, 800, 1000], 7.5, (1.0, 0.2)) * rise(7.5, 3.0, 2.5), 0.45)
    return x


def part(sid, start, end, lo, hi, attack, release):
    """A stretch of a recording between two pitches, of loudness 1 and with soft ends."""
    x = lowpass(cut(load(sid), start, end, lo), hi)
    return x / np.sqrt(np.mean(x ** 2)) * rise((len(x) + 2) / RATE, attack, release)[:len(x)]


def flatbed(seconds=20, seed=5):
    """The scanner: a flatbed one. Its lamp goes along slowly and its head runs back."""
    x = 0.02 * hum(seconds, [(100, 1.0)], np.random.default_rng(seed))
    for at, start, end, hi, attack, release, gain in ((0.2, 26, 34, 4000, 0.4, 0.3, 0.55), (8.6, 60.5, 62.4, 5000, 0.08, 0.12, 0.5),
                                                      (10.9, 71.6, 79.4, 4500, 0.4, 0.3, 0.55), (19, 60.6, 61.5, 5000, 0.08, 0.12, 0.45)):
        put(x, at, part(521298, start, end, 70, hi, attack, release), gain)
    return x


def static(seconds=32, seed=9):
    """A dish that searches: an empty channel in a small loudspeaker, and now and then the whistle of a station that is not quite there."""
    x = part(545962, 5, 5 + seconds + CROSSFADE, 380, 2300, 0.001, 0.001)
    n = int(CROSSFADE * RATE)
    t = np.linspace(0, np.pi / 2, n)
    y = x[n:(seconds + 1) * RATE].copy()
    y[-n:] = y[-n:] * np.cos(t) + x[:n] * np.sin(t)
    y *= 0.5 * np.clip(1 + 0.45 * shaped_noise(len(y), np.random.default_rng(seed), 0.05, 0.4, 0.5), 0.25, 2)
    for at, way in ((3, [900, 520, 640]), (13.5, [480, 760, 700]), (23, [1100, 620, 560])):
        put(y, at, glide(way, 3.6) * rise(3.6, 1, 1.4), 0.32)
    return lowpass(y, 3200)


def reading(seconds=16, seed=27):
    """The memory reader: bursts of data, as an old modem heard through a wall."""
    rng = np.random.default_rng(seed)
    x = np.zeros(seconds * RATE)
    at = 0.2
    while at < seconds - 1.4:
        length = rng.uniform(0.5, 1.2)
        low = rng.choice([233, 277, 330])
        put(x, at, warble(length, rng, low, low * 1.5, rng.choice([14, 20, 28])) * rise(length, 0.05, 0.12), 0.6)
        at += length + rng.uniform(0.25, 0.8)
    return echoes(x, rng, 1.2, 0.25, 0.45, 1500)


def rift(seconds=24, seed=29):
    """The world loader: an opening to elsewhere, a chord whose notes come and go in slow turns."""
    rng = np.random.default_rng(seed)
    t = np.arange(seconds * RATE) / RATE
    x = np.zeros(len(t))
    for i, (f, a) in enumerate([(73.4, 1.0), (110, 0.9), (146.8, 0.7), (220, 0.5), (293.7, 0.35), (440, 0.22), (587.3, 0.12)]):
        turn = 0.55 + 0.45 * np.sin(2 * np.pi * (1 + i % 4) / seconds * t + i * 1.9)
        x += hum(seconds, [(f, a), (f + 0.3, a * 0.6)], rng) * turn
    wind = shaped_noise(len(t), rng, 200, 1400, 1.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 3 / seconds * t)) ** 2
    return x + 0.35 * wind


def shimmer(seconds=24, seed=31):
    """An entangled link: high, thin tones that swell in pairs."""
    rng = np.random.default_rng(seed)
    t = np.arange(seconds * RATE) / RATE
    x = np.zeros(len(t))
    for i, f in enumerate([523.3, 659.3, 784, 987.8, 1174.7, 1568]):
        turn = np.clip(np.sin(2 * np.pi * (2 + i % 3) / seconds * t + i * 2.4), 0, 1) ** 2
        x += hum(seconds, [(f, 1.0), (f + 0.7, 0.9)], rng) * turn / (1 + 0.5 * i)
    return x + 0.25 * hum(seconds, [(130.8, 1.0), (196, 0.6)], rng)


def radio(seconds=32, seed=32):
    """The antenna: a dark static that breathes, and readings from very far away."""
    rng = np.random.default_rng(seed)
    t = np.arange(seconds * RATE) / RATE
    static = shaped_noise(len(t), rng, 60, 1500, 0.9, knee=500, steep=1.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 3 / seconds * t))
    far = np.zeros(len(t))
    for at in (2.0, 11.5, 17.0, 25.5):
        put(far, at, telemetry(rng, 440.0, int(rng.integers(6, 11)), 0.16), 0.6)
    put(far, 7.5, ping(494.0, 1.2), 0.5)
    put(far, 22.0, ping(440.0, 1.2), 0.5)
    return 0.55 * static + 0.8 * echoes(far, rng, 3.5, 0.9, 1.1, 1300)


def engine(pump, seed=41):
    """An engine room around the recording of a pump, which is too deep for small speakers to play: a hum and the air of the
    hull, both of which rise with the pump's own strokes. The recording must last whole seconds."""
    rng = np.random.default_rng(seed)
    n = len(pump)
    seconds = n // RATE
    f = np.fft.rfftfreq(n, 1 / RATE)
    stroke = np.fft.irfft(np.fft.rfft(np.abs(pump)) * np.exp(-(f / 2.2) ** 2), n)
    low, high = np.percentile(stroke, (5, 95))
    stroke = np.clip((stroke - low) / (high - low), 0, 1.15)
    drone = hum(seconds, [(55, 1.0), (55.17, 0.7), (82.5, 0.6), (110, 0.8), (110.25, 0.6), (165, 0.4), (220, 0.25), (220.5, 0.18), (330, 0.08)], rng)
    core = hum(seconds, [(73.4, 0.8), (110, 0.8), (146.8, 0.8), (220, 0.45), (293.7, 0.25), (440, 0.07)], rng)
    hull = shaped_noise(n, rng, 40, 600, 1.2, knee=180, steep=1.2)
    y = 0.45 * drone + 0.6 * core * stroke + 0.4 * hull * (0.5 + 0.6 * stroke)
    return 0.6 * pump / np.std(pump) + room(y / np.std(y), 1.4, 0.35, 0.4, 700, rng)


def bleeps(seconds=40, seed=34):
    """A switch: silence, and a small bleep now and again."""
    rng = np.random.default_rng(seed)
    x = np.zeros(seconds * RATE)
    for at, base, steps, gain in ((1.5, 523.25, (0, 5), 0.9), (8.0, 440.0, (7,), 0.7), (13.5, 440.0, (7, 3, 7), 0.8), (20.0, 523.25, (0, 0), 0.75),
                                  (26.5, 392.0, (9, 5), 0.9), (31.0, 523.25, (5,), 0.6), (36.0, 440.0, (0, 5, 9), 0.8)):
        put(x, at, chirp(base, steps), gain)
    return echoes(x, rng, 1.0, 0.2, 0.3, 2400)


def platters(seconds=24, seed=35):
    """A NAS: many disks at 7200 turns a minute behind steel, each a little off the others, so that they beat."""
    rng = np.random.default_rng(seed)
    x = hum(seconds, [(60, 0.7), (120, 1.0), (120.35, 0.8), (119.8, 0.7), (240, 0.4), (240.5, 0.3), (360, 0.1)], rng)
    x += 0.4 * shaped_noise(seconds * RATE, rng, 30, 700, 1.1, knee=250, steep=1.0)
    for at in (4.0, 11.0, 17.5):
        put(x, at, murmur(1.8, rng, 110, 200, 7), 0.35)
    return x


def notes(freqs, seconds, gap, decay):
    """Notes of an old instrument panel: round, low and with a little of the room around them."""
    x = np.zeros(int(((len(freqs) - 1) * gap + seconds + 0.5) * RATE))
    for i, f in enumerate(freqs):
        put(x, i * gap, ping(f, decay)[:int(seconds * RATE)] * rise(seconds, 0.01, 0.5 * seconds))
    return echoes(x, np.random.default_rng(3), 0.4, 0.1, 0.35, 2600)


def beep():
    return notes([523.25, 783.99], 0.16, 0.09, 0.12)


def boop():
    return notes([329.63, 246.94], 0.2, 0.12, 0.14)


def chime():
    return notes([440.0, 554.37, 659.26], 1.2, 0.13, 0.4)


def whoosh(seconds, rng, way, wide=0.8):
    """Air that is drawn along: noise in a band whose middle slides through these pitches."""
    n = int(seconds * RATE)
    at = np.arange(n) / n
    middle = np.exp(np.interp(at, np.linspace(0, 1, len(way)), np.log(way)))
    # Noise in bands of a third of an octave, each as loud as it is near the middle at that moment.
    x = np.zeros(n)
    for f in np.geomspace(min(way) / 2, max(way) * 2, 3 * int(np.log2(4 * max(way) / min(way))) + 1):
        x += shaped_noise(n, rng, f * 0.89, f * 1.12, 0.5) * np.exp(-(np.log2(f / middle) / wide) ** 2)
    return x / np.sqrt(np.mean(x ** 2))


def thump(freq, seconds=0.9):
    """Something heavy that falls into place far below."""
    return glide([freq * 2.2, freq * 1.1, freq, freq], seconds, (1.0, 0.3, 0.1)) * rise(seconds, 0.02, 0.8 * seconds)


# The chord of the ring reactor. It runs up to it, holds it and falls back from it.
RING = [(55, 1.0), (82.5, 0.7), (110, 0.9), (165, 0.5), (220, 0.35), (330, 0.12)]


def reactor_start(seconds=4.2, seed=51):
    """The ring reactor lights: a deep thump, then the plasma gathers speed until it has the pitch of its hum."""
    rng = np.random.default_rng(seed)
    x = np.zeros(int((seconds + 0.8) * RATE))
    put(x, 0.0, thump(48), 1.0)
    for f, a in RING:
        put(x, 0.15, glide([f * 0.3, f * 0.55, f * 0.9, f, f], seconds, (1.0, 0.25)) * rise(seconds, 2.2, 1.3), 0.5 * a)
    put(x, 0.3, whoosh(seconds - 0.4, rng, [140, 300, 900, 1100, 700]) * rise(seconds - 0.4, 2.0, 1.4), 0.28)
    return echoes(x, rng, 1.2, 0.3, 0.35, 2600)


def reactor_loop(seconds=24, seed=52):
    """The ring reactor at work: its chord, and the plasma that goes round behind the glass."""
    rng = np.random.default_rng(seed)
    t = np.arange(seconds * RATE) / RATE
    x = hum(seconds, RING + [(f + 0.25, 0.6 * a) for f, a in RING], rng)
    # Five rounds a second, felt more than heard, and stronger and weaker over the loop.
    spin = 1 + (0.14 + 0.06 * np.sin(2 * np.pi * 2 / seconds * t)) * np.sin(2 * np.pi * 5 * t)
    plasma = shaped_noise(len(t), rng, 180, 1500, 0.9, knee=600, steep=1.2)
    return x * spin + 0.5 * plasma * spin ** 3 * (0.7 + 0.3 * np.sin(2 * np.pi * 3 / seconds * t))


def reactor_stop(seconds=3.6, seed=54):
    """The ring reactor goes out: the hum runs down, the plasma lets go and the ring settles."""
    rng = np.random.default_rng(seed)
    x = np.zeros(int((seconds + 0.9) * RATE))
    for f, a in RING:
        put(x, 0.0, glide([f, f * 0.92, f * 0.6, f * 0.3], seconds, (1.0, 0.25)) * rise(seconds, 0.08, 2.6), 0.5 * a)
    put(x, 0.0, whoosh(2.4, rng, [900, 500, 160]) * rise(2.4, 0.06, 2.0), 0.25)
    put(x, 2.7, thump(44), 0.45)
    return echoes(x, rng, 1.2, 0.3, 0.35, 2200)


def tunnel_start(seconds=3.6, seed=55):
    """A way opens: air is drawn in, a chord rises out of the dark, and it stands open with a soft blow."""
    rng = np.random.default_rng(seed)
    x = np.zeros(int((seconds + 1.4) * RATE))
    put(x, 0.0, whoosh(2.4, rng, [180, 420, 1500, 2100]) * rise(2.4, 1.9, 0.25), 0.4)
    put(x, 2.15, thump(62, 1.2), 1.1)
    put(x, 2.2, whoosh(1.6, rng, [1300, 500, 260]) * rise(1.6, 0.03, 1.4), 0.3)
    for i, f in enumerate((146.8, 220, 293.7, 440)):
        put(x, 0.5 + 0.35 * i, glide([f * 0.75, f * 0.9, f, f], seconds - 0.35 * i, (1.0, 0.15)) * rise(seconds - 0.35 * i, 1.4, 1.5), 0.4 / (1 + 0.4 * i))
    return echoes(x, rng, 1.8, 0.5, 0.6, 2600)


def tunnel_loop(seconds=24, seed=56):
    """An open tunnel: a hollow fifth that leans to and fro, a slow double beat as of something alive, and air that is drawn in."""
    rng = np.random.default_rng(seed)
    t = np.arange(seconds * RATE) / RATE
    x = np.zeros(len(t))
    for i, (f, a) in enumerate([(65.4, 1.0), (98, 0.8), (130.8, 0.6), (196, 0.5), (311.1, 0.22), (466.2, 0.1)]):
        x += hum(seconds, [(f, a), (f + 0.4, 0.7 * a)], rng) * (0.65 + 0.35 * np.sin(2 * np.pi * (1 + i % 3) / seconds * t + 2.1 * i))
    for beat in range(0, seconds, 3):
        put(x, beat + 0.2, thump(49, 0.7), 1.3)
        put(x, beat + 0.62, thump(46, 0.7), 0.8)
    air = shaped_noise(len(t), rng, 200, 1300, 0.9, knee=500, steep=1.0) * (0.55 + 0.45 * np.sin(2 * np.pi * 4 / seconds * t))
    return x + 0.45 * air


def tunnel_stop(seconds=2.8, seed=58):
    """A way closes: the chord sinks, the air falls back and the dark plate shuts."""
    rng = np.random.default_rng(seed)
    x = np.zeros(int((seconds + 1.2) * RATE))
    for i, f in enumerate((146.8, 220, 293.7, 440)):
        put(x, 0.0, glide([f, f * 0.94, f * 0.7, f * 0.5], seconds - 0.4 * i, (1.0, 0.15)) * rise(seconds - 0.4 * i, 0.1, 1.8), 0.4 / (1 + 0.4 * i))
    put(x, 0.1, whoosh(1.9, rng, [1500, 700, 180]) * rise(1.9, 0.5, 0.9), 0.32)
    put(x, 1.85, thump(52, 1.0), 0.9)
    return echoes(x, rng, 1.6, 0.4, 0.5, 2200)


# What the script lays over a cut loop.
OVER = {"quantum_loop": engine}

# (event, file, maker, loudness, whether it is measured as a whole, whether it loops)
MADE = [
    ("qubit_loop", "qubit_loop", qubits, QUBIT_DB, False, True),
    ("capacitor_loop", "capacitor_loop", charge, LOOP_DB, True, True),
    ("scanner_loop", "scanner_loop", flatbed, WORK_DB - 1, False, True),
    ("reader_loop", "reader_loop", reading, WORK_DB, False, True),
    ("loader_loop", "loader_loop", rift, LOOP_DB, True, True),
    ("link_loop", "link_loop", shimmer, LOOP_DB, True, True),
    ("antenna_loop", "antenna_loop", radio, BACK_DB, True, True),
    ("radio_loop", "radio_loop", static, RADIO_DB, False, True),
    ("switch_loop", "switch_loop", bleeps, BLEEP_DB, False, True),
    ("nas_loop", "nas_loop", platters, BACK_DB, True, True),
    ("beep", "beep", beep, NOTE_DB, False, False),
    ("boop", "boop", boop, NOTE_DB, False, False),
    ("chime", "chime", chime, NOTE_DB, False, False),
    ("reactor_loop", "reactor_loop", reactor_loop, LOOP_DB, True, True),
    ("reactor_start", "reactor_start", reactor_start, NOTE_DB, False, False),
    ("reactor_stop", "reactor_stop", reactor_stop, NOTE_DB, False, False),
    ("tunnel_loop", "tunnel_loop", tunnel_loop, LOOP_DB, True, True),
    ("tunnel_start", "tunnel_start", tunnel_start, NOTE_DB, False, False),
    ("tunnel_stop", "tunnel_stop", tunnel_stop, NOTE_DB, False, False),
]

# The recording that a maker puts together anew, for the credits.
USES = {"scanner_loop": 521298, "radio_loop": 545962}


def write_ogg(path, x, squeeze=0.6):
    with sf.SoundFile(path, "w", RATE, 1, format="OGG", subtype="VORBIS", compression_level=squeeze) as f:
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
    cuts = [(event, name, BURSTS.get(name, STEADY.get(name, LOOP_DB)), name not in BURSTS, True, (make_loop, sid, start, end, hz))
            for event, name, sid, start, end, hz in LOOPS]
    cuts += [(event, name, DETAIL_DB if event in QUIET else SHOT_DB, False, False, (make_shot, sid, start, end, hz))
             for event, name, sid, start, end, hz in SHOTS]
    made = [(event, name, target, whole, looped, (make,)) for event, name, make, target, whole, looped in MADE]
    wanted = set(sys.argv[1:])
    unknown = wanted - {job[1] for job in cuts + made}
    if unknown:
        raise SystemExit("no such sound: " + ", ".join(sorted(unknown)))
    for event, name, target, whole, looped, (make, *source) in cuts + made:
        path = out / f"{name}.ogg"
        sid = source[0] if source else None
        lift = LIFT if sid is None or sid in CHECKED_ON else 1
        if not wanted or name in wanted:
            if sid is None:
                write_ogg(path, level(make(), target + 20 * np.log10(LIFT), whole), 0.35)
            else:
                if sid not in cache:
                    cache[sid] = load(sid)
                options = {key: table[name] for key, table in (("release", RELEASE), ("attack", ATTACK), ("dull", DULL), ("slow", SLOW), ("over", OVER), ("fade", FADE)) if name in table}
                if name in BURSTS:
                    options["whole"] = False
                write_ogg(path, make(cache[sid], *source[1:3], target + 20 * np.log10(lift), source[3], **options), 0.6 if lift == 1 else 0.35)
        y, rate = sf.read(path)
        if np.abs(y).max() >= 0.999:
            failures.append(f"{name} clips")
        # From here on as the game plays it.
        y = y / lift
        line = (f"{name:18s} {len(y) / rate:5.2f} s {path.stat().st_size / 1024:6.1f} KB  "
                f"heard {heard_db(y, whole):6.1f} dB  "
                f"peak {20 * np.log10(np.abs(y).max()):5.1f} dB")
        if abs(heard_db(y, whole) - target) > SPREAD_DB:
            failures.append(f"{name} is {heard_db(y, whole) - target:+.1f} dB from its group")
        if looped:
            step, typical = seam(y)
            line += f"  seam {step:.5f} <= {typical:.5f}"
            if step > typical:
                failures.append(f"{name} seam {step:.5f} above {typical:.5f}")
        print(line)
        events.setdefault(event, []).append(
            {"name": f"siliconics:{name}", "stream": False, "attenuation_distance": ATTENUATION[event]} | ({"volume": 1 / lift} if lift > 1 else {}))
        sid = sid or USES.get(name)
        rows.append(f"| `{name}` | made by the script | | | | |" if sid is None else
                    f"| `{name}` | {SOURCES[sid][2]} | {SOURCES[sid][1]} | {page_url(sid)} | Creative Commons 0 | {CHECKED_ON.get(sid, CHECKED)} |")

    write_text(ASSETS / "sounds.json", json.dumps(
        {event: {"subtitle": f"siliconics.subtitle.{event}", "sounds": sounds}
         for event, sounds in events.items()}, indent=2) + "\n")
    write_text(CREDITS, "\n".join([
        "# Sound credits", "",
        "Every sound is cut from CC0 recordings, or made by `tools/sounds.py`, which also wrote this file.",
        "The recordings are published on freesound.org under Creative Commons 0",
        "(https://creativecommons.org/publicdomain/zero/1.0/). The cuts were made from the public HQ previews,",
        "which are the same work under the same licence. A sound made by the script is computed from nothing but",
        "its code and uses no recording.", "",
        "| id | title | author | page | licence | checked |",
        "|---|---|---|---|---|---|", *rows, ""]))
    total = sum(p.stat().st_size for p in out.glob("*.ogg"))
    print(f"{len(rows)} files, {total / 1024:.0f} KB")
    if total > 4 * 1024 * 1024:
        failures.append("sounds folder over 4 MB")
    if failures:
        raise SystemExit("\n".join(failures))


if __name__ == "__main__":
    main()
