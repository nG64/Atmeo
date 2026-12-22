package health.athletedata.app.ui

import androidx.compose.foundation.verticalScroll
import health.athletedata.app.t
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Greeting
import health.athletedata.app.Load
import health.athletedata.app.Milestone
import health.athletedata.app.RecapPage
import health.athletedata.app.Share
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

private val weekdays get() = if (health.athletedata.app.I18n.en) listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    else listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
private val months get() = if (health.athletedata.app.I18n.en) listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    else listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

/** „Guten Morgen, Alex“ + Datum + ein Satz zum Tag. */
@Composable
fun GreetingHeader(
    name: String?, now: Greeting.Now?, plan: JSONObject?,
    today: LocalDate = LocalDate.now(), hour: Int = LocalTime.now().hour,
) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp)) {
        Text(
            (if (health.athletedata.app.I18n.en) "${weekdays[today.dayOfWeek.value - 1]}, ${today.dayOfMonth} ${months[today.monthValue - 1]}"
            else "${weekdays[today.dayOfWeek.value - 1]}, ${today.dayOfMonth}. ${months[today.monthValue - 1]}").uppercase(),
            color = TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
        )
        Text(
            Greeting.salutation(hour) + (name?.let { ", $it" } ?: ""),
            color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
        )
        Text(Greeting.sentence(plan, today, now, hour), color = TextSecondary, fontSize = TextSize.Body)
    }
}

/** Kleine Erfolge: neue Bestwerte, Countdown-Marken, längste Einheiten, Plan-Treue. */
@Composable
fun MilestonesCard(list: List<Milestone>) {
    if (list.isEmpty()) return
    DarkCard(padding = 14.dp) {
        Caps(t("Meilensteine", "Milestones"), info = Info.MILESTONES, area = Area.GOALS)
        list.take(3).forEach { m ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val (icon, color) = Sym.milestone(m.emoji)
                IconBadge(icon, color, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(m.text, color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
    }
}

/** Hinweis auf den Wochenrückblick (Sonntag ab 17 Uhr und Montag). */
@Composable
fun RecapTeaser(
    title: String = t("Dein Wochenrückblick ist da", "Your weekly recap is here"),
    sub: String = t("Wischen, staunen, teilen", "Swipe, enjoy, share"),
    onOpen: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Sym.Chart,
) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
            .background(Brush.horizontalGradient(if (ThemeState.light) listOf(Color(0xFFD5F2E3), Color(0xFFDCE7F6)) else listOf(Color(0xFF0F5132), Color(0xFF16324F))))
            .clickable(onClick = onOpen).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(TextPrimary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = TextPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                Text(sub, color = TextPrimary.copy(alpha = 0.7f), fontSize = TextSize.Footnote)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextPrimary)
        }
    }
}

fun recapVisible(now: java.time.LocalDateTime = java.time.LocalDateTime.now()) =
    (now.dayOfWeek == java.time.DayOfWeek.SUNDAY && now.hour >= 17) || now.dayOfWeek == java.time.DayOfWeek.MONDAY

