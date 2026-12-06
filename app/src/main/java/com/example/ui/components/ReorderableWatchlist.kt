package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.data.WatchlistItem
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics

/**
 * Pure helper for reordering a watchlist slice cleanly without out-of-bounds failures.
 */
fun moveWatchlistItem(
    items: List<WatchlistItem>,
    fromIndex: Int,
    toIndex: Int
): List<WatchlistItem> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) {
        return items
    }
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}

/**
 * Compose Foundation drag-reorder state for LazyColumn items.
 * Tracks visual drag delta and swaps items seamlessly across layout frames without visual jumps.
 */
@Stable
class ReorderableListState(
    val lazyListState: LazyListState,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    private val onDragStarted: () -> Unit = {},
    private val onItemSwapped: () -> Unit = {},
    private val onDragEnded: () -> Unit = {}
) {
    var draggingItemKey: Any? by mutableStateOf(null)
        private set

    private var draggedDeltaY by mutableFloatStateOf(0f)
    private var lastKnownIndex by mutableIntStateOf(-1)
    private var lastKnownOffset by mutableIntStateOf(0)

    fun startDragAtY(touchY: Float): Boolean {
        val hit = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            touchY >= info.offset && touchY <= info.offset + info.size
        } ?: return false
        return startDrag(hit)
    }

    fun startDragByKey(key: Any): Boolean {
        val hit = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            ?: return false
        return startDrag(hit)
    }

    private fun startDrag(hit: LazyListItemInfo): Boolean {
        draggingItemKey = hit.key
        draggedDeltaY = 0f
        lastKnownIndex = hit.index
        lastKnownOffset = hit.offset
        onDragStarted()
        return true
    }

    fun onDragBy(deltaY: Float) {
        val activeKey = draggingItemKey ?: return
        val visible = lazyListState.layoutInfo.visibleItemsInfo
        val posInVisible = visible.indexOfFirst { it.key == activeKey }
        if (posInVisible < 0) return

        val current = visible[posInVisible]
        if (current.index != lastKnownIndex) {
            draggedDeltaY -= (current.offset - lastKnownOffset)
            lastKnownIndex = current.index
            lastKnownOffset = current.offset
        }

        draggedDeltaY += deltaY
        val currentTop = current.offset + draggedDeltaY
        val currentCenter = currentTop + current.size / 2f

        val next = visible.getOrNull(posInVisible + 1)
        val prev = visible.getOrNull(posInVisible - 1)

        when {
            deltaY > 0f && next != null && currentCenter > (next.offset + next.size / 2f) -> {
                onMove(current.index, next.index)
                onItemSwapped()
            }
            deltaY < 0f && prev != null && currentCenter < (prev.offset + prev.size / 2f) -> {
                onMove(current.index, prev.index)
                onItemSwapped()
            }
        }
    }

    fun endDrag() {
        val wasDragging = draggingItemKey != null
        draggingItemKey = null
        draggedDeltaY = 0f
        lastKnownIndex = -1
        lastKnownOffset = 0
        if (wasDragging) {
            onDragEnded()
        }
    }

    fun offsetForKey(key: Any): Float {
        if (draggingItemKey != key) return 0f
        val current = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            ?: return draggedDeltaY
        return if (current.index != lastKnownIndex) {
            draggedDeltaY - (current.offset - lastKnownOffset)
        } else {
            draggedDeltaY
        }
    }
}

@Composable
fun rememberReorderableListState(
    lazyListState: LazyListState = rememberLazyListState(),
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onDragStarted: () -> Unit = {},
    onItemSwapped: () -> Unit = {},
    onDragEnded: () -> Unit = {}
): ReorderableListState {
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnStart by rememberUpdatedState(onDragStarted)
    val latestOnSwap by rememberUpdatedState(onItemSwapped)
    val latestOnEnd by rememberUpdatedState(onDragEnded)
    return remember(lazyListState) {
        ReorderableListState(
            lazyListState = lazyListState,
            onMove = { from, to -> latestOnMove(from, to) },
            onDragStarted = { latestOnStart() },
            onItemSwapped = { latestOnSwap() },
            onDragEnded = { latestOnEnd() }
        )
    }
}

