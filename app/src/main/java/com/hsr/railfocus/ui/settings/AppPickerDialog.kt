package com.hsr.railfocus.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import com.hsr.railfocus.util.protectedFocusPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 已安装应用信息模型
 */
data class AppItem(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val iconBitmap: ImageBitmap?,
)

/**
 * 应用列表与图标加载器（单例缓存）
 */
object AppListLoader {
    @Volatile
    private var cachedAppsRef: java.lang.ref.SoftReference<List<AppItem>>? = null

    suspend fun getInstalledApps(context: Context, refresh: Boolean = false): List<AppItem> = withContext(Dispatchers.IO) {
        if (!refresh) cachedAppsRef?.get()?.let { return@withContext it }

        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val loadedMap = mutableMapOf<String, AppItem>()

        for (resolveInfo in resolveInfos) {
            try {
                val appInfo = resolveInfo.activityInfo.applicationInfo
                val pkgName = appInfo.packageName
                if (loadedMap.containsKey(pkgName)) continue

                val label = resolveInfo.loadLabel(pm).toString()
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val iconDrawable = resolveInfo.loadIcon(pm)
                val bitmap = drawableToBitmap(iconDrawable)?.asImageBitmap()

                loadedMap[pkgName] = AppItem(
                    packageName = pkgName,
                    appName = label,
                    isSystemApp = isSystem,
                    iconBitmap = bitmap,
                )
            } catch (_: Exception) {
            }
        }

        val sortedList = loadedMap.values.sortedWith(
            compareBy<AppItem> { it.isSystemApp }
                .thenBy { it.appName.lowercase() }
        )

        cachedAppsRef = java.lang.ref.SoftReference(sortedList)
        sortedList
    }

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceIn(48, 128) else 96
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceIn(48, 128) else 96
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}

enum class AppCategoryFilter {
    ALL,
    SELECTED,
    USER,
    SYSTEM,
}

/**
 * 场景通知与暂停应用共用选择器，分别提交各自的名单。
 */
