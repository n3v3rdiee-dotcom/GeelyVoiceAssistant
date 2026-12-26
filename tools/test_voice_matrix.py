"""Synthetic fixtures, no recordings or model files."""
import unittest
import numpy as np
from score_voice import opposite
from voice_matrix import PROFILES, variant, spectral_trial


class MatrixTest(unittest.TestCase):
    def setUp(self):
        self.voice = np.tile(np.array([-700,700],dtype="<i2"),16000).tobytes()

    def test_all_profiles_are_deterministic_pcm16_frames(self):
        self.assertEqual(len(set(PROFILES)),27)
        for name in PROFILES:
            with self.subTest(name=name):
                actual = variant(name,self.voice,self.voice,3)
                self.assertEqual(actual,variant(name,self.voice,self.voice,3))
                self.assertEqual(len(actual)%3200,0)
                self.assertGreater(len(actual),0)

    def test_pause_preserves_samples_and_gain_saturates(self):
        actual = variant("pause1500",self.voice,self.voice,2)
        self.assertEqual(len(actual),len(self.voice)+48000)
        self.assertEqual(actual.replace(bytes(48000),b"",1),self.voice)
        hot = np.array([-32000,32000],dtype="<i2").tobytes()
        out = variant("gain150",hot,hot,0)
        self.assertEqual(np.frombuffer(out,dtype="<i2").tolist(),[-32768,32767])

    def test_filter_never_invents_voice_from_silence(self):
        self.assertEqual(spectral_trial(bytes(32000)),bytes(32000))
        signal = bytes(32000)+self.voice+bytes(32000)
        pcm = variant("white20",signal,self.voice,2)
        self.assertEqual(len(pcm),len(spectral_trial(pcm)))

    def test_known_clip_end(self):
        from check_emulator_mic import speech_end_ms
        self.assertEqual(0,speech_end_ms(bytes(6400)))
        self.assertEqual(2200,speech_end_ms(bytes(6400)+self.voice+bytes(6400)))

    def test_polarity_and_zone(self):
        for a,b in (("сложить","разложи"),("холоднее","теплее"),("водителя","пассажира"),
                    ("левое","правое"),("передние","задние"),("предыдущий","следующий")):
            self.assertTrue(opposite(a,b))
            self.assertTrue(opposite(b,a))
            self.assertFalse(opposite(a,a))


if __name__=="__main__":
    unittest.main()
