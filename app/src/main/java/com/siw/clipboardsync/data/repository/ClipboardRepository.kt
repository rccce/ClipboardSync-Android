package com.siw.clipboardsync.data.repository

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import com.siw.clipboardsync.data.model.ClipboardItem
import com.siw.clipboardsync.data.model.ClipboardSyncRequest
import com.siw.clipboardsync.data.network.ApiService
import com.siw.clipboardsync.utils.ApiErrorParser
import com.siw.clipboardsync.utils.DeviceUtils
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClipboardRepository @Inject constructor(
    private val apiService: ApiService
) {
    
    suspend fun syncClipboard(
        content: String,
        contentType: String,
        deviceId: String
    ): Result<ClipboardItem> {
        return try {
            val hash = DeviceUtils.generateContentHash(content)
            val request = ClipboardSyncRequest(
                content = content,
                contentType = contentType,
                deviceId = deviceId,
                hash = hash
            )
            val response = apiService.syncClipboard(request)
            
            if (response.isSuccessful && response.body()?.success == true) {
                val clipboardItem = response.body()!!.data!!
                Result.success(clipboardItem)
            } else {
                val errorMessage = if (response.isSuccessful) {
                    response.body()?.error ?: response.body()?.message ?: str(R.string.sync_failed_2)
                } else {
                    ApiErrorParser.parseError(response, str(R.string.sync_failed_2))
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    suspend fun getLatestClipboard(): Result<ClipboardItem?> {
        return try {
            val response = apiService.getLatestClipboard()
            
            if (response.isSuccessful && response.body()?.success == true) {
                val clipboardItem = response.body()!!.data
                Result.success(clipboardItem)
            } else {
                val errorMessage = if (response.isSuccessful) {
                    response.body()?.error ?: response.body()?.message ?: str(R.string.could_not_get_the_latest)
                } else {
                    ApiErrorParser.parseError(response, str(R.string.could_not_get_the_latest))
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    suspend fun getClipboardHistory(limit: Int = 50, offset: Int = 0): Result<List<ClipboardItem>> {
        return try {
            val response = apiService.getClipboardHistory(limit, offset)
            
            if (response.isSuccessful && response.body()?.success == true) {
                val history = response.body()!!.data ?: emptyList()
                Result.success(history)
            } else {
                val errorMessage = if (response.isSuccessful) {
                    response.body()?.error ?: response.body()?.message ?: str(R.string.could_not_load_history)
                } else {
                    ApiErrorParser.parseError(response, str(R.string.could_not_load_history))
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    suspend fun deleteClipboardItem(itemId: String): Result<Unit> {
        return try {
            val response = apiService.deleteClipboardItem(itemId)
            
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val errorMessage = ApiErrorParser.parseError(response, str(R.string.could_not_delete_item))
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}