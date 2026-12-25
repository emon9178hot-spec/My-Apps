package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.Gender
import com.example.model.SearchField
import com.example.model.Voter
import com.example.model.toBn
import com.example.viewmodel.UiState
import com.example.viewmodel.VoterStats

@Composable
fun SearchVotersScreen(
    votersState: UiState<List<Voter>>,
    filteredVoters: List<Voter>,
    stats: VoterStats,
    searchQuery: String,
    searchField: SearchField,
    selectedWard: String?,
    selectedGender: Gender?,
    onSearchQueryChange: (String) -> Unit,
    onSearchFieldChange: (SearchField) -> Unit,
    onSelectedWardChange: (String?) -> Unit,
    onSelectedGenderChange: (Gender?) -> Unit,
    onClearFilters: () -> Unit,
    onVoterClick: (Voter) -> Unit,
    onCopyVoter: (Voter) -> Unit,
    onNavigateToImport: () -> Unit,
    onOpenManualAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActiveFilter = searchQuery.isNotBlank() ||
        selectedWard != null ||
        selectedGender != null ||
        searchField != SearchField.ALL

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_header") {
                SummaryHeaderCard(
                    stats = stats,
                    showingCount = filteredVoters.size,
                    hasActiveFilter = hasActiveFilter,
                    selectedGender = selectedGender,
                    onSelectGender = onSelectedGenderChange
                )
            }

            item(key = "gender_switcher") {
                GenderSegmentedBar(
                    stats = stats,
                    selectedGender = selectedGender,
                    onSelectGender = onSelectedGenderChange
                )
            }

            item(key = "search_bar") {
                val hint = when (searchField) {
                    SearchField.ALL -> stringResource(R.string.search_hint)
                    SearchField.NAME -> "ভোটারের নাম লিখুন…"
                    SearchField.FATHER -> "পিতা বা স্বামীর নাম লিখুন…"
                    SearchField.MOTHER -> "মাতার নাম লিখুন…"
                    SearchField.VOTER_NO -> "ভোটার নং বা ক্রমিক নং লিখুন…"
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = hint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voter_search_input")
                )
            }

            item(key = "search_mode_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchField.entries.forEach { field ->
                        FilterChip(
                            selected = searchField == field,
                            onClick = { onSearchFieldChange(field) },
                            label = { Text(field.labelBn) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("search_field_${field.name.lowercase()}")
                        )
                    }
                }
            }

            if (stats.wards.size > 1) {
                item(key = "ward_filter_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedWard == null,
                            onClick = { onSelectedWardChange(null) },
                            label = { Text("সব ওয়ার্ড") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                        stats.wards.forEach { ward ->
                            FilterChip(
                                selected = selectedWard == ward,
                                onClick = {
                                    onSelectedWardChange(if (selectedWard == ward) null else ward)
                                },
                                label = { Text(ward) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            when (votersState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "ভোটার তালিকা লোড হচ্ছে…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = votersState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val allVoters = votersState.data
                    if (allVoters.isEmpty()) {
                        item(key = "empty_database") {
                            EmptyVotersState(
                                onNavigateToImport = onNavigateToImport,
                                onOpenManualAdd = onOpenManualAdd
                            )
                        }
                    } else if (filteredVoters.isEmpty()) {
                        item(key = "empty_search") {
                            EmptySearchResultState(
                                query = searchQuery,
                                onClearFilters = onClearFilters
                            )
                        }
                    } else {
                        item(key = "results_count") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (hasActiveFilter) {
                                        "খুঁজে পাওয়া গেছে: ${filteredVoters.size.toBn()} জন"
                                    } else {
                                        "সকল ভোটার (${filteredVoters.size.toBn()} জন)"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (hasActiveFilter) {
                                    TextButton(onClick = onClearFilters) {
                                        Text("রিসেট")
                                    }
                                }
                            }
                        }

                        items(
                            items = filteredVoters,
                            key = { it.id.ifEmpty { "${it.serialNo}_${it.name}_${it.fatherName}" } }
                        ) { voter ->
                            VoterCard(
                                voter = voter,
                                onClick = { onVoterClick(voter) },
                                onCopyClick = { onCopyVoter(voter) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryHeaderCard(
    stats: VoterStats,
    showingCount: Int,
    hasActiveFilter: Boolean,
    selectedGender: Gender?,
    onSelectGender: (Gender?) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = "Developed By Md Nahid Hasan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (hasActiveFilter) {
                                "ফিল্টারকৃত ফলাফল: ${showingCount.toBn()} জন"
                            } else {
                                "ওয়ার্ডের সংরক্ষিত ভোটার তথ্য"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stats.total.toBn(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "মোট ভোটার",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeaderMiniPill(
                        text = "পুরুষ: ${stats.male.toBn()}",
                        selected = selectedGender == Gender.MALE,
                        onClick = { onSelectGender(if (selectedGender == Gender.MALE) null else Gender.MALE) },
                        modifier = Modifier.weight(1f)
                    )
                    HeaderMiniPill(
                        text = "মহিলা: ${stats.female.toBn()}",
                        selected = selectedGender == Gender.FEMALE,
                        onClick = { onSelectGender(if (selectedGender == Gender.FEMALE) null else Gender.FEMALE) },
                        modifier = Modifier.weight(1f)
                    )
                    HeaderMiniPill(
                        text = "ওয়ার্ড: ${stats.wards.size.toBn()}",
                        selected = false,
                        onClick = { onSelectGender(null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderMiniPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.30f)
        } else {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
        },
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun GenderSegmentedBar(
    stats: VoterStats,
    selectedGender: Gender?,
    onSelectGender: (Gender?) -> Unit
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
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GenderSegmentTab(
                label = "সব (${stats.total.toBn()})",
                selected = selectedGender == null,
                useSecondary = false,
                onClick = { onSelectGender(null) },
                testTag = "gender_tab_all",
                modifier = Modifier.weight(1f)
            )
            GenderSegmentTab(
                label = "পুরুষ (${stats.male.toBn()})",
                selected = selectedGender == Gender.MALE,
                useSecondary = false,
                onClick = { onSelectGender(Gender.MALE) },
                testTag = "gender_tab_male",
                modifier = Modifier.weight(1f)
            )
            GenderSegmentTab(
                label = "মহিলা (${stats.female.toBn()})",
                selected = selectedGender == Gender.FEMALE,
                useSecondary = true,
                onClick = { onSelectGender(Gender.FEMALE) },
                testTag = "gender_tab_female",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun GenderSegmentTab(
    label: String,
    selected: Boolean,
    useSecondary: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeBg = if (useSecondary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val activeFg = if (useSecondary) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeBg else MaterialTheme.colorScheme.surface,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VoterCard(
    voter: Voter,
    onClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("voter_card_${voter.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when (voter.parsedGender) {
                            Gender.FEMALE -> MaterialTheme.colorScheme.secondaryContainer
                            Gender.OTHER -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = voter.serialNo.ifBlank { voter.name.trim().take(1) }.take(4),
                    style = MaterialTheme.typography.labelLarge,
                    color = when (voter.parsedGender) {
                        Gender.FEMALE -> MaterialTheme.colorScheme.onSecondaryContainer
                        Gender.OTHER -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = voter.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                if (voter.fatherName.isNotBlank()) {
                    Text(
                        text = "পিতা/স্বামী: ${voter.fatherName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (voter.motherName.isNotBlank()) {
                    Text(
                        text = "মাতা: ${voter.motherName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (voter.voterNo.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Badge,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = voter.voterNo,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (voter.wardName.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = voter.wardName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onCopyClick,
                modifier = Modifier.testTag("copy_voter_icon_${voter.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_voter),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyVotersState(
    onNavigateToImport: () -> Unit,
    onOpenManualAdd: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_voters_1798214833878)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_voters_1798214833878,
                contentDescription = stringResource(R.string.cd_empty_state),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(18.dp))
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "এখনো কোনো ভোটার এন্ট্রি করা হয়নি",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "আপনার ওয়ার্ডের ভোটার তালিকা PDF আপলোড করুন। অ্যাপটি স্বয়ংক্রিয়ভাবে নাম, পিতা ও মাতার নাম আলাদা করে সাজিয়ে রাখবে।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onNavigateToImport,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_state_import_pdf_button")
            ) {
                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.pick_pdf))
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onOpenManualAdd,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_state_manual_add_button")
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.manual_add))
            }
        }
    }
}

@Composable
private fun EmptySearchResultState(
    query: String,
    onClearFilters: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "কোনো ভোটার পাওয়া যায়নি",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (query.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "“$query” এর সাথে মিল পাওয়া যায়নি। বানান বা সার্চ ফিল্টার পরিবর্তন করে চেষ্টা করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = onClearFilters,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("ফিল্টার মুছুন")
            }
        }
    }
}