/**
 * Compose Foundation reorderable container modifier (long-press anywhere on an item to reorder).
 */
fun Modifier.reorderable(state: ReorderableListState): Modifier =
    pointerInput(state) {
        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                state.startDragAtY(offset.y)
            },
            onDrag = { change, dragAmount ->
                if (state.draggingItemKey != null) {
                    change.consume()
                    state.onDragBy(dragAmount.y)
                }
            },
            onDragEnd = { state.endDrag() },
            onDragCancel = { state.endDrag() }
        )
    }

/**
 * Compose Foundation immediate drag-handle modifier (drag the handle without waiting for long-press).
 */
fun Modifier.detectReorder(
    state: ReorderableListState,
    itemKey: Any
): Modifier = pointerInput(state, itemKey) {
    detectDragGestures(
        onDragStart = {
            state.startDragByKey(itemKey)
        },
        onDrag = { change, dragAmount ->
            if (state.draggingItemKey == itemKey) {
                change.consume()
                state.onDragBy(dragAmount.y)
            }
        },
        onDragEnd = { state.endDrag() },
        onDragCancel = { state.endDrag() }
    )
}

/**
 * Applies smooth translation, elevation, and scale feedback to the currently dragged row.
 */
fun Modifier.reorderableItem(
    state: ReorderableListState,
    key: Any
): Modifier = composed {
    val isDragging = state.draggingItemKey == key
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.02f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "reorder_item_scale"
    )
    val translationY = state.offsetForKey(key)

    this
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            this.translationY = translationY
            this.scaleX = scale
            this.scaleY = scale
        }
}

/**
 * Reorderable Watchlist Priority List powered by Compose Foundation gestures & LazyColumn animateItem.
 * Allows users to drag-and-drop tracked assets into their preferred priority order and persists changes.
 */
