"""Synthesise the Elio sound cues: warm sine partials, exponential decay, soft attack."""
import os, subprocess
import numpy as np

SR = 48000
PEAK = 10 ** (-15 / 20)  # headroom under the -14 dBFS cap
NAMES = ["log", "undo", "session_start", "session_end", "goal", "bell"]
PICKS = {"log": 3, "undo": 2, "session_start": 3, "session_end": 3, "goal": 2, "bell": 1}
# per-variant (pitch ratio, brightness of upper partial)
VAR = {1: (1.0, 0.25), 2: (1.0595, 0.45), 3: (0.9439, 0.12)}


def _t(d):
    return np.arange(int(SR * d)) / SR


def _note(f, d, decay, attack=.008, partials=((1, 1.0),), start=0.0, total=None):
    t = _t(d)
    x = sum(a * np.sin(2 * np.pi * f * r * t) for r, a in partials if f * r < 5000)
    env = np.exp(-t * decay) * np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2
    fade = np.minimum(1, (d - t) / .01)
    y = x * env * fade
    n = total if total is not None else len(y)
    out = np.zeros(n)
    s = int(start * SR)
    out[s:s + len(y)] += y[:n - s]
    return out


def _tick(f, b, rev=False):
    d = .1
    y = _note(f, d, 38, .006, ((1, 1), (2, b)))
    if rev:  # slow swell, quick close: the tick played back-to-front
        t = _t(d)
        y = _note(f, d, 0, .07, ((1, 1), (2, b))) * np.minimum(1, (d - t) / .015)
    return y


LEAD = .004  # silence before every new-take sound so the first samples are ~0


def _voice(freqs, amps, decays, d, attack=.002, noise=0.0, nd=.003, seed=0):
    """Modal strike: inharmonic sine partials, each with its own exponential decay."""
    t = _t(d)
    x = sum(a * np.exp(-t * k) * np.sin(2 * np.pi * f * t)
            for f, a, k in zip(freqs, amps, decays) if f < 9000)
    if noise:
        n = int(SR * nd)
        r = np.random.RandomState(seed).randn(n)
        r = np.convolve(r, np.ones(4) / 4, "same")  # soften the strike
        x[:n] += noise * r * np.hanning(n)
    x = x * np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2
    return x * np.minimum(1, (d - t) / .01)


def _mix(parts, total):
    out = np.zeros(int(SR * total))
    for start, y in parts:
        s = int((start + LEAD) * SR)
        out[s:s + len(y)] += y[:len(out) - s]
    return out


def _svf_noise(f0, f1, d, q=10.0, seed=1, attack=.006):
    """Band-passed noise whose centre falls from f0 to f1 (state-variable filter)."""
    n = int(SR * d)
    r = np.random.RandomState(seed).randn(n)
    fc = np.geomspace(f0, f1, n)
    lo = bp = 0.0
    y = np.empty(n)
    for i in range(n):
        g = 2 * np.sin(np.pi * fc[i] / SR)
        lo += g * bp
        hi = r[i] - lo - bp / q
        bp += g * hi
        y[i] = bp
    t = _t(d)
    env = np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2 * np.exp(-t * 14) * np.minimum(1, (d - t) / .015)
    return y * env


def _sweep(f0, f1, d, tau_f, decay, attack=.002):
    """Minnaert-style bubble: sine gliding f0 -> f1 with exponential decay."""
    t = _t(d)
    f = f1 + (f0 - f1) * np.exp(-t / tau_f)
    ph = 2 * np.pi * np.cumsum(f) / SR
    env = np.exp(-t * decay) * np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2
    return np.sin(ph) * env * np.minimum(1, (d - t) / .01)


def _lowsplash(d, seed, gain):
    n = int(SR * d)
    r = np.random.RandomState(seed).randn(n)
    r = np.convolve(r, np.ones(24) / 24, "same")
    t = _t(d)
    return gain * r * np.sin(np.pi / 2 * np.minimum(1, t / .004)) ** 2 * np.exp(-t * 45) * np.minimum(1, (d - t) / .01)


def _click(base, seed):
    """Stopwatch tick: metal partials near 3-6 kHz with tiny decays."""
    fr = [base, base * 1.47, base * 1.93]
    return _voice(fr, [1, .6, .35], [160, 220, 300], .04, .0025, .25, .002, seed)


def _kalimba(f, d=.4):
    return _voice([f, f * 5.4, f * 13.4], [1, .12, .03], [9, 40, 90], d, .004, .08, .004, 3)


def _wood(f, d=.1):
    return _voice([f, f * 2.4, f * 4.1], [1, .5, .2], [38, 55, 80], d, .002, .1, .003, 5)


