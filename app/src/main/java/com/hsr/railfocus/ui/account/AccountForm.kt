package com.hsr.railfocus.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.RailTransitionContent

/** 身份卡或登录方式跟随标题出现。其余控件在同一滚动区域内向下追加，首项位置不变。 */
@Composable
internal fun AccountForm(
    modifier: Modifier,
    padding: PaddingValues,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = Arrangement.spacedBy(16.dp)
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
        verticalArrangement = spacing,
    ) {
        header()
        RailTransitionContent {
            Column(verticalArrangement = spacing, content = content)
        }
    }
}
