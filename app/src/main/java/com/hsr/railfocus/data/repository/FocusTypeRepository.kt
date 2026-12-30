package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.FocusTypeDataAccess
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.FocusName
import com.hsr.railfocus.domain.model.FocusType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 专注类型仓库
 */
@Singleton
class FocusTypeRepository @Inject constructor(
    private val focusTypeDataAccess: FocusTypeDataAccess,
    private val preferences: UserPreferencesRepository,
) {
    /**
     * 获取所有专注类型流，如果数据库为空则初始化默认值
     */
    fun getFocusTypesFlow(): Flow<List<FocusType>> {
        return focusTypeDataAccess.getAllFlow().map { entities ->
            if (entities.isEmpty()) {
                initializeDefaults()
                FocusType.DEFAULT_LIST
            } else {
                entities.map { FocusType.fromEntity(it) }
            }
        }.combine(preferences.pausedAppsByScene) { types, apps ->
            types.map { type -> type.copy(pausedAppPackages = apps[type.id].orEmpty()) }
        }
    }

    /**
     * 初始化默认专注类型
     */
    private suspend fun initializeDefaults() {
        if (focusTypeDataAccess.getCount() == 0) {
            val entities = FocusType.DEFAULT_LIST.mapIndexed { index, focusType ->
                focusType.toEntity(order = index)
            }
            focusTypeDataAccess.insertAll(entities)
        }
    }

    /**
     * 添加或更新专注类型
     */
    suspend fun saveFocusType(focusType: FocusType, order: Int? = null) {
        val previous = focusTypeDataAccess.getById(focusType.id)
        // 旧版长名称只改颜色、通知等设置时保留原文。
        val updated = if (previous?.displayName == focusType.displayName) focusType else {
            require(FocusName.isValid(focusType.displayName))
            focusType.copy(displayName = FocusName.clean(focusType.displayName))
        }
        val targetOrder = order ?: previous?.order ?: focusTypeDataAccess.getCount()
        focusTypeDataAccess.insert(updated.toEntity(targetOrder))
        preferences.setPausedApps(focusType.id, focusType.pausedAppPackages)
    }

    /**
     * 删除专注类型
     */
    suspend fun deleteFocusType(id: String) {
        focusTypeDataAccess.deleteById(id)
        preferences.setPausedApps(id, emptySet())
    }

    /**
     * 清除所有专注类型
     */
    suspend fun clearAll() {
        focusTypeDataAccess.deleteAll()
        preferences.clearPausedApps()
        initializeDefaults()
    }
}
