package com.enoch02.viewer.model

enum class DocumentInfoValueKind {
    TEXT,
    PDF_DATE,
}

data class DocumentInfoField(
    val label: String,
    val value: String,
    val kind: DocumentInfoValueKind = DocumentInfoValueKind.TEXT,
)

data class DocumentInfo(
    val fields: List<DocumentInfoField> = emptyList(),
) {
    fun visibleFields(): List<DocumentInfoField> = fields.filter { it.value.isNotBlank() }
}
