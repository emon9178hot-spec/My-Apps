package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Female
import androidx.compose.material.icons.outlined.Male
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ExtractedVoter
import com.example.model.Gender
import com.example.model.Voter
import com.example.model.toBn
import com.example.ui.components.VoterFormDialog
import com.example.viewmodel.ImportState
import com.example.viewmodel.VoterStats
import java.util.Locale

@Composable
fun PdfImportScreen(
    importState: ImportState,
    stats: VoterStats,
    onPdfSelected: (Uri, Gender?) -> Unit,
    onUpdateReadyConfig: (startPage: Int, endPage: Int, wardName: String) -> Unit,
    onStartExtraction: () -> Unit,
    onCancelExtraction: () -> Unit,
    onUpdateReviewWard: (String) -> Unit,
    onUpdateExtractedVoter: (ExtractedVoter) -> Unit,
    onRemoveExtractedVoter: (String) -> Unit,
    onSaveReviewedVoters: () -> Unit,
    onResetImport: () -> Unit,
    onOpenManualAdd: () -> Unit,
    onGoToSearch: (Gender?) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingTargetGender by remember { mutableStateOf<Gender?>(null) }
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPdfSelected(uri, pendingTargetGender)
        }
    }

    val launchPickerFor: (Gender?) -> Unit = { gender ->
        pendingTargetGender = gender
        pdfPickerLauncher.launch(arrayOf("application/pdf"))
    }

    var editingExtracted by remember { mutableStateOf<ExtractedVoter?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = importState,
            contentKey = { it::class },
            label = "import_state_transition",
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) { state ->
            when (state) {
                is ImportState.Idle -> {
                    IdleImportContent(
                        stats = stats,
                        onPickMalePdf = { launchPickerFor(Gender.MALE) },
                        onPickFemalePdf = { launchPickerFor(Gender.FEMALE) },
                        onOpenManualAdd = onOpenManualAdd
                    )
                }

                is ImportState.Inspecting -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "PDF ফাইলটি যাচাই করা হচ্ছে…",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                is ImportState.Ready -> {
                    ReadyImportContent(
                        state = state,
                        onUpdateConfig = onUpdateReadyConfig,
                        onStartExtraction = onStartExtraction,
                        onPickAnother = { launchPickerFor(state.targetGender) },
                        onReset = onResetImport
                    )
                }

                is ImportState.Extracting -> {
                    ExtractingContent(
                        state = state,
                        onCancel = onCancelExtraction
                    )
                }

                is ImportState.Review -> {
                    ReviewImportContent(
                        state = state,
                        onUpdateWard = onUpdateReviewWard,
                        onEditVoter = { editingExtracted = it },
                        onRemoveVoter = onRemoveExtractedVoter,
                        onSaveAll = onSaveReviewedVoters,
                        onCancel = onResetImport
                    )
                }

                is ImportState.Saving -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "${state.count.toBn()} জন ভোটার সংরক্ষণ করা হচ্ছে…",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                is ImportState.Saved -> {
                    SavedImportContent(
                        count = state.count,
                        fileName = state.fileName,
                        targetGender = state.targetGender,
                        onGoToSearch = { onGoToSearch(state.targetGender) },
                        onImportAnother = {
                            onResetImport()
                        }
                    )
                }

                is ImportState.Error -> {
                    ErrorImportContent(
                        message = state.message,
                        onPickAnother = {
                            onResetImport()
                            launchPickerFor(pendingTargetGender)
                        },
                        onReset = onResetImport
                    )
                }
            }
        }
    }

    editingExtracted?.let { target ->
        VoterFormDialog(
            title = "ভোটারের তথ্য যাচাই ও সম্পাদনা",
            initialVoter = Voter(
                serialNo = target.serialNo,
                voterNo = target.voterNo,
                name = target.name,
                fatherName = target.fatherName,
                motherName = target.motherName,
                dateOfBirth = target.dateOfBirth,
                occupation = target.occupation,
                address = target.address,
                gender = target.gender.name,
                wardName = target.wardName
            ),
            onDismiss = { editingExtracted = null },
            onSave = { updated ->
                onUpdateExtractedVoter(
                    target.copy(
                        serialNo = updated.serialNo,
                        voterNo = updated.voterNo,
                        name = updated.name,
                        fatherName = updated.fatherName,
                        motherName = updated.motherName,
                        dateOfBirth = updated.dateOfBirth,
                        occupation = updated.occupation,
                        address = updated.address,
                        gender = Gender.fromRaw(updated.gender),
                        wardName = updated.wardName
                    )
                )
                editingExtracted = null
            }
        )
    }
}

