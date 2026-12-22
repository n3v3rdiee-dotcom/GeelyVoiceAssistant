"""No emulator, network or private recordings required."""
import struct
import unittest

import numpy as np
from asr_lab import MODES, mix, packet, report, vocab


class LabTest(unittest.TestCase):
    def test_vocabulary_follows_model_and_tokens(self):
        pieces = [line.split("\t")[0] for line in vocab().splitlines()]
        self.assertEqual(len(pieces), 500)
        self.assertEqual(len(set(pieces)), 500)
        self.assertIn("▁", pieces)
        self.assertEqual(len(set(MODES)), 8)

    def test_noise_is_repeatable_and_overlaps_speech(self):
        source = np.tile(np.array([-1000, 1000], dtype="<i2"), 16000)
        for kind in ("white", "fan"):
            for db in (0, 5, 10, 15, 20):
                out = mix(source.tobytes(), db, kind)
                self.assertEqual(out, mix(source.tobytes(), db, kind))
                noise = np.frombuffer(out, dtype="<i2").astype(float) - source
                self.assertAlmostEqual(db, 20*np.log10(1000/np.sqrt(np.mean(noise**2))), places=2)
                self.assertGreater(np.std(noise[-4000:]), 10)

    def test_packet_has_frame_count_before_id(self):
        block = packet(42, bytes(3200))
        self.assertEqual(struct.unpack(">ii", block[:8]), (16, 42))
        self.assertEqual(len(block), 8 + 16*3200)
        with self.assertRaises(ValueError):
            packet(4, bytes(42))

    def test_false_wake_and_preview_are_distinct(self):
        line = "L\t27\t10\t200000000\t20\ttrue\tfalse\t\t-"
        self.assertEqual(report([line], [""], "background")[4:7], [1, 0, .2])
        self.assertEqual(report([line.replace("false", "true")], [""], "background")[5], 1)

    def test_reject_incomplete_and_count_inversion_and_negation(self):
        line = "L\t6\t10\t200000000\t20\tfalse\tfalse\tвключи кондиционер\tАвто · включи кондиционер"
        with self.assertRaises(ValueError):
            report([], ["цель"], "clean")
        self.assertEqual(report([line], ["выключи кондиционер"], "clean")[:3], [0, 1, 0])
        self.assertEqual(report([line.replace("\t6\t", "\t24\t")], ["не включай"], "clean")[2], 1)


if __name__ == "__main__":
    unittest.main()