@Composable
fun WatchlistPriorityListCard(
    watchlist: List<WatchlistItem>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onReorderCommitted: (List<WatchlistItem>) -> Unit,
    onRemoveWatchlist: ((ResolvedAsset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (watchlist.isEmpty()) return

    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val haptics = rememberTactileHaptics()

    val localOrder = remember { mutableStateListOf<WatchlistItem>().apply { addAll(watchlist) } }
    val lazyListState = rememberLazyListState()

    val reorderState = rememberReorderableListState(
        lazyListState = lazyListState,
        onMove = { from, to ->
            if (from in localOrder.indices && to in localOrder.indices && from != to) {
                val moved = localOrder.removeAt(from)
                localOrder.add(to, moved)
            }
        },
        onDragStarted = { haptics.tap() },
        onItemSwapped = { haptics.selectionTick() },
        onDragEnded = {
            onReorderCommitted(localOrder.toList())
        }
    )

    // Sync external Room updates when not actively dragging
    LaunchedEffect(watchlist, reorderState.draggingItemKey) {
        if (reorderState.draggingItemKey == null) {
            localOrder.clear()
            localOrder.addAll(watchlist)
        }
    }

    val displayedItems = if (localOrder.isEmpty()) watchlist else localOrder
    val boundedHeight = (displayedItems.size * 74 + 8).coerceIn(82, 370).dp

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watchlist_reorderable_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Urutan Prioritas Watchlist" else "Watchlist Priority Order",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Seret ikon pegangan atau tekan lama untuk memprioritaskan aset"
                            } else {
                                "Drag handle or long-press any asset to prioritize"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(boundedHeight)
                    .reorderable(reorderState)
                    .testTag("watchlist_reorderable_list"),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = displayedItems,
                    key = { _, item -> item.tvSymbol.ifBlank { item.id } }
                ) { index, item ->
                    val itemKey = item.tvSymbol.ifBlank { item.id }
                    val isDragging = reorderState.draggingItemKey == itemKey
                    val resolved = remember(item.tvSymbol, item.symbol) { item.toResolvedAsset() }
                    val snapshot = snapshots[resolved.tvSymbol] ?: snapshots[item.tvSymbol]
                    val hasLivePrice = snapshot != null && snapshot.lastPrice > 0.0
                    val pct = snapshot?.changePercent ?: 0.0
                    val isUp = pct >= 0.0

                    val priceDisplay = snapshot?.takeIf { it.lastPrice > 0.0 }?.let { snap ->
                        PriceFormatter.formatPriceDisplay(
                            price = snap.lastPrice,
                            isIdxStock = resolved.category == AssetCategory.IDX_STOCK,
                            isIndex = resolved.category == AssetCategory.INDEX,
                            isUsdIdr = resolved.symbol == "USDIDR",
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            compact = true,
                            priceScale = snap.priceScale,
                            isGoldSpot = resolved.symbol == "XAUUSD"
                        )
                    } ?: "—"

                    val displaySymbol = when (resolved.symbol) {
                        "USDIDR" -> "USD/IDR"
                        "EURUSD" -> "EUR/USD"
                        "XAUUSD" -> "XAU/USD"
                        "XAGUSD" -> "XAG/USD"
                        else -> item.symbol.ifBlank { resolved.symbol }
                    }

                    val isTopPriority = index == 0
                    val rowBg = when {
                        isDragging -> tpColors.cardBg
                        else -> tpColors.subtleSurface
                    }
                    val rowBorder = when {
                        isDragging -> BorderStroke(1.4.dp, tpColors.blueAccent)
                        isTopPriority -> BorderStroke(0.9.dp, tpColors.blueAccent.copy(alpha = 0.35f))
                        else -> BorderStroke(0.6.dp, tpColors.cardBorder)
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .reorderableItem(reorderState, itemKey)
                            .testTag("watchlist_priority_row_${resolved.symbol}"),
                        shape = RoundedCornerShape(18.dp),
                        color = rowBg,
                        border = rowBorder,
                        shadowElevation = if (isDragging) 10.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    onSelectAsset(resolved)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Immediate Drag Handle (Compose Foundation detectDragGestures)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .detectReorder(reorderState, itemKey)
                                    .testTag("watchlist_drag_handle_${resolved.symbol}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = if (isId) {
                                        "Seret untuk urutkan ${resolved.symbol}"
                                    } else {
                                        "Drag to reorder ${resolved.symbol}"
                                    },
                                    tint = if (isDragging) tpColors.blueAccent else tpColors.textMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Priority Rank Badge (#1, #2, ...)
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isTopPriority) tpColors.blueAccent else tpColors.pillBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTopPriority) Color.White else tpColors.textMuted
                                    )
                                )
                            }

                            Spacer(Modifier.width(9.dp))

                            AssetLogoAvatar(asset = resolved, size = 36.dp)

                            Spacer(Modifier.width(9.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displaySymbol,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.displayName.ifBlank { resolved.displayName },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 10.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.width(6.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = priceDisplay,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(12f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !hasLivePrice -> tpColors.pillBg
                                                isUp -> tpColors.greenSoft
                                                else -> tpColors.redSoft
                                            }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (hasLivePrice) PriceFormatter.formatPercent(pct) else "•••",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                !hasLivePrice -> tpColors.textMuted
                                                isUp -> tpColors.greenText
                                                else -> tpColors.redText
                                            }
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            if (onRemoveWatchlist != null) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.tap()
                                            onRemoveWatchlist(resolved)
                                        }
                                        .testTag("watchlist_remove_${resolved.symbol}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkRemove,
                                        contentDescription = if (isId) {
                                            "Hapus ${resolved.symbol} dari watchlist"
                                        } else {
                                            "Remove ${resolved.symbol} from watchlist"
                                        },
                                        tint = tpColors.textMuted,
                                        modifier = Modifier.size(20.dp)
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
