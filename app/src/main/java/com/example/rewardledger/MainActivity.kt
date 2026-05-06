package com.example.rewardledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rewardledger.data.AwardTypes
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import com.example.rewardledger.ui.ImportMode
import com.example.rewardledger.ui.MainViewModel
import com.example.rewardledger.ui.RewardForm
import com.example.rewardledger.util.DateUtils
import com.example.rewardledger.util.RecordRules

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                RewardLedgerApp(viewModel)
            }
        }
    }
}

private sealed interface Screen {
    data object Pending : Screen
    data object Add : Screen
    data object All : Screen
    data object Settings : Screen
    data class Detail(val id: Long) : Screen
    data class Edit(val id: Long) : Screen
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RewardLedgerApp(viewModel: MainViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    var screen by remember { mutableStateOf<Screen>(Screen.Pending) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (screen) {
                            Screen.Pending -> "待核销"
                            Screen.Add -> "新增中奖记录"
                            Screen.All -> "全部记录"
                            Screen.Settings -> "设置"
                            is Screen.Detail -> "记录详情"
                            is Screen.Edit -> "修改记录"
                        }
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (screen !is Screen.Detail && screen !is Screen.Edit) {
                NavigationBar {
                    NavigationBarItem(
                        selected = screen == Screen.Pending,
                        onClick = { screen = Screen.Pending },
                        label = { Text("待核销") },
                        icon = { Text("验") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Add,
                        onClick = { screen = Screen.Add },
                        label = { Text("新增") },
                        icon = { Text("+") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.All,
                        onClick = { screen = Screen.All },
                        label = { Text("全部") },
                        icon = { Text("录") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Settings,
                        onClick = { screen = Screen.Settings },
                        label = { Text("设置") },
                        icon = { Text("设") },
                    )
                }
            }
        }
    ) { padding ->
        Surface(Modifier.padding(padding).fillMaxSize()) {
            when (val current = screen) {
                Screen.Pending -> PendingScreen(viewModel) { screen = Screen.Detail(it) }
                Screen.Add -> RecordFormScreen(
                    initial = RewardForm(awardType = AwardTypes.DAILY),
                    saveText = "保存",
                    onBack = { screen = Screen.Pending },
                    onSave = { form -> viewModel.addRecord(form) { screen = Screen.Detail(it) } },
                )
                Screen.All -> AllRecordsScreen(viewModel) { screen = Screen.Detail(it) }
                Screen.Settings -> SettingsScreen(viewModel)
                is Screen.Detail -> DetailScreen(
                    id = current.id,
                    viewModel = viewModel,
                    onBack = { screen = Screen.Pending },
                    onEdit = { screen = Screen.Edit(current.id) },
                    onDeleted = { screen = Screen.Pending },
                )
                is Screen.Edit -> EditScreen(
                    id = current.id,
                    viewModel = viewModel,
                    onBack = { screen = Screen.Detail(current.id) },
                )
            }
        }
    }
}

@Composable
private fun PendingScreen(viewModel: MainViewModel, onOpen: (Long) -> Unit) {
    LaunchedEffect(Unit) { viewModel.expireUnused() }
    val records by viewModel.pendingRecords.collectAsStateWithLifecycle()
    val query by viewModel.pendingQuery.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SearchField(value = query, onValueChange = { viewModel.pendingQuery.value = it })
        Spacer(Modifier.height(12.dp))
        if (records.isEmpty()) {
            EmptyText("暂无待核销记录")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(records, key = { it.id }) { record ->
                    RewardCard(record, onClick = { onOpen(record.id) })
                }
            }
        }
    }
}

@Composable
private fun AllRecordsScreen(viewModel: MainViewModel, onOpen: (Long) -> Unit) {
    LaunchedEffect(Unit) { viewModel.expireUnused() }
    val records by viewModel.allRecords.collectAsStateWithLifecycle()
    val query by viewModel.allQuery.collectAsStateWithLifecycle()
    val status by viewModel.statusFilter.collectAsStateWithLifecycle()
    val awardType by viewModel.awardFilter.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SearchField(value = query, onValueChange = { viewModel.allQuery.value = it })
        Spacer(Modifier.height(10.dp))
        ChipRow(
            selected = status,
            values = listOf("") + RecordStatuses.all,
            label = { if (it.isEmpty()) "全部状态" else it },
            onSelected = { viewModel.statusFilter.value = it },
        )
        Spacer(Modifier.height(8.dp))
        ChipRow(
            selected = awardType,
            values = listOf("") + AwardTypes.all,
            label = { if (it.isEmpty()) "全部奖项" else it },
            onSelected = { viewModel.awardFilter.value = it },
        )
        Spacer(Modifier.height(12.dp))
        if (records.isEmpty()) {
            EmptyText("暂无记录")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(records, key = { it.id }) { record ->
                    RewardCard(record, showStatus = true, onClick = { onOpen(record.id) })
                }
            }
        }
    }
}

