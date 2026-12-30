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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.NexGradientButton
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.82f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        launch { alpha.animateTo(1f, tween(550)) }
        delay(1250)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(NexCobalt.copy(alpha = 0.18f), NexObsidian),
                    radius = 900f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.5.dp, Brush.linearGradient(listOf(NexCobalt, NexViolet)), RoundedCornerShape(28.dp))
                    .background(NexObsidian),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_nexbuild_emblem),
                    contentDescription = "NexBuild logo",
                    modifier = Modifier.size(92.dp),
                    contentScale = ContentScale.Crop
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "NexBuild",
                style = MaterialTheme.typography.displayLarge,
                color = NexTextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "AI-Powered Android Studio",
                style = MaterialTheme.typography.titleMedium,
                color = NexCobaltBright
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Build Apps. Anywhere. Anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = NexTextMuted
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "POWERED BY NEXBRAND",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = NexTextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "© 2026 Nabil Rahman",
                style = MaterialTheme.typography.bodySmall,
                color = NexTextMuted
            )
        }
    }
}

private data class OnboardingPage(
    val title: String,
    val badge: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val pages = remember {
        listOf(
            OnboardingPage(
                title = "Generate real Android apps with Gemini",
                badge = "AI STUDIO",
                description = "Describe screens, features, and architecture in plain English. NexBuild writes real Kotlin, Jetpack Compose, Gradle, and XML files directly into your private workspace.",
                icon = Icons.Default.AutoAwesome
            ),
            OnboardingPage(
                title = "Import existing projects securely",
                badge = "ZIP IMPORTER",
                description = "Inspect Gradle wrappers, AGP versions, Compose setup, and dependencies with built-in Zip Slip protection, archive-bomb guards, and full project isolation.",
                icon = Icons.Default.FolderZip
            ),
            OnboardingPage(
                title = "Honest on-device NELBE build engine",
                badge = "ARM64 READY",
                description = "Validate manifests, XML resources, Kotlin syntax, and secrets instantly. Install ARM64 runtime bundles for local compilation and review Gemini-powered repair diffs safely.",
                icon = Icons.Default.Memory
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_onboarding_studio) else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NexObsidian)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NEXBUILD",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = NexCobaltBright
                )
                TextButton(onClick = onComplete) {
                    Text("Skip", color = NexTextSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.dp, NexBorder, RoundedCornerShape(28.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_onboarding_studio,
                    contentDescription = "NexBuild mobile development studio illustration",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, NexObsidian.copy(alpha = 0.85f))
                            )
                        )
                )
                val current = pages[pagerState.currentPage]
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NexSurfaceCard.copy(alpha = 0.92f))
                        .border(1.dp, NexCobalt.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(current.icon, contentDescription = null, tint = NexCobaltBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(current.badge, style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
            ) { index ->
                val p = pages[index]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = p.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = NexTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = p.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NexTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(pages.size) { i ->
                    val active = pagerState.currentPage == i
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 24.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) NexCobalt else NexBorder)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            NexGradientButton(
                text = if (pagerState.currentPage == pages.lastIndex) "Enter NexBuild Studio" else "Next",
                onClick = {
                    if (pagerState.currentPage == pages.lastIndex) {
                        onComplete()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "onboarding_next_button"
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
