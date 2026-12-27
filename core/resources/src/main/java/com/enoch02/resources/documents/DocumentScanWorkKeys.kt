package com.enoch02.resources.documents

import java.util.UUID

const val SAVED_WORK_IDS_KEY = "work_ids"
val FILE_SCAN_WORKER_ID: UUID = UUID.randomUUID()
val COVER_SCAN_WORKER_ID: UUID = UUID.randomUUID()
val CBR_CONVERSION_WORKER_ID: UUID =
    UUID.nameUUIDFromBytes("literarylinc-cbr-conversion".toByteArray())
const val FILE_SCAN_WORKER_KEY = "file_scan_work_id"
const val COVER_SCAN_WORKER_KEY = "cover_scan_work_id"
const val CBR_CONVERSION_UNIQUE_WORK_NAME = "cbrConversion"
