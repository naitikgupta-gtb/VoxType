"""Devanagari to Roman (Hinglish) transliteration, with no dependencies.

Speech models bias towards Devanagari even when asked for Roman letters, so
Voxtype runs every transcript through this filter when Hinglish output is on.
English words pass through untouched; only Devanagari runs are rewritten, so
"main shop gaya" stays mixed, never translated, never in Devanagari.

The spelling rules follow how people actually type Hinglish: "kya haal hai",
"mujhe lagta hai", "aaj bahut garmi hai". Consonants keep their inherent "a"
unless a matra replaces it, a virama joins the next consonant, or the word
ends (Hindi drops the final vowel in speech).
"""

import re
import unicodedata

# Consonants carry a short "a" unless a matra, a virama or the word end takes it.
CONSONANTS = {
    "क": "k", "ख": "kh", "ग": "g", "घ": "gh", "ङ": "n",
    "च": "ch", "छ": "chh", "ज": "j", "झ": "jh", "ञ": "n",
    "ट": "t", "ठ": "th", "ड": "d", "ढ": "dh", "ण": "n",
    "त": "t", "थ": "th", "द": "d", "ध": "dh", "न": "n",
    "प": "p", "फ": "ph", "ब": "b", "भ": "bh", "म": "m",
    "य": "y", "र": "r", "ल": "l", "व": "v", "श": "sh",
    "ष": "sh", "स": "s", "ह": "h", "ळ": "l", "ऴ": "l", "ऱ": "r",
    # Nukta letters (single codepoints U+0958-U+095F).
    "\u0958": "k", "\u0959": "kh", "\u095a": "g", "\u095b": "z", "\u095c": "d",
    "\u095d": "dh", "\u095e": "f", "\u095f": "y",
}

VOWELS = {
    "अ": "a", "आ": "aa", "इ": "i", "ई": "i", "उ": "u", "ऊ": "u",
    "ऋ": "ri", "ॠ": "ri", "ए": "e", "ऐ": "ai", "ओ": "o", "औ": "au",
    "ऍ": "e", "ऑ": "o",
}

# Matras replace the inherent "a" of the previous consonant. Word-final "ा"
# is trimmed to a single "a" after assembly ("khaana" -> keep, "rahaa" -> "raha").
MATRAS = {
    "ा": "aa", "ि": "i", "ी": "i", "ु": "u", "ू": "u",
    "ृ": "ri", "ॄ": "ri", "ॢ": "li", "े": "e", "ै": "ai",
    "ो": "o", "ौ": "au", "ॅ": "e", "ॆ": "e", "ॊ": "o", "ॉ": "o",
}

# Common conjuncts get the spelling people type, not the letter-by-letter one.
CONJUNCTS = {"ज्ञ": "gy", "च्छ": "chh", "क्ष": "ksh", "श्र": "shr", "त्र": "tr"}

DIGITS = {"०": "0", "१": "1", "२": "2", "३": "3", "४": "4",
          "५": "5", "६": "6", "७": "7", "८": "8", "९": "9"}

PUNCTUATION = {"।": ".", "॥": "."}

VIRAMA = "्"
ANUSVARA = "ं"
CHANDRABINDU = "ँ"
VISARGA = "ः"
# Characters that glue clusters together but never surface in the roman text.
INVISIBLE = "\u200c\u200d"

# Unicode never composes base+nukta during normalisation, so decomposed pairs
# are fused to their single codepoints here; otherwise a stray "़" would
# survive into the roman text.
NUKTA_PAIRS = {
    "क" + "\u093c": "\u0958", "ख" + "\u093c": "\u0959", "ग" + "\u093c": "\u095a",
    "ज" + "\u093c": "\u095b", "ड" + "\u093c": "\u095c", "ढ" + "\u093c": "\u095d",
    "फ" + "\u093c": "\u095e", "य" + "\u093c": "\u095f",
}


def has_devanagari(text):
    """True when any character comes from the Devanagari block."""
    return any("\u0900" <= ch <= "\u097f" for ch in (text or ""))


def romanize(text):
    """Rewrite Devanagari runs as typed Hinglish; leave everything else alone."""
    if not has_devanagari(text):
        return text
    text = unicodedata.normalize("NFC", text)
    for pair, fused in NUKTA_PAIRS.items():
        text = text.replace(pair, fused)
    out = []
    word = []
    for ch in text:
        if "\u0900" <= ch <= "\u097f" or ch in INVISIBLE:
            word.append(ch)
        else:
            if word:
                out.append(_word("".join(word)))
                word = []
            out.append(ch)
    if word:
        out.append(_word("".join(word)))
    return "".join(out)


