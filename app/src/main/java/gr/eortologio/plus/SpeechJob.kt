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
        thread = Thread {
            try {
                T.init(app)
                Speech.announceIfOn(app)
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

        /** Ζητά από το σύστημα να μιλήσει τώρα (αν είναι ανοιχτή η φωνή). */
        fun enqueue(ctx: Context) {
            if (!Speech.enabled(ctx)) return
            try {
                val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                js.schedule(
                    JobInfo.Builder(JOB_ID, ComponentName(ctx, SpeechJob::class.java))
                        .setOverrideDeadline(3_000)
                        .build(),
                )
            } catch (_: Exception) {
            }
        }
    }
}
