package com.kuangru52.embysic

import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.compose.AsyncImage
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

@androidx.media3.common.util.UnstableApi
class ArtistAdapter(
    var backdropProvider: (() -> com.kyant.backdrop.backdrops.LayerBackdrop?)? = null,
    private val onItemClick: (EmbyItem) -> Unit,
) : ListAdapter<EmbyItem, ArtistAdapter.ViewHolder>(DiffCallback()) {

    private var serverUrl: String = ""
    private var accessToken: String = ""

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        val prefs = recyclerView.context.getSharedPreferences("embysic_prefs", android.content.Context.MODE_PRIVATE)
        serverUrl = prefs.getString("server_url", "") ?: ""
        accessToken = prefs.getString("access_token", "") ?: ""
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val composeView = ComposeView(parent.context)
        val holder = ViewHolder(composeView)
        composeView.setContent {
            val item = holder.item ?: return@setContent
            ArtistItemRow(
                item = item,
                imageUrl = holder.imageUrl,
                backdrop = holder.backdrop,
                onClick = holder.onClick,
            )
        }
        holder.onClick = {
            holder.item?.let { onItemClick(it) }
        }
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val baseUrl = if (serverUrl.endsWith("/")) serverUrl else "$serverUrl/"
        holder.item = item
        holder.imageUrl = "${baseUrl}emby/Items/${item.Id}/Images/Primary?api_key=$accessToken"
        holder.backdrop = backdropProvider?.invoke()
    }

    class ViewHolder(view: ComposeView) : RecyclerView.ViewHolder(view) {
        var item by mutableStateOf<EmbyItem?>(null)
        var imageUrl by mutableStateOf("")
        var backdrop by mutableStateOf<com.kyant.backdrop.backdrops.LayerBackdrop?>(null)
        var onClick: () -> Unit = {}
    }

    class DiffCallback : DiffUtil.ItemCallback<EmbyItem>() {
        override fun areItemsTheSame(oldItem: EmbyItem, newItem: EmbyItem): Boolean = oldItem.Id == newItem.Id
        override fun areContentsTheSame(oldItem: EmbyItem, newItem: EmbyItem): Boolean = oldItem == newItem
    }
}

@androidx.media3.common.util.UnstableApi
@Composable
fun ArtistItemRow(
    item: EmbyItem,
    imageUrl: String,
    backdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    onClick: () -> Unit,
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and android.content.res.Configuration.SCREENLAYOUT_SIZE_MASK) >= android.content.res.Configuration.SCREENLAYOUT_SIZE_LARGE)
            && (configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
    val context = LocalContext.current
    val homeActivity = remember(context) { context.findHomeActivity() }
    val isDark = if (isTabletLandscape) true else (homeActivity?.isAppDark() ?: androidx.compose.foundation.isSystemInDarkTheme())

    val p = HoneyBead.of(isDark)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HoneyBead.margin)
                .height(68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
                placeholder = painterResource(id = R.drawable.logo),
                error = painterResource(id = R.drawable.logo),
            )

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = item.Name,
                style = HoneyBead.rowTitle,
                color = p.text,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            val count = item.RecursiveItemCount ?: item.ChildCount
            if (count != null && count > 0) {
                Text(
                    text = stringResource(R.string.folder_count_songs, count),
                    style = HoneyBead.meta,
                    color = p.tertiary,
                )
            }
        }

        HoneyHairline(
            isDark = isDark,
            modifier = Modifier.padding(start = HoneyBead.margin + 66.dp, end = HoneyBead.margin),
        )
    }
}

@androidx.media3.common.util.UnstableApi
@androidx.compose.ui.tooling.preview.Preview(name = "Artist Item Row Preview", showBackground = true)
@Composable
fun ArtistItemRowPreview() {
    androidx.compose.material3.MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E1E2C))
                .padding(16.dp)
        ) {
            ArtistItemRow(
                item = EmbyItem(
                    Id = "artist_1",
                    Name = "周杰伦",
                    Type = "MusicArtist",
                    IsFolder = true
                ),
                imageUrl = "",
                onClick = {}
            )
        }
    }
}
