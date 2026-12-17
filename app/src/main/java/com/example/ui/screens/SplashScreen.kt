package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.TechTagChip
import com.example.ui.theme.InfinityAccent
import com.example.ui.theme.InfinityBackground
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySurfaceBorder
import com.example.ui.theme.KaliBlue
import com.example.ui.theme.UbuntuOrange
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplashScreen(
    firstLaunchCompleted: Boolean,
    onContinue: (goToSetup: Boolean) -> Unit,
) {
    val scale = remember { Animatable(0.88f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(firstLaunchCompleted) {
        scale.animateTo(1f, animationSpec = tween(400, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, animationSpec = tween(300))
        delay(620L)
        onContinue(!firstLaunchCompleted)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        InfinityPrimary.copy(alpha = 0.20f),
                        InfinityBackground,
                    ),
                ),
            )
            .systemBarsPadding()
            .padding(InfinityDimens.ScreenPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .scale(scale.value)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(InfinityPrimary, InfinitySecondary)),
                        shape = RoundedCornerShape(22.dp),
                    ),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_infinity_terminal_fg_1797518486469),
                    contentDescription = "Infinity Terminal logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.height(InfinityDimens.SectionGap))

            Text(
                text = "Infinity Terminal",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Native ARM64 Linux Workspace • PRoot • PTY",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(InfinityDimens.ComponentGap))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TechTagChip(label = "UBUNTU 24.04", accentColor = UbuntuOrange)
                TechTagChip(label = "KALI ROLLING", accentColor = KaliBlue)
                TechTagChip(label = "NO ROOT", accentColor = InfinityAccent)
            }

            Spacer(modifier = Modifier.height(InfinityDimens.SectionGap + 4.dp))

            LinearProgressIndicator(
                color = InfinityPrimary,
                trackColor = InfinitySurfaceBorder,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
        }
    }
}