@Composable
private fun DetailScreen(
    id: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
) {
    LaunchedEffect(id) { viewModel.expireUnused() }
    val record by viewModel.recordFlow(id).collectAsStateWithLifecycle(initialValue = null)
    var confirmRedeem by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (record == null) {
        EmptyText("记录不存在")
        return
    }
    val item = record!!
    val canRedeem = RecordRules.canRedeem(item, System.currentTimeMillis())

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(onClick = onBack) { Text("返回") }
        DetailRow("微信昵称", item.nickname)
        DetailRow("奖项类型", item.awardType)
        DetailRow("奖品内容", item.prizeContent)
        DetailRow("中奖日期", DateUtils.formatDate(item.winDate))
        DetailRow("有效期截止日期", DateUtils.formatDate(item.expireDate))
        DetailRow("当前状态", item.status)
        if (item.usedAt != null) DetailRow("核销时间", DateUtils.formatDateTime(item.usedAt))
        DetailRow("备注", item.note.orEmpty().ifEmpty { "无" })
        DetailRow("创建时间", DateUtils.formatDateTime(item.createdAt))
        DetailRow("更新时间", DateUtils.formatDateTime(item.updatedAt))
        Spacer(Modifier.height(8.dp))
        if (canRedeem) {
            Button(
                onClick = { confirmRedeem = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("确认核销") }
        }
        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("修改记录") }
        OutlinedButton(
            enabled = item.status != RecordStatuses.USED && item.status != RecordStatuses.CANCELED,
            onClick = { confirmCancel = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("取消记录") }
        OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text("删除记录")
        }
    }

    if (confirmRedeem) {
        ConfirmDialog(
            text = "确认该顾客已经到店使用奖品？",
            onDismiss = { confirmRedeem = false },
            onConfirm = {
                confirmRedeem = false
                viewModel.redeem(item.id)
            },
        )
    }
    if (confirmCancel) {
        ConfirmDialog(
            text = "确认取消这条中奖记录？",
            onDismiss = { confirmCancel = false },
            onConfirm = {
                confirmCancel = false
                viewModel.cancel(item.id)
            },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            text = "删除后无法恢复，确认删除这条记录？",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                viewModel.delete(item, onDeleted)
            },
        )
    }
}

@Composable
private fun EditScreen(id: Long, viewModel: MainViewModel, onBack: () -> Unit) {
    val record by viewModel.recordFlow(id).collectAsStateWithLifecycle(initialValue = null)
    if (record == null) {
        EmptyText("记录不存在")
        return
    }
    val item = record!!
    RecordFormScreen(
        initial = RewardForm(
            nickname = item.nickname,
            awardType = item.awardType,
            prizeContent = item.prizeContent,
            winDate = item.winDate,
            expireDate = item.expireDate,
            note = item.note.orEmpty(),
        ),
        saveText = "保存修改",
        onBack = onBack,
        onSave = { form -> viewModel.updateRecord(item, form, onBack) },
    )
}

@Composable
private fun SettingsScreen(viewModel: MainViewModel) {
    var importMode by remember { mutableStateOf<ImportMode?>(null) }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showImportTip by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri -> uri?.let(viewModel::exportTo) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && importMode == ImportMode.Overwrite) {
            pendingImportUri = uri
            showOverwriteConfirm = true
        } else if (uri != null && importMode == ImportMode.Merge) {
            viewModel.importFrom(uri, ImportMode.Merge)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = {
                exportLauncher.launch("reward_ledger_backup_${DateUtils.backupTimestamp()}.xlsx")
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("导出 Excel 备份") }
        OutlinedButton(
            onClick = { showImportTip = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("导入 Excel 备份") }
        Text("数据只保存在本机；导入覆盖前请先导出现有数据。", color = Color.Gray)
    }

    if (showImportTip) {
        AlertDialog(
            onDismissRequest = { showImportTip = false },
            title = { Text("导入备份") },
            text = { Text("导入备份前，建议先导出现有数据。导入操作可能覆盖或合并当前数据。") },
            confirmButton = {
                TextButton(onClick = {
                    showImportTip = false
                    importMode = ImportMode.Merge
                    importLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                }) { Text("合并导入") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showImportTip = false }) { Text("取消") }
                    TextButton(onClick = {
                        showImportTip = false
                        importMode = ImportMode.Overwrite
                        importLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    }) { Text("覆盖导入") }
                }
            },
        )
    }
    if (showOverwriteConfirm && pendingImportUri != null) {
        ConfirmDialog(
            text = "覆盖导入会清空当前数据库后导入备份。确认继续？",
            onDismiss = {
                showOverwriteConfirm = false
                pendingImportUri = null
            },
            onConfirm = {
                showOverwriteConfirm = false
                pendingImportUri?.let { viewModel.importFrom(it, ImportMode.Overwrite) }
                pendingImportUri = null
            },
        )
    }
}

