package com.amed.clinic

import com.amed.clinic.core.search.FuzzySearchMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchMatcherTest {
    @Test
    fun matchesExactPrefixSubstringAndTypos() {
        assertTrue(FuzzySearchMatcher.matches("ramesh", "Ramesh Kumar", "Rampur"))
        assertTrue(FuzzySearchMatcher.matches("rames", "Ramesh Kumar"))
        assertTrue(FuzzySearchMatcher.matches("ramsh", "Ramesh Kumar")) // 1 typo
        assertTrue(FuzzySearchMatcher.matches("paracetmol", "Paracetamol 650mg")) // typo in long word
        assertTrue(FuzzySearchMatcher.matches("dolo", "Dolo 650"))
        assertTrue(FuzzySearchMatcher.matches("ramesh rampur", "Ramesh Kumar", "Rampur"))
        assertTrue(FuzzySearchMatcher.matches("98765", "Sunita Devi", "9876543210"))
    }

    @Test
    fun rejectsUnrelatedQueries() {
        assertFalse(FuzzySearchMatcher.matches("xyzqw", "Ramesh Kumar", "Rampur"))
        assertFalse(FuzzySearchMatcher.matches("dolo", "Azee 500"))
    }
}
