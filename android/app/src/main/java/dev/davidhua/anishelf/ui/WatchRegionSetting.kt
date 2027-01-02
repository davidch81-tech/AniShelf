package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun WatchRegionSetting(region: String, onChange: (String) -> Unit) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    fun name(code: String) = Locale("", code).getDisplayCountry(locale).ifBlank { code }
    val system = locale.country.takeIf(String::isNotBlank)?.let(::name)
    SettingAction(
        "默认国家或地区",
        if (region.isBlank()) listOfNotNull("跟随系统", system).joinToString(" · ") else name(region),
    ) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("默认国家或地区") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("搜索国家或地区") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("跟随系统") },
                            supportingContent = { system?.let { Text(it) } },
                            modifier = Modifier.clickable { onChange(""); open = false },
                        )
                    }
                    items(Locale.getISOCountries().filter {
                        it.contains(query.trim(), true) || name(it).contains(query.trim(), true)
                    }.sortedBy(::name)) { code ->
                        ListItem(
                            headlineContent = { Text(name(code)) },
                            modifier = Modifier.clickable { onChange(code); open = false },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("取消") } },
    )
}
