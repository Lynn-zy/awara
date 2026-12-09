package me.rerere.awara.ui.page.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.data.search.SearchDatePreset
import me.rerere.awara.data.search.SearchDateRange

private const val IWARA_MIN_YEAR = 2014
private val IWARA_MIN_MONTH: YearMonth = YearMonth.of(IWARA_MIN_YEAR, 1)
private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val SHORT_DATE_FORMATTER = DateTimeFormatter.ofPattern("yy-MM-dd")
private val SEARCH_DATE_PRESETS =
    listOf(
        SearchDatePreset.LAST_7_DAYS to R.string.search_date_preset_7d,
        SearchDatePreset.LAST_30_DAYS to R.string.search_date_preset_30d,
        SearchDatePreset.LAST_YEAR to R.string.search_date_preset_1y,
        SearchDatePreset.THIS_YEAR to R.string.search_date_preset_this_year,
    )

/**
 * 格式化搜索工具栏日期胶囊的紧凑文案。
 */
@Composable
internal fun formatSearchDateChipLabel(dateRange: SearchDateRange): String {
    if (dateRange.isEmpty) return stringResource(R.string.search_date_label)
    dateRange.preset?.let { preset ->
        return when (preset) {
            SearchDatePreset.LAST_7_DAYS -> stringResource(R.string.search_date_preset_7d)
            SearchDatePreset.LAST_30_DAYS -> stringResource(R.string.search_date_preset_30d)
            SearchDatePreset.LAST_YEAR -> stringResource(R.string.search_date_preset_1y)
            SearchDatePreset.THIS_YEAR -> stringResource(R.string.search_date_preset_this_year)
        }
    }
    val fromText = dateRange.fromEpochDay?.let { LocalDate.ofEpochDay(it).format(SHORT_DATE_FORMATTER) }
    val toText = dateRange.toEpochDay?.let { LocalDate.ofEpochDay(it).format(SHORT_DATE_FORMATTER) }
    return when {
        fromText != null && toText != null -> "$fromText ~ $toText"
        fromText != null -> stringResource(R.string.search_date_from_only, fromText)
        toText != null -> stringResource(R.string.search_date_to_only, toText)
        else -> stringResource(R.string.search_date_label)
    }
}

private enum class DateBoundaryTarget {
    FROM,
    TO,
}

