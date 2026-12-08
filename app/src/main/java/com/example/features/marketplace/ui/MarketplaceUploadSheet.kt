package com.example.features.marketplace.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.NftContractConfigDto
import com.example.features.marketplace.model.MarketplaceFormatting
import com.example.ui.theme.*
import com.japx.media.picker.JapXPickerMediaType
import com.japx.media.picker.rememberJapXFilePicker
import com.japx.media.picker.rememberJapXPhotoPicker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceUploadSheet(
    configuredContracts: List<NftContractConfigDto>,
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitUpload: (
        form: MarketplaceUploadForm,
        previewUri: Uri?,
        masterUri: Uri?,
        releaseDocUri: Uri?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var form by remember { mutableStateOf(MarketplaceUploadForm()) }
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var masterUri by remember { mutableStateOf<Uri?>(null) }
    var releaseDocUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberJapXPhotoPicker(
        mediaType = if (form.assetType == "VIDEO") JapXPickerMediaType.VIDEO_ONLY else JapXPickerMediaType.IMAGE_ONLY,
        onMediaPicked = { previewUri = it }
    )
    val audioMasterPicker = rememberJapXFilePicker(
        primaryMime = "audio/*",
        allowedMimeTypes = arrayOf("audio/*", "application/zip"),
        onFilePicked = {
            if (previewUri == null) previewUri = it
            masterUri = it
        }
    )
    val docReleasePicker = rememberJapXFilePicker(
        primaryMime = "application/pdf",
        allowedMimeTypes = arrayOf("application/pdf", "image/*"),
        onFilePicked = { releaseDocUri = it }
    )

    val assetOptions = listOf(
        "NFT_ART" to "NFT & Art",
        "MUSIC" to "Music Rights",
        "MODEL_PHOTO" to "Model & Cover",
        "VIDEO" to "Video Rights"
    )

    val licenceChoices = when (form.assetType) {
        "MUSIC" -> listOf(
            "MASTER_RIGHTS",
            "PUBLISHING_RIGHTS",
            "SYNC_LICENCE",
            "COMMERCIAL_LICENCE",
            "BEAT_INSTRUMENTAL_LICENCE",
            "DISTRIBUTION_RIGHTS",
            "COPYRIGHT_ASSIGNMENT"
        )
        "MODEL_PHOTO" -> listOf(
            "MAGAZINE_COVER_LICENCE",
            "EDITORIAL_FEATURE_LICENCE",
            "FASHION_CAMPAIGN_LICENCE",
            "BRAND_AMBASSADOR_LICENCE",
            "COMMERCIAL_ADVERTISING_LICENCE",
            "EXCLUSIVE_IMAGE_RIGHTS",
            "STOCK_MEDIA_LICENCE"
        )
        "VIDEO" -> listOf(
            "COMMERCIAL_LICENCE",
            "EXCLUSIVE_RIGHTS",
            "EDITORIAL_LICENCE",
            "STOCK_FOOTAGE_LICENCE",
            "COPYRIGHT_ASSIGNMENT"
        )
        else -> listOf(
            "DIGITAL_COLLECTIBLE",
            "COMMERCIAL_LICENCE",
            "EXCLUSIVE_LICENCE",
            "COPYRIGHT_ASSIGNMENT"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Create Marketplace Listing",
                color = Slate50,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Original assets only. Nudity, non-consensual content, and pirated works are strictly blocked.",
                color = Slate400,
                fontSize = 12.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                assetOptions.forEach { (type, label) ->
                    val selected = form.assetType == type
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val defaultLic = when (type) {
                                "MUSIC" -> "SYNC_LICENCE"
                                "MODEL_PHOTO" -> "MAGAZINE_COVER_LICENCE"
                                "VIDEO" -> "COMMERCIAL_LICENCE"
                                else -> "DIGITAL_COLLECTIBLE"
                            }
                            form = form.copy(assetType = type, licenceType = defaultLic)
                        },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Gold600,
                            selectedLabelColor = Slate950,
                            containerColor = Slate800,
                            labelColor = Slate300
                        ),
                        border = null
                    )
                }
            }

            OutlinedTextField(
                value = form.title,
                onValueChange = { form = form.copy(title = it) },
                label = { Text("Title") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("marketplace_upload_title_input"),
                colors = uploadFieldColors(),
                singleLine = true
            )

            OutlinedTextField(
                value = form.description,
                onValueChange = { form = form.copy(description = it) },
                label = { Text("Description & Creative Details") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("marketplace_upload_description_input"),
                colors = uploadFieldColors(),
                minLines = 2
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = form.priceJap,
                    onValueChange = { form = form.copy(priceJap = it) },
                    label = { Text("Price (JAP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("marketplace_upload_price_input"),
                    colors = uploadFieldColors(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = form.royaltyPercent,
                    onValueChange = { form = form.copy(royaltyPercent = it) },
                    label = { Text("Royalty %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f),
                    colors = uploadFieldColors(),
                    singleLine = true
                )
            }

            Text("Licence / Rights Tier", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(licenceChoices.size) { idx ->
                    val code = licenceChoices[idx]
                    FilterChip(
                        selected = form.licenceType == code,
                        onClick = { form = form.copy(licenceType = code) },
                        label = { Text(MarketplaceFormatting.readableLicence(code), fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Gold600,
                            selectedLabelColor = Slate950,
                            containerColor = Slate800,
                            labelColor = Slate200
                        ),
                        border = null
                    )
                }
            }

            // Media Selection (Zero-permission Android Photo Picker & OpenDocument)
            OutlinedButton(
                onClick = { photoPicker.launchSystemPhotoPicker() },
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("marketplace_pick_preview_button")
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = "Pick Preview Media", tint = Gold400)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (previewUri != null) "Preview Selected (${previewUri!!.lastPathSegment?.takeLast(20)})" else "Select Cover / Preview Media",
                    color = Slate50
                )
            }

            if (form.assetType == "MUSIC") {
                OutlinedButton(
                    onClick = { audioMasterPicker.launchFolderBrowser() },
                    border = BorderStroke(1.dp, Slate600),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("marketplace_pick_audio_master_button")
                ) {
                    Text(
                        text = if (masterUri != null) "Master Audio Attached" else "Attach Locked Audio Master / Stems",
                        color = Gold400
                    )
                }
                OutlinedTextField(
                    value = form.artistName,
                    onValueChange = { form = form.copy(artistName = it) },
                    label = { Text("Artist Name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = uploadFieldColors(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = form.authorityDeclaration,
                    onValueChange = { form = form.copy(authorityDeclaration = it) },
                    label = { Text("Rights Authority Declaration") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = uploadFieldColors()
                )
            }

            if (form.assetType == "MODEL_PHOTO") {
                OutlinedTextField(
                    value = form.photographerName,
                    onValueChange = { form = form.copy(photographerName = it) },
                    label = { Text("Photographer Name (Copyright Holder)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = uploadFieldColors(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = form.modelLegalName,
                    onValueChange = { form = form.copy(modelLegalName = it) },
                    label = { Text("Model Name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = uploadFieldColors(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = form.modelAgeVerified,
                        onCheckedChange = { form = form.copy(modelAgeVerified = it) },
                        colors = CheckboxDefaults.colors(checkedColor = Gold400)
                    )
                    Text("Model is verified 18+ adult", color = Slate200, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = form.consentSigned,
                        onCheckedChange = { form = form.copy(consentSigned = it) },
                        colors = CheckboxDefaults.colors(checkedColor = Gold400)
                    )
                    Text("Signed commercial model release attached", color = Slate200, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { docReleasePicker.launchFolderBrowser() },
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("marketplace_pick_release_doc_button")
                ) {
                    Text(
                        text = if (releaseDocUri != null) "Model Release PDF/Doc Selected" else "Attach Model Release Document",
                        color = Gold400
                    )
                }
            }

            if (form.assetType == "VIDEO") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = form.resolution,
                        onValueChange = { form = form.copy(resolution = it) },
                        label = { Text("Resolution") },
                        modifier = Modifier.weight(1f),
                        colors = uploadFieldColors(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = form.frameRate,
                        onValueChange = { form = form.copy(frameRate = it) },
                        label = { Text("FPS") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.5f),
                        colors = uploadFieldColors(),
                        singleLine = true
                    )
                }
            }

            if (form.assetType == "NFT_ART") {
                val activeContracts = configuredContracts.filter { it.configured }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = form.requestNftRegistration,
                        onCheckedChange = { form = form.copy(requestNftRegistration = it) },
                        enabled = activeContracts.isNotEmpty(),
                        colors = CheckboxDefaults.colors(checkedColor = Gold400)
                    )
                    Text(
                        text = if (activeContracts.isNotEmpty()) {
                            "Register & Verify On-Chain NFT (${activeContracts.first().network})"
                        } else {
                            "On-chain NFT contract not yet configured on server (listing publishes as verified artwork)"
                        },
                        color = Slate300,
                        fontSize = 12.sp
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(errorMessage, color = Rose400, fontSize = 12.sp)
            }

            Button(
                onClick = { onSubmitUpload(form, previewUri, masterUri, releaseDocUri) },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("marketplace_upload_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Slate950, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Uploading & Publishing…", fontWeight = FontWeight.Bold)
                } else {
                    Text("Publish to JapX Marketplace", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun uploadFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Gold400,
    unfocusedBorderColor = Slate700,
    focusedLabelColor = Gold400,
    unfocusedLabelColor = Slate400,
    focusedTextColor = Slate50,
    unfocusedTextColor = Slate50
)
