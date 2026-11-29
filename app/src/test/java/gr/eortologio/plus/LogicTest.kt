package gr.eortologio.plus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Αυτόματα τεστ λογικής (τρέχουν στο CI σε κάθε build, χωρίς emulator).
 * Αν κάποιο αποτύχει, ΔΕΝ βγαίνει έκδοση — άρα δεν φτάνει ποτέ λάθος εορτολόγιο στα κινητά.
 */
class LogicTest {
    @Test fun orthodoxEaster() {
        assertEquals(LocalDate.of(2024, 5, 5), EventStore.orthodoxEaster(2024))
        assertEquals(LocalDate.of(2025, 4, 20), EventStore.orthodoxEaster(2025))
        assertEquals(LocalDate.of(2026, 4, 12), EventStore.orthodoxEaster(2026))
        assertEquals(LocalDate.of(2027, 5, 2), EventStore.orthodoxEaster(2027))
        assertEquals(LocalDate.of(2028, 4, 16), EventStore.orthodoxEaster(2028))
        assertEquals(LocalDate.of(2030, 4, 28), EventStore.orthodoxEaster(2030))
    }

    private fun nameDay(title: String, d: Int, m: Int) =
        Event("t", title, EventStore.CAT_NAME, d, m, 0, 0, movable = false, personal = false)

    @Test fun saintGeorgeAndMarkMoveAfterEaster() {
        // 2024: Πάσχα 5/5 → Αγ. Γεώργιος Δευτέρα του Πάσχα 6/5, Αγ. Μάρκος Τρίτη 7/5
        assertEquals(LocalDate.of(2024, 5, 6), nameDay("Γεώργιος", 23, 4).onYear(2024))
        assertEquals(LocalDate.of(2024, 5, 7), nameDay("Μάρκος", 25, 4).onYear(2024))
        // 2026: Πάσχα 12/4 → κανονικά 23/4 και 25/4
        assertEquals(LocalDate.of(2026, 4, 23), nameDay("Γεώργιος", 23, 4).onYear(2026))
        assertEquals(LocalDate.of(2026, 4, 25), nameDay("Μάρκος", 25, 4).onYear(2026))
    }

    @Test fun movableFeasts() {
        val lazarus = Event("t", "Λάζαρος", EventStore.CAT_NAME, 1, 1, -8, 0, movable = true, personal = false)
        assertEquals(LocalDate.of(2026, 4, 4), lazarus.onYear(2026))
        val leap = Event("t", "Κασσιανός", EventStore.CAT_PERSONAL, 29, 2, 0, 0, movable = false, personal = true)
        assertEquals(LocalDate.of(2027, 2, 28), leap.onYear(2027))
        assertEquals(LocalDate.of(2028, 2, 29), leap.onYear(2028))
    }

    @Test fun holidaysAndMayDay() {
        val h2026 = Church.holidays(2026)
        assertEquals("Καθαρά Δευτέρα", h2026[LocalDate.of(2026, 2, 23)])
        assertEquals("Αγίου Πνεύματος", h2026[LocalDate.of(2026, 6, 1)])
        // 2024: η Πρωτομαγιά έπεσε Μ. Τετάρτη → μετατέθηκε Τρίτη 7/5
        assertEquals("Πρωτομαγιά", Church.holidays(2024)[LocalDate.of(2024, 5, 7)])
        assertEquals(null, Church.holidays(2024)[LocalDate.of(2024, 5, 1)])
    }

    @Test fun fasting() {
        assertEquals(Church.Fast.STRICT, Church.fast(LocalDate.of(2026, 4, 10)).type) // Μεγάλη Παρασκευή
        assertEquals(Church.Fast.FREE, Church.fast(LocalDate.of(2026, 4, 15)).type)   // Διακαινήσιμος
        assertEquals(Church.Fast.FAST, Church.fast(LocalDate.of(2026, 8, 10)).type)   // Δεκαπενταύγουστος
        assertEquals(Church.Fast.FREE, Church.fast(LocalDate.of(2026, 12, 30)).type)  // Δωδεκαήμερο
    }

    @Test fun vocative() {
        assertEquals("Νίκο", Names.vocative("Νίκος"))
        assertEquals("Αλέξανδρε", Names.vocative("Αλέξανδρος"))
        assertEquals("Κώστα", Names.vocative("Κώστας"))
        assertEquals("Δημήτρη", Names.vocative("Δημήτρης"))
        assertEquals("Νικόλαε", Names.vocative("Νικόλαος"))
        assertEquals("Μαρία", Names.vocative("Μαρία"))
    }

    @Test fun genderAndGenderedWishes() {
        assertEquals(Names.Gender.M, Names.gender("Νίκος"))
        assertEquals(Names.Gender.F, Names.gender("Μαρία"))
        assertEquals(Names.Gender.F, Names.gender("Ελπίς"))
        assertEquals(Names.Gender.M, Names.gender("Πλάτων"))
        val t = "Να είσαι γερός/γερή, ευτυχισμένος/η, αγαπημένε/η μου"
        assertEquals("Να είσαι γερός, ευτυχισμένος, αγαπημένε μου", Wishes.applyGender(t, Names.Gender.M))
        assertEquals("Να είσαι γερή, ευτυχισμένη, αγαπημένη μου", Wishes.applyGender(t, Names.Gender.F))
        assertEquals(t, Wishes.applyGender(t, null))
    }

    @Test fun phoneNumbers() {
        assertEquals("306971234567", Wishes.intl("697 123 4567"))
        assertEquals("306971234567", Wishes.intl("+30 697 123 4567"))
        assertEquals("306971234567", Wishes.intl("0030 6971234567"))
        assertTrue(ContactSync.isMobile("6971234567"))
        assertFalse(ContactSync.isMobile("2463012345"))
    }

    @Test fun voiceSearchCleanup() {
        assertEquals("Δέσποινα", cleanSpoken("Πότε γιορτάζει η Δέσποινα;"))
        assertEquals("Nikos", cleanSpoken("Nikos"))
    }

    // ---------- Δεδομένα εορτολογίου ----------
    private fun dataLines(name: String) = File("src/main/assets/$name").readLines(Charsets.UTF_8)
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(";") }

    @Test fun todayDatIsValid() {
        val lines = dataLines("TODAY.DAT")
        assertTrue("πολύ λίγες γιορτές", lines.size > 400)
        assertEquals("διπλές γραμμές", lines.size, lines.toSet().size)
        for (l in lines) {
            val p = l.split(Regex("\\s+"), limit = 2)
            assertEquals("κακή γραμμή: $l", 2, p.size)
            if (p[0][0] == '+' || p[0][0] == '-') p[0].toInt()
            else {
                val (d, m) = p[0].split("/").map { it.toInt() }
                assertTrue("κακή ημερομηνία: $l", m in 1..12 && d in 1..31)
            }
        }
        // γνωστές διορθώσεις — να μη γυρίσουν ποτέ πίσω
        assertTrue("18/8 Φλώρος" in lines)
        assertTrue("18/12 Φλώρος" in lines)
        assertFalse("24/11 Φλώρος" in lines)
        assertTrue("23/4 Γεώργιος" in lines)
        assertTrue("15/8 Μαρία" in lines)
        assertTrue("7/1 Ιωάννης" in lines)
    }

    @Test fun namesDatIsValid() {
        for (l in dataLines("NAMES.DAT")) {
            val canon = l.substringBefore('=').trim()
            assertTrue("κενό όνομα: $l", canon.isNotEmpty())
        }
    }
}