@Composable
private fun IdleImportContent(
    stats: VoterStats,
    onPickMalePdf: () -> Unit,
    onPickFemalePdf: () -> Unit,
    onOpenManualAdd: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "পুরুষ ও মহিলা PDF আপলোড",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "আপনার ওয়ার্ডের পুরুষ এবং মহিলা ভোটার তালিকার ২টি PDF আলাদা আলাদাভাবে আপলোড করুন। প্রতিটি ভোটার স্বয়ংক্রিয়ভাবে সঠিক তালিকায় সংরক্ষিত হবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            GenderUploadOptionCard(
                title = "পুরুষ ভোটার তালিকা",
                subtitle = "পুরুষ ভোটারদের PDF ফাইল আপলোড করুন",
                savedCountText = "সংরক্ষিত পুরুষ ভোটার: ${stats.male.toBn()} জন",
                buttonText = "পুরুষ PDF আপলোড",
                icon = Icons.Outlined.Male,
                isFemale = false,
                onClick = onPickMalePdf,
                testTag = "upload_male_pdf_card"
            )
        }

        item {
            GenderUploadOptionCard(
                title = "মহিলা ভোটার তালিকা",
                subtitle = "মহিলা ভোটারদের PDF ফাইল আপলোড করুন",
                savedCountText = "সংরক্ষিত মহিলা ভোটার: ${stats.female.toBn()} জন",
                buttonText = "মহিলা PDF আপলোড",
                icon = Icons.Outlined.Female,
                isFemale = true,
                onClick = onPickFemalePdf,
                testTag = "upload_female_pdf_card"
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "কীভাবে কাজ করে",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    StepLine("১", "ভোটার তালিকার PDF নির্বাচন করুন এবং প্রয়োজনীয় পৃষ্ঠা রেঞ্জ বাছাই করুন।")
                    StepLine("২", "অ্যাপটি প্রতিটি পৃষ্ঠা থেকে নাম, পিতা, মাতা, ভোটার নং ও ঠিকানা পড়ে আলাদা করবে।")
                    StepLine("৩", "সংরক্ষণের আগে তথ্য দেখে প্রয়োজনে সম্পাদনা করে এক ক্লিকেই সংরক্ষণ করুন।")
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenManualAdd,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("import_tab_manual_add_button")
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("PDF ছাড়া একক ভোটার যোগ করুন")
            }
        }
    }
}

@Composable
private fun StepLine(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReadyImportContent(
    state: ImportState.Ready,
    onUpdateConfig: (Int, Int, String) -> Unit,
    onStartExtraction: () -> Unit,
    onPickAnother: () -> Unit,
    onReset: () -> Unit
) {
    val sizeText = formatFileSize(state.pdfInfo.sizeBytes)
    val selectedPageCount = (state.endPage - state.startPage + 1).coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        state.targetGender?.let { gender ->
                            GenderTagChip(gender)
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = state.pdfInfo.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "মোট ${state.pdfInfo.pageCount.toBn()} পৃষ্ঠা • $sizeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "পৃষ্ঠা ও ওয়ার্ড নির্ধারণ",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = state.wardName,
                        onValueChange = { onUpdateConfig(state.startPage, state.endPage, it.take(120)) },
                        label = { Text("ওয়ার্ড নং / এলাকা (ঐচ্ছিক)") },
                        placeholder = { Text("যেমন: ওয়ার্ড নং ০৪, উত্তরপাড়া") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_ward_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PageStepperCard(
                            label = "শুরুর পৃষ্ঠা",
                            value = state.startPage,
                            onDecrement = { onUpdateConfig(state.startPage - 1, state.endPage, state.wardName) },
                            onIncrement = { onUpdateConfig(state.startPage + 1, state.endPage, state.wardName) },
                            modifier = Modifier.weight(1f)
                        )
                        PageStepperCard(
                            label = "শেষ পৃষ্ঠা",
                            value = state.endPage,
                            onDecrement = { onUpdateConfig(state.startPage, state.endPage - 1, state.wardName) },
                            onIncrement = { onUpdateConfig(state.startPage, state.endPage + 1, state.wardName) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "মোট ${selectedPageCount.toBn()} টি পৃষ্ঠা স্ক্যান করা হবে। বড় PDF হলে একবারে ৩–৫ পৃষ্ঠা করে নিলে দ্রুত ও নির্ভুল ফল পাওয়া যায়।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onStartExtraction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_pdf_extraction_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "তথ্য পড়া শুরু করুন (${selectedPageCount.toBn()} পৃষ্ঠা)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickAnother,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("অন্য PDF")
                    }
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("বাতিল")
                    }
                }
            }
        }
    }
}

@Composable
private fun PageStepperCard(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onDecrement) {
                    Icon(Icons.Outlined.Remove, contentDescription = "$label কমান")
                }
                Text(
                    text = value.toBn(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onIncrement) {
                    Icon(Icons.Outlined.Add, contentDescription = "$label বাড়ান")
                }
            }
        }
    }
}

