package com.alkhiwani.office.data

import androidx.compose.runtime.Immutable

@Immutable
data class Profile(
    val id: String = "",
    val fullName: String,
    val username: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val role: String,
    val status: String = "approved",
    val nationalId: String? = null,
    val address: String? = null,
    val clientCode: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val permissions: Map<String, Boolean> = emptyMap()
)

@Immutable
data class CaseRecord(
    val id: String,
    val caseNumber: String,
    val title: String,
    val description: String? = null,
    val status: String,
    val court: String?,
    val judge: String? = null,
    val caseType: String = "other",
    val clientId: String = "",
    val clientName: String? = null,
    val progress: Int,
    val nextHearingAt: String? = null,
    val openedAt: String? = null,
    val plaintiff: String? = null,
    val defendant: String? = null
)

@Immutable
data class HearingRecord(
    val id: String,
    val caseId: String?,
    val caseTitle: String?,
    val scheduledAt: String,
    val courtroom: String?,
    val purpose: String?,
    val status: String,
    val judge: String? = null,
    val outcome: String? = null,
    val nextSteps: String? = null
)

@Immutable
data class DocumentRecord(
    val id: String,
    val title: String,
    val category: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val isArchived: Boolean,
    val createdAt: String,
    val storagePath: String? = null,
    val fileName: String? = null,
    val caseId: String? = null,
    val clientId: String? = null,
    val clientName: String? = null,
    val direction: String = "to_client",
    val uploadedBy: String? = null
)

@Immutable
data class InvoiceRecord(
    val id: String,
    val invoiceNumber: String,
    val clientId: String = "",
    val clientName: String? = null,
    val total: Double,
    val paid: Double,
    val status: String,
    val attachmentPath: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val issueDate: String? = null,
    val caseId: String? = null
)

@Immutable
data class ConsultationRecord(
    val id: String,
    val clientId: String,
    val clientName: String? = null,
    val mode: String,
    val status: String,
    val subject: String,
    val details: String? = null,
    val scheduledAt: String? = null,
    val createdAt: String? = null,
    val attachmentPath: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentSize: Long = 0,
    val reply: String? = null,
    val repliedAt: String? = null
)

@Immutable
data class NotificationRecord(
    val id: String,
    val title: String,
    val body: String?,
    val kind: String,
    val isRead: Boolean,
    val createdAt: String
)

@Immutable
data class ArchiveRecord(
    val id: String,
    val entityType: String,
    val entityId: String,
    val reason: String?,
    val archivedAt: String,
    val restoredAt: String? = null
)

@Immutable
data class PaymentResult(
    val paid: Double,
    val remaining: Double,
    val status: String,
    val clientId: String? = null,
    val clientPhone: String? = null
)

data class PickedFile(
    val bytes: ByteArray,
    val name: String,
    val mimeType: String,
    val size: Long
)

@Immutable
data class PortalData(
    val profile: Profile?,
    val cases: List<CaseRecord>,
    val hearings: List<HearingRecord>,
    val documents: List<DocumentRecord>,
    val invoices: List<InvoiceRecord>,
    val consultations: List<ConsultationRecord>,
    val clients: List<Profile>,
    val notifications: List<NotificationRecord>,
    val connected: Boolean
) {
    val isAdmin: Boolean get() = profile?.role == "admin"

    companion object {
        val Empty = PortalData(
            profile = null,
            cases = emptyList(),
            hearings = emptyList(),
            documents = emptyList(),
            invoices = emptyList(),
            consultations = emptyList(),
            clients = emptyList(),
            notifications = emptyList(),
            connected = false
        )
    }
}
