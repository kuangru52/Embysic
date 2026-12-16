@file:Suppress("UnstableApiUsage", "OPT_IN_IS_NOT_ENABLED")

package com.kuangru52.embysic

import kotlin.OptIn
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.LayerBackdrop

@UnstableApi
class LibraryAdapter(
    private val onItemClick: (EmbyItem) -> Unit,
    private val onItemDoubleClick: ((EmbyItem) -> Unit)? = null,
    private val onItemDelete: ((EmbyItem) -> Unit)? = null,
    var backdropProvider: (() -> LayerBackdrop?)? = null,
    private val onSelectionModeChanged: ((Boolean) -> Unit)? = null,
) : ListAdapter<EmbyItem, LibraryAdapter.ViewHolder>(DiffCallback()) {

    var items: List<EmbyItem> = emptyList()
        private set

    private var currentMediaId: String? = null
    private var currentAlbumId: String? = null
    private var currentPlayingPath: String? = null
    private var expandedDeletePosition: Int = -1

    private var isSelectionMode = false
    private val selectedIds = mutableSetOf<String>()

    private var serverUrl: String = ""
    private var accessToken: String = ""

    private var lastClickTime: Long = 0

    fun setCurrentMediaId(mediaId: String?, albumId: String? = null, path: String? = null) {
        if ((currentMediaId == mediaId) && (currentAlbumId == albumId) && (currentPlayingPath == path)) return
        // 只有「正在播放」标记发生变化的行才需要重绘，避免整表重绑
        val before = playingPositions()
        currentMediaId = mediaId
        currentAlbumId = albumId
        currentPlayingPath = path
        val after = playingPositions()
        (before + after).forEach { if (it in 0 until itemCount) notifyItemChanged(it) }
    }

    private fun playingPositions(): Set<Int> {
        val result = HashSet<Int>()
        for (i in 0 until itemCount) {
            if (isPlayingItem(getItem(i))) result.add(i)
        }
        return result
    }

    private fun isPlayingItem(item: EmbyItem): Boolean {
        val itemBaseId = item.Id.split("_").firstOrNull() ?: item.Id
        val cleanMediaId = currentMediaId?.split("_")?.firstOrNull() ?: currentMediaId
        val cleanAlbumId = currentAlbumId?.split("_")?.firstOrNull() ?: currentAlbumId

        val isPlayingTrack = (cleanMediaId != null) && ((item.Id == cleanMediaId) || (itemBaseId == cleanMediaId))
        val isPlayingFolder = item.IsFolder && (
            ((cleanAlbumId != null) && ((item.Id == cleanAlbumId) || (itemBaseId == cleanAlbumId))) ||
                ((!item.Path.isNullOrEmpty()) && (currentPlayingPath?.startsWith(item.Path) == true)) ||
                ((currentPlayingPath?.contains(item.Name, ignoreCase = true)) == true)
            )
        return isPlayingTrack || isPlayingFolder
    }

    fun setSelectionMode(enabled: Boolean) {
        if (isSelectionMode != enabled) {
            isSelectionMode = enabled
            if (!enabled) selectedIds.clear()
            onSelectionModeChanged?.invoke(enabled)
            notifyDataSetChanged()
        }
    }

    fun getSelectedItems() = currentList.filter { (it.Id in selectedIds) && (it.Id != "BACK_FOLDER") }

    fun clearExpandedDelete(): Boolean {
        if (expandedDeletePosition != -1) {
            val prev = expandedDeletePosition
            expandedDeletePosition = -1
            notifyItemChanged(prev)
            return true
        }
        return false
    }

    fun toggleSelection(itemId: String, position: Int = -1) {
        val nowSelected = if (selectedIds.contains(itemId)) {
            selectedIds.remove(itemId)
            false
        } else {
            selectedIds.add(itemId)
            true
        }
        if (position >= 0) notifyItemChanged(position) else notifyDataSetChanged()
        nowSelected
    }

    override fun submitList(newItems: List<EmbyItem>?) {
        this.items = newItems ?: emptyList()
        super.submitList(newItems)
    }

    @Suppress("UNUSED_PARAMETER")
    fun submitList(newItems: List<EmbyItem>, context: android.content.Context?) {
        submitList(newItems)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        val context = recyclerView.context
        val prefs = context.getSharedPreferences("embysic_prefs", AppCompatActivity.MODE_PRIVATE)
        serverUrl = prefs.getString("server_url", "") ?: ""
        accessToken = prefs.getString("access_token", "") ?: ""
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val composeView = ComposeView(parent.context)
        // Compose 内容只搭一次，之后靠 holder 里的快照状态驱动更新
        val holder = ViewHolder(composeView)
        composeView.setContent {
            val item = holder.item ?: return@setContent
            LibraryItemRow(
                item = item,
                isPlayingThis = holder.isPlayingThis,
                isSelected = holder.isSelected,
                showDelete = holder.showDelete,
                imageUrl = holder.imageUrl,
                onClick = holder.onClick,
                onLongClick = holder.onLongClick,
                onDeleteClick = holder.onDeleteClick,
            )
        }
        holder.onClick = {
            val item = holder.item
            if (item != null && item.Id != "BACK_FOLDER") {
                if (isSelectionMode) {
                    toggleSelection(item.Id, holder.bindingAdapterPosition)
                } else if (expandedDeletePosition != -1) {
                    val prev = expandedDeletePosition
                    expandedDeletePosition = -1
                    notifyItemChanged(prev)
                } else {
                    val currentTime = System.currentTimeMillis()
                    if ((currentTime - lastClickTime) < 300) {
                        onItemDoubleClick?.invoke(item)
                    } else {
                        onItemClick(item)
                    }
                    lastClickTime = currentTime
                }
            }
        }
        holder.onLongClick = {
            val item = holder.item
            val pos = holder.bindingAdapterPosition
            if (item != null && item.Id != "BACK_FOLDER" && onItemDelete != null && pos != RecyclerView.NO_POSITION) {
                val prev = expandedDeletePosition
                expandedDeletePosition = pos
                if (prev != -1) notifyItemChanged(prev)
                notifyItemChanged(pos)
            }
        }
        holder.onDeleteClick = {
            val item = holder.item
            val pos = holder.bindingAdapterPosition
            if (item != null) {
                if (pos != RecyclerView.NO_POSITION) {
                    expandedDeletePosition = -1
                    notifyItemChanged(pos)
                }
                onItemDelete?.invoke(item)
            }
        }
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)

        // 曲目没有真实封面标签时，primaryImageUrl 会退到父文件夹拼一个 404 地址，这里直接不给它发请求
        val serverImageUrl = if (item.Type != "Audio" || item.hasPrimaryImage()) {
            item.primaryImageUrl(serverUrl, accessToken, 300) ?: ""
        } else ""

        holder.item = item
        holder.isPlayingThis = isPlayingItem(item)
        holder.isSelected = selectedIds.contains(item.Id)
        holder.showDelete = expandedDeletePosition == position
        holder.imageUrl = serverImageUrl
    }

    class ViewHolder(val composeView: ComposeView) : RecyclerView.ViewHolder(composeView) {
        var item by mutableStateOf<EmbyItem?>(null)
        var isPlayingThis by mutableStateOf(false)
        var isSelected by mutableStateOf(false)
        var showDelete by mutableStateOf(false)
        var imageUrl by mutableStateOf("")
        var onClick: () -> Unit = {}
        var onLongClick: () -> Unit = {}
        var onDeleteClick: () -> Unit = {}
    }

    class DiffCallback : DiffUtil.ItemCallback<EmbyItem>() {
        override fun areItemsTheSame(oldItem: EmbyItem, newItem: EmbyItem): Boolean = oldItem.Id == newItem.Id
        override fun areContentsTheSame(oldItem: EmbyItem, newItem: EmbyItem): Boolean {
            return (oldItem.Id == newItem.Id) &&
                (oldItem.Name == newItem.Name) &&
                (oldItem.UserData?.IsFavorite == newItem.UserData?.IsFavorite) &&
                (oldItem.UserData?.PlaybackPositionTicks == newItem.UserData?.PlaybackPositionTicks)
        }
    }
}

