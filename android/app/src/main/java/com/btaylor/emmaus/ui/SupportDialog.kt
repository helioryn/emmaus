package com.btaylor.emmaus.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.Support

/**
 * A quiet invitation, not a gate: nothing is locked behind it and it never
 * appears on its own. Reached from Settings only.
 */
@Composable
fun SupportDialog(vm: AppViewModel, onClose: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current

    fun open(url: String) {
        vm.openUrl(context, url)
    }

    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                stringResource(R.string.support_title),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.support_body),
                color = c.ink.copy(alpha = 0.88f),
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            if (Support.hasDonationPage) {
                Image(
                    painter = painterResource(R.drawable.paypal_qr),
                    contentDescription = stringResource(R.string.support_donate),
                    modifier = Modifier
                        .size(132.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { open(Support.DONATION_URL) }
                )
                Text(
                    stringResource(R.string.support_donate),
                    color = c.background,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.accent)
                        .clickable { open(Support.DONATION_URL) }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
            } else {
                Text(
                    stringResource(R.string.support_no_page),
                    color = c.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp
                )
            }
            HorizontalDivider(color = c.border.copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = stringResource(
                    if (Support.hasDonationPage) R.string.support_open_project else R.string.support_ways
                )
                Text(
                    label,
                    color = c.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            open(if (Support.hasDonationPage) Support.PROJECT_URL else Support.SPONSORS_URL)
                        }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.common_action_not_now),
                    color = c.muted,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}
