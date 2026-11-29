package gr.eortologio.plus

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Η φωνητική ανακοίνωση τρέχει ως JobService (όχι μέσα στον BroadcastReceiver):
 * ο receiver τελειώνει σε λίγα ms, ενώ η ομιλία (έως ~45″) δεν κινδυνεύει να «κοπεί» από το σύστημα (ANR).
 */
class SpeechJob : JobService() {
    @Volatile private var thread: Thread? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        val day = params.extras.getString(EXTRA_DAY) ?: java.time.LocalDate.now().toString()
        val tries = params.extras.getInt(EXTRA_TRIES, 0)
        thread = Thread {
            try {
                T.init(app)
                // Ανακοίνωση μόνο για τη σημερινή μέρα (όχι «χθεσινά» μετά από μεγάλη κλήση τα μεσάνυχτα)
                if (day == java.time.LocalDate.now().toString() &&
                    Speech.announceIfOn(app) == Speech.Result.BUSY && tries < MAX_TRIES
                ) {
                    schedule(app, day, tries + 1, RETRY_MS) // μιλάει στο τηλέφωνο → ξανά σε λίγο, μετά την κλήση
                }
            } catch (_: Exception) {
            } finally {
                jobFinished(params, false)
            }
        }.also { it.start() }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 4711
        private const val EXTRA_DAY = "day"
        private const val EXTRA_TRIES = "tries"
        /** Κάθε 1 λεπτό έλεγχος αν τελείωσε η κλήση, για έως 2 ώρες. */
        private const val RETRY_MS = 60_000L
        private const val MAX_TRIES = 120

        /** Ζητά από το σύστημα να μιλήσει τώρα (αν είναι ανοιχτή η φωνή). */
        fun enqueue(ctx: Context) {
            if (!Speech.enabled(ctx)) return
            schedule(ctx, java.time.LocalDate.now().toString(), 0, 0)
        }

        private fun schedule(ctx: Context, day: String, tries: Int, delayMs: Long) {
            try {
                val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val extras = android.os.PersistableBundle().apply { putString(EXTRA_DAY, day); putInt(EXTRA_TRIES, tries) }
                val b = JobInfo.Builder(JOB_ID, ComponentName(ctx, SpeechJob::class.java)).setExtras(extras)
                if (delayMs > 0) b.setMinimumLatency(delayMs)
                b.setOverrideDeadline(delayMs + 5_000)
                js.schedule(b.build())
            } catch (_: Exception) {
            }
        }
    }
}
