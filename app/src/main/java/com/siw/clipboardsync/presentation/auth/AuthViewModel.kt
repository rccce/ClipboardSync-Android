package com.siw.clipboardsync.presentation.auth

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.siw.clipboardsync.data.repository.AuthRepository
import com.siw.clipboardsync.data.repository.DeviceRepository
import com.siw.clipboardsync.utils.DeviceUtils
import com.siw.clipboardsync.utils.ServerConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()
    
    val isLoggedIn = authRepository.isLoggedIn
    
    /** Saves the server typed on screen; false, with an error shown, if it is unusable. */
    fun useServer(input: String): Boolean {
        val url = ServerConfig.normalize(input)
        if (url == null) {
            _uiState.value = _uiState.value.copy(errorMessage = str(R.string.invalid_server_address))
            return false
        }
        ServerConfig.save(url)
        return true
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            
            try {
                val deviceId = DeviceUtils.generateDeviceId(context)
                val deviceName = DeviceUtils.getDeviceName()
                val osVersion = DeviceUtils.getOsVersion()
                val appVersion = DeviceUtils.getAppVersion(context)
                
                val result = authRepository.login(email, password, deviceId, deviceName, osVersion, appVersion)
                
                if (result.isSuccess) {
                    // Register device after successful login to ensure device info is up-to-date
                    deviceRepository.registerDevice(deviceId, deviceName, osVersion, appVersion)
                    _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: str(R.string.login_failed)
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: str(R.string.something_went_wrong)
                )
            }
        }
    }
    
    fun register(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            
            try {
                val result = authRepository.register(email, password)
                
                if (result.isSuccess) {
                    // The register token carries no device ID, so log in to get one
                    login(email, password)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: str(R.string.registration_failed)
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: str(R.string.something_went_wrong)
                )
            }
        }
    }
    
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
    
    fun clearSuccess() {
        _uiState.value = _uiState.value.copy(isSuccess = false)
    }
}

data class AuthUiState(
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val errorMessage: String? = null
)