/**
 * 文件夹行的副标题。
 *
 * 只装曲目的文件夹报「N 首」，里面还有子文件夹的合集报「N 个文件夹」——否则 82 张专辑会被说成 82 首。
 * 判据是 Emby 的两个计数：子项只有歌时「递归子项数」和「直接子项数」相等；
 * 一旦还有下一层文件夹，递归计数会把歌也算进去，必然大于直接子项数。
 */
private fun folderMetaText(context: android.content.Context, item: EmbyItem): String {
    val direct = item.ChildCount ?: 0
    if (direct <= 0) return ""
    val recursive = item.RecursiveItemCount ?: 0
    return if (recursive > direct) {
        context.getString(R.string.folder_count_folders, direct)
    } else {
        context.getString(R.string.folder_count_songs, direct)
    }
}

fun getQualityTag(item: EmbyItem): String? {
    val source = item.MediaSources?.firstOrNull() ?: return null
    val stream = source.MediaStreams?.firstOrNull { (it.Codec != null) && (it.Codec.lowercase() != "mjpeg") && (it.Codec.lowercase() != "png") }
    val codec = stream?.Codec?.uppercase() ?: source.Container?.uppercase() ?: return null
    val sampleRate = stream?.SampleRate ?: 0
    val bitRate = stream?.BitRate ?: source.Bitrate ?: 0

    return when (codec) {
        "FLAC" -> if (sampleRate >= 88200 || bitRate > 1500000) "Hi-Res 24bit" else if (sampleRate >= 48000) "FLAC 24bit" else "FLAC"
        "ALAC", "DSD", "WAV" -> "Hi-Res"
        "AAC", "MP3" -> if (bitRate >= 320000) "320K" else codec
        else -> codec
    }
}

