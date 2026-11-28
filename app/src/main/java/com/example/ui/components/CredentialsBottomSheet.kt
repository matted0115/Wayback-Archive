package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.S3Credentials
import com.example.ui.KeyVerificationState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialsBottomSheet(
    currentCredentials: S3Credentials,
    verificationState: KeyVerificationState,
    onDismiss: () -> Unit,
    onVerify: (accessKey: String, secretKey: String) -> Unit,
    onSave: (accessKey: String, secretKey: String) -> Unit,
    onClear: () -> Unit,
    onOpenS3Portal: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var accessKey by rememberSaveable(currentCredentials.accessKey) {
        mutableStateOf(currentCredentials.accessKey)
    }
    var secretKey by rememberSaveable(currentCredentials.secretKey) {
        mutableStateOf(currentCredentials.secretKey)
    }
    var showSecret by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ext.surfaceObsidian,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.cyanContainer,
                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ext.cyanAccent,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.credentials_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "AES-256 Encrypted On-Device",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.emeraldAccent
                    )
                }
            }

            Text(
                text = stringResource(R.string.credentials_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenS3Portal()
                    }
                    .testTag("s3_portal_link"),
                shape = RoundedCornerShape(14.dp),
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Generate or view S3 API keys",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "archive.org/account/s3.php",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.cyanAccent
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open archive.org S3 key page",
                        tint = ext.cyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            OutlinedTextField(
                value = accessKey,
                onValueChange = { accessKey = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("s3_access_key_input"),
                label = { Text(stringResource(R.string.credentials_access_key_label)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                accessKey = pasted
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = stringResource(R.string.paste_desc),
                            tint = ext.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.background,
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedBorderColor = ext.cyanAccent,
                    unfocusedBorderColor = ext.hairlineBorderStrong,
                    focusedLabelColor = ext.cyanAccent
                )
            )

            OutlinedTextField(
                value = secretKey,
                onValueChange = { secretKey = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("s3_secret_key_input"),
                label = { Text(stringResource(R.string.credentials_secret_key_label)) },
                singleLine = true,
                visualTransformation = if (showSecret) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    secretKey = pasted
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.paste_desc),
                                tint = ext.cyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSecret = !showSecret },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showSecret) "Hide secret key" else "Reveal secret key",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.background,
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedBorderColor = ext.cyanAccent,
                    unfocusedBorderColor = ext.hairlineBorderStrong,
                    focusedLabelColor = ext.cyanAccent
                )
            )

            AnimatedVisibility(
                visible = verificationState !is KeyVerificationState.Idle,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                when (verificationState) {
                    KeyVerificationState.Verifying -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.cyanContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.cyanAccent
                                )
                                Text(
                                    text = "Checking S3 credentials with web.archive.org…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    is KeyVerificationState.Verified -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.emeraldContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = ext.emeraldAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = verificationState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.emeraldAccent
                                )
                            }
                        }
                    }

                    is KeyVerificationState.Failed -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.coralErrorContainer.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = ext.coralError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = verificationState.reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.coralError
                                )
                            }
                        }
                    }

                    KeyVerificationState.Idle -> Unit
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onVerify(accessKey, secretKey)
                    },
                    enabled = verificationState !is KeyVerificationState.Verifying &&
                        accessKey.isNotBlank() && secretKey.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("verify_keys_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = ext.cyanAccent
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.credentials_verify_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (currentCredentials.isConfigured || accessKey.isNotBlank() || secretKey.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            accessKey = ""
                            secretKey = ""
                            onClear()
                        },
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("clear_keys_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = ext.coralError
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.credentials_clear_action),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.credentials_clear_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave(accessKey, secretKey)
                },
                enabled = accessKey.isNotBlank() && secretKey.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_keys_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.cyanAccent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = ext.surfaceElevated,
                    disabledContentColor = ext.textMuted
                )
            ) {
                Text(
                    text = stringResource(R.string.credentials_save_action),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
