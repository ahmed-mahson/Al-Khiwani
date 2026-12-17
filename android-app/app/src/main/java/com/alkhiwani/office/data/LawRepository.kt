package com.alkhiwani.office.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class LawRepository(private val client: SupabaseClient, context: Context? = null) {

    private val uid: String? get() = client.session?.userId

    /** Persists the last portal per user so the app opens instantly on the next launch. */
    private val cachePrefs =
        context?.applicationContext?.getSharedPreferences("alkhiwani_portal_cache", Context.MODE_PRIVATE)

    /** Last successfully loaded portal, used to paint the UI instantly on the next launch. */
    @Volatile
    var cachedPortal: PortalData? = null
        private set

    /** Raw profile JSON from the most recent load, kept for the disk cache. */
    private var lastProfileJson: String? = null

    init {
        // Bump when the stored shape or the office data changes, so stale
        // cached records are never shown after an upgrade.
        if (cachePrefs != null) {
            if (cachePrefs.getInt("cache_version", 0) != PORTAL_CACHE_VERSION) {
                cachePrefs.edit().clear().putInt("cache_version", PORTAL_CACHE_VERSION).apply()
            }
        }
        cachedPortal = readCachedPortal()
    }

    private companion object {
        const val PORTAL_CACHE_VERSION = 2
    }

    suspend fun loadPortal(prefetchedProfile: Profile? = null): PortalData = coroutineScope {
        val connected = AtomicBoolean(true)

        suspend fun <T> safe(block: suspend () -> T, fallback: T): T = try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            connected.set(false)
            fallback
        }

        val profile = prefetchedProfile ?: safe({ loadProfile() }, null)
        // Assistants and lawyers see the same office data as the admin (RLS: is_staff()).
        val isStaffAccount = profile?.role in listOf("admin", "lawyer", "assistant")

        // Fetch every table in parallel; only the mapping step depends on the client names.
        val clientsDeferred = async {
            safe(
                {
                    if (isStaffAccount) {
                        client.select("profiles", "select=*&role=eq.client&order=created_at.desc&limit=500")
                    } else {
                        JSONArray()
                    }
                },
                JSONArray()
            )
        }
        val casesDeferred = async {
            safe({ client.select("cases", "select=*&order=created_at.desc&limit=300") }, JSONArray())
        }
        val hearingsDeferred = async {
            safe({ client.select("hearings", "select=*,cases(title)&order=scheduled_at.asc&limit=300") }, JSONArray())
        }
        val documentsDeferred = async {
            safe(
                { client.select("documents", "select=*&is_archived=eq.false&order=created_at.desc&limit=300") },
                JSONArray()
            )
        }
        val invoicesDeferred = async {
            safe({ client.select("invoices", "select=*&order=created_at.desc&limit=300") }, JSONArray())
        }
        val consultationsDeferred = async {
            safe({ client.select("consultations", "select=*&order=created_at.desc&limit=200") }, JSONArray())
        }
        val notificationsDeferred = async {
            safe({ client.select("notifications", "select=*&order=created_at.desc&limit=50") }, JSONArray())
        }

        val clientsJson = clientsDeferred.await()
        val casesJson = casesDeferred.await()
        val hearingsJson = hearingsDeferred.await()
        val documentsJson = documentsDeferred.await()
        val invoicesJson = invoicesDeferred.await()
        val consultationsJson = consultationsDeferred.await()
        val notificationsJson = notificationsDeferred.await()

        val clients = clientsJson.mapObjects(::parseProfile)
        val nameById = HashMap<String, String>()
        clients.forEach { nameById[it.id] = it.fullName.ifBlank { it.username.orEmpty() } }
        profile?.let { nameById[it.id] = it.fullName.ifBlank { it.username.orEmpty() } }

        val result = PortalData(
            profile = profile,
            cases = casesJson.mapObjects { parseCase(it, nameById) },
            hearings = hearingsJson.mapObjects(::parseHearing),
            documents = documentsJson.mapObjects { parseDocument(it, nameById) },
            invoices = invoicesJson.mapObjects { parseInvoice(it, nameById) },
            consultations = consultationsJson.mapObjects { parseConsultation(it, nameById) },
            clients = clients,
            notifications = notificationsJson.mapObjects(::parseNotification),
            connected = connected.get()
        )
        if (result.profile != null) {
            cachedPortal = result
            saveCachedPortal(clientsJson, casesJson, hearingsJson, documentsJson, invoicesJson, consultationsJson, notificationsJson)
        }
        result
    }

    /** Stores the signed-in profile on its own so the next offline launch keeps the identity. */
    fun cacheProfile(profile: Profile) {
        val prefs = cachePrefs ?: return
        val userId = uid ?: return
        prefs.edit().putString("u_${userId}_profile", profileToJson(profile).toString()).apply()
    }

    private fun saveCachedPortal(
        clientsJson: JSONArray,
        casesJson: JSONArray,
        hearingsJson: JSONArray,
        documentsJson: JSONArray,
        invoicesJson: JSONArray,
        consultationsJson: JSONArray,
        notificationsJson: JSONArray
    ) {
        val prefs = cachePrefs ?: return
        val userId = uid ?: return
        // Serialize the profile when the raw JSON was not fetched in this run
        // (e.g. it was reused from AccountGate), so the cache is never skipped.
        val profileJson = lastProfileJson
            ?: cachedPortal?.profile?.let { profileToJson(it).toString() }
            ?: return
        prefs.edit()
            .putString("u_${userId}_profile", profileJson)
            .putString("u_${userId}_clients", clientsJson.toString())
            .putString("u_${userId}_cases", casesJson.toString())
            .putString("u_${userId}_hearings", hearingsJson.toString())
            .putString("u_${userId}_documents", documentsJson.toString())
            .putString("u_${userId}_invoices", invoicesJson.toString())
            .putString("u_${userId}_consultations", consultationsJson.toString())
            .putString("u_${userId}_notifications", notificationsJson.toString())
            .apply()
    }

    private fun readCachedPortal(): PortalData? {
        val prefs = cachePrefs ?: return null
        val userId = uid ?: return null
        val profileJson = prefs.getString("u_${userId}_profile", null) ?: return null
        return runCatching {
            val profile = parseProfile(JSONObject(profileJson))
            val clients = JSONArray(prefs.getString("u_${userId}_clients", "[]")).mapObjects(::parseProfile)
            val names = HashMap<String, String>()
            clients.forEach { names[it.id] = it.fullName.ifBlank { it.username.orEmpty() } }
            names[profile.id] = profile.fullName.ifBlank { profile.username.orEmpty() }
            PortalData(
                profile = profile,
                cases = JSONArray(prefs.getString("u_${userId}_cases", "[]")).mapObjects { parseCase(it, names) },
                hearings = JSONArray(prefs.getString("u_${userId}_hearings", "[]")).mapObjects(::parseHearing),
                documents = JSONArray(prefs.getString("u_${userId}_documents", "[]")).mapObjects { parseDocument(it, names) },
                invoices = JSONArray(prefs.getString("u_${userId}_invoices", "[]")).mapObjects { parseInvoice(it, names) },
                consultations = JSONArray(prefs.getString("u_${userId}_consultations", "[]")).mapObjects { parseConsultation(it, names) },
                clients = clients,
                notifications = JSONArray(prefs.getString("u_${userId}_notifications", "[]")).mapObjects(::parseNotification),
                connected = true
            )
        }.getOrNull()
    }

    /** Loads only the signed-in user's profile (used to check approval status). */
    suspend fun loadProfile(): Profile? {
        val userId = client.session?.userId ?: return null
        val json = client.select("profiles", "select=*&id=eq.$userId&limit=1").optJSONObject(0)
            ?: return null
        lastProfileJson = json.toString()
        return parseProfile(json)
    }

    suspend fun requestConsultation(
        mode: String,
        subject: String,
        details: String,
        attachment: PickedFile? = null
    ): Boolean {
        val userId = uid ?: return false
        var path: String? = null
        if (attachment != null) {
            val storagePath = "$userId/${UUID.randomUUID()}_${sanitizeFileName(attachment.name)}"
            client.uploadObject(storagePath, attachment.bytes, attachment.mimeType.ifBlank { "application/octet-stream" })
            path = storagePath
        }
        client.rpc(
            "request_consultation",
            JSONObject()
                .put("p_mode", mode)
                .put("p_subject", subject.trim().ifBlank { "استشارة" })
                .put("p_details", details.trim())
                .put("p_attachment_path", path ?: JSONObject.NULL)
                .put("p_attachment_name", attachment?.name ?: JSONObject.NULL)
                .put("p_attachment_mime", attachment?.mimeType ?: JSONObject.NULL)
                .put("p_attachment_size", attachment?.size ?: 0L)
        )
        return true
    }

    /** Admin only: reply to a consultation and notify the client. */
    suspend fun replyConsultation(id: String, reply: String) {
        client.rpc(
            "reply_consultation",
            JSONObject()
                .put("p_consultation_id", id)
                .put("p_reply", reply.trim())
        )
    }

    /** Marks the signed-in user's notifications of these kinds as read. */
    suspend fun markNotificationsRead(kinds: List<String>) {
        val userId = uid ?: return
        val kindFilter = if (kinds.isEmpty()) "" else "&kind=in.(${kinds.joinToString(",")})"
        client.update(
            "notifications",
            "user_id=eq.$userId&is_read=eq.false$kindFilter",
            JSONObject().put("is_read", true)
        )
    }

    /** Admin only: permanently delete a consultation and its stored attachment. */
    suspend fun deleteConsultation(consultationId: String, attachmentPath: String?) {
        client.deleteRow("consultations", "id=eq.$consultationId")
        if (!attachmentPath.isNullOrBlank()) runCatching { client.deleteObject(attachmentPath) }
    }

    suspend fun updateConsultationStatus(id: String, status: String) {
        client.update(
            "consultations",
            "id=eq.$id",
            JSONObject().put("status", status)
        )
    }

    suspend fun createCase(
        caseNumber: String,
        title: String,
        court: String,
        status: String,
        clientId: String,
        caseType: String,
        description: String,
        judge: String,
        progress: Int,
        plaintiff: String = "",
        defendant: String = ""
    ): Boolean {
        val userId = uid ?: return false
        if (clientId.isBlank()) throw IllegalStateException("CLIENT_REQUIRED")
        val payload = JSONObject()
            .put("case_number", caseNumber.trim())
            .put("title", title.trim())
            .put("court", court.trim().ifBlank { JSONObject.NULL })
            .put("judge", judge.trim().ifBlank { JSONObject.NULL })
            .put("description", description.trim().ifBlank { JSONObject.NULL })
            .put("status", status)
            .put("case_type", caseType)
            .put("progress", progress.coerceIn(0, 100))
            .put("client_id", clientId)
            .put("lead_lawyer_id", userId)
            .put("created_by", userId)
            .put("plaintiff", plaintiff.trim().ifBlank { JSONObject.NULL })
            .put("defendant", defendant.trim().ifBlank { JSONObject.NULL })
        client.insert("cases", payload)
        return true
    }

    suspend fun createHearing(
        caseId: String,
        scheduledAt: String,
        courtroom: String,
        purpose: String,
        judge: String,
        outcome: String
    ): Boolean {
        val payload = JSONObject()
            .put("case_id", caseId)
            .put("scheduled_at", scheduledAt)
            .put("courtroom", courtroom.trim().ifBlank { JSONObject.NULL })
            .put("judge", judge.trim().ifBlank { JSONObject.NULL })
            .put("purpose", purpose.trim().ifBlank { JSONObject.NULL })
            .put("outcome", outcome.trim().ifBlank { JSONObject.NULL })
            .put("status", "scheduled")
        client.insert("hearings", payload)
        runCatching {
            client.update("cases", "id=eq.$caseId", JSONObject().put("next_hearing_at", scheduledAt))
        }
        return true
    }

    suspend fun updateHearingOutcome(hearingId: String, outcome: String, nextSteps: String, status: String) {
        client.update(
            "hearings",
            "id=eq.$hearingId",
            JSONObject()
                .put("outcome", outcome.trim().ifBlank { JSONObject.NULL })
                .put("next_steps", nextSteps.trim().ifBlank { JSONObject.NULL })
                .put("status", status)
        )
    }

    /** Admin only: edit every field of a hearing. */
    suspend fun updateHearing(
        hearingId: String,
        scheduledAt: String,
        courtroom: String,
        purpose: String,
        judge: String,
        status: String,
        outcome: String,
        nextSteps: String
    ) {
        client.update(
            "hearings",
            "id=eq.$hearingId",
            JSONObject()
                .put("scheduled_at", scheduledAt)
                .put("courtroom", courtroom.trim().ifBlank { JSONObject.NULL })
                .put("purpose", purpose.trim().ifBlank { JSONObject.NULL })
                .put("judge", judge.trim().ifBlank { JSONObject.NULL })
                .put("status", status)
                .put("outcome", outcome.trim().ifBlank { JSONObject.NULL })
                .put("next_steps", nextSteps.trim().ifBlank { JSONObject.NULL })
        )
    }

    suspend fun createDocument(
        title: String,
        category: String,
        caseId: String?,
        targetClientId: String?,
        direction: String,
        file: PickedFile?,
        onProgress: ((Float) -> Unit)? = null
    ): Boolean {
        val userId = uid ?: return false
        val owner = targetClientId?.takeIf { it.isNotBlank() } ?: userId
        val payload = JSONObject()
            .put("owner_id", owner)
            .put("client_id", owner)
            .put("title", title.trim())
            .put("category", category)
            .put("direction", direction)
            .put("created_by", userId)
            .put("uploaded_by", userId)
        if (!caseId.isNullOrBlank()) payload.put("case_id", caseId) else payload.put("case_id", JSONObject.NULL)

        if (file != null) {
            val path = "${owner}/${UUID.randomUUID()}_${sanitizeFileName(file.name)}"
            client.uploadObject(path, file.bytes, file.mimeType.ifBlank { "application/octet-stream" }, onProgress)
            payload.put("storage_path", path)
            payload.put("file_name", file.name)
            payload.put("mime_type", file.mimeType.ifBlank { "application/octet-stream" })
            payload.put("size_bytes", file.size)
        } else {
            payload.put("mime_type", JSONObject.NULL)
        }
        client.insert("documents", payload)
        return true
    }

    suspend fun createInvoice(
        invoiceNumber: String,
        clientId: String,
        totalAmount: Double,
        paidAmount: Double,
        status: String,
        attachment: PickedFile?,
        caseId: String? = null
    ): Boolean {
        if (clientId.isBlank()) throw IllegalStateException("CLIENT_REQUIRED")
        val payload = JSONObject()
            .put("invoice_number", invoiceNumber.trim())
            .put("client_id", clientId)
            .put("total_amount", totalAmount)
            .put("paid_amount", paidAmount)
            .put("status", status)
            .put("case_id", caseId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
        if (attachment != null) {
            val path = "$clientId/${UUID.randomUUID()}_${sanitizeFileName(attachment.name)}"
            client.uploadObject(path, attachment.bytes, attachment.mimeType.ifBlank { "application/octet-stream" })
            payload.put("attachment_path", path)
            payload.put("attachment_name", attachment.name)
            payload.put("attachment_mime", attachment.mimeType.ifBlank { "application/octet-stream" })
            payload.put("attachment_size", attachment.size)
        }
        client.insert("invoices", payload)
        return true
    }

    /** Admin only: edit an existing invoice and optionally replace its attachment. */
    suspend fun updateInvoice(
        invoiceId: String,
        invoiceNumber: String,
        clientId: String,
        totalAmount: Double,
        paidAmount: Double,
        status: String,
        attachment: PickedFile? = null
    ): Boolean {
        if (invoiceId.isBlank()) throw IllegalStateException("INVOICE_NOT_FOUND")
        val payload = JSONObject()
            .put("invoice_number", invoiceNumber.trim())
            .put("total_amount", totalAmount)
            .put("paid_amount", paidAmount)
            .put("status", status)
        if (attachment != null) {
            val owner = clientId.ifBlank { uid.orEmpty() }
            val path = "$owner/${UUID.randomUUID()}_${sanitizeFileName(attachment.name)}"
            client.uploadObject(path, attachment.bytes, attachment.mimeType.ifBlank { "application/octet-stream" })
            payload.put("attachment_path", path)
            payload.put("attachment_name", attachment.name)
            payload.put("attachment_mime", attachment.mimeType.ifBlank { "application/octet-stream" })
            payload.put("attachment_size", attachment.size)
        }
        client.update("invoices", "id=eq.$invoiceId", payload)
        return true
    }

    suspend fun recordPayment(
        invoiceId: String,
        amount: Double,
        method: String,
        reference: String
    ): PaymentResult {
        val text = client.rpc(
            "record_payment",
            JSONObject()
                .put("p_invoice_id", invoiceId)
                .put("p_amount", amount)
                .put("p_method", method)
                .put("p_reference", reference)
        )
        val json = JSONObject(text.ifBlank { "{}" })
        return PaymentResult(
            paid = json.optDouble("paid", 0.0),
            remaining = json.optDouble("remaining", 0.0),
            status = json.optString("status", "partial"),
            clientId = json.optString("client_id").ifBlank { null },
            clientPhone = json.optString("client_phone").ifBlank { null }
        )
    }

    suspend fun loadArchivedDocuments(names: Map<String, String> = emptyMap()): List<DocumentRecord> =
        client.select("documents", "select=*&is_archived=eq.true&order=created_at.desc&limit=300")
            .mapObjects { parseDocument(it, names) }

    suspend fun archiveDocument(documentId: String, reason: String) {
        client.rpc(
            "archive_document",
            JSONObject()
                .put("p_document_id", documentId)
                .put("p_reason", reason)
        )
    }

    suspend fun archiveCase(caseId: String, reason: String) {
        client.rpc(
            "archive_case",
            JSONObject()
                .put("p_case_id", caseId)
                .put("p_reason", reason)
        )
    }

    suspend fun listArchive(): List<ArchiveRecord> =
        client.select("archive_records", "select=*&order=archived_at.desc&limit=200")
            .mapObjects(::parseArchive)

    suspend fun restoreArchive(archiveId: String) {
        client.rpc("restore_archive", JSONObject().put("p_archive_id", archiveId))
    }

    /** Admin only: all accounts, newest first. */
    suspend fun listUsers(): List<Profile> =
        client.select("profiles", "select=*&order=created_at.desc")
            .mapObjects(::parseProfile)

    /** Admin only: approve or reject an account. */
    suspend fun setUserStatus(userId: String, status: String) {
        client.rpc(
            "admin_set_status",
            JSONObject()
                .put("p_target", userId)
                .put("p_status", status)
        )
    }

    /** Admin only: delete an account that has no legal or financial records. */
    /** Admin only: create an approved assistant/lawyer account. Returns the new user id. */
    suspend fun adminCreateStaff(
        fullName: String,
        username: String,
        phone: String,
        password: String,
        role: String = "assistant"
    ): String {
        val text = client.rpc(
            "admin_create_staff",
            JSONObject()
                .put("p_full_name", fullName.trim())
                .put("p_username", username.trim())
                .put("p_phone", phone.trim())
                .put("p_password", password)
                .put("p_role", role)
        )
        return JSONObject(text.ifBlank { "{}" }).optString("user_id")
    }

    /** Admin only: grant or revoke the window permissions of a staff account. */
    suspend fun adminSetPermissions(userId: String, permissions: Map<String, Boolean>) {
        val payload = JSONObject()
        permissions.forEach { (key, value) -> payload.put(key, value) }
        client.rpc(
            "admin_set_permissions",
            JSONObject()
                .put("p_target", userId)
                .put("p_permissions", payload)
        )
    }

    suspend fun deleteUser(userId: String) {
        client.rpc(
            "admin_delete_user",
            JSONObject().put("p_target", userId)
        )
    }

    /** Admin only: create an already-approved client account. Returns the new user id. */
    suspend fun adminCreateClient(
        fullName: String,
        username: String,
        phone: String,
        password: String
    ): String {
        val text = client.rpc(
            "admin_create_client",
            JSONObject()
                .put("p_full_name", fullName.trim())
                .put("p_username", username.trim())
                .put("p_phone", phone.trim())
                .put("p_password", password)
        )
        return JSONObject(text.ifBlank { "{}" }).optString("user_id")
    }

    /** Admin only: edit a client profile. */
    suspend fun adminUpdateClient(
        userId: String,
        fullName: String,
        username: String,
        phone: String,
        clientCode: String,
        notes: String
    ) {
        client.rpc(
            "admin_update_client",
            JSONObject()
                .put("p_target", userId)
                .put("p_full_name", fullName.trim())
                .put("p_username", username.trim())
                .put("p_phone", phone.trim())
                .put("p_client_code", clientCode.trim())
                .put("p_notes", notes.trim())
        )
    }

    /** Admin only: delete a client that has no records. */
    suspend fun adminDeleteClient(userId: String) {
        client.rpc("admin_delete_client", JSONObject().put("p_target", userId))
    }

    suspend fun updateMyProfile(fullName: String, username: String, phone: String) {
        val payload = JSONObject()
        if (fullName.isNotBlank()) payload.put("p_full_name", fullName.trim())
        if (username.isNotBlank()) payload.put("p_username", username.trim())
        if (phone.isNotBlank()) payload.put("p_phone", phone.trim())
        client.rpc("update_my_profile", payload)
    }

    suspend fun updatePassword(newPassword: String) {
        client.updatePassword(newPassword)
    }

    suspend fun getSetting(key: String): JSONObject? =
        client.select("app_settings", "select=*&key=eq.$key&limit=1")
            .optJSONObject(0)
            ?.optJSONObject("value")

    suspend fun saveSetting(key: String, value: JSONObject) {
        client.upsert(
            "app_settings",
            JSONObject()
                .put("key", key)
                .put("value", value)
                .put("updated_by", uid ?: JSONObject.NULL)
        )
    }

    suspend fun signedUrl(path: String): String = client.createSignedUrl(path)

    suspend fun downloadFile(path: String): ByteArray = client.downloadObject(path)

    suspend fun deleteDocumentFile(path: String) {
        runCatching { client.deleteObject(path) }
    }

    /** Admin only: permanently delete a document (row + stored file). */
    suspend fun deleteDocument(documentId: String, storagePath: String?) {
        client.deleteRow("documents", "id=eq.$documentId")
        if (!storagePath.isNullOrBlank()) runCatching { client.deleteObject(storagePath) }
    }

    /** Admin only: permanently delete an invoice (its payments cascade). */
    suspend fun deleteInvoice(invoiceId: String) {
        client.deleteRow("invoices", "id=eq.$invoiceId")
    }

    /** Admin only: permanently delete a case (hearings cascade, files unlink). */
    suspend fun deleteCase(caseId: String) {
        client.deleteRow("cases", "id=eq.$caseId")
    }

    /** Admin only: permanently delete one hearing. */
    suspend fun deleteHearing(hearingId: String) {
        client.deleteRow("hearings", "id=eq.$hearingId")
    }

    suspend fun buildBackup(): String {
        val data = loadPortal()
        val root = JSONObject()
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(java.util.Date())
        root.put("exported_at", stamp)
        root.put("office", "مكتب المحامي.محمد الخيواني وشركاؤه")
        root.put("profile", data.profile?.let(::profileJson) ?: JSONObject.NULL)
        root.put("clients", JSONArray(data.clients.map(::profileJson)))
        root.put("cases", JSONArray(data.cases.map(::caseJson)))
        root.put("hearings", JSONArray(data.hearings.map(::hearingJson)))
        root.put("documents", JSONArray(data.documents.map(::documentJson)))
        root.put("invoices", JSONArray(data.invoices.map(::invoiceJson)))
        root.put("consultations", JSONArray(data.consultations.map(::consultationJson)))
        return root.toString(2)
    }

    /**
     * Storage object keys must be ASCII-safe: Supabase rejects Arabic and
     * other non-ASCII characters with InvalidKey. The original name is kept
     * in the database columns (file_name) and used for Google Drive.
     */
    private fun sanitizeFileName(name: String): String {
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").lowercase()
        val asciiBase = base.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_').take(60).ifBlank { "file" }
        val asciiExtension = extension.replace(Regex("[^A-Za-z0-9]"), "").take(8)
        return if (asciiExtension.isBlank()) asciiBase else "$asciiBase.$asciiExtension"
    }

    private fun profileToJson(profile: Profile): JSONObject = JSONObject()
        .put("id", profile.id)
        .put("full_name", profile.fullName)
        .put("username", profile.username)
        .put("phone", profile.phone)
        .put("email", profile.email)
        .put("role", profile.role)
        .put("status", profile.status)
        .put("national_id", profile.nationalId)
        .put("address", profile.address)
        .put("client_code", profile.clientCode)
        .put("notes", profile.notes)
        .put("created_at", profile.createdAt)
        .put("permissions", JSONObject(profile.permissions))

    private fun parseProfile(json: JSONObject) = Profile(
        id = json.optString("id"),
        fullName = json.optString("full_name"),
        username = json.optString("username").ifBlank { null },
        phone = json.optString("phone").ifBlank { null },
        email = json.optString("email").ifBlank { null },
        role = json.optString("role", "client"),
        status = json.optString("status", "approved"),
        nationalId = json.optString("national_id").ifBlank { null },
        address = json.optString("address").ifBlank { null },
        clientCode = json.optString("client_code").ifBlank { null },
        notes = json.optString("notes").ifBlank { null },
        createdAt = json.optString("created_at").ifBlank { null },
        permissions = json.optJSONObject("permissions")?.let { obj ->
            obj.keys().asSequence().associateWith { obj.optBoolean(it, false) }
        } ?: emptyMap()
    )

    private fun parseCase(json: JSONObject, names: Map<String, String>) = CaseRecord(
        id = json.optString("id"),
        caseNumber = json.optString("case_number"),
        title = json.optString("title"),
        description = json.optString("description").ifBlank { null },
        status = json.optString("status", "active"),
        court = json.optString("court").ifBlank { null },
        judge = json.optString("judge").ifBlank { null },
        caseType = json.optString("case_type", "other"),
        clientId = json.optString("client_id"),
        clientName = names[json.optString("client_id")],
        progress = json.optInt("progress", 0),
        nextHearingAt = json.optString("next_hearing_at").ifBlank { null },
        openedAt = json.optString("opened_at").ifBlank { null },
        plaintiff = json.optString("plaintiff").ifBlank { null },
        defendant = json.optString("defendant").ifBlank { null }
    )

    private fun parseHearing(json: JSONObject) = HearingRecord(
        id = json.optString("id"),
        caseId = json.optString("case_id").ifBlank { null },
        caseTitle = json.optJSONObject("cases")?.optString("title")?.ifBlank { null },
        scheduledAt = json.optString("scheduled_at"),
        courtroom = json.optString("courtroom").ifBlank { null },
        purpose = json.optString("purpose").ifBlank { null },
        status = json.optString("status", "scheduled"),
        judge = json.optString("judge").ifBlank { null },
        outcome = json.optString("outcome").ifBlank { null },
        nextSteps = json.optString("next_steps").ifBlank { null }
    )

    private fun parseDocument(json: JSONObject, names: Map<String, String>) = DocumentRecord(
        id = json.optString("id"),
        title = json.optString("title"),
        category = json.optString("category", "other"),
        mimeType = json.optString("mime_type").ifBlank { null },
        sizeBytes = json.optLong("size_bytes", 0L),
        isArchived = json.optBoolean("is_archived", false),
        createdAt = json.optString("created_at"),
        storagePath = json.optString("storage_path").ifBlank { null },
        fileName = json.optString("file_name").ifBlank { null },
        caseId = json.optString("case_id").ifBlank { null },
        clientId = json.optString("client_id").ifBlank { null },
        clientName = names[json.optString("client_id")],
        direction = json.optString("direction", "to_client"),
        uploadedBy = json.optString("uploaded_by").ifBlank { null }
    )

    private fun parseInvoice(json: JSONObject, names: Map<String, String>) = InvoiceRecord(
        id = json.optString("id"),
        invoiceNumber = json.optString("invoice_number"),
        clientId = json.optString("client_id"),
        clientName = names[json.optString("client_id")],
        total = json.optDouble("total_amount", 0.0),
        paid = json.optDouble("paid_amount", 0.0),
        status = json.optString("status", "unpaid"),
        attachmentPath = json.optString("attachment_path").ifBlank { null },
        attachmentName = json.optString("attachment_name").ifBlank { null },
        attachmentMime = json.optString("attachment_mime").ifBlank { null },
        issueDate = json.optString("issue_date").ifBlank { null },
        caseId = json.optString("case_id").ifBlank { null }
    )

    private fun parseConsultation(json: JSONObject, names: Map<String, String>) = ConsultationRecord(
        id = json.optString("id"),
        clientId = json.optString("client_id"),
        clientName = names[json.optString("client_id")],
        mode = json.optString("mode", "in_person"),
        status = json.optString("status", "requested"),
        subject = json.optString("subject"),
        details = json.optString("details").ifBlank { null },
        scheduledAt = json.optString("scheduled_at").ifBlank { null },
        createdAt = json.optString("created_at").ifBlank { null },
        attachmentPath = json.optString("attachment_path").ifBlank { null },
        attachmentName = json.optString("attachment_name").ifBlank { null },
        attachmentMime = json.optString("attachment_mime").ifBlank { null },
        attachmentSize = json.optLong("attachment_size", 0L),
        reply = json.optString("reply").ifBlank { null },
        repliedAt = json.optString("replied_at").ifBlank { null }
    )

    private fun parseNotification(json: JSONObject) = NotificationRecord(
        id = json.optString("id"),
        title = json.optString("title"),
        body = json.optString("body").ifBlank { null },
        kind = json.optString("kind", "general"),
        isRead = json.optBoolean("is_read", false),
        createdAt = json.optString("created_at")
    )

    private fun parseArchive(json: JSONObject) = ArchiveRecord(
        id = json.optString("id"),
        entityType = json.optString("entity_type"),
        entityId = json.optString("entity_id"),
        reason = json.optString("reason").ifBlank { null },
        archivedAt = json.optString("archived_at"),
        restoredAt = json.optString("restored_at").ifBlank { null }
    )

    private fun profileJson(p: Profile) = JSONObject()
        .put("id", p.id)
        .put("full_name", p.fullName)
        .put("username", p.username ?: JSONObject.NULL)
        .put("phone", p.phone ?: JSONObject.NULL)
        .put("role", p.role)
        .put("status", p.status)

    private fun caseJson(c: CaseRecord) = JSONObject()
        .put("case_number", c.caseNumber)
        .put("title", c.title)
        .put("status", c.status)
        .put("court", c.court ?: JSONObject.NULL)
        .put("judge", c.judge ?: JSONObject.NULL)
        .put("case_type", c.caseType)
        .put("client_name", c.clientName ?: JSONObject.NULL)
        .put("progress", c.progress)

    private fun hearingJson(h: HearingRecord) = JSONObject()
        .put("case_title", h.caseTitle ?: JSONObject.NULL)
        .put("scheduled_at", h.scheduledAt)
        .put("courtroom", h.courtroom ?: JSONObject.NULL)
        .put("purpose", h.purpose ?: JSONObject.NULL)
        .put("status", h.status)
        .put("outcome", h.outcome ?: JSONObject.NULL)

    private fun documentJson(d: DocumentRecord) = JSONObject()
        .put("title", d.title)
        .put("category", d.category)
        .put("client_name", d.clientName ?: JSONObject.NULL)
        .put("direction", d.direction)
        .put("file_name", d.fileName ?: JSONObject.NULL)
        .put("storage_path", d.storagePath ?: JSONObject.NULL)

    private fun invoiceJson(i: InvoiceRecord) = JSONObject()
        .put("invoice_number", i.invoiceNumber)
        .put("client_name", i.clientName ?: JSONObject.NULL)
        .put("total", i.total)
        .put("paid", i.paid)
        .put("status", i.status)

    private fun consultationJson(c: ConsultationRecord) = JSONObject()
        .put("client_name", c.clientName ?: JSONObject.NULL)
        .put("mode", c.mode)
        .put("status", c.status)
        .put("subject", c.subject)
        .put("details", c.details ?: JSONObject.NULL)
        .put("attachment_name", c.attachmentName ?: JSONObject.NULL)
        .put("reply", c.reply ?: JSONObject.NULL)
        .put("replied_at", c.repliedAt ?: JSONObject.NULL)
}

private fun <T> JSONArray.mapObjects(parser: (JSONObject) -> T): List<T> {
    val result = ArrayList<T>(length())
    for (index in 0 until length()) {
        optJSONObject(index)?.let { result.add(parser(it)) }
    }
    return result
}
