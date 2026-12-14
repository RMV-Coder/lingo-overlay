package dev.lingooverlay

import org.junit.Assert.*
import org.junit.Test

class VocabularyTest {
    @Test fun spokenAliasOnlyMatchesExactWords() {
        val terms = Vocabulary("Jho = Fiona")
        assertEquals("Piona", terms.correct("Piona"))
        assertEquals("Jho", terms.correct("Fiona"))
        assertEquals("short", Vocabulary("x".repeat(55) + " = short").correct("short"))
    }

    @Test fun filipinoSoundPairsContributeHalfTheScore() {
        // One spelling change in five letters, with an identical sound key.
        assertEquals(0.90, matchScore("piona", "fiona"), 0.00001)
        assertEquals(0.80, matchScore("maria", "marie"), 0.00001)
    }

    @Test fun correctionsPreservePunctuationSpacingAndUnicode() {
        val terms = Vocabulary("Fiona, Kuya Berto, Niño")
        assertEquals("“Fiona,”  Kuya Berto! Niño?", terms.correct("“Piona,”  kuya verto! niño?"))
    }

    @Test fun explicitPronunciationSupportsShortAndMultiwordNicknames() {
        val terms = Vocabulary("Jho = joe, BINI = bee knee")
        assertEquals("Jho met BINI.", terms.correct("Joe met bee knee."))
        assertEquals("Jho", terms.correct("jho"))
    }

    @Test fun ambiguousOrWeakMatchesStayUnchanged() {
        assertEquals("piona", Vocabulary("Fiona, Fionah = fiona").correct("piona"))
        assertEquals("a cat and a dog", Vocabulary("Kat, Doug").correct("a cat and a dog"))
        assertEquals("Robbie", Vocabulary("").correct("Robbie"))
        assertEquals("I know", Vocabulary("  , =, ").correct("I know"))
    }

    @Test fun anExactSpellingWinsOverASimilarName() {
        assertEquals("Piona", Vocabulary("Fiona, Piona").correct("piona"))
    }
}
