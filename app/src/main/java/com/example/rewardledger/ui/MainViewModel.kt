package com.example.rewardledger.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.rewardledger.data.AppDatabase
import com.example.rewardledger.data.RecordStatuses
import com.example.rewardledger.data.RewardRecord
import com.example.rewardledger.repository.RewardRepository
import com.example.rewardledger.util.DateUtils
import com.example.rewardledger.util.RecordRules
import com.example.rewardledger.util.RewardExcel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RewardForm(
    val nickname: String = "",
    val awardType: String = "",
    val prizeContent: String = "",
    val winDate: Long = DateUtils.startOfToday(),
    val expireDate: Long = DateUtils.endOfDay(System.currentTimeMillis()),
    val note: String = "",
)

enum class ImportMode {
    Overwrite,
    Merge,
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RewardRepository(AppDatabase.get(application))
    private val resolver = application.contentResolver

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    val pendingQuery = MutableStateFlow("")
    val allQuery = MutableStateFlow("")
    val statusFilter = MutableStateFlow("")
    val awardFilter = MutableStateFlow("")
    private val allFilterKey = MutableStateFlow(Triple("", "", ""))

    val pendingRecords: StateFlow<List<RewardRecord>> = pendingQuery
        .flatMapLatest { repository.observePending(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allRecords: StateFlow<List<RewardRecord>> = allFilterKey
        .flatMapLatest { (query, status, awardType) -> repository.observeAll(query, status, awardType) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        expireUnused()
        viewModelScope.launch {
            allQuery.collect { syncAllFilterKey() }
        }
        viewModelScope.launch {
            statusFilter.collect { syncAllFilterKey() }
        }
        viewModelScope.launch {
            awardFilter.collect { syncAllFilterKey() }
        }
    }

    fun recordFlow(id: Long) = repository.observeById(id)

    fun expireUnused() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.expireUnused()
            }
        }
    }

    fun addRecord(form: RewardForm, onSaved: (Long) -> Unit) {
        val error = validate(form)
        if (error != null) {
            _messages.tryEmit(error)
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = withContext(Dispatchers.IO) {
                repository.add(
                    RewardRecord(
                        nickname = form.nickname.trim(),
                        awardType = form.awardType,
                        prizeContent = form.prizeContent.trim(),
                        winDate = DateUtils.startOfDay(form.winDate),
                        expireDate = DateUtils.endOfDay(form.expireDate),
                        note = form.note.trim().ifEmpty { null },
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            }
            _messages.emit("保存成功")
            onSaved(id)
        }
    }

    fun updateRecord(record: RewardRecord, form: RewardForm, onSaved: () -> Unit) {
        val error = validate(form)
        if (error != null) {
            _messages.tryEmit(error)
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                repository.update(
                    record.copy(
                        nickname = form.nickname.trim(),
                        awardType = form.awardType,
                        prizeContent = form.prizeContent.trim(),
                        winDate = DateUtils.startOfDay(form.winDate),
                        expireDate = DateUtils.endOfDay(form.expireDate),
                        note = form.note.trim().ifEmpty { null },
                        updatedAt = now,
                    )
                )
            }
            _messages.emit("修改成功")
            onSaved()
        }
    }

    fun redeem(id: Long) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                repository.redeem(id)
            }
            _messages.emit(if (success) "核销成功" else "该记录当前不能核销")
        }
    }

    fun cancel(id: Long) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                repository.cancel(id)
            }
            _messages.emit(if (success) "已取消记录" else "已使用记录不能取消")
        }
    }

    fun delete(record: RewardRecord, onDeleted: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.delete(record)
            }
            _messages.emit("删除成功")
            onDeleted()
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val records = repository.getAll()
                    resolver.openOutputStream(uri)?.use { output ->
                        RewardExcel.write(records, output)
                    } ?: error("无法打开保存位置")
                }
            }.onSuccess {
                _messages.emit("导出成功")
            }.onFailure {
                _messages.emit(it.message ?: "导出失败")
            }
        }
    }

    fun importFrom(uri: Uri, mode: ImportMode) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val records = resolver.openInputStream(uri)?.use(RewardExcel::read)
                        ?: error("无法打开文件")
                    if (mode == ImportMode.Overwrite) {
                        repository.replaceAllImported(records)
                        "覆盖导入成功，共导入${records.size}条"
                    } else {
                        val result = repository.mergeImported(records)
                        "合并导入成功，新增${result.inserted}条，跳过重复${result.skipped}条"
                    }
                }
            }.onSuccess { text ->
                expireUnused()
                _messages.emit(text)
            }.onFailure {
                _messages.emit(
                    if (it is IllegalArgumentException) {
                        it.message ?: "Excel格式不正确，请选择由本App导出的备份文件。"
                    } else {
                        "导入失败：${it.message ?: "未知错误"}"
                    }
                )
            }
        }
    }

    private fun validate(form: RewardForm): String? = when {
        form.nickname.trim().isEmpty() -> "请填写微信昵称"
        form.awardType.isEmpty() -> "请选择奖项类型"
        form.prizeContent.trim().isEmpty() -> "请填写奖品内容"
        !RecordRules.isValidPeriod(form.winDate, form.expireDate) -> "有效期不能早于中奖日期"
        else -> null
    }

    private fun syncAllFilterKey() {
        allFilterKey.value = Triple(allQuery.value, statusFilter.value, awardFilter.value)
    }
}
