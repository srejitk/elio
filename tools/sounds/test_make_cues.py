import os, sys, tempfile, unittest
import numpy as np
sys.path.insert(0, os.path.dirname(__file__))
import make_cues as m

SR = 48000
CAPS = {"log": .22, "undo": .22, "session_start": .65, "session_end": .65, "goal": 1.3, "bell": 2.5}
NAMES = list(CAPS)

class T(unittest.TestCase):
    def test_lengths(self):
        for n, c in CAPS.items():
            for v in (1, 2, 3):
                self.assertLessEqual(len(m.render(n, v)) / SR, c, n)

    def test_peak(self):
        for n in NAMES:
            for v in (1, 2, 3):
                self.assertLessEqual(np.abs(m.render(n, v)).max(), 10 ** (-14 / 20), n)

    def test_new_peak_level(self):
        for n in NAMES:
            if n == "bell":
                continue
            for v in (1, 2, 3):
                db = 20 * np.log10(np.abs(m.render(n, v)).max())
                self.assertAlmostEqual(db, -15, delta=0.5, msg=f"{n} v{v}")

    def test_attack(self):
        k = int(SR * .004)
        for n in NAMES:
            x = m.render(n, 1)
            self.assertLess(abs(x[0]), 1e-3)
            self.assertLess(np.abs(x[:k]).max(), 0.8 * np.abs(x).max(), n)
            # envelope rises: peak of 2 ms windows non-decreasing over first 4 ms
            w = [np.abs(x[i * k // 2:(i + 1) * k // 2]).max() for i in range(2)]
            self.assertLessEqual(w[0], w[1] + 1e-9, n)

    def test_spectrum(self):
        for n in NAMES:
            s = np.abs(np.fft.rfft(m.render(n, 1))) ** 2
            f = np.fft.rfftfreq(len(m.render(n, 1)), 1 / SR)
            self.assertLess(s[f > 9000].sum() / s.sum(), 0.01, n)

    def test_variants_differ(self):
        for n in NAMES:
            a, b = m.render(n, 1), m.render(n, 2)
            self.assertFalse(len(a) == len(b) and np.allclose(a, b), n)

    def test_picks_cover_all_cues(self):
        self.assertEqual(set(m.PICKS), {"log", "undo", "session_start", "session_end", "goal", "bell"})
        for n, v in m.PICKS.items():
            self.assertIn(v, {1, 2, 3}, n)

    def test_main_writes(self):
        with tempfile.TemporaryDirectory() as r, tempfile.TemporaryDirectory() as a:
            m.main(r, a)
            for n in NAMES:
                self.assertTrue(os.path.getsize(f"{r}/cue_{n}.ogg") > 0)
                for v in (1, 2, 3):
                    self.assertTrue(os.path.exists(f"{a}/cue_{n}_v{v}.ogg"))
            self.assertTrue(os.path.exists(f"{a}/index.html"))

if __name__ == "__main__":
    unittest.main()
