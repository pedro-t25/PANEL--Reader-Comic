package com.example.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.VinetaTheme

private const val PAYPAL_URL = "https://paypal.me/Otako000"

@Composable
fun AboutDonateScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val accentOrange = VinetaTheme.extendedColors.coverOverlayAccent
    val paypalWord = stringResource(R.string.about_paypal_word)
    val englishText = stringResource(R.string.about_english_message)
    val spanishText = stringResource(R.string.about_spanish_message)
    val linkErrorMsg = stringResource(R.string.link_open_error)

    val openPayPal: () -> Unit = remember(context, linkErrorMsg) {
        {
            openExternalUrl(
                context = context,
                url = PAYPAL_URL,
                errorMessage = linkErrorMsg
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("about_donate_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with only the back arrow matching the reader's position and style
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("about_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White
                    )
                }
            }

            // Centered scrollable content for small screens, tablets, and landscape
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 520.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PayPalMessageBlock(
                            fullText = englishText,
                            linkWord = paypalWord,
                            accentColor = accentOrange,
                            onLinkClick = openPayPal,
                            testTag = "about_english_text"
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth(0.55f)
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        PayPalMessageBlock(
                            fullText = spanishText,
                            linkWord = paypalWord,
                            accentColor = accentOrange,
                            onLinkClick = openPayPal,
                            testTag = "about_spanish_text"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PayPalMessageBlock(
    fullText: String,
    linkWord: String,
    accentColor: Color,
    onLinkClick: () -> Unit,
    testTag: String
) {
    val annotated = remember(fullText, linkWord, accentColor) {
        buildAnnotatedString {
            append(fullText)
            val startIndex = fullText.indexOf(linkWord)
            if (startIndex >= 0) {
                val endIndex = startIndex + linkWord.length
                val linkStyle = TextLinkStyles(
                    style = SpanStyle(
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    ),
                    pressedStyle = SpanStyle(
                        color = accentColor.copy(alpha = 0.72f),
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = "paypal_link",
                        styles = linkStyle,
                        linkInteractionListener = { onLinkClick() }
                    ),
                    start = startIndex,
                    end = endIndex
                )
            }
        }
    }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 18.sp,
            lineHeight = 29.sp,
            letterSpacing = 0.15.sp,
            color = Color.White,
            textAlign = TextAlign.Center
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

private fun openExternalUrl(
    context: Context,
    url: String,
    errorMessage: String
) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}
