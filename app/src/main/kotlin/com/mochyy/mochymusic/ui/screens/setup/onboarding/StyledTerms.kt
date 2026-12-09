package com.mochyy.mochymusic.ui.screens.setup.onboarding

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.mochyy.mochymusic.R

@Composable
internal fun styledTermsOfUse(): AnnotatedString {
    val body = LocalResources.current.getText(R.string.terms_of_use_body)
    return remember(body) {
        buildAnnotatedString {
            append(body.toString())
            if (body is Spanned) {
                body.getSpans(0, body.length, StyleSpan::class.java)
                    .filter { it.style == Typeface.BOLD }
                    .forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), body.getSpanStart(it), body.getSpanEnd(it)) }
            }
        }
    }
}
