package com.sierracode.norte.data.backup

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import com.sierracode.norte.data.local.AppDatabase
import com.sierracode.norte.data.local.dao.DebtDao
import com.sierracode.norte.data.local.dao.DocumentDao
import com.sierracode.norte.data.local.dao.ExpenseDao
import com.sierracode.norte.data.local.dao.GoalDao
import com.sierracode.norte.data.local.dao.IncomeDao
import com.sierracode.norte.data.local.dao.SalaryDao
import com.sierracode.norte.data.local.entity.*
import com.sierracode.norte.data.settings.*
import com.sierracode.norte.workers.ReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val documentDao: DocumentDao,
    private val expenseDao: ExpenseDao,
    private val goalDao: GoalDao,
    private val debtDao: DebtDao,
    private val incomeDao: IncomeDao,
    private val salaryDao: SalaryDao,
    private val settingsStore: SettingsStore,
) {

    companion object {
        const val MAX_UNCOMPRESSED_BYTES = 1024L * 1024L * 1024L // 1 GB
        private const val BACKUP_JSON_NAME = "backup.json"
        private const val ATTACHMENTS_DIR_NAME = "attachments"
    }

    /**
     * Exporta todos los datos de Room y los adjuntos locales a un archivo ZIP.
     */
    suspend fun exportBackup(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val documents = documentDao.getAll()
        val expenses = expenseDao.getAll()
        val incomes = incomeDao.getAll()
        val salaries = salaryDao.getAll()
        val goals = goalDao.getAll()
        val debts = debtDao.getAll()
        val movements = goalDao.getAllMovements()
        val settings = settingsStore.settings.first()

        val rootJson = JSONObject().apply {
            put("schemaVersion", AppDatabase.SCHEMA_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("settings", settingsToJson(settings))
            put("documents", documentsToJson(documents))
            put("expenses", expensesToJson(expenses))
            put("incomes", incomesToJson(incomes))
            put("salaries", salariesToJson(salaries))
            put("goals", goalsToJson(goals))
            put("debts", debtsToJson(debts))
            put("goalMovements", goalMovementsToJson(movements))
        }

        val addedAttachmentNames = mutableSetOf<String>()
        val attachmentsDir = File(context.filesDir, ATTACHMENTS_DIR_NAME)

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
            // 1. Escribir backup.json
            val jsonBytes = rootJson.toString(2).toByteArray(Charsets.UTF_8)
            val jsonEntry = ZipEntry(BACKUP_JSON_NAME)
            zipOut.putNextEntry(jsonEntry)
            zipOut.write(jsonBytes)
            zipOut.closeEntry()

            // 2. Adjuntos de la carpeta interna files/attachments
            if (attachmentsDir.exists() && attachmentsDir.isDirectory) {
                attachmentsDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                    if (addedAttachmentNames.add(file.name)) {
                        zipOut.putNextEntry(ZipEntry("$ATTACHMENTS_DIR_NAME/${file.name}"))
                        file.inputStream().use { input -> input.copyTo(zipOut) }
                        zipOut.closeEntry()
                    }
                }
            }

            // 3. Adjuntos referenciados en Document
            documents.forEach { doc ->
                doc.allAttachments().forEachIndexed { index, uriStr ->
                    exportSingleAttachment(
                        uriStr,
                        "doc_${doc.id}_${index + 1}",
                        zipOut,
                        addedAttachmentNames,
                        zipEntryName = documentAttachmentZipName(doc.id, index, uriStr)
                    )
                }
            }

            // 4. Adjuntos referenciados en Expense
            expenses.forEach { exp ->
                exp.photoUri?.let { uriStr ->
                    exportSingleAttachment(uriStr, "exp_${exp.id}.jpg", zipOut, addedAttachmentNames)
                }
            }

            zipOut.finish()
            zipOut.flush()
        }
    }

    private fun exportSingleAttachment(
        uriStr: String,
        fallbackName: String,
        zipOut: ZipOutputStream,
        addedNames: MutableSet<String>,
        zipEntryName: String? = null
    ) {
        val uri = Uri.parse(uriStr)
        val filename = zipEntryName ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallbackName
        if (addedNames.add(filename)) {
            val stream = runCatching {
                if (uri.scheme == "file") {
                    val f = File(uri.path ?: "")
                    if (f.exists() && f.isFile) f.inputStream() else null
                } else {
                    context.contentResolver.openInputStream(uri)
                }
            }.getOrNull()

            stream?.use { input ->
                zipOut.putNextEntry(ZipEntry("$ATTACHMENTS_DIR_NAME/$filename"))
                input.copyTo(zipOut)
                zipOut.closeEntry()
            }
        }
    }

    /**
     * Importa un respaldo ZIP: valida versión, previene Zip-Slip, limita a 1 GB,
     * restaura la base de datos dentro de una transacción Room y reprograma recordatorios.
     */
    suspend fun importBackup(inputStream: InputStream) = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "norte_restore_${System.currentTimeMillis()}").apply { mkdirs() }
        val canonicalDest = tempDir.canonicalPath
        var totalExtractedBytes = 0L

        try {
            // 1. Extraer ZIP con protección contra Zip-Slip y límite de 1 GB
            ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                var entry: ZipEntry?
                while (zipIn.nextEntry.also { entry = it } != null) {
                    val currentEntry = entry!!
                    val targetFile = File(tempDir, currentEntry.name)
                    val canonicalTarget = targetFile.canonicalPath

                    // Protección contra Zip-Slip
                    if (!canonicalTarget.startsWith(canonicalDest + File.separator) && canonicalTarget != canonicalDest) {
                        throw SecurityException("Entrada ZIP inválida detectada (posible ataque Zip-Slip): ${currentEntry.name}")
                    }

                    if (currentEntry.isDirectory) {
                        targetFile.mkdirs()
                    } else {
                        targetFile.parentFile?.mkdirs()
                        targetFile.outputStream().use { fos ->
                            val buffer = ByteArray(8192)
                            var count: Int
                            while (zipIn.read(buffer).also { count = it } != -1) {
                                totalExtractedBytes += count
                                if (totalExtractedBytes > MAX_UNCOMPRESSED_BYTES) {
                                    throw IllegalStateException("El archivo de respaldo supera el límite permitido de 1 GB.")
                                }
                                fos.write(buffer, 0, count)
                            }
                        }
                    }
                    zipIn.closeEntry()
                }
            }

            // 2. Validar que exista backup.json
            val backupFile = File(tempDir, BACKUP_JSON_NAME)
            if (!backupFile.exists() || !backupFile.isFile) {
                throw IllegalArgumentException("El archivo ZIP no contiene un respaldo válido ($BACKUP_JSON_NAME ausente).")
            }

            val jsonContent = backupFile.readText(Charsets.UTF_8)
            val rootObj = JSONObject(jsonContent)

            // 3. Validar schemaVersion
            if (!rootObj.has("schemaVersion")) {
                throw IllegalArgumentException("El archivo de respaldo no especifica la versión del esquema (schemaVersion).")
            }
            val schemaVersion = rootObj.getInt("schemaVersion")
            if (schemaVersion > AppDatabase.SCHEMA_VERSION) {
                throw IllegalArgumentException("La versión del respaldo (v$schemaVersion) es más reciente que la versión actual de la aplicación (v${AppDatabase.SCHEMA_VERSION}). Actualiza la app para restaurar.")
            }
            if (schemaVersion < 1) {
                throw IllegalArgumentException("Versión del esquema inválida: $schemaVersion")
            }

            // 4. Copiar adjuntos a files/attachments
            val appAttachmentsDir = File(context.filesDir, ATTACHMENTS_DIR_NAME).apply { mkdirs() }
            val extractedAttachments = File(tempDir, ATTACHMENTS_DIR_NAME)
            if (extractedAttachments.exists() && extractedAttachments.isDirectory) {
                extractedAttachments.listFiles()?.filter { it.isFile }?.forEach { file ->
                    val dest = File(appAttachmentsDir, file.name)
                    file.copyTo(dest, overwrite = true)
                }
            }

            // 5. Parsear tablas
            val restoredDocuments = parseDocuments(rootObj.optJSONArray("documents"), appAttachmentsDir)
            val restoredIncomes = parseIncomes(rootObj.optJSONArray("incomes")).toMutableList()
            val restoredSalaries = parseSalaries(rootObj.optJSONArray("salaries")).toMutableList()
            val expensesArray = rootObj.optJSONArray("expenses")
            val restoredExpenses = if (schemaVersion <= 8) {
                val (gastos, legacyIncomes) = parseLegacyExpensesAndIncomes(expensesArray, appAttachmentsDir)
                restoredIncomes.addAll(legacyIncomes)
                restoredSalaries.addAll(
                    parseLegacySalarySources(rootObj.optJSONObject("settings")?.optJSONArray("salarySources"))
                )
                gastos
            } else {
                parseExpenses(expensesArray, appAttachmentsDir)
            }
            val restoredGoals = parseGoals(rootObj.optJSONArray("goals"))
            val restoredDebts = parseDebts(rootObj.optJSONArray("debts"))
            val restoredMovements = parseGoalMovements(rootObj.optJSONArray("goalMovements"))

            // 6. Restaurar en una transacción Room
            database.withTransaction {
                documentDao.deleteAll()
                expenseDao.deleteAll()
                incomeDao.deleteAll()
                salaryDao.deleteAll()
                goalDao.deleteAllMovements()
                goalDao.deleteAll()
                debtDao.deleteAll()

                documentDao.upsertAll(restoredDocuments)
                expenseDao.upsertAll(restoredExpenses)
                incomeDao.upsertAll(restoredIncomes)
                salaryDao.upsertAll(restoredSalaries)
                goalDao.upsertAll(restoredGoals)
                goalDao.upsertAllMovements(restoredMovements)
                debtDao.upsertAll(restoredDebts)
            }

            // 7. Reprogramar recordatorios
            ReminderScheduler.rescheduleReminders(context)

        } finally {
            tempDir.deleteRecursively()
        }
    }

    /**
     * Exporta todos los gastos a formato CSV con encabezados, codificación UTF-8 BOM y escape de caracteres.
     */
    suspend fun exportExpensesToCsv(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val expenses = expenseDao.getAll().filter { it.type == TransactionType.GASTO }
        val writer = OutputStreamWriter(outputStream, Charsets.UTF_8).buffered()

        // UTF-8 BOM para compatibilidad con Microsoft Excel
        writer.write("\uFEFF")

        // Encabezados
        val headers = listOf(
            "ID",
            "Fecha",
            "Tipo",
            "Categoría",
            "Monto",
            "Moneda",
            "Comercio",
            "Método de Pago",
            "Notas",
            "Fecha de Registro"
        )
        writer.write(headers.joinToString(",") { escapeCsv(it) } + "\r\n")

        val dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        for (e in expenses) {
            val dateStr = if (e.dateEpochDay > 0) LocalDate.ofEpochDay(e.dateEpochDay).toString() else ""
            val amountStr = String.format(Locale.US, "%.2f", e.amountCents / 100.0)
            val createdStr = Instant.ofEpochMilli(e.createdAt)
                .atZone(ZoneId.systemDefault())
                .format(dtf)

            val row = listOf(
                e.id,
                dateStr,
                e.type.name,
                e.displayCategory,
                amountStr,
                e.currency,
                e.merchant ?: "",
                e.paymentMethod.name,
                e.notes ?: "",
                createdStr
            )
            writer.write(row.joinToString(",") { escapeCsv(it) } + "\r\n")
        }
        writer.flush()
    }

    /**
     * Exporta todos los ingresos a formato CSV con encabezados, codificación UTF-8 BOM y escape de caracteres.
     */
    suspend fun exportIncomesToCsv(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val incomes = incomeDao.getAll()
        val writer = OutputStreamWriter(outputStream, Charsets.UTF_8).buffered()

        // UTF-8 BOM para compatibilidad con Microsoft Excel
        writer.write("\uFEFF")

        // Encabezados
        val headers = listOf(
            "ID",
            "Fecha",
            "Categoría",
            "Monto",
            "Moneda",
            "Origen",
            "Notas",
            "Fecha de registro"
        )
        writer.write(headers.joinToString(",") { escapeCsv(it) } + "\r\n")

        val dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        for (i in incomes) {
            val dateStr = if (i.dateEpochDay > 0) LocalDate.ofEpochDay(i.dateEpochDay).toString() else ""
            val amountStr = String.format(Locale.US, "%.2f", i.amountCents / 100.0)
            val createdStr = Instant.ofEpochMilli(i.createdAt)
                .atZone(ZoneId.systemDefault())
                .format(dtf)

            val row = listOf(
                i.id,
                dateStr,
                i.displayCategory,
                amountStr,
                i.currency,
                i.source ?: "",
                i.notes ?: "",
                createdStr
            )
            writer.write(row.joinToString(",") { escapeCsv(it) } + "\r\n")
        }
        writer.flush()
    }

    /**
     * Elimina todos los datos de Room y borra los adjuntos guardados localmente.
     */
    suspend fun clearAllData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            documentDao.deleteAll()
            expenseDao.deleteAll()
            incomeDao.deleteAll()
            salaryDao.deleteAll()
            goalDao.deleteAllMovements()
            goalDao.deleteAll()
            debtDao.deleteAll()
        }

        val attachmentsDir = File(context.filesDir, ATTACHMENTS_DIR_NAME)
        if (attachmentsDir.exists()) {
            attachmentsDir.deleteRecursively()
            attachmentsDir.mkdirs()
        }

        ReminderScheduler.rescheduleReminders(context)
    }

    private fun escapeCsv(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun documentAttachmentZipName(documentId: String, index: Int, uriStr: String): String {
        val uri = Uri.parse(uriStr)
        val sourceName = uri.lastPathSegment?.substringAfterLast('/')
        val extension = sourceName
            ?.substringAfterLast('.', "")
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
                ?.let(MimeTypeMap.getSingleton()::getExtensionFromMimeType)
        val safeId = documentId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "doc_${safeId}_${index + 1}" + extension?.let { ".$it" }.orEmpty()
    }

    private fun resolveRestoredUri(rawUri: String?, attachmentsDir: File): String? {
        if (rawUri.isNullOrBlank() || rawUri == "null") return null
        val filename = Uri.parse(rawUri).lastPathSegment?.substringAfterLast('/') ?: return rawUri
        val localFile = File(attachmentsDir, filename)
        return if (localFile.exists()) {
            Uri.fromFile(localFile).toString()
        } else {
            rawUri
        }
    }

    // --- Serialización JSON ---

    private fun settingsToJson(s: AppSettings): JSONObject = JSONObject().apply {
        put("baseCurrency", s.baseCurrency)
        put("themeConfig", s.themeConfig.name)
        put("defaultReminderDays", s.defaultReminderDays)
        put("monthlyDebtBudgetCents", s.monthlyDebtBudgetCents)
        put("monthlyDebtBudgetPercent", s.monthlyDebtBudgetPercent)
        s.paymentStrategy?.let { put("paymentStrategy", it.name) }
    }

    private fun documentsToJson(list: List<Document>): JSONArray {
        val array = JSONArray()
        for (d in list) {
            val obj = JSONObject().apply {
                put("id", d.id)
                put("ownerName", d.ownerName)
                put("category", d.category)
                put("name", d.name)
                put("documentType", d.documentType.name)
                d.issueDateEpochDay?.let { put("issueDateEpochDay", it) }
                d.expiryDateEpochDay?.let { put("expiryDateEpochDay", it) }
                put("reminderLeadDays", d.reminderLeadDays)
                val backupAttachmentUris = d.allAttachments().mapIndexed { index, uri ->
                    "$ATTACHMENTS_DIR_NAME/${documentAttachmentZipName(d.id, index, uri)}"
                }
                put("attachmentUris", JSONArray().apply { backupAttachmentUris.forEach { put(it) } })
                backupAttachmentUris.firstOrNull()?.let { put("fileUri", it) }
                d.notes?.let { put("notes", it) }
                d.lastNotifiedHito?.let { put("lastNotifiedHito", it) }
            }
            array.put(obj)
        }
        return array
    }

    private fun expensesToJson(list: List<Expense>): JSONArray {
        val array = JSONArray()
        for (e in list) {
            val obj = JSONObject().apply {
                put("id", e.id)
                put("amountCents", e.amountCents)
                put("currency", e.currency)
                put("category", e.category.name)
                e.customCategoryName?.let { put("customCategoryName", it) }
                put("dateEpochDay", e.dateEpochDay)
                e.merchant?.let { put("merchant", it) }
                put("paymentMethod", e.paymentMethod.name)
                e.notes?.let { put("notes", it) }
                e.photoUri?.let { put("photoUri", it) }
                put("type", e.type.name)
                put("createdAt", e.createdAt)
            }
            array.put(obj)
        }
        return array
    }

    private fun incomesToJson(list: List<Income>): JSONArray {
        val array = JSONArray()
        for (i in list) {
            val obj = JSONObject().apply {
                put("id", i.id)
                put("amountCents", i.amountCents)
                put("currency", i.currency)
                put("category", i.category.name)
                i.customCategoryName?.let { put("customCategoryName", it) }
                put("dateEpochDay", i.dateEpochDay)
                i.source?.let { put("source", it) }
                i.notes?.let { put("notes", it) }
                i.salaryId?.let { put("salaryId", it) }
                put("createdAt", i.createdAt)
            }
            array.put(obj)
        }
        return array
    }

    private fun salariesToJson(list: List<Salary>): JSONArray {
        val array = JSONArray()
        for (s in list) {
            val obj = JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                s.origin?.let { put("origin", it) }
                put("amountCents", s.amountCents)
                put("frequency", s.frequency.name)
                s.payDay?.let { put("payDay", it) }
                put("active", s.active)
                s.startDateEpochDay?.let { put("startDateEpochDay", it) }
                s.notes?.let { put("notes", it) }
                s.lastRemindedDueEpochDay?.let { put("lastRemindedDueEpochDay", it) }
                put("createdAt", s.createdAt)
            }
            array.put(obj)
        }
        return array
    }

    private fun goalsToJson(list: List<Goal>): JSONArray {
        val array = JSONArray()
        for (g in list) {
            val obj = JSONObject().apply {
                put("id", g.id)
                put("title", g.title)
                g.description?.let { put("description", it) }
                put("targetAmountCents", g.targetAmountCents)
                put("currentAmountCents", g.currentAmountCents)
                put("priority", g.priority.name)
                g.targetDateEpochDay?.let { put("targetDateEpochDay", it) }
                g.categoryId?.let { put("categoryId", it) }
                put("createdAt", g.createdAt)
                put("status", g.status.name)
            }
            array.put(obj)
        }
        return array
    }

    private fun debtsToJson(list: List<Debt>): JSONArray {
        val array = JSONArray()
        for (d in list) {
            val obj = JSONObject().apply {
                put("id", d.id)
                put("creditorName", d.creditorName)
                put("description", d.description)
                put("type", d.type.name)
                put("amountCents", d.amountCents)
                put("interestRatePercent", d.interestRatePercent.toDouble())
                put("minimumPaymentCents", d.minimumPaymentCents)
                d.dueDateEpochDay?.let { put("dueDateEpochDay", it) }
                put("strategy", d.strategy.name)
                put("status", d.status.name)
                put("createdAt", d.createdAt)
            }
            array.put(obj)
        }
        return array
    }

    private fun goalMovementsToJson(list: List<GoalMovement>): JSONArray {
        val array = JSONArray()
        for (m in list) {
            val obj = JSONObject().apply {
                put("id", m.id)
                put("goalId", m.goalId)
                put("amountCents", m.amountCents)
                m.description?.let { put("description", it) }
                put("timestamp", m.timestamp)
            }
            array.put(obj)
        }
        return array
    }

    // --- Deserialización JSON ---

    private fun parseDocuments(array: JSONArray?, attachmentsDir: File): List<Document> {
        if (array == null) return emptyList()
        val list = mutableListOf<Document>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val rawFileUri = obj.optString("fileUri").takeIf { it.isNotBlank() && it != "null" }
            val rawAttachmentUris = obj.optJSONArray("attachmentUris")?.let { attachmentArray ->
                (0 until attachmentArray.length()).mapNotNull { index ->
                    attachmentArray.optString(index).takeIf { it.isNotBlank() && it != "null" }
                }
            }?.takeIf { it.isNotEmpty() } ?: listOfNotNull(rawFileUri)
            val resolvedAttachmentUris = rawAttachmentUris.mapNotNull { resolveRestoredUri(it, attachmentsDir) }
            val resolvedUri = resolvedAttachmentUris.firstOrNull()

            list.add(
                Document(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    ownerName = obj.optString("ownerName", "Yo"),
                    category = obj.optString("category", "Otros"),
                    name = obj.optString("name", "Documento"),
                    documentType = runCatching { DocumentType.valueOf(obj.optString("documentType")) }.getOrDefault(DocumentType.OTRO),
                    issueDateEpochDay = if (obj.has("issueDateEpochDay") && !obj.isNull("issueDateEpochDay")) obj.getLong("issueDateEpochDay") else null,
                    expiryDateEpochDay = if (obj.has("expiryDateEpochDay") && !obj.isNull("expiryDateEpochDay")) obj.getLong("expiryDateEpochDay") else null,
                    reminderLeadDays = obj.optInt("reminderLeadDays", 60),
                    fileUri = resolvedUri,
                    attachmentUris = resolvedAttachmentUris,
                    notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                    lastNotifiedHito = if (obj.has("lastNotifiedHito") && !obj.isNull("lastNotifiedHito")) obj.getInt("lastNotifiedHito") else null
                )
            )
        }
        return list
    }

    private fun parseExpenses(array: JSONArray?, attachmentsDir: File): List<Expense> {
        if (array == null) return emptyList()
        val list = mutableListOf<Expense>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(parseSingleExpense(obj, attachmentsDir))
        }
        return list
    }

    private fun parseLegacyExpensesAndIncomes(
        array: JSONArray?,
        attachmentsDir: File
    ): Pair<List<Expense>, List<Income>> {
        if (array == null) return emptyList<Expense>() to emptyList()
        val expenses = mutableListOf<Expense>()
        val incomes = mutableListOf<Income>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val txType = runCatching { TransactionType.valueOf(obj.optString("type")) }
                .getOrDefault(TransactionType.GASTO)
            if (txType == TransactionType.INGRESO) {
                val rawCategory = obj.optString("category").takeIf { it.isNotBlank() && it != "null" }
                val rawCustomName = if (obj.has("customCategoryName") && !obj.isNull("customCategoryName")) {
                    obj.getString("customCategoryName").takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val formattedOldCategory = rawCustomName ?: rawCategory?.let { cat ->
                    cat.substring(0, 1).uppercase(Locale.ROOT) + cat.substring(1).lowercase(Locale.ROOT)
                }
                incomes.add(
                    Income(
                        id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                        amountCents = obj.optLong("amountCents", 0L),
                        currency = obj.optString("currency").takeIf { it.isNotBlank() && it != "null" } ?: "MXN",
                        category = IncomeCategory.OTROS,
                        customCategoryName = formattedOldCategory,
                        dateEpochDay = obj.optLong("dateEpochDay", 0L),
                        source = if (obj.has("merchant") && !obj.isNull("merchant")) obj.getString("merchant") else null,
                        notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                        salaryId = null,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            } else {
                expenses.add(parseSingleExpense(obj, attachmentsDir))
            }
        }
        return expenses to incomes
    }

    private fun parseSingleExpense(obj: JSONObject, attachmentsDir: File): Expense {
        val rawPhotoUri = obj.optString("photoUri").takeIf { it.isNotBlank() && it != "null" }
        val resolvedUri = resolveRestoredUri(rawPhotoUri, attachmentsDir)
        return Expense(
            id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
            amountCents = obj.optLong("amountCents", 0L),
            currency = obj.optString("currency").takeIf { it.isNotBlank() && it != "null" } ?: "MXN",
            category = runCatching { ExpenseCategory.valueOf(obj.optString("category")) }.getOrDefault(ExpenseCategory.OTROS),
            customCategoryName = if (obj.has("customCategoryName") && !obj.isNull("customCategoryName")) obj.getString("customCategoryName") else null,
            dateEpochDay = obj.optLong("dateEpochDay", 0L),
            merchant = if (obj.has("merchant") && !obj.isNull("merchant")) obj.getString("merchant") else null,
            paymentMethod = runCatching { PaymentMethod.valueOf(obj.optString("paymentMethod")) }.getOrDefault(PaymentMethod.EFECTIVO),
            notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
            photoUri = resolvedUri,
            type = runCatching { TransactionType.valueOf(obj.optString("type")) }.getOrDefault(TransactionType.GASTO),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun parseIncomes(array: JSONArray?): List<Income> {
        if (array == null) return emptyList()
        val list = mutableListOf<Income>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Income(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    amountCents = obj.optLong("amountCents", 0L),
                    currency = obj.optString("currency").takeIf { it.isNotBlank() && it != "null" } ?: "MXN",
                    category = runCatching { IncomeCategory.valueOf(obj.optString("category")) }.getOrDefault(IncomeCategory.OTROS),
                    customCategoryName = if (obj.has("customCategoryName") && !obj.isNull("customCategoryName")) obj.getString("customCategoryName") else null,
                    dateEpochDay = obj.optLong("dateEpochDay", 0L),
                    source = if (obj.has("source") && !obj.isNull("source")) obj.getString("source") else null,
                    notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                    salaryId = if (obj.has("salaryId") && !obj.isNull("salaryId")) obj.getString("salaryId") else null,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return list
    }

    private fun parseSalaries(array: JSONArray?): List<Salary> {
        if (array == null) return emptyList()
        val list = mutableListOf<Salary>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Salary(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    name = if (obj.has("name") && !obj.isNull("name")) obj.getString("name") else "",
                    origin = if (obj.has("origin") && !obj.isNull("origin")) obj.getString("origin") else null,
                    amountCents = obj.optLong("amountCents", 0L),
                    frequency = runCatching { SalaryFrequency.valueOf(obj.optString("frequency")) }.getOrDefault(SalaryFrequency.MONTHLY),
                    payDay = if (obj.has("payDay") && !obj.isNull("payDay")) obj.getInt("payDay") else null,
                    active = obj.optBoolean("active", true),
                    startDateEpochDay = if (obj.has("startDateEpochDay") && !obj.isNull("startDateEpochDay")) obj.getLong("startDateEpochDay") else null,
                    notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                    lastRemindedDueEpochDay = if (obj.has("lastRemindedDueEpochDay") && !obj.isNull("lastRemindedDueEpochDay")) obj.getLong("lastRemindedDueEpochDay") else null,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return list
    }

    private fun parseLegacySalarySources(array: JSONArray?): List<Salary> {
        if (array == null) return emptyList()
        val list = mutableListOf<Salary>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Salary(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    name = if (obj.has("name") && !obj.isNull("name")) obj.getString("name") else "",
                    amountCents = obj.optLong("amountCents", 0L),
                    frequency = runCatching { SalaryFrequency.valueOf(obj.optString("frequency")) }.getOrDefault(SalaryFrequency.MONTHLY),
                    payDay = null
                )
            )
        }
        return list
    }

    private fun parseGoals(array: JSONArray?): List<Goal> {
        if (array == null) return emptyList()
        val list = mutableListOf<Goal>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Goal(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    title = obj.optString("title", "Meta"),
                    description = if (obj.has("description") && !obj.isNull("description")) obj.getString("description") else null,
                    targetAmountCents = obj.optLong("targetAmountCents", 0L),
                    currentAmountCents = obj.optLong("currentAmountCents", 0L),
                    priority = runCatching { GoalPriority.valueOf(obj.optString("priority")) }.getOrDefault(GoalPriority.MEDIA),
                    targetDateEpochDay = if (obj.has("targetDateEpochDay") && !obj.isNull("targetDateEpochDay")) obj.getLong("targetDateEpochDay") else null,
                    categoryId = if (obj.has("categoryId") && !obj.isNull("categoryId")) obj.getString("categoryId") else null,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    status = runCatching { GoalStatus.valueOf(obj.optString("status")) }.getOrDefault(GoalStatus.PENDIENTE)
                )
            )
        }
        return list
    }

    private fun parseDebts(array: JSONArray?): List<Debt> {
        if (array == null) return emptyList()
        val list = mutableListOf<Debt>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Debt(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    creditorName = obj.optString("creditorName", ""),
                    description = obj.optString("description", ""),
                    type = runCatching { DebtType.valueOf(obj.optString("type")) }.getOrDefault(DebtType.OTRA),
                    amountCents = obj.optLong("amountCents", 0L),
                    interestRatePercent = obj.optDouble("interestRatePercent", 0.0).toFloat(),
                    minimumPaymentCents = obj.optLong("minimumPaymentCents", 0L),
                    dueDateEpochDay = if (obj.has("dueDateEpochDay") && !obj.isNull("dueDateEpochDay")) obj.getLong("dueDateEpochDay") else null,
                    strategy = runCatching { DebtStrategy.valueOf(obj.optString("strategy")) }.getOrDefault(DebtStrategy.SNOWBALL),
                    status = runCatching { DebtStatus.valueOf(obj.optString("status")) }.getOrDefault(DebtStatus.ACTIVA),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return list
    }

    private fun parseGoalMovements(array: JSONArray?): List<GoalMovement> {
        if (array == null) return emptyList()
        val list = mutableListOf<GoalMovement>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                GoalMovement(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    goalId = obj.optString("goalId", ""),
                    amountCents = obj.optLong("amountCents", 0L),
                    description = if (obj.has("description") && !obj.isNull("description")) obj.getString("description") else null,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
            )
        }
        return list
    }
}