def _wind(seed=7):
    rs = np.random.RandomState(seed)
    base = [1318.5, 1568, 1760, 2093, 2349]
    order = rs.permutation(5)
    t = 0.0
    parts = []
    for i in order:
        f = base[i]
        a = .6 + .4 * rs.rand()
        y = _voice([f, f * 2.76, f * 5.40, f * 8.93], [a, a * .35, a * .15, a * .06],
                   [3.2, 6, 10, 16], .9, .002, .05, .003, int(i))
        parts.append((t, y))
        t += .06 + .05 * rs.rand()
    return _mix(parts, 1.25)


def _bellnote(f, d=1.0):
    return _voice([f, f * 2.76, f * 5.4], [1, .45, .2], [4.5, 8, 14], d, .004, .05, .003, 9)


def _marimba(f, d=.5):
    return _voice([f, f * 3.9, f * 9.2], [1, .35, .1], [8, 30, 70], d, .003, .06, .003, 11)


def _pair(fn, a, b, total, gap=.11):
    return _mix([(0, fn(a)), (gap, fn(b))], total)


def _new(name, v):
    if name == "log":
        if v == 1:
            return _mix([(0, _voice([160, 190], [1, .4], [25, 30], .15, .002, .15, .003, 2)
                          + _voice([1100, 2600, 4300], [.35, .3, .2], [16, 12, 9], .15, .002))], .2)
        if v == 2:
            return _mix([(0, _voice([2200, 3900, 5600, 7400], [1, .6, .35, .2], [22, 30, 38, 48],
                                    .18, .002, .25, .003, 4))], .2)
        return _mix([(0, _sweep(900, 1500, .12, .018, 33) + _lowsplash(.12, 6, .12))], .2)
    if name == "undo":
        if v == 1:
            return _mix([(0, _svf_noise(900, 300, .08))], .12)
        if v == 2:
            return _mix([(0, _voice([430, 640, 1100], [1, .6, .2], [45, 60, 90], .15, .002, .1, .003, 8))], .2)
        return _mix([(0, .6 * _sweep(1300, 800, .12, .03, 30))], .2)
    if name in ("session_start", "session_end"):
        up = name == "session_start"
        if v == 1:
            a, b = (_click(3200, 1), _click(4400, 2)) if up else (_click(4400, 2), _click(3200, 1))
            return _mix([(0, a), (.05, b)], .12)
        if v == 2:
            f = (440, 587.33) if up else (587.33, 440)
            return _pair(_kalimba, *f, .6)
        f = (800, 1050) if up else (1050, 800)
        return _pair(_wood, *f, .3)
    if name == "goal":
        if v == 1:
            return _wind()
        if v == 2:
            fs = (440, 554.37, 659.25)
            return _mix([(i * .14, _bellnote(f)) for i, f in enumerate(fs)], 1.25)
        fs = (523.25, 659.25, 783.99)
        return _mix([(i * .14, _marimba(f)) for i, f in enumerate(fs)], 1.0)
    raise ValueError(name)


def render(name, variant):
    if name != "bell":
        y = _new(name, variant)
        return (y / np.abs(y).max() * PEAK).astype(np.float32)
    p, b = VAR[variant]
    f = 220 * p
    parts = ((1, 1), (2.76, .35 + b / 2), (5.4, .12 + b / 4))
    y = _note(f, 2.3, 2.2, .015, parts)
    return (y / np.abs(y).max() * PEAK).astype(np.float32)


def _encode(x, path):
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1",
                    "-i", "-", "-c:a", "libvorbis", "-q:a", "4", path],
                   input=x.astype("<f4").tobytes(), check=True)


def main(out_raw, out_audition):
    os.makedirs(out_raw, exist_ok=True)
    os.makedirs(out_audition, exist_ok=True)
    rows = []
    for n in NAMES:
        _encode(render(n, PICKS[n]), f"{out_raw}/cue_{n}.ogg")
        cells = []
        for v in (1, 2, 3):
            _encode(render(n, v), f"{out_audition}/cue_{n}_v{v}.ogg")
            cells.append(f'<td>v{v}<br><audio controls src="cue_{n}_v{v}.ogg"></audio></td>')
        rows.append(f"<tr><th>cue_{n}</th>{''.join(cells)}</tr>")
    html = ("<!doctype html><meta charset=utf-8><title>Elio cues</title>"
            "<style>body{font:15px system-ui;margin:24px;background:#faf7f2;color:#333}"
            "th{text-align:left;padding:8px 16px}td{padding:8px}</style>"
            f"<h1>Elio cue audition</h1><table>{''.join(rows)}</table>")
    with open(f"{out_audition}/index.html", "w") as fh:
        fh.write(html)


if __name__ == "__main__":
    root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
    main(f"{root}/app/src/main/res/raw", f"{root}/design/sounds")
