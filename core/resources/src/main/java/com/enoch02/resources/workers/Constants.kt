package com.enoch02.resources.workers

import java.util.UUID

// shared prefs keys
const val APP_PREFS_KEY = "app_prefs"
const val DOCUMENT_DIR_KEY = "directory_uri"

// UUIDs for when scanning
const val SAVED_WORK_IDS_KEY = "work_ids"
val FILE_SCAN_WORKER_ID: UUID = UUID.randomUUID()
val COVER_SCAN_WORKER_ID: UUID = UUID.randomUUID()
const val FILE_SCAN_WORKER_KEY = "file_scan_work_id"
const val COVER_SCAN_WORKER_KEY = "cover_scan_work_id"

//BackupWorker
val CREATE_BACKUP_WORKER_ID: UUID = UUID.randomUUID()
val RESTORE_BACKUP_WORKER_ID: UUID = UUID.randomUUID()
const val BACKUP_FILE_URI_KEY = "BACKUP_KEY"
const val EXCEL_FRIENDLY_KEY = "EXCEL_FRIENDLY"
const val BACKUP_FORMAT_KEY = "BACKUP_FORMAT"
const val CSV_IMPORT_CONFLICT_MODE_KEY = "CSV_IMPORT_CONFLICT_MODE"
const val AUTOMATIC_BACKUP_DIRECTORY_URI_KEY = "AUTOMATIC_BACKUP_DIRECTORY_URI"
const val AUTOMATIC_BACKUP_WORK_NAME = "scheduledAutomaticBackup"
const val PROGRESS_KEY = "PROGRESS"

// CBR to CBZ conversion reporting
const val CBR_CONVERSION_CONVERTED_COUNT_KEY = "CBR_CONVERSION_CONVERTED_COUNT"
const val CBR_CONVERSION_FAILED_COUNT_KEY = "CBR_CONVERSION_FAILED_COUNT"
const val CBR_CONVERSION_FAILURES_KEY = "CBR_CONVERSION_FAILURES"
const val MAX_REPORTED_CBR_CONVERSION_FAILURES = 20
