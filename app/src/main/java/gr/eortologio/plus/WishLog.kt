package gr.eortologio.plus

import android.content.Context
import java.time.LocalDate

/**
 * Ιστορικό ευχών: σε ποιον ευχήθηκες, πότε και πώς (SMS, WhatsApp, Viber, κάρτα, κλήση…).
 * Μένει μόνο στη συσκευή. Χρησιμοποιείται και για το «Ξέχασες κάποιον;» το απόγευμα.
 */
object WishLog {
    private const val KEY = "wishLog"
    private const val MAX = 400

    /** Γραμμή: 2026-11-29|<κλειδί επαφής>|<όνομα>|<τρόπος> */
    private fun lines(c: Context): List<String> =
        (Prefs.sp(c).getString(KEY, "") ?: "").split('\n').filter { it.isNotBlank() }

    @Synchronized fun record(c: Context, p: Person, method: String) {
        val today = LocalDate.now().toString()
        val line = listOf(today, p.key, p.displayName.replace('|', ' '), method).joinToString("|")
        val all = lines(c).toMutableList()
        if (all.firstOrNull() == line) return // ίδια ενέργεια δύο φορές στη σειρά
        all.add(0, line)
        while (all.size > MAX) all.removeAt(all.size - 1)
        Prefs.sp(c).edit().putString(KEY, all.joinToString("\n")).apply()
    }

    /** Κλειδιά επαφών που πήραν ευχή σήμερα (χειροκίνητα ή με αυτόματο SMS). */
    fun wishedToday(c: Context): Set<String> {
        val today = LocalDate.now().toString()
        val out = HashSet<String>()
        for (l in lines(c)) {
            if (!l.startsWith(today)) break // νεότερα πρώτα
            l.split('|').getOrNull(1)?.let { out.add(it) }
        }
        return out
    }

    /** Πώς ευχήθηκες σήμερα σε αυτή την επαφή (null = όχι ακόμα). */
    fun todayMethod(c: Context, p: Person): String? {
        val today = LocalDate.now().toString()
        for (l in lines(c)) {
            if (!l.startsWith(today)) break
            val x = l.split('|')
            if (x.getOrNull(1) == p.key) return x.getOrNull(3)
        }
        return null
    }

    fun history(c: Context): String {
        val l = lines(c)
        if (l.isEmpty()) return T.t("Δεν έχεις στείλει ακόμα ευχές από την εφαρμογή.")
        return l.take(150).joinToString("\n") { line ->
            val x = line.split('|')
            val d = try { Fmt.short(LocalDate.parse(x[0])) } catch (_: Exception) { x[0] }
            "$d · ${x.getOrElse(2) { "" }} · ${x.getOrElse(3) { "" }}"
        }
    }

    fun clear(c: Context) = Prefs.sp(c).edit().remove(KEY).apply()
}
