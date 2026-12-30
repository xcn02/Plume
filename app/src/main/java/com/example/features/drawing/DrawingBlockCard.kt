package com.example.features.drawing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.DrawingBlock
import com.example.data.model.NoteAttachment
import com.example.ui.components.AttachmentThumbnailImage
import com.example.ui.theme.LocalPlumeStrings
import javax.crypto.SecretKey

@Composable
fun DrawingBlockCard(
    drawingBlock: DrawingBlock,
    attachment: NoteAttachment?,
    imageAttachmentManager: ImageAttachmentManager?,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    isFocused: Boolean = false,
    onEdit: (() -> Unit)? = null,
    onOpenViewer: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val aspect = if (drawingBlock.width > 0 && drawingBlock.height > 0) {
        (drawingBlock.width.toFloat() / drawingBlock.height.toFloat()).coerceIn(0.6f, 1.8f)
    } else if (attachment != null && attachment.width > 0 && attachment.height > 0) {
        (attachment.width.toFloat() / attachment.height.toFloat()).coerceIn(0.6f, 1.8f)
    } else {
        0.8f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("drawing_block_${drawingBlock.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = (!readOnly && onEdit != null) || onOpenViewer != null) {
                    if (!readOnly && onEdit != null) {
                        onEdit()
                    } else {
                        onOpenViewer?.invoke()
                    }
                }
        ) {
            if (attachment != null && imageAttachmentManager != null) {
                AttachmentThumbnailImage(
                    attachment = attachment,
                    imageAttachmentManager = imageAttachmentManager,
                    vaultKey = vaultKey,
                    maxDecodePx = 1200,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 420.dp)
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape(16.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = drawingBlock.title.ifBlank { strings.features.drawingLabel },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!readOnly && onEdit != null) {
                IconButton(
                    onClick = onEdit,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xCC2A2A2E),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .testTag("draw_edit_btn_${drawingBlock.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Brush,
                        contentDescription = strings.features.editDrawingAction,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!readOnly && onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xCC2A2A2E),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .testTag("draw_delete_btn_${drawingBlock.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.features.deleteDrawingAction,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
