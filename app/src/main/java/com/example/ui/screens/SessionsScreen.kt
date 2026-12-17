package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.domain.model.DistroId
import com.example.terminal.PtySessionController
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityEmptyState
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionsScreen(
    installedDistros: Map<DistroId, DistroEnvironmentEntity>,
    sessions: List<PtySessionController>,
    activeSessionId: String?,
    onCreateSession: (DistroId) -> Unit,
    onOpenSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
) {
    val installedList = DistroId.entries.filter { installedDistros[it]?.isInstalled == true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = InfinityDimens.ScreenPadding, vertical = InfinityDimens.ComponentGap),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Terminal Sessions",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (sessions.isNotEmpty()) {
                    CompactCountBadge(count = sessions.size)
                }
            }

            Text(
                text = "Create and switch between concurrent Ubuntu and Kali Linux PTY terminal sessions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(top = 8.dp, bottom = 12.dp),
            )

            if (installedList.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .padding(top = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    installedList.forEach { distro ->
                        Button(
                            onClick = { onCreateSession(distro) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = distro.brandColor(),
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("sessions_new_${distro.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "New ${distro.displayName}",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (sessions.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.Terminal,
                    title = "No Active Sessions",
                    description = if (installedList.isEmpty()) {
                        "Install Ubuntu or Kali Linux first to start a terminal session."
                    } else {
                        "Tap a button above to launch a new interactive Linux shell."
                    },
                    accentColor = InfinitySecondary,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sessions.forEach { controller ->
                        val state by controller.state.collectAsStateWithLifecycle()
                        val isActive = controller.sessionId == activeSessionId
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight()
                                .heightIn(min = 110.dp)
                                .testTag("session_card_${controller.sessionId}"),
                            shape = RoundedCornerShape(InfinityDimens.CornerLarge),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (isActive) controller.distro.brandColor() else MaterialTheme.colorScheme.outline,
                            ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp)
                                    .padding(InfinityDimens.CardPadding),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .wrapContentHeight(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    DistroEmblem(distro = controller.distro, size = 44.dp)

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .wrapContentHeight(),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = controller.title,
                                                fontSize = 15.sp,
                                                lineHeight = 19.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                            CompactSessionStatusPill(
                                                isRunning = state.isRunning,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                        }
                                        Text(
                                            text = "${state.runtimeModeLabel} • ${state.columns}x${state.rows} • ${state.lines.size} lines",
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onOpenSession(controller.sessionId) }
                                                .testTag("session_open_${controller.sessionId}"),
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = controller.distro.brandColor(),
                                                contentColor = Color.White,
                                                modifier = Modifier.height(40.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Terminal,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                    Text(
                                                        text = "Open",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onCloseSession(controller.sessionId) }
                                                .testTag("session_close_${controller.sessionId}"),
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = InfinityError.copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, InfinityError.copy(alpha = 0.35f)),
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = "Close session",
                                                        tint = InfinityError,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactCountBadge(count: Int) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = InfinitySecondary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, InfinitySecondary.copy(alpha = 0.35f)),
    ) {
        Text(
            text = "$count active",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = InfinitySecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CompactSessionStatusPill(
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (isRunning) InfinitySuccess else InfinityError
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.38f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = if (isRunning) "Running" else "Exited",
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
            )
        }
    }
}