/**
 * Honey Bead track row: 54pt, tertiary track number (ember waveform while playing), 10pt-radius
 * art, bold title over secondary meta, duration in tertiary. The playing row sits on a white slab.
 */
@UnstableApi
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryItemRow(
    item: EmbyItem,
    isPlayingThis: Boolean,
    isSelected: Boolean,
    showDelete: Boolean,
    imageUrl: String,
    backdrop: LayerBackdrop? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = (configuration.screenLayout and android.content.res.Configuration.SCREENLAYOUT_SIZE_MASK) >= android.content.res.Configuration.SCREENLAYOUT_SIZE_LARGE &&
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current
    val homeActivity = remember(context) { context.findHomeActivity() }
    val isDark = if (isTabletLandscape) true else (homeActivity?.isAppDark() ?: isSystemInDarkTheme())
    val p = HoneyBead.of(isDark)

    val isParentFolder = item.Id == "BACK_FOLDER"
    val isFolderLike = (item.IsFolder) || (item.Type == "CollectionFolder") || (item.Type == "MusicArtist") || (item.Type == "MusicAlbum") || (isParentFolder)

    val qualityTag = if (!isFolderLike) getQualityTag(item) else null
    val isFavorite = item.UserData?.IsFavorite == true

    val rowBackground = when {
        isParentFolder -> Color.Transparent
        isSelected -> p.tile
        else -> Color.Transparent
    }
    val rowShape = RoundedCornerShape(if (isPlayingThis) 14.dp else 12.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 1.dp)
            .then(
                // 正在播放的行用液态玻璃底
                if (isPlayingThis) Modifier.frostedRow(isDark = isDark, accent = p.accent, corner = 14.dp)
                else Modifier
            )
            .clip(rowShape)
            .background(rowBackground)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isFolderLike) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.CenterStart) {
                    if (isPlayingThis) {
                        EmberWaveform(isDark = isDark, isPlaying = PlaybackUiState.isPlaying)
                    } else {
                        val trackNum = item.IndexNumber ?: run {
                            val nameToMatch = item.FileName ?: item.Filename ?: item.Name
                            Regex("""^(\d{1,3})[\s._\-]""").find(nameToMatch.trim())?.groupValues?.get(1)?.toIntOrNull()
                        }
                        Text(
                            text = if (trackNum != null && trackNum > 0) trackNum.toString() else "",
                            style = HoneyBead.meta,
                            color = p.tertiary,
                        )
                    }
                }
            } else if (isPlayingThis) {
                // 正在播放的文件夹（含「上一级」那行）：左边同样摆上跳动波形
                Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.CenterStart) {
                    EmberWaveform(isDark = isDark, isPlaying = PlaybackUiState.isPlaying)
                }
            } else {
                Spacer(modifier = Modifier.width(6.dp))
            }

            when {
                isParentFolder -> androidx.compose.material3.Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_up_one_level),
                    tint = p.ink.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(22.dp),
                )

                else -> {
                    // 在线补封面成功后 version 会 +1，这里重新取一次文件，行内立刻换成真封面
                    val coverVersion by CoverResolver.version.collectAsState()
                    val localCover = remember(item.Id, coverVersion) { CoverResolver.coverFile(context, item.Id) }
                    val canFetchOnline = !isParentFolder && (!isFolderLike || item.Type == "MusicAlbum")
                    val missingOnServer = !item.hasPrimaryImage()
                    LaunchedEffect(item.Id, imageUrl, coverVersion) {
                        if (canFetchOnline && missingOnServer && !localCover.exists()) {
                            CoverResolver.ensure(
                                context = context,
                                itemId = item.Id,
                                title = item.Name,
                                artist = item.AlbumArtist ?: item.Artists?.firstOrNull(),
                                album = if (item.Type == "MusicAlbum") null else item.Album,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(HoneyBead.artShape),
                    ) {
                        // 底层兜底：文件夹画条纹磁贴，曲目画扁平海报（不再出现旧 logo / 绿菱形）
                        if (isFolderLike) {
                            Box(modifier = Modifier.fillMaxSize().background(p.tile)) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(HoneyBead.stripeWidth)
                                        .height(44.dp)
                                        .background(HoneyBead.stripeFor(item.Name ?: "", p)),
                                )
                            }
                        } else {
                            HoneyAlbumPoster(seed = item.Name ?: "", isDark = isDark)
                        }

                        if (imageUrl.isNotEmpty() || localCover.exists()) {
                            val imageModel = remember(item.Id, imageUrl, coverVersion) {
                                coil.request.ImageRequest.Builder(context)
                                    .data(if (localCover.exists()) localCover else imageUrl)
                                    .crossfade(enable = true)
                                    .build()
                            }
                            AsyncImage(
                                model = imageModel,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.Name,
                    style = HoneyBead.rowTitle,
                    // 正在播放：标题直接换成强调色，滚到白底上也一眼能认出来
                    color = if (isPlayingThis) p.accent else p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val artistText = item.Artists?.joinToString(", ") ?: item.AlbumArtist ?: ""
                val albumText = item.Album ?: ""
                val subText = when {
                    !isFolderLike && artistText.isNotEmpty() && albumText.isNotEmpty() -> "$artistText · $albumText"
                    !isFolderLike && artistText.isNotEmpty() -> artistText
                    !isFolderLike && albumText.isNotEmpty() -> albumText
                    isFolderLike -> folderMetaText(context, item)
                    else -> ""
                }
                if (subText.isNotEmpty()) {
                    Text(
                        text = subText,
                        style = HoneyBead.meta,
                        color = if (isPlayingThis) p.accent.copy(alpha = 0.78f) else p.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!qualityTag.isNullOrEmpty()) {
                        HoneyCapsule(text = qualityTag, isDark = isDark)
                    }
                    if (isFavorite && !isFolderLike) {
                        if (!qualityTag.isNullOrEmpty()) Spacer(modifier = Modifier.width(6.dp))
                        androidx.compose.material3.Icon(
                            painter = painterResource(id = R.drawable.ic_heart),
                            contentDescription = stringResource(R.string.cd_favorited),
                            tint = p.accent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                if (!isFolderLike && item.RunTimeTicks != null && item.RunTimeTicks > 0) {
                    val totalSeconds = item.RunTimeTicks / 10000000
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(java.util.Locale.getDefault(), "%d:%02d", totalSeconds / 60, totalSeconds % 60),
                        style = HoneyBead.meta,
                        color = p.tertiary,
                    )
                }
            }

            if (showDelete) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onDeleteClick,
                    color = HoneyDanger,
                    shape = HoneyBead.buttonShape,
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        fontSize = 13.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@UnstableApi
@androidx.compose.ui.tooling.preview.Preview(name = "Honey Bead Row", showBackground = true)
@Composable
fun LibraryItemRowLightPreview() {
    androidx.compose.material3.MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HoneyBead.light.canvas)
                .padding(vertical = 12.dp),
        ) {
            Column {
                LibraryItemRow(
                    item = EmbyItem(
                        Id = "1",
                        Name = "晴天",
                        Type = "Audio",
                        IsFolder = false,
                        Artists = listOf("周杰伦"),
                        Album = "叶惠美",
                        RunTimeTicks = 2690000000L,
                        UserData = UserData(IsFavorite = true),
                    ),
                    isPlayingThis = true,
                    isSelected = false,
                    showDelete = false,
                    imageUrl = "",
                    onClick = {},
                    onLongClick = {},
                    onDeleteClick = {},
                )
                LibraryItemRow(
                    item = EmbyItem(Id = "2", Name = "叶惠美", Type = "MusicAlbum", IsFolder = true, ChildCount = 11),
                    isPlayingThis = false,
                    isSelected = false,
                    showDelete = false,
                    imageUrl = "",
                    onClick = {},
                    onLongClick = {},
                    onDeleteClick = {},
                )
            }
        }
    }
}
