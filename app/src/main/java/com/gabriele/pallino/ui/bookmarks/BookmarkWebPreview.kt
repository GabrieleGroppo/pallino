package com.gabriele.pallino.ui.bookmarks

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import java.net.URI

/** The same web metadata on Add, the bookmark's page and its card. Images are cached by Coil. */
@Composable
fun BookmarkWebPreview(preview: BookmarkPreview, color: Color, modifier: Modifier = Modifier, compact: Boolean = false, openLink: Boolean = false) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var imageFailed by remember(preview.imageUrl) { mutableStateOf(false) }
        if (preview.imageUrl != null && !imageFailed) {
            Box(
                Modifier.fillMaxWidth().height(if (compact) 100.dp else 170.dp)
                    .clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Bookmark, null, tint = color.copy(alpha = 0.3f), modifier = Modifier.size(30.dp))
                AsyncImage(
                    model = preview.imageUrl, contentDescription = "Web preview image",
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onError = { imageFailed = true },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(AppIcons.Bookmark, "Bookmark", tint = color, modifier = Modifier.size(16.dp))
            Text(URI(preview.url).host.removePrefix("www."), color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (preview.description.isNotBlank()) {
            Text(preview.description, color = color.copy(alpha = 0.85f), fontSize = if (compact) 13.sp else 15.sp,
                maxLines = if (compact) 3 else 5, overflow = TextOverflow.Ellipsis)
        }
        if (openLink) {
            Pill(onClick = {
                runCatching { uriHandler.openUri(preview.url) }.onFailure {
                    Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
                }
            }, background = color.copy(alpha = 0.12f), height = 40.dp, startPad = 12.dp, endPad = 14.dp) {
                Icon(AppIcons.Export, null, tint = color, modifier = Modifier.size(16.dp))
                Text("Open website", color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
