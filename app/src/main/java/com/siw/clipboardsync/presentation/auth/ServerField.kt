package com.siw.clipboardsync.presentation.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.siw.clipboardsync.R
import com.siw.clipboardsync.utils.ServerConfig
import com.siw.clipboardsync.utils.str

@Composable
fun ServerField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(str(R.string.server_address)) },
        placeholder = { Text(ServerConfig.DEFAULT_URL) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}
