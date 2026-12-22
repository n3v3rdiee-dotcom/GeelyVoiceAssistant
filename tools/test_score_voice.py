"""Scoring checks with no recordings and no Android dependencies."""
import contextlib
import io
from pathlib import Path
import tempfile
import unittest

from score_voice import DELAYS, expected_effect, opposite, ordered_hits, summarize, timed_score


class ScoreTest(unittest.TestCase):
    def test_inverse_verbs(self):
        for a, b in [("включи", "отключи"), ("открой", "закрой"), ("подними", "опусти"),
                     ("щетки вверх", "верни щетки"), ("громче", "тише")]:
            self.assertTrue(opposite(a, b))
            self.assertTrue(opposite(b, a))
        self.assertFalse(opposite("выключи", "отключи"))

    def test_actual_preview_effect(self):
        self.assertFalse(expected_effect("выключи кондиционер", "текст → Кондиционер включён"))
        self.assertTrue(expected_effect("привет джилли включи кондиционер", "текст → Кондиционер включён"))
        self.assertFalse(expected_effect("щетки вверх", "текст → Сервисный режим щёток выключен"))

    def test_merged_endpoints_do_not_score_twice(self):
        self.assertEqual(ordered_hits(["пауза", "плей"], ["пауза плей"]), 0)
        self.assertEqual(ordered_hits(["пауза", "плей"], ["плей", "пауза"]), 1)

    def test_missing_first_action_cannot_mask_second_inversion(self):
        goals = ["включи подогрев руля", "выключи подогрев руля"]
        result = (425, goals[0], "руль → Грею руль", True, True)
        self.assertEqual(ordered_hits(goals, [result[1]]), 1)
        self.assertEqual(timed_score(goals, [result], [375, 400, 426]), (0, [2], [], []))
        first = (404, *result[1:])
        self.assertEqual(timed_score(goals, [first, first], [375, 400, 426]), (1, [], [], [1]))

    def test_delay_suite_rejects_missing_or_opposite_action(self):
        lines = []
        for delay in DELAYS:
            lines.append(f"{delay}\tR\t6\t60\t123\tвыключи кондиционер\tАвто · кондиционер → Кондиционер выключен")
            lines.append(f"{delay}\tM\t1000\t123456")
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            trial = Path(tmp) / "data.tsv"
            trial.write_text("\n".join(lines))
            self.assertFalse(summarize(trial, "delay"))
            trial.write_text("\n".join(lines).replace("выключи кондиционер", "включи кондиционер", 1))
            self.assertTrue(summarize(trial, "delay"))
            trial.write_text("\n".join(lines[2:]))
            with self.assertRaises(ValueError):
                summarize(trial, "delay")


if __name__ == "__main__":
    unittest.main()