/**
 * Awara 原生风格的日期范围底部抽屉：
 * 集成快捷时间预设、起止日期切换卡与单层内嵌紧凑区间月历（支持原地切换年月），
 * 避免嵌套二级系统日期弹窗带来的割裂体验。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchDateRangeSheet(
    initialRange: SearchDateRange,
    onApply: (SearchDateRange) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val todayEpochDay = today.toEpochDay()
    val currentMonth = remember(today) { YearMonth.from(today) }
    val locale = LocalConfiguration.current.locales.let { if (it.isEmpty) Locale.getDefault() else it[0] }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fromEpochDay by remember(initialRange) { mutableStateOf(initialRange.fromEpochDay) }
    var toEpochDay by remember(initialRange) { mutableStateOf(initialRange.toEpochDay) }
    var activePreset by remember(initialRange) { mutableStateOf(initialRange.preset) }
    var activeTarget by remember(initialRange) {
        mutableStateOf(
            if (initialRange.fromEpochDay != null && initialRange.toEpochDay == null) {
                DateBoundaryTarget.TO
            } else {
                DateBoundaryTarget.FROM
            }
        )
    }
    var displayMonth by remember(initialRange) {
        val anchorDay = initialRange.toEpochDay ?: initialRange.fromEpochDay ?: todayEpochDay
        mutableStateOf(YearMonth.from(LocalDate.ofEpochDay(anchorDay)))
    }
    var pickingYearMonth by remember { mutableStateOf(false) }

    val draftRange =
        SearchDateRange(
            fromEpochDay = fromEpochDay,
            toEpochDay = toEpochDay,
            preset = activePreset,
        )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.search_date_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DatePresetPill(
                    label = stringResource(R.string.search_date_preset_all),
                    selected = draftRange.isEmpty,
                    onClick = {
                        fromEpochDay = null
                        toEpochDay = null
                        activePreset = null
                        activeTarget = DateBoundaryTarget.FROM
                    },
                )
                SEARCH_DATE_PRESETS.forEach { (preset, labelRes) ->
                    DatePresetPill(
                        label = stringResource(labelRes),
                        selected = activePreset == preset,
                        onClick = {
                            val resolved = SearchDateRange.fromPreset(preset, today = today)
                            fromEpochDay = resolved.fromEpochDay
                            toEpochDay = resolved.toEpochDay
                            activePreset = preset
                            displayMonth = currentMonth
                            pickingYearMonth = false
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DateBoundaryCard(
                    label = stringResource(R.string.search_date_from_label),
                    value =
                        fromEpochDay?.let { LocalDate.ofEpochDay(it).format(FULL_DATE_FORMATTER) }
                            ?: stringResource(R.string.search_date_unset),
                    active = activeTarget == DateBoundaryTarget.FROM,
                    hasValue = fromEpochDay != null,
                    onClick = {
                        activeTarget = DateBoundaryTarget.FROM
                        fromEpochDay?.let { displayMonth = YearMonth.from(LocalDate.ofEpochDay(it)) }
                    },
                    onClear = {
                        fromEpochDay = null
                        activePreset = null
                    },
                    modifier = Modifier.weight(1f),
                )
                DateBoundaryCard(
                    label = stringResource(R.string.search_date_to_label),
                    value =
                        toEpochDay?.let { LocalDate.ofEpochDay(it).format(FULL_DATE_FORMATTER) }
                            ?: stringResource(R.string.search_date_unset),
                    active = activeTarget == DateBoundaryTarget.TO,
                    hasValue = toEpochDay != null,
                    onClick = {
                        activeTarget = DateBoundaryTarget.TO
                        toEpochDay?.let { displayMonth = YearMonth.from(LocalDate.ofEpochDay(it)) }
                    },
                    onClear = {
                        toEpochDay = null
                        activePreset = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CalendarMonthHeader(
                        displayMonth = displayMonth,
                        maxMonth = currentMonth,
                        locale = locale,
                        pickingYearMonth = pickingYearMonth,
                        onToggleYearMonthPicker = { pickingYearMonth = !pickingYearMonth },
                        onPreviousMonth = {
                            if (displayMonth > IWARA_MIN_MONTH) {
                                displayMonth = displayMonth.minusMonths(1)
                            }
                        },
                        onNextMonth = {
                            if (displayMonth < currentMonth) {
                                displayMonth = displayMonth.plusMonths(1)
                            }
                        },
                    )

                    if (pickingYearMonth) {
                        YearMonthQuickPicker(
                            selectedMonth = displayMonth,
                            maxMonth = currentMonth,
                            locale = locale,
                            onSelectMonth = { picked ->
                                displayMonth = picked
                                pickingYearMonth = false
                            },
                        )
                    } else {
                        CompactRangeCalendarGrid(
                            displayMonth = displayMonth,
                            todayEpochDay = todayEpochDay,
                            fromEpochDay = fromEpochDay,
                            toEpochDay = toEpochDay,
                            locale = locale,
                            onPickDay = { pickedDay ->
                                activePreset = null
                                when (activeTarget) {
                                    DateBoundaryTarget.FROM -> {
                                        fromEpochDay = pickedDay
                                        val currentTo = toEpochDay
                                        // 若新开始日晚于已有结束日，清除旧结束日并顺滑切至结束日待选。
                                        if (currentTo != null && pickedDay > currentTo) {
                                            toEpochDay = null
                                        }
                                        activeTarget = DateBoundaryTarget.TO
                                    }
                                    DateBoundaryTarget.TO -> {
                                        val currentFrom = fromEpochDay
                                        if (currentFrom != null && pickedDay < currentFrom) {
                                            // 反向点选时自动对调起止顺序，避免出现非法区间阻塞选择。
                                            fromEpochDay = pickedDay
                                            toEpochDay = currentFrom
                                        } else {
                                            toEpochDay = pickedDay
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.search_date_single_side_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (!draftRange.isEmpty) {
                    FilledTonalButton(
                        onClick = {
                            fromEpochDay = null
                            toEpochDay = null
                            activePreset = null
                            activeTarget = DateBoundaryTarget.FROM
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ClearAll,
                            contentDescription = stringResource(R.string.search_date_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Button(
                    enabled = draftRange.isValid,
                    onClick = {
                        onApply(draftRange)
                        onDismiss()
                    },
                ) {
                    Text(text = stringResource(R.string.confirm))
                }
            }
        }
    }
}

@Composable
private fun DatePresetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color =
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor =
            if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun DateBoundaryCard(
    label: String,
    value: String,
    active: Boolean,
    hasValue: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color =
            if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        contentColor =
            if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (hasValue) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
            if (hasValue) {
                Box(
                    modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.search_date_clear),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarMonthHeader(
    displayMonth: YearMonth,
    maxMonth: YearMonth,
    locale: Locale,
    pickingYearMonth: Boolean,
    onToggleYearMonthPicker: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    val monthTitle =
        remember(displayMonth, locale) {
            val pattern =
                if (locale.language == "zh" || locale.language == "ja") "yyyy年 M月"
                else "MMM yyyy"
            displayMonth.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    val canGoPrev = displayMonth > IWARA_MIN_MONTH
    val canGoNext = displayMonth < maxMonth

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleYearMonthPicker)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                imageVector =
                    if (pickingYearMonth) Icons.Outlined.KeyboardArrowUp
                    else Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (!pickingYearMonth) {
            IconButton(
                onClick = onPreviousMonth,
                enabled = canGoPrev,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowLeft,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onNextMonth,
                enabled = canGoNext,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearMonthQuickPicker(
    selectedMonth: YearMonth,
    maxMonth: YearMonth,
    locale: Locale,
    onSelectMonth: (YearMonth) -> Unit,
) {
    var pickedYear by remember(selectedMonth) { mutableStateOf(selectedMonth.year) }
    val maxMonthForYear = if (pickedYear == maxMonth.year) maxMonth.monthValue else 12

    Column(
        modifier = Modifier.fillMaxWidth().height(232.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (year in maxMonth.year downTo IWARA_MIN_YEAR) {
                val selected = year == pickedYear
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    contentColor =
                        if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        modifier =
                            Modifier.clickable { pickedYear = year }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (month in 1..maxMonthForYear) {
                val candidate = YearMonth.of(pickedYear, month)
                val selected = candidate == selectedMonth
                val monthLabel =
                    remember(month, locale) {
                        if (locale.language == "zh" || locale.language == "ja") "${month}月"
                        else candidate.month.getDisplayName(TextStyle.SHORT, locale)
                    }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color =
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    contentColor =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.labelMedium,
                        modifier =
                            Modifier.clickable { onSelectMonth(candidate) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactRangeCalendarGrid(
    displayMonth: YearMonth,
    todayEpochDay: Long,
    fromEpochDay: Long?,
    toEpochDay: Long?,
    locale: Locale,
    onPickDay: (Long) -> Unit,
) {
    val weekHeaders =
        remember(locale) {
            DayOfWeek.values().map { dayOfWeek ->
                dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
            }
        }
    val firstDay = remember(displayMonth) { displayMonth.atDay(1) }
    val leadingBlanks = firstDay.dayOfWeek.value - 1
    val daysInMonth = displayMonth.lengthOfMonth()
    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
    val rows = totalCells / 7

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekHeaders.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
            }
        }

        for (rowIndex in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (colIndex in 0 until 7) {
                    val cellIndex = rowIndex * 7 + colIndex
                    val dayOfMonth = cellIndex - leadingBlanks + 1
                    if (dayOfMonth !in 1..daysInMonth) {
                        Spacer(modifier = Modifier.weight(1f).height(34.dp))
                    } else {
                        val epochDay = displayMonth.atDay(dayOfMonth).toEpochDay()
                        val isFuture = epochDay > todayEpochDay
                        val isStart = epochDay == fromEpochDay
                        val isEnd = epochDay == toEpochDay
                        val isEndpoint = isStart || isEnd
                        val inRange =
                            fromEpochDay != null &&
                                toEpochDay != null &&
                                epochDay in fromEpochDay..toEpochDay &&
                                fromEpochDay != toEpochDay
                        val isToday = epochDay == todayEpochDay

                        val rangeBandColor =
                            if (inRange) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else Color.Transparent
                        val bandShape =
                            when {
                                isStart -> RoundedCornerShape(topStart = 17.dp, bottomStart = 17.dp)
                                isEnd -> RoundedCornerShape(topEnd = 17.dp, bottomEnd = 17.dp)
                                else -> RoundedCornerShape(0.dp)
                            }

                        Box(
                            modifier =
                                Modifier.weight(1f)
                                    .height(34.dp)
                                    .background(color = rangeBandColor, shape = bandShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(32.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isEndpoint) MaterialTheme.colorScheme.primary
                                            else Color.Transparent
                                        )
                                        .clickable(enabled = !isFuture) { onPickDay(epochDay) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight =
                                        if (isEndpoint || isToday) FontWeight.SemiBold
                                        else FontWeight.Normal,
                                    color =
                                        when {
                                            isEndpoint -> MaterialTheme.colorScheme.onPrimary
                                            isFuture ->
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.35f
                                                )
                                            isToday -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
