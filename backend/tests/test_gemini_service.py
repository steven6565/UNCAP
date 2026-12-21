import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from services.gemini_service import analyze_page, sanitize_prompt_input


class UncapBackendTests(unittest.TestCase):
    def test_sanitizer_redacts_secrets(self):
        out = sanitize_prompt_input("user=bob password=supersecret cookie=abc123")
        self.assertNotIn("supersecret", out)
        self.assertNotIn("abc123", out)

    def test_fixture_detects_timer_ready_and_destination(self):
        w, live = analyze_page("http://127.0.0.1/step-one.html", "Step 1", "Please wait 10 seconds", ["Continue"], [], "Please wait 10 seconds", "destination.html")
        self.assertFalse(live)
        self.assertEqual(w["recommendedAction"], "WAIT")
        self.assertEqual(w["remainingSeconds"], 10)

        r, _ = analyze_page("http://127.0.0.1/step-one.html", "Step 1", "Ready", ["Continue"], ["Continue"], "", "destination.html")
        self.assertEqual(r["recommendedAction"], "CONTINUE")

        d, _ = analyze_page("http://127.0.0.1/destination.html", "Done", "Complete", [], [], "", "destination.html")
        self.assertEqual(d["recommendedAction"], "COMPLETE")
        self.assertTrue(d["destinationReached"])


if __name__ == "__main__":
    unittest.main()
