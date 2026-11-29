package gr.eortologio.plus

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Εξαγωγή σε αρχείο ημερολογίου (.ics) για Google Calendar / Outlook / Samsung / Apple:
 * «Δικά μου», γενέθλια επαφών και ονομαστικές γιορτές επαφών.
 * Σταθερές ημερομηνίες → ετήσια επανάληψη· κινητές (από το Πάσχα, Αγ. Γεώργιος) → 10 χρόνια μπροστά.
 */
object Ics {
    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")
    private const val YEARS = 10

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    /** Γραμμές ≤ 75 bytes (RFC 5545) — κόβει σε χαρακτήρες ώστε να μη σπάνε τα ελληνικά. */
    private fun fold(line: String): String {
        val out = StringBuilder()
        var cur = StringBuilder()
        var bytes = 0
        for (ch in line) {
            val b = ch.toString().toByteArray(Charsets.UTF_8).size
            if (bytes + b > 73) { out.append(cur).append("\r\n "); cur = StringBuilder(); bytes = 1 }
            cur.append(ch); bytes += b
        }
        return out.append(cur).toString()
    }

    fun build(ctx: Context): Pair<String, Int> {
        val store = EventStore.get(ctx)
        val today = LocalDate.now()
        val stamp = ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
        val sb = StringBuilder()
        var n = 0
        fun line(s: String) { sb.append(fold(s)).append("\r\n") }
        fun event(uid: String, date: LocalDate, title: String, yearly: Boolean) {
            line("BEGIN:VEVENT")
            line("UID:$uid@eortologio.plus")
            line("DTSTAMP:$stamp")
            line("DTSTART;VALUE=DATE:" + date.format(DAY))
            line("DTEND;VALUE=DATE:" + date.plusDays(1).format(DAY))
            if (yearly) {
                // 29/2: κάθε χρόνο στις 28/2 όταν δεν είναι δίσεκτο (οι περισσότερες εφαρμογές το χειρίζονται έτσι)
                line("RRULE:FREQ=YEARLY")
            }
            line("SUMMARY:" + esc(title))
            line("TRANSP:TRANSPARENT")
            line("BEGIN:VALARM")
            line("ACTION:DISPLAY")
            line("DESCRIPTION:" + esc(title))
            line("TRIGGER:PT9H") // 09:00 την ίδια μέρα
            line("END:VALARM")
            line("END:VEVENT")
            n++
        }
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//ALU DEV TEAM//Eortologio+//EL")
        line("CALSCALE:GREGORIAN")
        line("X-WR-CALNAME:" + esc(T.t("Εορτολόγιο+ · Γιορτές & γενέθλια")))

        // «Δικά μου»
        for (e in store.editable()) {
            val icon = Repo.icon(e)
            if (e.movable) {
                for (y in today.year until today.year + YEARS) event("p-${e.id}-$y", e.onYear(y), "$icon ${e.title}", false)
            } else {
                val first = if (e.year > 0) safe(e.year, e.month, e.day) else e.next(today)
                if (first != null) event("p-${e.id}", first, "$icon ${e.title}", true)
            }
        }
        // Επαφές: γενέθλια + ονομαστικές γιορτές
        val seen = HashSet<String>()
        for (p in ContactSync.load(ctx)) {
            val key = Names.norm(p.displayName)
            if (!seen.add(key)) continue
            if (p.hasBirthday()) {
                val first = (if (p.bYear > 0) safe(p.bYear, p.bMonth, p.bDay) else null) ?: p.birthdayOn(today.year)
                if (first != null) event("b-${key.hashCode()}", first, "🎂 " + T.t("Γενέθλια") + ": " + p.displayName, true)
            }
            for (canon in p.canon) for (e in store.nameDaysOf(canon)) {
                val special = e.movable || (e.month == 4 && (e.day == 23 || e.day == 25))
                if (special) {
                    for (y in today.year until today.year + YEARS)
                        event("n-${key.hashCode()}-${e.id.hashCode()}-$y", e.onYear(y), "🎉 " + T.t("Γιορτή") + ": " + p.displayName, false)
                } else {
                    event("n-${key.hashCode()}-${e.id.hashCode()}", e.next(today), "🎉 " + T.t("Γιορτή") + ": " + p.displayName, true)
                }
            }
        }
        line("END:VCALENDAR")
        return sb.toString() to n
    }

    private fun safe(y: Int, m: Int, d: Int): LocalDate? = try { LocalDate.of(y, m, d) } catch (_: Exception) {
        try { LocalDate.of(y, m, 28) } catch (_: Exception) { null }
    }

    /** Γράφει το .ics στο αρχείο που διάλεξε ο χρήστης· επιστρέφει πόσα γεγονότα γράφτηκαν. */
    fun write(ctx: Context, uri: Uri): Int {
        val (text, n) = build(ctx)
        val os = ctx.contentResolver.openOutputStream(uri, "wt") ?: throw IOException(T.t("Δεν άνοιξε το αρχείο"))
        os.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return n
    }
}
