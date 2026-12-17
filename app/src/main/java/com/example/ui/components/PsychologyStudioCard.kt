package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.CognitiveArchetype
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.LiveMarketQuizPrompt
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.PsychologyQuestion
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.UserPsychologyProfile
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.ApplePurpleDark
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Dedicated Cognitive Psychology & Live Price Prediction Lab completely separated from the Trading Journal.
 * Synchronizes user mindset profile, biases, and prediction calibration across AssetDetail, Calculator, and Journal.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PsychologyStudioCard(
    profile: UserPsychologyProfile,
    answers: Map<String, String>,
    predictions: List<PricePredictionRecord>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSelectQuizAnswer: (questionId: String, optionId: String) -> Unit,
    onResetQuiz: () -> Unit,
    onSubmitPrediction: (
        asset: ResolvedAsset,
        currentPrice: Double,
        direction: PredictionDirection,
        confidencePct: Int,
        rationale: String,
        appSignal: String
    ) -> Unit,
    onRefreshPredictionEvaluations: () -> Unit,
    onDeletePrediction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val purpleAccent = if (tpColors.isDark) ApplePurpleDark else Color(0xFF7E22CE)

    val questions = remember(snapshots, usdToIdrRate, language) {
        CognitivePsychologyEngine.buildInteractiveQuestions(
            snapshots = snapshots,
            usdToIdrRate = usdToIdrRate,
            language = language
        )
    }
    val hasPendingQuiz = remember(questions, answers) {
        questions.any { !answers.containsKey(it.id) }
    }

    // Modes: 0 = Profil Pikir, 1 = Kuis Interaktif (8, shown only when quiz has unanswered items), 2 = Lab Prediksi Harga Live
    var activeSubTab by remember {
        mutableIntStateOf(if (hasPendingQuiz && profile.answeredCount == 0) 1 else 0)
    }
    var currentQuestionIdx by remember { mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(hasPendingQuiz) {
        if (!hasPendingQuiz && activeSubTab == 1) {
            activeSubTab = 0
        }
    }

    // Vivid Apple Chart semantic accents matching the candlestick & market palette
    val chartGreen = tpColors.greenAccent
    val chartGreenSoft = chartGreen.copy(alpha = if (tpColors.isDark) 0.16f else 0.13f)

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("psychology_studio_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp,
        accentGlowColor = purpleAccent,
        borderAccentColor = purpleAccent.copy(alpha = 0.36f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(purpleAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = purpleAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isId) "Analisis Psikologi & Pola Pikir" else "Mindset & Cognitive Profiler",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "${profile.archetype.titleId} • Kesiapan ${profile.readinessScore}/100"
                            } else {
                                "${profile.archetype.titleEn} • Readiness ${profile.readinessScore}/100"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = purpleAccent,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = chartGreenSoft,
                    border = BorderStroke(0.75.dp, chartGreen.copy(alpha = 0.34f))
                ) {
                    Text(
                        text = if (isId) "Sinkron App" else "App Synced",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = chartGreen
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Detached 3D Liquid Glass Pill Switcher: hides Kuis tab automatically once all 8 questions are answered
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val visibleTabs = buildList {
                    add(0 to (if (isId) "Profil Pikir" else "Mind Profile"))
                    if (hasPendingQuiz) {
                        add(1 to (if (isId) "Kuis (${profile.answeredCount}/8)" else "Quiz (${profile.answeredCount}/8)"))
                    }
                    add(2 to (if (isId) "Prediksi Live" else "Live Calls"))
                }
                val activeBlueBrush = Brush.verticalGradient(
                    colors = listOf(
                        lerp(tpColors.blueAccent, Color.White, 0.22f),
                        tpColors.blueAccent,
                        lerp(tpColors.blueAccent, Color.Black, 0.12f)
                    )
                )
                visibleTabs.forEach { (tabId, label) ->
                    val selected = activeSubTab == tabId
                    LiquidGlassChromeSurface(
                        shape = CircleShape,
                        cornerRadius = 50.dp,
                        elevation = if (selected) 7.dp else 4.dp,
                        tintColor = if (selected) tpColors.blueAccent else null,
                        contentAlignment = Alignment.Center,
                        onClick = { activeSubTab = tabId },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("psych_subtab_$tabId")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .then(
                                    if (selected) Modifier.background(activeBlueBrush)
                                    else Modifier
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else tpColors.textPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (activeSubTab) {
                0 -> PsychologyProfileOverviewSection(
                    profile = profile,
                    isId = isId,
                    purpleAccent = purpleAccent,
                    onStartOrRetakeQuiz = {
                        currentQuestionIdx = 0
                        activeSubTab = 1
                    },
                    onOpenPredictionLab = { activeSubTab = 2 },
                    onResetQuiz = {
                        onResetQuiz()
                        currentQuestionIdx = 0
                        activeSubTab = 1
                    }
                )
                1 -> PsychologyInteractiveQuizSection(
                    questions = questions,
                    answers = answers,
                    currentQuestionIdx = currentQuestionIdx,
                    isId = isId,
                    purpleAccent = purpleAccent,
                    onSelectQuestionIdx = { currentQuestionIdx = it.coerceIn(0, questions.lastIndex) },
                    onSelectAnswer = { qId, optId ->
                        onSelectQuizAnswer(qId, optId)
                    },
                    onFinishToProfile = { activeSubTab = 0 },
                    onResetQuiz = {
                        onResetQuiz()
                        currentQuestionIdx = 0
                    }
                )
                else -> LivePricePredictionLabSection(
                    snapshots = snapshots,
                    predictions = predictions,
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    language = language,
                    purpleAccent = purpleAccent,
                    onSubmitPrediction = onSubmitPrediction,
                    onRefreshEvaluations = onRefreshPredictionEvaluations,
                    onDeletePrediction = onDeletePrediction
                )
            }
        }
    }
}

@Composable
private fun PsychologyProfileOverviewSection(
    profile: UserPsychologyProfile,
    isId: Boolean,
    purpleAccent: Color,
    onStartOrRetakeQuiz: () -> Unit,
    onOpenPredictionLab: () -> Unit,
    onResetQuiz: () -> Unit
) {
    val tpColors = TradePulseTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Archetype + How Mind Works card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = purpleAccent.copy(alpha = if (tpColors.isDark) 0.16f else 0.08f),
            border = BorderStroke(0.85.dp, purpleAccent.copy(alpha = 0.32f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("psych_archetype_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isId) profile.archetype.titleId else profile.archetype.titleEn,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.textPrimary
                        )
                    )
                    Surface(
                        shape = CircleShape,
                        color = tpColors.blueSoft
                    ) {
                        Text(
                            text = if (isId) {
                                "Maks Risiko ${String.format(Locale.US, "%.1f", profile.recommendedMaxRiskPct)}%"
                            } else {
                                "Max Risk ${String.format(Locale.US, "%.1f", profile.recommendedMaxRiskPct)}%"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = if (isId) profile.archetype.taglineId else profile.archetype.taglineEn,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = purpleAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = if (isId) profile.archetype.howMindWorksId else profile.archetype.howMindWorksEn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = tpColors.textPrimary,
                        lineHeight = 18.sp
                    )
                )
                HorizontalDivider(color = tpColors.hairline.copy(alpha = 0.6f))
                val blindSpotAccent = tpColors.amberAccent
                Text(
                    text = if (isId) {
                        "Titik Buta Utama: ${profile.dominantBlindSpotId}"
                    } else {
                        "Primary Blind Spot: ${profile.dominantBlindSpotEn}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = blindSpotAccent,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 16.sp
                    )
                )
                Text(
                    text = if (isId) {
                        "Langkah Perbaikan: ${profile.archetype.upgradePlanId}"
                    } else {
                        "Upgrade Plan: ${profile.archetype.upgradePlanEn}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = tpColors.textSecondary,
                        lineHeight = 17.sp
                    )
                )
            }
        }

        // 6 Cognitive Bias Bars — Vivid Apple Chart Green / Blue / Red Palette
        val chartGreen = tpColors.greenAccent
        val chartBlue = tpColors.blueAccent
        val chartRed = tpColors.redAccent
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(
                text = if (isId) "Peta 6 Dimensi Pola Pikir" else "6 Cognitive Bias Dimensions",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
            profile.biasDimensions().forEach { dim ->
                val barColor = when {
                    dim.score >= 70 -> chartGreen
                    dim.score >= 52 -> chartBlue
                    else -> chartRed
                }
                val softPillBg = barColor.copy(alpha = if (tpColors.isDark) 0.18f else 0.13f)
                val softTrackBg = barColor.copy(alpha = if (tpColors.isDark) 0.18f else 0.13f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) dim.labelId else dim.labelEn,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = softPillBg
                        ) {
                            Text(
                                text = "${dim.score}/100",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = barColor
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (dim.score / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape),
                        color = barColor,
                        trackColor = softTrackBg,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = if (isId) dim.summaryId else dim.summaryEn,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textSecondary,
                            lineHeight = 14.sp
                        )
                    )
                }
            }
        }

        // App-Wide Active Guardrails List
        val guardrails = if (isId) profile.activeGuardrailsId else profile.activeGuardrailsEn
        if (guardrails.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tpColors.subtleSurface,
                border = BorderStroke(0.75.dp, tpColors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) {
                                "Guardrail Aktif (Detail Aset, Kalkulator & Jurnal)"
                            } else {
                                "Active App-Wide Guardrails (Detail, Calculator & Journal)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                    }
                    guardrails.forEach { rule ->
                        Text(
                            text = "• $rule",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                color = tpColors.textSecondary,
                                lineHeight = 16.sp
                            )
                        )
                    }
                }
            }
        }

        // Symmetrical 3D Liquid Glass Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassButton(
                onClick = if (profile.answeredCount >= 8) onResetQuiz else onStartOrRetakeQuiz,
                isOutlined = true,
                accentColor = purpleAccent,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("psych_retake_quiz_btn")
            ) {
                Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (profile.answeredCount >= 8) {
                        if (isId) "Ulangi Kuis" else "Retake Quiz"
                    } else {
                        if (isId) "Lanjut (${profile.answeredCount}/8)" else "Continue (${profile.answeredCount}/8)"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LiquidGlassButton(
                onClick = onOpenPredictionLab,
                accentColor = purpleAccent,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("psych_open_pred_lab_btn")
            ) {
                Icon(Icons.Rounded.ShowChart, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (isId) "Tes Prediksi (${profile.predictionCount})" else "Predict (${profile.predictionCount})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PsychologyInteractiveQuizSection(
    questions: List<PsychologyQuestion>,
    answers: Map<String, String>,
    currentQuestionIdx: Int,
    isId: Boolean,
    purpleAccent: Color,
    onSelectQuestionIdx: (Int) -> Unit,
    onSelectAnswer: (questionId: String, optionId: String) -> Unit,
    onFinishToProfile: () -> Unit,
    onResetQuiz: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val q = questions.getOrNull(currentQuestionIdx) ?: questions.first()
    val selectedOptId = answers[q.id]
    val selectedOption = q.options.firstOrNull { it.id == selectedOptId }
    val answeredTotal = answers.keys.count { id -> questions.any { it.id == id } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("psych_interactive_quiz_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Progress + question dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isId) "Pertanyaan ${q.number} dari ${questions.size}" else "Question ${q.number} of ${questions.size}",
                style = TabularMonoTextStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
            Surface(
                shape = CircleShape,
                color = purpleAccent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (isId) q.categoryBadgeId else q.categoryBadgeEn,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = purpleAccent
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Clickable step indicators
        val chartGreen = tpColors.greenAccent
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            questions.forEachIndexed { idx, item ->
                val isCurrent = idx == currentQuestionIdx
                val isDone = answers.containsKey(item.id)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isCurrent -> purpleAccent
                                isDone -> chartGreen
                                else -> tpColors.subtleSurface
                            }
                        )
                        .clickable { onSelectQuestionIdx(idx) }
                )
            }
        }

        // Optional Live Market Context Card for Prediction Questions
        q.marketPrompt?.let { prompt ->
            LiveMarketQuizContextCard(prompt = prompt, isId = isId)
        }

        // Question Prompt
        Text(
            text = if (isId) q.questionId else q.questionEn,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                color = tpColors.textPrimary,
                lineHeight = 20.sp
            )
        )

        // Answer Choices
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            q.options.forEach { option ->
                val isSelected = selectedOptId == option.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        purpleAccent.copy(alpha = if (tpColors.isDark) 0.22f else 0.12f)
                    } else {
                        tpColors.subtleSurface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.3.dp else 0.8.dp,
                        color = if (isSelected) purpleAccent else tpColors.hairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("psych_quiz_option_${option.id}")
                        .clickable(role = Role.RadioButton) {
                            onSelectAnswer(q.id, option.id)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) purpleAccent else Color.Transparent)
                                .border(1.5.dp, if (isSelected) purpleAccent else tpColors.textMuted, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                            }
                        }
                        Text(
                            text = if (isId) option.labelId else option.labelEn,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = tpColors.textPrimary,
                                lineHeight = 17.sp
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Immediate Personalized Micro-Feedback after selecting an answer
        AnimatedVisibility(visible = selectedOption != null) {
            selectedOption?.let { chosen ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tpColors.blueSoft,
                    border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("psych_quiz_micro_feedback")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) chosen.insightId else chosen.insightEn,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp
                            )
                        )
                    }
                }
            }
        }

        // Symmetrical 50/50 3D Liquid Glass Prev / Next Navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassButton(
                onClick = {
                    if (currentQuestionIdx > 0) onSelectQuestionIdx(currentQuestionIdx - 1)
                    else onResetQuiz()
                },
                isOutlined = true,
                accentColor = purpleAccent,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (currentQuestionIdx > 0) (if (isId) "Sebelumnya" else "Prev") else "Reset",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (currentQuestionIdx < questions.lastIndex) {
                LiquidGlassButton(
                    onClick = { onSelectQuestionIdx(currentQuestionIdx + 1) },
                    accentColor = purpleAccent,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("psych_quiz_next_btn")
                ) {
                    Text(
                        text = if (isId) "Lanjut" else "Next",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                }
            } else {
                LiquidGlassButton(
                    onClick = onFinishToProfile,
                    accentColor = tpColors.greenText,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("psych_quiz_finish_btn")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isId) "Lihat Profil ($answeredTotal/8)" else "Profile ($answeredTotal/8)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveMarketQuizContextCard(
    prompt: LiveMarketQuizPrompt,
    isId: Boolean
) {
    val tpColors = TradePulseTheme.colors
    val isUp = prompt.changePercent >= 0.0
    val mindEmerald = tpColors.greenText
    val deltaColor = if (isUp) mindEmerald else tpColors.redText

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tpColors.subtleSurface,
        border = BorderStroke(0.8.dp, tpColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = prompt.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = prompt.priceFormatted,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = PriceFormatter.formatPercent(prompt.changePercent),
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = deltaColor
                        )
                    )
                }
                Text(
                    text = if (isId) {
                        "RSI(14): ${prompt.rsi14.roundToInt()} • Sinyal App: ${prompt.appSignal} (${prompt.appScore}/100)"
                    } else {
                        "RSI(14): ${prompt.rsi14.roundToInt()} • App Signal: ${prompt.appSignal} (${prompt.appScore}/100)"
                    },
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (prompt.sparklineCloses.size >= 4) {
                Canvas(modifier = Modifier.size(width = 66.dp, height = 28.dp)) {
                    val vals = prompt.sparklineCloses
                    val minV = vals.minOrNull() ?: return@Canvas
                    val maxV = vals.maxOrNull() ?: return@Canvas
                    val span = (maxV - minV).takeIf { it > 1e-9 } ?: 1.0
                    val path = Path()
                    vals.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (vals.size - 1)) * size.width
                        val y = size.height - (((v - minV) / span).toFloat() * (size.height - 4f)) - 2f
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = deltaColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LivePricePredictionLabSection(
    snapshots: Map<String, MarketAssetSnapshot>,
    predictions: List<PricePredictionRecord>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    purpleAccent: Color,
    onSubmitPrediction: (
        asset: ResolvedAsset,
        currentPrice: Double,
        direction: PredictionDirection,
        confidencePct: Int,
        rationale: String,
        appSignal: String
    ) -> Unit,
    onRefreshEvaluations: () -> Unit,
    onDeletePrediction: (String) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val availableSnapshots = remember(snapshots) {
        snapshots.values.filter { it.lastPrice > 0.0 }.sortedByDescending { kotlin.math.abs(it.changePercent) }.take(8)
    }
    var selectedTvSymbol by remember(availableSnapshots) {
        mutableStateOf(availableSnapshots.firstOrNull()?.asset?.tvSymbol.orEmpty())
    }
    val activeSnap = snapshots[selectedTvSymbol] ?: availableSnapshots.firstOrNull()
    val activeAnalysis = remember(activeSnap?.asset?.tvSymbol, activeSnap?.lastPrice, language) {
        activeSnap?.takeIf { it.dailyCandles.size >= 14 }?.let { snap ->
            TechnicalEngine.analyzeTechnicals(
                symbol = snap.asset.symbol,
                candles = snap.dailyCandles,
                mode = StrategyMode.TRADING,
                category = snap.asset.category,
                language = language
            )
        }
    }
    var selectedDir by remember { mutableStateOf(PredictionDirection.BULLISH) }
    var confidenceSlider by remember { mutableFloatStateOf(65f) }
    var selectedRationaleIdx by remember { mutableIntStateOf(0) }
    val rationaleOptions = if (isId) {
        listOf("Pantulan Support & Tren", "Momentum Breakout", "Divergensi / RSI Jenuh", "Firasat Pasar")
    } else {
        listOf("Support Bounce & Trend", "Breakout Momentum", "RSI Extreme Reversal", "Market Gut Feel")
    }

    var showLivePredHowItWorks by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("psych_prediction_lab"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isId) {
                    "Uji insting vs data nyata. Prediksimu dinilai otomatis dari harga live!"
                } else {
                    "Test your conviction vs live market prices with auto-grading."
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = tpColors.textSecondary,
                    lineHeight = 16.sp
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LiquidGlassButton(
                    onClick = { showLivePredHowItWorks = !showLivePredHowItWorks },
                    accentColor = tpColors.blueAccent,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                    modifier = Modifier.testTag("live_pred_how_it_works_toggle")
                ) {
                    Text(
                        text = if (isId) "? Cara Kerja" else "? How It Works",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                IconButton(
                    onClick = onRefreshEvaluations,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = if (isId) "Evaluasi prediksi live" else "Refresh live prediction evaluations",
                        tint = tpColors.blueAccent
                    )
                }
            }
        }

        AnimatedVisibility(visible = showLivePredHowItWorks) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.32f else 0.65f),
                border = BorderStroke(1.dp, tpColors.blueAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_pred_how_it_works_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isId) "Cara Kerja Lab Prediksi Harga Live" else "How the Live Price Prediction Lab Works",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.blueOnSoft
                        )
                    )
                    Text(
                        text = if (isId) {
                            "1. Pilih aset pasar nyata (mis. BTC, NVDA, XAUUSD, BBCA), lalu kunci harga pasar live saat ini sebagai titik awal.\n" +
                                "2. Pilih proyeksi arah (Bullish/Naik, Bearish/Turun, atau Sideways) beserta tingkat keyakinan (50%–95%) dan alasan singkat.\n" +
                                "3. Setiap kali harga live bergerak, sistem otomatis mengevaluasi apakah arah prediksimu Tepat (HIT), Meleset (MISS), atau Masih Berjalan (PENDING).\n" +
                                "4. Selisih antara tingkat keyakinanmu vs akurasi nyata (Kalibrasi Brier) dianalisis untuk mendeteksi bias Overconfidence atau keraguan berlebih, lalu disinkronkan ke Kalkulator Risiko & Trading Plan."
                        } else {
                            "1. Pick a live market asset and lock its current real-time price as your baseline.\n" +
                                "2. Choose your directional call (Bullish, Bearish, or Sideways), conviction level (50%–95%), and rationale.\n" +
                                "3. As live market ticks arrive, the engine automatically grades your call as HIT, MISS, or PENDING.\n" +
                                "4. The gap between your conviction % and actual hit rate calibrates your cognitive profile (detecting overconfidence or hesitation) and syncs across Risk Calculator & Trading Plan."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = tpColors.textPrimary,
                            lineHeight = 17.sp
                        )
                    )
                }
            }
        }

        if (availableSnapshots.isNotEmpty()) {
            // Asset Quick Picker (3D Centered Capsules)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableSnapshots.forEach { snap ->
                    val selected = snap.asset.tvSymbol == activeSnap?.asset?.tvSymbol
                    val chipBrush = if (selected) {
                        Brush.verticalGradient(
                            listOf(
                                lerp(purpleAccent, Color.White, 0.22f),
                                purpleAccent,
                                lerp(purpleAccent, Color.Black, 0.12f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            if (tpColors.isDark) listOf(Color(0xCC2A2B36), Color(0xB31E1F28))
                            else listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(chipBrush)
                            .border(
                                width = 0.85.dp,
                                color = if (selected) Color.White.copy(alpha = 0.45f) else tpColors.hairline,
                                shape = CircleShape
                            )
                            .clickable { selectedTvSymbol = snap.asset.tvSymbol }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${snap.asset.symbol} ${PriceFormatter.formatPercent(snap.changePercent)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else tpColors.textPrimary
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            activeSnap?.let { snap ->
                val priceFormatted = PriceFormatter.formatPriceDisplay(
                    price = snap.lastPrice,
                    isIdxStock = snap.asset.category == AssetCategory.IDX_STOCK,
                    isIndex = snap.asset.category == AssetCategory.INDEX,
                    isUsdIdr = snap.asset.symbol == "USDIDR",
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    compact = false,
                    priceScale = snap.priceScale,
                    isGoldSpot = snap.asset.symbol == "XAUUSD"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tpColors.subtleSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${snap.asset.symbol} • $priceFormatted",
                                style = TabularMonoTextStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = if (isId) {
                                    "Sinyal Teknikal App: ${activeAnalysis?.decision?.name ?: "MENUNGGU"} (${activeAnalysis?.totalScore ?: 50}/100)"
                                } else {
                                    "App Technical Signal: ${activeAnalysis?.decision?.name ?: "NEUTRAL"} (${activeAnalysis?.totalScore ?: 50}/100)"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted)
                            )
                        }
                    }
                }

                // Centered Symmetrical 3D Liquid Glass Direction Chips (Bullish / Bearish / Sideways)
                val chartGreen = tpColors.greenAccent
                val chartRed = tpColors.redAccent
                val chartAmber = tpColors.amberAccent
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PredictionDirection.entries.forEach { dir ->
                        val active = selectedDir == dir
                        val accent = when (dir) {
                            PredictionDirection.BULLISH -> chartGreen
                            PredictionDirection.BEARISH -> chartRed
                            PredictionDirection.SIDEWAYS -> chartAmber
                        }
                        val dirBrush = if (active) {
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = if (tpColors.isDark) 0.28f else 0.20f),
                                    accent.copy(alpha = if (tpColors.isDark) 0.16f else 0.11f)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                if (tpColors.isDark) listOf(Color(0xCC2A2B36), Color(0xB31E1F28))
                                else listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(dirBrush)
                                .border(
                                    width = if (active) 1.15.dp else 0.85.dp,
                                    color = if (active) accent.copy(alpha = 0.78f) else tpColors.hairline,
                                    shape = CircleShape
                                )
                                .clickable { selectedDir = dir }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isId) dir.labelId else dir.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) accent else tpColors.textPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Confidence Calibration Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) "Tingkat Keyakinan" else "Conviction Level",
                            style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textSecondary, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "${confidenceSlider.roundToInt()}%",
                            style = TabularMonoTextStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = purpleAccent)
                        )
                    }
                    Slider(
                        value = confidenceSlider,
                        onValueChange = { confidenceSlider = it },
                        valueRange = 50f..95f,
                        colors = SliderDefaults.colors(thumbColor = purpleAccent, activeTrackColor = purpleAccent)
                    )
                }

                // Quick Rationale Pills (Centered 3D Capsules)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rationaleOptions.forEachIndexed { idx, label ->
                        val active = selectedRationaleIdx == idx
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        if (active) {
                                            listOf(
                                                tpColors.blueSoft,
                                                tpColors.blueSoft.copy(alpha = 0.72f)
                                            )
                                        } else if (tpColors.isDark) {
                                            listOf(Color(0xCC2A2B36), Color(0xB31E1F28))
                                        } else {
                                            listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                                        }
                                    )
                                )
                                .border(0.85.dp, if (active) tpColors.blueAccent else tpColors.hairline, CircleShape)
                                .clickable { selectedRationaleIdx = idx }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) tpColors.blueOnSoft else tpColors.textPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }

                LiquidGlassButton(
                    onClick = {
                        onSubmitPrediction(
                            snap.asset,
                            snap.lastPrice,
                            selectedDir,
                            confidenceSlider.roundToInt(),
                            rationaleOptions[selectedRationaleIdx],
                            activeAnalysis?.decision?.name ?: "UNKNOWN"
                        )
                    },
                    accentColor = tpColors.blueAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("psych_submit_prediction_btn")
                ) {
                    Text(
                        text = if (isId) "Kunci Prediksi ${snap.asset.symbol}" else "Lock ${snap.asset.symbol} Prediction",
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Text(
                text = if (isId) "Menunggu harga live pasar termuat..." else "Waiting for live market snapshots...",
                style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
            )
        }

        // Recorded Predictions History
        if (predictions.isNotEmpty()) {
            HorizontalDivider(color = tpColors.hairline)
            Text(
                text = if (isId) "Riwayat Prediksi & Kalibrasi" else "Prediction Calibration History",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = tpColors.textPrimary)
            )
            val chartGreen = tpColors.greenAccent
            val chartRed = tpColors.redAccent
            val chartAmber = tpColors.amberAccent
            predictions.take(6).forEach { item ->
                val badgeColor = when (item.wasAccurate) {
                    true -> chartGreen
                    false -> chartRed
                    null -> chartAmber
                }
                val statusLabel = when (item.wasAccurate) {
                    true -> if (isId) "TEPAT" else "HIT"
                    false -> if (isId) "MELESET" else "MISS"
                    null -> if (isId) "PANTAU" else "LIVE"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tpColors.subtleSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${item.symbol} • ${if (isId) item.predictedDirection.labelId else item.predictedDirection.labelEn}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = statusLabel,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeColor
                                    )
                                )
                            }
                            val moveStr = item.actualMovePct?.let { PriceFormatter.formatPercent(it) } ?: "0.00%"
                            Text(
                                text = "${item.rationale} • Yakin ${item.confidencePct}% • Gerak $moveStr",
                                style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onDeletePrediction(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = chartRed)
                        }
                    }
                }
            }
        }
    }
}