def _word(word):
    """Convert one Devanagari word (or word plus danda) to Roman letters."""
    for sequence, token in (("ज्ञ", "\x01"), ("च्छ", "\x02"), ("क्ष", "\x03"),
                            ("श्र", "\x04"), ("त्र", "\x05")):
        word = word.replace(sequence, token)
    tokens = {"\x01": "gy", "\x02": "chh", "\x03": "ksh", "\x04": "shr", "\x05": "tr"}

    out = []
    pending = -1  # Index of the inherent "a" that a matra or the word end may drop.
    just_deleted = False  # True right after a schwa deletion; the next schwa survives.
    i = 0
    while i < len(word):
        ch = word[i]
        if ch in CONSONANTS:
            core = CONSONANTS[ch]
            if _delete_schwa(word, i, ch, just_deleted):
                # Medial schwa vanishes in speech: "karana" -> "karna",
                # "milana" -> "milna", "matalaba" -> "matlab".
                out.append(core)
                pending = -1
                just_deleted = True
            else:
                out.append(core)
                out.append("a")
                pending = len(out) - 1
                just_deleted = False
        elif ch in tokens:
            out.append(tokens[ch])
            out.append("a")
            pending = len(out) - 1
            just_deleted = False
        elif ch == VIRAMA:
            if pending >= 0:
                out[pending] = ""  # Cluster: the vowel moves to the next consonant.
                pending = -1
        elif ch in MATRAS:
            sound = MATRAS[ch]
            if ch == "ा" and word[i + 1:i + 2] in VOWELS:
                sound = "a"  # "बताओ" reads "batao"; the long vowel merges into the diphthong.
            if pending >= 0:
                out[pending] = sound  # Replaces the inherent "a".
                pending = -1
            else:
                out.append(sound)
            just_deleted = False
        elif ch in VOWELS:
            out.append(VOWELS[ch])
            pending = -1
            just_deleted = False
        elif ch in (ANUSVARA, CHANDRABINDU):
            nxt = word[i + 1] if i + 1 < len(word) else ""
            if nxt in CONSONANTS or nxt in tokens:
                core = tokens.get(nxt) or CONSONANTS[nxt]
                out.append("m" if core[0] in "pbm" else "n")
            else:
                # Word-final nasal: "me" + n -> "mein", everything else just "n".
                out.append("in" if out and out[-1] == "e" else "n")
                pending = -1
        elif ch == VISARGA:
            pass  # Silent in spoken Hindi, so "duhkha" comes out as "dukh".
        elif ch in INVISIBLE:
            pass
        elif ch in DIGITS:
            out.append(DIGITS[ch])
            pending = -1
        elif ch in PUNCTUATION:
            out.append(PUNCTUATION[ch])
            pending = -1
        elif ch == "ॐ":
            out.append("om")
            pending = -1
        else:
            out.append(ch)
        i += 1

    # Spoken Hindi drops the final vowel: "kar" not "kara", "kal" not "kala".
    if pending >= 0 and pending < len(out) and out[pending] == "a":
        out[pending] = ""
    roman = "".join(out)
    if roman.endswith("aa"):  # Word-final "ा" reads as a plain "a": "raha", "karna".
        roman = roman[:-2] + "a"
    return roman


# Consonants whose inherent "a" usually vanishes between two others in speech.
# "करना" is typed "karna", "मिलना" "milna", "मतलब" "matlab" — never "karana".
SCHWA_SET = set("रलनतगटडदबम") | {"\u095c", "\u095d"}  # plus ड़ and ढ़
# A deletion must not smother these: "जगह" stays "jagah", "परहेज" "parhez",
# "नमस्ते" "namaste", "समझना" "samajhna".
HARD_NEXT = set("वयहझ")

def _delete_schwa(word, i, ch, just_deleted):
    """True when the inherent "a" of word[i] disappears in spoken Hindi."""
    if ch not in SCHWA_SET or just_deleted or i == 0:
        return False
    prev = word[i - 1]
    if prev not in CONSONANTS and prev not in MATRAS and prev not in "\x01\x02\x03\x04\x05":
        return False  # Needs a syllable in front: "अमर" keeps its "a".
    nxt = word[i + 1:i + 2]
    if not nxt or nxt not in CONSONANTS or nxt in HARD_NEXT:
        return False
    nxt2 = word[i + 2:i + 3]
    return nxt2 in MATRAS or (nxt2 in CONSONANTS and nxt2 not in HARD_NEXT)


# ------------------------------------------------------ model output guards

# Two ways speech models answer badly on short or quiet clips: they mishear
# Hindi as Urdu and reply in the Arabic-based script, or they hallucinate —
# repeating the instruction prompt back or emitting famous filler lines.
# Both are caught before anything reaches the page.

ARABIC_BLOCKS = (("\u0600", "\u06ff"), ("\u0750", "\u077f"),
                 ("\ufb50", "\ufdff"), ("\ufe70", "\ufeff"))

# Fragments that only ever come from Voxtype's own speech-model prompt being
# echoed back as if it were dictation.
PROMPT_ECHOES = (
    "never use devanagari",
    "devanagari script",
    "normal english spelling",
    "write hindi words",
    "hindi words in latin",
    "roman hinglish",
    "i'm not sure what i'm saying",
    "i am not sure what i'm saying",
)

# Famous Whisper filler lines on silence.
HALLUCINATIONS = (
    "thank you for watching",
    "thanks for watching",
    "subscribe to my channel",
    "as an ai language model",
    "i'm sorry, but i cannot",
    "i am sorry, but i cannot",
    # The large models' other favourite filler for silence and short clips is
    # the Indonesian YouTube outro — the one that typed "Terima kasih telah
    # menonton!" over a spoken Hinglish sentence.
    "terima kasih telah menonton",
    "terima kasih sudah menonton",
    "terima kasih menonton",
    "jangan lupa like dan subscribe",
    "jangan lupa subscribe",
    "like and subscribe",
    "please like and subscribe",
)


def has_arabic_script(text):
    """True when any character comes from the Arabic/Urdu script blocks."""
    return any(any(lo <= ch <= hi for lo, hi in ARABIC_BLOCKS) for ch in (text or ""))


def strip_model_echo(text):
    """Drop hallucinated sentences: echoed instructions and famous filler lines."""
    if not text:
        return text
    kept = []
    for sentence in re.split(r"(?<=[.!?\u0964])\s+", text):
        low = sentence.lower()
        if any(phrase in low for phrase in PROMPT_ECHOES):
            continue
        if any(phrase in low for phrase in HALLUCINATIONS):
            continue
        kept.append(sentence)
    return " ".join(kept).strip()
