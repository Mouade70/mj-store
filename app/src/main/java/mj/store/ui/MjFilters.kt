package mj.store.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orion.store.data.AppItem

/** Improved filtering (v3.2.0): sort + rating/downloads/size/recency/hide-installed. */
enum class MjSort(val label: String) {
    POPULAR("Popular"), RATING("Top rated"), DOWNLOADS("Most downloaded"),
    SMALLEST("Smallest"), UPDATED("Recently updated"), NAME("Name A–Z"),
}

data class MjFilter(
    val sort: MjSort = MjSort.POPULAR,
    val minStars: Int = 0,
    val hideInstalled: Boolean = false,
    val maxSizeMb: Int = 0, // 0 = any
)

fun AppItem.sizeBytes(): Long =
    variants.mapNotNull { it.size }.maxOrNull()
        ?: availableVersions.flatMap { it.variants }.mapNotNull { it.size }.maxOrNull()
        ?: parseSize(size)

private fun parseSize(s: String): Long {
    val m = Regex("""([\d.]+)\s*(KB|MB|GB)""", RegexOption.IGNORE_CASE).find(s) ?: return 0
    val v = m.groupValues[1].toDoubleOrNull() ?: return 0
    return (v * when (m.groupValues[2].uppercase()) {
        "GB" -> 1_000_000_000; "MB" -> 1_000_000; else -> 1_000
    }).toLong()
}

fun List<AppItem>.mjFiltered(f: MjFilter, installed: Set<String>): List<AppItem> {
    var out = this
    if (f.hideInstalled) out = out.filter { it.id !in installed }
    if (f.minStars > 0) out = out.filter { (it.stars ?: 0) >= f.minStars }
    if (f.maxSizeMb > 0) out = out.filter {
        val b = it.sizeBytes(); b == 0L || b <= f.maxSizeMb * 1_000_000L
    }
    return when (f.sort) {
        MjSort.POPULAR -> out.sortedByDescending { (it.downloadCount ?: 0) + (it.stars ?: 0) * 100L }
        MjSort.RATING -> out.sortedByDescending { it.stars ?: 0 }
        MjSort.DOWNLOADS -> out.sortedByDescending { it.downloadCount ?: 0L }
        MjSort.SMALLEST -> out.sortedBy { it.sizeBytes().takeIf { b -> b > 0 } ?: Long.MAX_VALUE }
        MjSort.UPDATED -> out.sortedByDescending {
            it.availableVersions.maxOfOrNull { v -> v.date } ?: ""
        }
        MjSort.NAME -> out.sortedBy { it.name.lowercase() }
    }
}

@Composable
fun MjFilterBar(filter: MjFilter, onChange: (MjFilter) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState())
            .padding(horizontal = Mj.Margin, vertical = Mj.Space4),
        horizontalArrangement = Arrangement.spacedBy(Mj.Space8),
    ) {
        MjSort.entries.forEach { sort ->
            FilterChip(sort.label, filter.sort == sort, Role.RadioButton) { onChange(filter.copy(sort = sort)) }
        }
        FilterChip("Hide installed", filter.hideInstalled) {
            onChange(filter.copy(hideInstalled = !filter.hideInstalled))
        }
        FilterChip("1K+ stars", filter.minStars >= 1000) {
            onChange(filter.copy(minStars = if (filter.minStars >= 1000) 0 else 1000))
        }
        FilterChip("Under 50 MB", filter.maxSizeMb == 50) {
            onChange(filter.copy(maxSizeMb = if (filter.maxSizeMb == 50) 0 else 50))
        }
    }
}

@Composable
private fun FilterChip(
    label: String, selected: Boolean, role: Role = Role.Checkbox, onClick: () -> Unit,
) {
    val c = LocalMj.current
    val bg by animateColorAsState(if (selected) c.pillBg else c.chipBg, label = "fchip")
    Box(
        Modifier.height(Mj.TouchTarget)
            .pressScale(label = label, role = role, selected = selected, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.clip(CircleShape).background(bg)
                .padding(horizontal = Mj.Space16, vertical = Mj.Space8),
        ) {
            Text(
                label, fontSize = Mj.TextCaption, fontWeight = FontWeight.SemiBold, maxLines = 1,
                color = if (selected) (if (c.dark) Color.Black else Color.White) else c.ink,
            )
        }
    }
}
