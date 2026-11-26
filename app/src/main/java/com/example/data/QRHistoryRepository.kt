package com.example.data

import kotlinx.coroutines.flow.Flow

class QRHistoryRepository(private val qrHistoryDao: QRHistoryDao) {
    val allHistory: Flow<List<QRHistory>> = qrHistoryDao.getAllHistory()
    val unsyncedCount: Flow<Int> = qrHistoryDao.observeUnsyncedCount()

    fun getHistoryByType(isGenerated: Boolean): Flow<List<QRHistory>> {
        return qrHistoryDao.getHistoryByType(isGenerated)
    }

    fun searchHistory(query: String): Flow<List<QRHistory>> {
        return qrHistoryDao.searchHistory(query)
    }

    suspend fun getUnsyncedHistory(): List<QRHistory> {
        return qrHistoryDao.getUnsyncedHistory()
    }

    suspend fun markSynced(id: Long, cloudId: String) {
        qrHistoryDao.markSynced(id, cloudId)
    }

    suspend fun clearCloudLink(cloudId: String) {
        qrHistoryDao.clearCloudLink(cloudId)
    }

    suspend fun clearAllCloudLinks() {
        qrHistoryDao.clearAllCloudLinks()
    }

    suspend fun insert(item: QRHistory): Long {
        return qrHistoryDao.insertHistory(item)
    }

    suspend fun deleteById(id: Long) {
        qrHistoryDao.deleteHistoryById(id)
    }

    suspend fun clearAll() {
        qrHistoryDao.clearAllHistory()
    }
}