@Composable
private fun ExtractingContent(
    state: ImportState.Extracting,
    onCancel: () -> Unit
) {
    val total = (state.endPage - state.startPage + 1).coerceAtLeast(1)
    val done = (state.currentPage - state.startPage).coerceIn(0, total)
    val progress = (done.toFloat() + 0.35f) / total.toFloat()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "পৃষ্ঠা ${state.currentPage.toBn()} / ${state.endPage.toBn()} পড়া হচ্ছে…",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "এ পর্যন্ত পাওয়া গেছে: ${state.extractedSoFar.toBn()} জন ভোটার",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = state.pdfInfo.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_extraction_button")
                ) {
                    Text("বাতিল করুন")
                }
            }
        }
    }
}

@Composable
private fun ReviewImportContent(
    state: ImportState.Review,
    onUpdateWard: (String) -> Unit,
    onEditVoter: (ExtractedVoter) -> Unit,
    onRemoveVoter: (String) -> Unit,
    onSaveAll: () -> Unit,
    onCancel: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "প্রাপ্ত ভোটার তালিকা (${state.voters.size.toBn()} জন)",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "সংরক্ষণের আগে নাম, পিতা ও মাতার নাম যাচাই করে নিন। প্রয়োজনে সম্পাদনা বা বাদ দিতে পারবেন।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.wardName,
                        onValueChange = { onUpdateWard(it.take(120)) },
                        label = { Text("সবার জন্য ওয়ার্ড / এলাকা") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (state.pageWarnings.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = state.pageWarnings.joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (state.voters.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "নির্বাচিত পৃষ্ঠাগুলো থেকে কোনো ভোটার পাওয়া যায়নি। অন্য পৃষ্ঠা রেঞ্জ দিয়ে আবার চেষ্টা করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            } else {
                items(items = state.voters, key = { it.localId }) { voter ->
                    ExtractedVoterRow(
                        voter = voter,
                        onEdit = { onEditVoter(voter) },
                        onRemove = { onRemoveVoter(voter.localId) }
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("বাতিল")
                }
                Button(
                    onClick = onSaveAll,
                    enabled = state.voters.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_extracted_voters_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("সংরক্ষণ করুন (${state.voters.size.toBn()})")
                }
            }
        }
    }
}

@Composable
private fun ExtractedVoterRow(
    voter: ExtractedVoter,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = (if (voter.serialNo.isNotBlank()) "${voter.serialNo}. " else "") + voter.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (voter.fatherName.isNotBlank()) {
                    Text(
                        text = "পিতা/স্বামী: ${voter.fatherName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (voter.motherName.isNotBlank()) {
                    Text(
                        text = "মাতা: ${voter.motherName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (voter.voterNo.isNotBlank()) {
                    Text(
                        text = "ভোটার নং: ${voter.voterNo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "সম্পাদনা",
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "বাদ দিন",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SavedImportContent(
    count: Int,
    fileName: String,
    targetGender: Gender?,
    onGoToSearch: () -> Unit,
    onImportAnother: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                targetGender?.let {
                    GenderTagChip(it)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = "${count.toBn()} জন ${targetGender?.labelBn ?: ""} ভোটার সংরক্ষিত হয়েছে!".replace("  ", " "),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = onGoToSearch,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("go_to_search_after_save_button")
                ) {
                    Text(
                        when (targetGender) {
                            Gender.MALE -> "পুরুষ ভোটার খুঁজুন"
                            Gender.FEMALE -> "মহিলা ভোটার খুঁজুন"
                            else -> "ভোটার খুঁজুন"
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onImportAnother,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("অন্য PDF আপলোড করুন")
                }
            }
        }
    }
}

@Composable
private fun GenderUploadOptionCard(
    title: String,
    subtitle: String,
    savedCountText: String,
    buttonText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isFemale: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val accent = if (isFemale) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val container = if (isFemale) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
    val onContainer = if (isFemale) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = container.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = savedCountText,
                            style = MaterialTheme.typography.labelSmall,
                            color = onContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = if (isFemale) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(buttonText, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun GenderTagChip(gender: Gender) {
    val isFemale = gender == Gender.FEMALE
    val container = if (isFemale) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
    val onContainer = if (isFemale) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        color = container,
        shape = CircleShape
    ) {
        Text(
            text = "${gender.labelBn} ভোটার তালিকা",
            style = MaterialTheme.typography.labelSmall,
            color = onContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ErrorImportContent(
    message: String,
    onPickAnother: () -> Unit,
    onReset: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "PDF পড়া সম্পন্ন হয়নি",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onPickAnother,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(stringResource(R.string.retry))
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onReset) {
                    Text("ফিরে যান")
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "আকার অজানা"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) {
        String.format(Locale.US, "%.0f KB", kb)
    } else {
        String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }
}