@Composable
fun AppPickerDialog(
    initialSelectedPackages: Set<String>,
    forPause: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    var selectedPackages by rememberSaveable { mutableStateOf(initialSelectedPackages) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var currentFilter by rememberSaveable { mutableStateOf(AppCategoryFilter.ALL) }

    val appListState = produceState<List<AppItem>?>(initialValue = null, forPause) {
        val installed = AppListLoader.getInstalledApps(context, refresh = forPause)
        if (forPause) {
            val excluded = withContext(Dispatchers.IO) { context.protectedFocusPackages() }
            // 设备上暂时不可见的旧应用仍保留在名单里，除非用户主动清空。
            selectedPackages = selectedPackages - excluded
            value = installed.filterNot { it.packageName in excluded }
        } else {
            value = installed
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RailSmoothShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. 极简顶栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 18.dp, top = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(if (forPause) R.string.scene_pause_picker else R.string.settings_app_picker_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(if (forPause) R.string.scene_pause_picker_hint else R.string.settings_app_picker_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val closeSource = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        interactionSource = closeSource,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .railPress(closeSource, CircleShape, pressedScale = 0.965f),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.settings_cancel),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // 2. 胶囊无边框搜索栏
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(48.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_app_picker_search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                singleLine = true,
                                cursorBrush = SolidColor(colors.primary),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            val clearSource = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = { searchQuery = "" },
                                interactionSource = clearSource,
                                modifier = Modifier
                                    .size(28.dp)
                                    .railPress(clearSource, CircleShape, pressedScale = 0.95f),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "清空搜索",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3. 分类过滤胶囊（无边框色调切换）
                val allApps = appListState.value ?: emptyList()
                val unavailable = stringResource(R.string.scene_pause_unavailable)
                val categoryApps = remember(allApps, currentFilter, selectedPackages, unavailable) {
                    when (currentFilter) {
                        AppCategoryFilter.ALL -> allApps
                        AppCategoryFilter.USER -> allApps.filterNot { it.isSystemApp }
                        AppCategoryFilter.SYSTEM -> allApps.filter { it.isSystemApp }
                        AppCategoryFilter.SELECTED -> {
                            // 旧名单中的应用可能暂时不可见，仍允许在「已选」里逐项取消。
                            val missing = selectedPackages.toMutableSet()
                            val visible = allApps.filter { missing.remove(it.packageName) }
                            visible + missing.map { AppItem(it, unavailable, isSystemApp = false, iconBitmap = null) }
                        }
                    }
                }
                val filteredApps = remember(categoryApps, searchQuery) {
                    val query = searchQuery.trim()
                    if (query.isEmpty()) categoryApps else categoryApps.filter { app ->
                        app.appName.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val filterTabs = listOf(
                        AppCategoryFilter.ALL to "${stringResource(R.string.settings_app_picker_cat_all)} ${allApps.size}",
                        AppCategoryFilter.SELECTED to "${stringResource(R.string.settings_app_picker_cat_selected)} ${selectedPackages.size}",
                        AppCategoryFilter.USER to "${stringResource(R.string.settings_app_picker_cat_user)} ${allApps.count { !it.isSystemApp }}",
                        AppCategoryFilter.SYSTEM to "${stringResource(R.string.settings_app_picker_cat_system)} ${allApps.count { it.isSystemApp }}",
                    )

                    filterTabs.forEach { (filter, label) ->
                        val isSelected = currentFilter == filter
                        val pillBg by animateColorAsState(
                            targetValue = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                            animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 600f),
                            label = "filter_pill_bg",
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 600f),
                            label = "filter_pill_fg",
                        )
                        val source = remember { MutableInteractionSource() }
                        Surface(
                            selected = isSelected,
                            onClick = { currentFilter = filter },
                            interactionSource = source,
                            modifier = Modifier.railPress(source, CircleShape, pressedScale = 0.965f),
                            shape = CircleShape,
                            color = pillBg,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = pillFg,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                // 统计数量与全选/清空行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_app_picker_count, filteredApps.size),
                        modifier = Modifier.weight(1f).railNumberMotion(filteredApps.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RailTextButton(
                            onClick = {
                                selectedPackages = selectedPackages + filteredApps.map { it.packageName }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_app_picker_select_all),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                        RailTextButton(
                            onClick = {
                                val clearAll = searchQuery.isBlank() &&
                                    (currentFilter == AppCategoryFilter.ALL || currentFilter == AppCategoryFilter.SELECTED)
                                selectedPackages = if (clearAll) emptySet() else {
                                    selectedPackages - filteredApps.map { it.packageName }.toSet()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_app_picker_clear_all),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // 4. 应用列表
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (appListState.value == null) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(34.dp))
                            Text(
                                text = stringResource(R.string.settings_app_picker_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else if (filteredApps.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_app_picker_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val isChecked = selectedPackages.contains(app.packageName)
                                val source = remember { MutableInteractionSource() }
                                val shape = railPressShape(source, if (isChecked) 22.dp else 18.dp)
                                val rowBg by animateColorAsState(
                                    targetValue = if (isChecked) {
                                        colors.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 600f),
                                    label = "app_row_bg",
                                )
                                Surface(
                                    onCheckedChange = { checked ->
                                        selectedPackages = if (!checked) {
                                            selectedPackages - app.packageName
                                        } else {
                                            selectedPackages + app.packageName
                                        }
                                    },
                                    interactionSource = source,
                                    checked = isChecked,
                                    shape = shape,
                                    color = rowBg,
                                    modifier = Modifier.fillMaxWidth().railPress(source, shape),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap,
                                                contentDescription = app.appName,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RailSmoothShape(12.dp)),
                                            )
                                        } else {
                                            Surface(
                                                modifier = Modifier.size(40.dp),
                                                shape = RailSmoothShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Apps,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = app.appName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (app.isSystemApp) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    ) {
                                                        Text(
                                                            text = "系统",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = app.packageName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        // 清爽圆形选中徽标（替代笨重方框 CheckBox）
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isChecked) colors.primary else colors.surfaceContainerHigh
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isChecked) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = colors.onPrimary,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. 底部双胶囊操作栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val cancelSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = onDismiss,
                        interactionSource = cancelSource,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .railPress(cancelSource, CircleShape, pressedScale = 0.965f),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.settings_cancel), fontWeight = FontWeight.Bold)
                    }

                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { onConfirm(selectedPackages) },
                        enabled = appListState.value != null,
                        interactionSource = confirmSource,
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .railPress(confirmSource, CircleShape, pressedScale = 0.965f),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_app_picker_confirm, selectedPackages.size),
                            modifier = Modifier.railNumberMotion(selectedPackages.size),
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}
