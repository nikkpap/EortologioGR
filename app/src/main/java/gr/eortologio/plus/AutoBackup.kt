package gr.eortologio.plus

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Αυτόματο αντίγραφο ασφαλείας μία φορά την εβδομάδα, σε φάκελο που διαλέγει ο χρήστης
 * (π.χ. Google Drive, Λήψεις). Γράφει πάντα το ίδιο αρχείο: eortologio-backup-auto.json.
 * Δεν χρειάζεται επιπλέον ξύπνημα: τρέχει με την ημερήσια ειδοποίηση ή όταν ανοίγει η εφαρμογή.
 */
object AutoBackup {
    const val NAME = "eortologio-backup-auto.json"
    private const val WEEK_MS = 7L * 24 * 3600_000L

    fun folder(c: Context): Uri? = Prefs.sp(c).getString("autoBackupUri", null)?.let { Uri.parse(it) }

    fun last(c: Context): Long = Prefs.sp(c).getLong("autoBackupLast", 0)

    /** Ο χρήστης διάλεξε φάκελο: κρατάμε μόνιμη άδεια και γράφουμε αμέσως. */
    fun setFolder(c: Context, tree: Uri?) {
        val sp = Prefs.sp(c)
        folder(c)?.let { old ->
            try { c.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
        }
        if (tree == null) { sp.edit().remove("autoBackupUri").remove("autoBackupLast").apply(); return }
        c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        sp.edit().putString("autoBackupUri", tree.toString()).apply()
    }

    /** Γράφει τώρα (background thread). true = επιτυχία. */
    fun runNow(c: Context): Boolean {
        val tree = folder(c) ?: return false
        return try {
            val cr = c.contentResolver
            val treeId = DocumentsContract.getTreeDocumentId(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
            var target: Uri? = null
            cr.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cur ->
                while (cur.moveToNext()) if (cur.getString(1) == NAME) {
                    target = DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0)); break
                }
            }
            val out = target ?: DocumentsContract.createDocument(cr, parent, "application/json", NAME) ?: return false
            cr.openOutputStream(out, "wt")?.use { it.write(Backup.export(c).toByteArray(Charsets.UTF_8)) } ?: return false
            Prefs.sp(c).edit().putLong("autoBackupLast", System.currentTimeMillis()).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Αν πέρασε μία εβδομάδα από το τελευταίο αντίγραφο, γράφει νέο. */
    fun runIfDue(c: Context) {
        if (folder(c) == null) return
        if (System.currentTimeMillis() - last(c) >= WEEK_MS) runNow(c)
    }
}
