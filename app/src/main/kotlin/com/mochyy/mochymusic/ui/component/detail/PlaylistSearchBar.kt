// PlaylistSearchBar.kt

package com.mochyy.mochymusic.ui.component.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.theme.OpusForeground
import com.mochyy.mochymusic.ui.theme.OpusPanel
import com.mochyy.mochymusic.ui.theme.opusColor
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding

private val BarHeight = 44.dp
private val BarFill = Color(0xFF3A3D42).copy(alpha = 0.78f)

private val FieldTextCache = com.mochyy.mochymusic.ui.theme.globalTextStyle(
    TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.2).sp),
)
private val FieldText: TextStyle get() = FieldTextCache.current()

// the list's own song search across the top of a playlist or album: the field in a pill and a round close beside it, the cover softened behind
@Composable
fun PlaylistSearchBar(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    placeholder: String,
    onClose: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val fill = opusColor(BarFill, OpusPanel)
    val foreground = opusColor(OpusForeground, MaterialTheme.colorScheme.onSurface)
    val placeholderColor = opusColor(Color.White, MaterialTheme.colorScheme.onSurfaceVariant)
    val focusColor = opusColor(Color.Transparent, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f))
    val fieldShape = RoundedCornerShape(50)
    // the keyboard comes up with the bar, so typing can start straight away
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .stableStatusBarsPadding()
            .padding(start = 28.dp, end = 22.dp, top = 6.dp, bottom = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(BarHeight)
                .clip(fieldShape)
                .background(fill)
                .then(if (focused) Modifier.border(1.dp, focusColor, fieldShape) else Modifier)
                .padding(horizontal = 18.dp),
        ) {
            if (query.text.isEmpty()) {
                Text(
                    text = placeholder,
                    style = FieldText,
                    color = placeholderColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = FieldText.copy(fontWeight = FontWeight.SemiBold, color = foreground),
                cursorBrush = SolidColor(foreground),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(BarHeight)
                .clip(CircleShape)
                .background(fill)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onClose,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.podium_close),
                contentDescription = stringResource(R.string.close_search),
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
