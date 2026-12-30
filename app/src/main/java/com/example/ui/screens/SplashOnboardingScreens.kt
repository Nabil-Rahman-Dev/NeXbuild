package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    val finish by androidx.compose.runtime.rememberUpdatedState(onFinished)
    var done by remember { androidx.compose.runtime.mutableStateOf(false) }
    var scene by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var typed by remember { androidx.compose.runtime.mutableStateOf("") }
    val pop = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    val loop = rememberInfiniteTransition(label = "intro")
    val phase by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "phase")
    fun leave() {
        if (!done) {
            done = true
            finish()
        }
    }

    LaunchedEffect(Unit) {
        launch { progress.animateTo(1f, tween(6200, easing = LinearEasing)) }
        val lines = listOf("Hey, I am\nNabil Rahman", "Mind It")
        for ((index, line) in lines.withIndex()) {
            scene = index
            pop.snapTo(0f)
            launch { pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 180f)) }
            for (n in 1..line.length) {
                typed = line.take(n)
                delay(55)
            }
            delay(700)
        }
        scene = 2
        pop.snapTo(0f)
        pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 120f))
        delay(1900)
        leave()
    }

    val accent = NexCobalt
    val accent2 = NexViolet
    Box(
        modifier = Modifier.fillMaxSize().background(NexObsidian).clickable { leave() },
        contentAlignment = Alignment.Center
    ) {
        // Rising particles and two rotating neon arcs.
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until 60) {
                val x = ((i * 137) % 101) / 101f * size.width
                val y = (1f - ((((i * 53) % 97) / 97f + phase * (1 + i % 3)) % 1f)) * size.height
                drawCircle(if (i % 2 == 0) accent else accent2, radius = 2f + i % 5, center = Offset(x, y), alpha = 0.25f + (i % 4) * 0.15f)
            }
            listOf(0.42f to accent, 0.48f to accent2).forEachIndexed { index, (factor, color) ->
                val r = size.width * factor * (0.9f + 0.1f * pop.value)
                val turn = phase * 360f * (if (index == 0) 2 else -1)
                drawArc(
                    color, turn, 110f, false,
                    topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2),
                    style = Stroke(width = 6f, cap = StrokeCap.Round), alpha = 0.8f
                )
            }
        }

        Column(
            modifier = Modifier.scale(0.5f + 0.5f * pop.value).alpha(pop.value.coerceIn(0f, 1f)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (scene < 2) {
                Text(
                    typed,
                    style = MaterialTheme.typography.displayLarge,
                    color = if (scene == 0) NexTextPrimary else accent,
                    textAlign = TextAlign.Center
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.ic_nexbuild_emblem),
                    contentDescription = "NexBuild logo",
                    modifier = Modifier.size(120.dp).rotate((1f - pop.value) * 180f).clip(RoundedCornerShape(30.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(20.dp))
                Text("NexBuild", style = MaterialTheme.typography.displayLarge, color = NexTextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("Your most useful app", style = MaterialTheme.typography.titleMedium, color = NexCobaltBright)
            }
        }

        LinearProgressIndicator(
            progress = { progress.value },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).width(180.dp)
        )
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
