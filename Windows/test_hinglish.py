"""Tests for the Devanagari to Roman (Hinglish) transliterator."""

import unittest

import hinglish


class HasDevanagari(unittest.TestCase):
    def test_detects_devanagari(self):
        self.assertTrue(hinglish.has_devanagari("क्या हाल है"))
        self.assertTrue(hinglish.has_devanagari("mixed में text"))

    def test_ignores_latin(self):
        self.assertFalse(hinglish.has_devanagari("kya haal hai"))
        self.assertFalse(hinglish.has_devanagari(""))
        self.assertFalse(hinglish.has_devanagari(None))


class Romanize(unittest.TestCase):
    def roman(self, text):
        self.assertEqual(hinglish.romanize(text), hinglish.romanize(text))
        result = hinglish.romanize(text)
        self.assertFalse(hinglish.has_devanagari(result), result)
        return result

    def test_english_passes_through(self):
        self.assertEqual(hinglish.romanize("hello world, shop there"), "hello world, shop there")

    def test_common_sentences(self):
        cases = {
            "क्या हाल है": "kya haal hai",
            "मुझे लगता है कि यह सही है": "mujhe lagta hai ki yah sahi hai",
            "आज बहुत गर्मी है": "aaj bahut garmi hai",
            "नहीं": "nahin",
            "मैं ठीक हूँ": "main thik hun",
            "अच्छा": "achha",
            "ज़रूर": "zarur",
            "में": "mein",
            "किताब": "kitaab",
            "धन्यवाद": "dhanyavaad",
            "करना है": "karna hai",
            "रहा है": "raha hai",
            "मतलब": "matlab",
            "कितना": "kitna",
            "सुनना": "sunna",
            "मिलना": "milna",
            "जनता": "janta",
            "गलती": "galti",
            "सरकार": "sarkaar",
            "बताओ": "batao",
            "समझ गया": "samajh gaya",
            "जागना": "jaagna",
            "करता हूँ": "karta hun",
        }
        for source, expected in cases.items():
            self.assertEqual(self.roman(source), expected, source)

    def test_mixed_speech_stays_mixed(self):
        self.assertEqual(self.roman("मैं shop गया था"), "main shop gaya tha")
        self.assertEqual(self.roman("meeting में बताओ"), "meeting mein batao")

    def test_conjuncts(self):
        self.assertEqual(self.roman("ज्ञान"), "gyaan")
        self.assertEqual(self.roman("रक्षा"), "raksha")
        self.assertEqual(self.roman("विद्या"), "vidya")

    def test_nasals(self):
        self.assertEqual(self.roman("लंबा"), "lamba")
        self.assertEqual(self.roman("संभव"), "sambhav")
        self.assertEqual(self.roman("मैं"), "main")

    def test_danda_and_digits(self):
        self.assertEqual(self.roman("रुको।"), "ruko.")
        self.assertEqual(self.roman("५ मिनट"), "5 minat")

    def test_empty_and_none(self):
        self.assertEqual(hinglish.romanize(""), "")
        self.assertEqual(hinglish.romanize(None), None)


class ArabicScript(unittest.TestCase):
    def test_detects_urdu(self):
        self.assertTrue(hinglish.has_arabic_script("اگر آپ کو ایسا"))
        self.assertTrue(hinglish.has_arabic_script("mixed اردو text"))
        self.assertTrue(hinglish.has_arabic_script("؟"))

    def test_ignores_latin_and_devanagari(self):
        self.assertFalse(hinglish.has_arabic_script("kya haal hai"))
        self.assertFalse(hinglish.has_arabic_script("क्या हाल है"))
        self.assertFalse(hinglish.has_arabic_script(""))
        self.assertFalse(hinglish.has_arabic_script(None))


class ModelEcho(unittest.TestCase):
    def test_drops_echoed_prompt_sentences(self):
        self.assertEqual(hinglish.strip_model_echo("Hello there. Never use Devanagari script."),
                         "Hello there.")
        self.assertEqual(hinglish.strip_model_echo(
            "Write Hindi words in Roman letters, like 'kal milte hain'"), "")
        self.assertEqual(hinglish.strip_model_echo(
            "Transcript style: Roman Hinglish — Hindi words in Latin letters"), "")
        self.assertEqual(hinglish.strip_model_echo(
            "I'm not sure what I'm saying. What do you think is?"), "What do you think is?")

    def test_drops_famous_hallucination_lines(self):
        self.assertEqual(hinglish.strip_model_echo("Thank you for watching!"), "")
        self.assertEqual(hinglish.strip_model_echo("Subscribe to my channel."), "")
        self.assertEqual(hinglish.strip_model_echo(
            "As an AI language model I cannot do that. Next sentence stays."), "Next sentence stays.")
        # The large models answer silence and short Hinglish clips with the
        # Indonesian YouTube outro.
        self.assertEqual(hinglish.strip_model_echo("Terima kasih telah menonton!"), "")
        self.assertEqual(hinglish.strip_model_echo(
            "kya kar rahe ho. Terima kasih telah menonton!"), "kya kar rahe ho.")
        self.assertEqual(hinglish.strip_model_echo(
            "Jangan lupa like dan subscribe!"), "")

    def test_keeps_normal_speech(self):
        self.assertEqual(hinglish.strip_model_echo("kal milte hain, shop there in the corner"),
                         "kal milte hain, shop there in the corner")
        self.assertEqual(hinglish.strip_model_echo(""), "")
        self.assertEqual(hinglish.strip_model_echo(None), None)


if __name__ == "__main__":
    unittest.main()
