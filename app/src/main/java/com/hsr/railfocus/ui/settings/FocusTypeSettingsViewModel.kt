package com.hsr.railfocus.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.R
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.domain.repository.PermissionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 场景编辑单独订阅自己的数据，打开时无需初始化设置页的同步和更新检查。 */
@HiltViewModel
class FocusTypeSettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val scenes: FocusTypeRepository,
    private val permissions: PermissionRepository,
) : ViewModel() {
    val focusTypes = scenes.getFocusTypesFlow()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val missing = MutableStateFlow<List<PermissionType>>(emptyList())
    private var permissionCheck: Job? = null
    val missingPermissions = missing.asStateFlow()

    fun refreshPermissions() {
        permissionCheck?.cancel()
        permissionCheck = viewModelScope.launch {
            missing.value = withContext(Dispatchers.IO) {
                listOf(PermissionType.USAGE_STATS, PermissionType.SYSTEM_ALERT_WINDOW)
                    .filterNot { permissions.checkSpecialPermission(it) }
            }
        }
    }

    fun requestPausePermission(type: PermissionType) {
        viewModelScope.launch {
            try {
                permissions.requestSpecialPermission(type)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.scene_pause_permission_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun saveFocusType(focusType: FocusType) {
        viewModelScope.launch { scenes.saveFocusType(focusType) }
    }

    fun deleteFocusType(id: String) {
        viewModelScope.launch { scenes.deleteFocusType(id) }
    }
}