@Composable
private fun RewardCard(record: RewardRecord, showStatus: Boolean = false, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(record.nickname, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (showStatus) Text(record.status, color = statusColor(record.status))
            }
            Text("${record.awardType} · ${record.prizeContent}", maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("中奖 ${DateUtils.formatDate(record.winDate)}", color = Color.Gray)
                Text("截止 ${DateUtils.formatDate(record.expireDate)}", color = expiryColor(record))
            }
            val tip = expiryTip(record)
            if (tip.isNotEmpty()) Text(tip, color = expiryColor(record), fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordFormScreen(
    initial: RewardForm,
    saveText: String,
    onBack: () -> Unit,
    onSave: (RewardForm) -> Unit,
) {
    var form by remember(initial) { mutableStateOf(initial) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = onBack) { Text("返回") }
        OutlinedTextField(
            value = form.nickname,
            onValueChange = { form = form.copy(nickname = it) },
            label = { Text("微信昵称 *") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        DropdownField(
            label = "奖项类型 *",
            value = form.awardType,
            options = AwardTypes.all,
            onSelected = { form = form.copy(awardType = it) },
        )
        OutlinedTextField(
            value = form.prizeContent,
            onValueChange = { form = form.copy(prizeContent = it) },
            label = { Text("奖品内容 *") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        DateField("中奖日期 *", form.winDate) { form = form.copy(winDate = DateUtils.startOfDay(it)) }
        DateField("有效期截止日期 *", form.expireDate) { form = form.copy(expireDate = DateUtils.endOfDay(it)) }
        OutlinedTextField(
            value = form.note,
            onValueChange = { form = form.copy(note = it) },
            label = { Text("备注") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        Button(onClick = { onSave(form) }, modifier = Modifier.fillMaxWidth()) {
            Text(saveText)
        }
    }
}

@Composable
private fun DropdownField(label: String, value: String, options: List<String>, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (value.isEmpty()) label else "$label：$value")
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: Long, onSelected: (Long) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label：${DateUtils.formatDate(value)}")
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = DateUtils.startOfDay(value))
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let(onSelected)
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("搜索微信昵称、奖品或备注") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}

@Composable
private fun ChipRow(
    selected: String,
    values: List<String>,
    label: (String) -> String,
    onSelected: (String) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEach { value ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelected(value) },
                label = { Text(label(value)) },
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Color.Gray, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EmptyText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Color.Gray)
    }
}

@Composable
private fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("请确认") },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("确认") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun statusColor(status: String): Color = when (status) {
    RecordStatuses.USED -> Color(0xFF1B7F46)
    RecordStatuses.EXPIRED -> Color(0xFFB3261E)
    RecordStatuses.CANCELED -> Color.Gray
    else -> Color(0xFF006C9C)
}

private fun expiryColor(record: RewardRecord): Color = when {
    record.status != RecordStatuses.UNUSED -> Color.Gray
    record.expireDate < System.currentTimeMillis() -> Color(0xFFB3261E)
    DateUtils.formatDate(record.expireDate) == DateUtils.formatDate(System.currentTimeMillis()) -> Color(0xFF9A5B00)
    else -> Color.Gray
}

private fun expiryTip(record: RewardRecord): String = when {
    record.status != RecordStatuses.UNUSED -> ""
    record.expireDate < System.currentTimeMillis() -> "已过期"
    DateUtils.formatDate(record.expireDate) == DateUtils.formatDate(System.currentTimeMillis()) -> "今日到期"
    else -> ""
}
