package com.nurababy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nurababy.app.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun SleepCalendarCard(
    month: YearMonth,
    markedDays: Set<LocalDate>,
    selectedDay: LocalDate?,
    onMonthChange: (YearMonth) -> Unit,
    onDaySelected: (LocalDate?) -> Unit
) {
    val monthFormatter = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()) }
    val weekDayLabels = remember {
        listOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY
        ).map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
                    Text(stringResource(R.string.calendar_previous_month))
                }
                Text(
                    text = month.format(monthFormatter)
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
                    Text(stringResource(R.string.calendar_next_month))
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekDayLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            monthRows(month).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        if (day == null) {
                            Box(modifier = Modifier.weight(1f).height(44.dp))
                        } else {
                            CalendarDayCell(
                                day = day,
                                selected = day == selectedDay,
                                marked = day in markedDays,
                                modifier = Modifier.weight(1f),
                                onClick = { onDaySelected(if (day == selectedDay) null else day) }
                            )
                        }
                    }
                }
            }
            if (selectedDay != null) {
                TextButton(onClick = { onDaySelected(null) }) {
                    Text(stringResource(R.string.calendar_show_all_days))
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    day: LocalDate,
    selected: Boolean,
    marked: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val description = if (marked) {
        stringResource(R.string.calendar_day_with_records, day.toDateLabel())
    } else {
        day.toDateLabel()
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.dayOfMonth.toString(),
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium
            )
            if (marked) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary
                        )
                )
            }
        }
    }
}
