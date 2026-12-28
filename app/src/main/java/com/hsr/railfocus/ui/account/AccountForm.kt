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

/** 顶栏先响应返回，输入框、头像和选项在容器展开时分帧准备。 */
@Composable
internal fun AccountForm(
    modifier: Modifier,
    padding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {
    RailTransitionContent(modifier) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}
