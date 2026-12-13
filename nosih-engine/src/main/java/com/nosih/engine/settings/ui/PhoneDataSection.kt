package com.nosih.engine.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.nosih.engine.NosihEngineApp
import com.nosih.engine.R
import com.nosih.engine.ui.components.ListRow
import com.nosih.engine.ui.components.RowChevron
import com.nosih.engine.ui.components.RowValue
import com.nosih.engine.ui.theme.MikaIcons

/**
 * 手机数据(短信、通话记录、联系人…)一行,放在「Mika 怎么操作手机」组里:能不能直接读只看内置助手。
 * 权限不用用户点:助手一连上就在后台补齐([com.nosih.engine.cap.phonedata.PhoneDataAutoGrant]),用到时也会先补;
 * 没连上时写清要先连,点了去内置助手页。
 */
@Composable
fun PhoneDataRow(helperReady: Boolean, onOpenHelper: () -> Unit) {
    val phoneData = (LocalContext.current.applicationContext as NosihEngineApp).phoneData
    val groups = remember { phoneData.status().keys.toList() }
    val names = groups.take(2).map { accessName(it) }.joinToString(stringResource(R.string.phone_data_list_separator))
    ListRow(
        MikaIcons.Data, stringResource(R.string.phone_data_group),
        if (helperReady) stringResource(R.string.phone_data_summary, names, groups.size) else stringResource(R.string.phone_data_needs_helper),
        onClick = if (helperReady) null else onOpenHelper,
        modifier = Modifier.testTag("phone-data"),
    ) {
        if (helperReady) RowValue(stringResource(R.string.phone_data_ready)) else RowChevron()
    }
}

/** 一组手机数据给用户看的名字;[key] 是内部的组名(`Access.name`),不直接显示。认不出的新组退回组名。 */
@Composable
private fun accessName(key: String): String = when (key) {
    "Sms" -> stringResource(R.string.phone_data_access_sms)
    "CallLog" -> stringResource(R.string.phone_data_access_calllog)
    "Contacts" -> stringResource(R.string.phone_data_access_contacts)
    "Calendar" -> stringResource(R.string.phone_data_access_calendar)
    "Media" -> stringResource(R.string.phone_data_access_media)
    "Location" -> stringResource(R.string.phone_data_access_location)
    "Usage" -> stringResource(R.string.phone_data_access_usage)
    "Apps" -> stringResource(R.string.phone_data_access_apps)
    "Phone" -> stringResource(R.string.phone_data_access_phone)
    "Settings" -> stringResource(R.string.phone_data_access_settings)
    "Health" -> stringResource(R.string.phone_data_access_health)
    else -> key
}
