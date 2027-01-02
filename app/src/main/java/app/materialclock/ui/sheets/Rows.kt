@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.materialclock.ui.sheets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
private fun rowColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
)

@Composable
private fun rowShapes() = ListItemDefaults.segmentedShapes(
    0, 1,
    ListItemDefaults.shapes(
        shape = MaterialTheme.shapes.large,
        pressedShape = MaterialTheme.shapes.extraLargeIncreased,
        focusedShape = MaterialTheme.shapes.large,
        hoveredShape = MaterialTheme.shapes.extraLarge,
    ),
)

private val rowModifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)

@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SegmentedListItem(
        onClick = { onChange(!checked) },
        content = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                thumbContent = {
                    Icon(
                        if (checked) Icons.Filled.Check else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
        colors = rowColors(),
        shapes = rowShapes(),
        modifier = rowModifier,
    )
}

/**
 * Hàng chọn một giá trị. Từ 4 lựa chọn trở xuống thì hiện nhóm nút nối liền ngay trong hàng,
 * nhiều hơn thì mở hộp thoại.
 */
@Composable
fun <T> ChoiceRow(
    title: String,
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    forceDialog: Boolean = false,
) {
    if (options.size <= 4 && !forceDialog) {
        SegmentedListItem(
            onClick = {},
            content = { Text(title) },
            supportingContent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    options.forEachIndexed { i, option ->
                        ToggleButton(
                            checked = option == value,
                            onCheckedChange = { onSelect(option) },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        ) { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            },
            colors = rowColors(),
            shapes = rowShapes(),
            modifier = rowModifier,
        )
        return
    }
    var open by remember { mutableStateOf(false) }
    SegmentedListItem(
        onClick = { open = true },
        content = { Text(title) },
        supportingContent = { Text(label(value)) },
        colors = rowColors(),
        shapes = rowShapes(),
        modifier = rowModifier,
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { open = false }) { Text(stringResource(app.materialclock.R.string.cancel)) } },
            title = { Text(title) },
            text = {
                Column(
                    Modifier.selectableGroup()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = option == value, role = Role.RadioButton, onClick = { onSelect(option); open = false })
                                .padding(vertical = 10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = option == value, onClick = null)
                            Text(label(option), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
        )
    }
}

/** Hàng mở ra thứ khác (hộp chọn của hệ thống, trang con). */
@Composable
fun NavigateRow(title: String, subtitle: String?, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        content = { Text(title) },
        // Cho xuống dòng: mô tả cố định (Quyền riêng tư, Crowdin…) dài hơn một dòng. Tên nhạc chuông
        // quá dài vẫn bị cắt bằng dấu "…" sau 4 dòng thay vì làm hàng phình ra.
        supportingContent = subtitle?.let { { Text(it, maxLines = 4, overflow = TextOverflow.Ellipsis) } },
        colors = rowColors(),
        shapes = rowShapes(),
        modifier = rowModifier,
    )
}

@Composable
fun SheetTitle(text: String, compact: Boolean = false) {
    Text(
        text,
        // Tên menu ("Cài đặt") giữ kiểu giãn rộng; tiêu đề nhóm dùng bản thu hẹp cho khỏi xuống dòng
        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmallEmphasized,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}
