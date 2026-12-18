package com.sayto.gtastudio.core.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.sayto.gtastudio.core.theme.SaytoColors

@Composable
fun SaytoLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(SaytoColors.ElectricBlue, SaytoColors.CyanBlue)
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground_art),
            contentDescription = "SAYTO GTA Studio Emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun SaytoBrandHeroCard(
    isArabic: Boolean,
    onOpenShowcase: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenShowcase,
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_brand_hero_card"),
        shape = MaterialTheme.shapes.large,
        color = SaytoColors.DarkNavy.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(SaytoColors.ElectricBlue, SaytoColors.CyanBlue.copy(alpha = 0.7f))
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.sayto_brand_splash),
                contentDescription = "SAYTO GTA Studio Ultimate Edition Artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, SaytoColors.ElectricBlueBright, RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                StatusPill(
                    label = if (isArabic) "الإصدار الاحترافي • ULTIMATE" else "ULTIMATE EDITION • ARM64",
                    foregroundColor = SaytoColors.CyanBlue,
                    backgroundColor = SaytoColors.ElectricBlueMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "SAYTO GTA STUDIO",
                    style = MaterialTheme.typography.titleMedium,
                    color = SaytoColors.PureWhite
                )
                Text(
                    text = if (isArabic) "منصة تعديل GTA San Andreas 2.10 المتكاملة — اضغط لعرض الهوية الكاملة"
                    else "Complete GTA San Andreas Android 2.10 modding suite — Tap for branding view",
                    style = MaterialTheme.typography.bodySmall,
                    color = SaytoColors.SoftGrey
                )
            }
        }
    }
}

@Composable
fun SaytoBrandingShowcaseDialog(
    isArabic: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SaytoColors.DeepCharcoal.copy(alpha = 0.96f))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق" else "Close",
                            tint = SaytoColors.PureWhite
                        )
                    }
                }
                Image(
                    painter = painterResource(id = R.drawable.sayto_brand_splash),
                    contentDescription = "SAYTO GTA Studio Splash Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            2.dp,
                            Brush.linearGradient(listOf(SaytoColors.ElectricBlue, SaytoColors.CyanBlue)),
                            RoundedCornerShape(20.dp)
                        )
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "SAYTO GTA STUDIO",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SaytoColors.PureWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic) "GTA San Andreas Android 2.10 • Samsung Galaxy A34 • OpenGL ES 3.2"
                    else "GTA San Andreas Android 2.10 • ARM64 • OpenGL ES 3.2",
                    style = MaterialTheme.typography.bodySmall,
                    color = SaytoColors.CyanBlue
                )
            }
        }
    }
}
