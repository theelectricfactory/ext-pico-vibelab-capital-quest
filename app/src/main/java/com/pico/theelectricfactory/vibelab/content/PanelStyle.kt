package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.DrawableRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween as animationTween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.SliderDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.tween
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.platform.Material
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalAppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.theme.fontFamily
import kotlin.math.roundToInt

/*
 * The single place the panels' look is defined.
 *
 * Nothing below is specific to one panel: the panel surfaces ([DescriptionPanel],
 * [PromptPanel], [SummaryPanel], [ResultCard]), the [PrimaryButton] and the text styles all read the
 * constants here. Change a value or a modifier chain in this file and every panel in the app follows —
 * that is the point. Panel files hold content and nothing else.
 */

// ---------------------------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------------------------

/** Panels share one width so they line up when placed side by side. */
internal val PANEL_WIDTH = 560.dp

internal val PANEL_CORNER_RADIUS = 24.dp
internal val FLOATING_CARD_Z_OFFSET = 16.dp

internal val PANEL_MATERIAL = Material.Thin

/** Colours of the quiz prompt (find-city panel). */
internal val ACCENT_BLUE = Color(0xFF5E9BE6)
internal val ACCENT_TURQUOISE = Color(0xFF5CC6E6)
internal val HINT_TEXT_COLOR = Color(0xFF9AA2B1)
internal val DIFFICULTY_EASY_COLOR = Color(0xFF3FD2B0)
internal val DIFFICULTY_MEDIUM_COLOR = Color(0xFFE8B34A)
internal val DIFFICULTY_HARD_COLOR = Color(0xFFE06D4A)

/** A gold capital in the collection — hit without a clue: its pin, and its count on the collection bar. */
internal val COLLECTION_GOLD_COLOR = Color(0xFFFFC83D)
internal val PROMPT_PANEL_BACKDROP = Color(0xFF22262F)
internal val PROMPT_PANEL_BORDER = Color(0xFF3A404D)

/** The panels' glass: slate, a touch lighter at the top than at the bottom as if lit from above (PanelGlass.kt). */
internal val PANEL_SURFACE_TOP = Color(0xFF2C313C)
internal val PANEL_SURFACE_BOTTOM = Color(0xFF1B1E26)

/** The 3D move bar under the game (MoveBar.kt): a light slate that reads against the room, like the glass's edge. */
internal val MOVE_BAR_COLOR = Color(0xFF7A8296)

/** The labels of the score and lives bars and of the help panel's heading: a bright cyan. */
internal val LABEL_CYAN = Color(0xFF55B9DE)

/** The large city name: turquoise into mint, left to right. */
private val HEADLINE_GRADIENT = listOf(Color(0xFF3CC8D8), Color(0xFF52E0A6))

// ---------------------------------------------------------------------------------------------
// Language
// ---------------------------------------------------------------------------------------------

/**
 * The font of labels and figures: the interface's own sans, in every language — set in capitals
 * and spaced a little in Latin, with tabular figures so a changing score never jitters.
 */
@Composable
private fun labelFamily(): FontFamily = LocalAppLanguage.current.fontFamily

/** Figures all one width ("tnum"), so a number that changes keeps its place. */
private const val TABULAR_FIGURES = "tnum"

/**
 * Letter spacing written for spaced-out Latin capitals ("HOW TO PLAY"). Chinese has no capitals and
 * its characters already sit apart, so it gets a fraction of it — at full width it falls apart into
 * single characters.
 */
@Composable
private fun tracking(latin: TextUnit, language: AppLanguage = LocalAppLanguage.current): TextUnit =
    if (language == AppLanguage.Chinese) latin * CHINESE_TRACKING else latin

private const val CHINESE_TRACKING = 0.25f

// ---------------------------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------------------------

/** How opaque a disabled control is drawn. */
internal const val DISABLED_ALPHA = 0.35f

internal val PRIMARY_BUTTON_WIDTH = 340.dp
/**
 * The `large` [PrimaryButton], for the intro's mode buttons. Three of them in a row (Continue,
 * Classic, Collector) must fit a wrapped panel's width: past about 1,280 dp for the row, the
 * platform squeezes the last button.
 */
internal val PRIMARY_BUTTON_LARGE_WIDTH = 380.dp
internal val PRIMARY_BUTTON_CORNER_RADIUS = 18.dp

/** The surface under [PromptPanel], [DescriptionPanel] and the rest: the glass ([panelGlass]), then its padding. */
@Composable
private fun DarkPanel(
    centered: Boolean,
    width: Dp = PANEL_WIDTH,
    padding: PaddingValues = PANEL_PADDING,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier.width(width)
                .panelGlass()
                .padding(padding),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        content = content,
    )
}

/** Near-black, blue-outlined, centred panel for the quiz prompt. */
@Composable
internal fun PromptPanel(content: @Composable ColumnScope.() -> Unit) =
    PromptColumn(PANEL_WIDTH, content)

/** Width of [SummaryPanel]: just enough for a score and a line or two of text. */
internal val SUMMARY_PANEL_WIDTH = 380.dp

/** The [PromptPanel] look, narrower, for short summaries such as the game-over score. */
@Composable
internal fun SummaryPanel(content: @Composable ColumnScope.() -> Unit) =
    PromptColumn(SUMMARY_PANEL_WIDTH, content)

/** The padding inside a [DarkPanel]. */
private val PANEL_PADDING = PaddingValues(horizontal = 48.dp, vertical = 44.dp)

/** The tighter padding of a [DialogPanel]. */
private val DIALOG_PANEL_PADDING = PaddingValues(horizontal = 32.dp, vertical = 28.dp)

/**
 * The [PromptPanel] look with tighter padding, for the questions and settings that open in front of
 * the game (leave, settings): compact, so they cover as little of it as they can.
 */
@Composable
internal fun DialogPanel(content: @Composable ColumnScope.() -> Unit) =
    PromptColumn(PANEL_WIDTH, content, DIALOG_PANEL_PADDING)

/**
 * A [DialogPanel] as narrow as the side panels ([DESCRIPTION_PANEL_WIDTH]), for one that opens
 * beside the globe rather than in front of it (Collector's album, in the clues' place).
 */
@Composable
internal fun SideDialogPanel(content: @Composable ColumnScope.() -> Unit) =
    PromptColumn(DESCRIPTION_PANEL_WIDTH, content, DIALOG_PANEL_PADDING)

/**
 * A [DialogPanel] laid out wide rather than tall: [header] centred on top, two columns of settings
 * side by side ([left], [right], each [WIDE_DIALOG_COLUMN_WIDTH]), and [actions] in one centred row
 * beneath. Settings uses it because a panel stacked any taller is cut off at the bottom by the
 * platform, however its content is measured.
 */
@Composable
internal fun WideDialogPanel(
    header: @Composable ColumnScope.() -> Unit,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) =
    PromptColumn(
        width = WIDE_DIALOG_COLUMN_WIDTH * 2 + WIDE_DIALOG_COLUMN_GAP + WIDE_DIALOG_SIDE_PADDING * 2,
        content = {
            header()
            Row(horizontalArrangement = Arrangement.spacedBy(WIDE_DIALOG_COLUMN_GAP)) {
                Column(Modifier.width(WIDE_DIALOG_COLUMN_WIDTH), content = left)
                Column(Modifier.width(WIDE_DIALOG_COLUMN_WIDTH), content = right)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(WIDE_DIALOG_COLUMN_GAP), content = actions)
        },
        padding = PaddingValues(horizontal = WIDE_DIALOG_SIDE_PADDING, vertical = 28.dp),
    )

private val WIDE_DIALOG_COLUMN_WIDTH = 430.dp
private val WIDE_DIALOG_COLUMN_GAP = 48.dp
private val WIDE_DIALOG_SIDE_PADDING = 32.dp

@Composable
private fun PromptColumn(
    width: Dp,
    content: @Composable ColumnScope.() -> Unit,
    padding: PaddingValues = PANEL_PADDING,
) =
    DarkPanel(centered = true, width = width, padding = padding) {
        // The prompt's lines sit closer together than the default panel rhythm.
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }

internal val DESCRIPTION_PANEL_WIDTH = 440.dp
internal val BODY_TEXT_COLOR = Color(0xFFB8C0D0)

/** The [PromptPanel] colourway, narrower and left-aligned, for a block of reading text. */
@Composable
internal fun DescriptionPanel(content: @Composable ColumnScope.() -> Unit) =
    DarkPanel(
        centered = false,
        width = DESCRIPTION_PANEL_WIDTH,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }

/** A small button at the foot of a [DescriptionPanel] ("More info"): the secondary look. */
@Composable
internal fun PanelLinkButton(label: String, onClick: () -> Unit) {
    Box(modifier = Modifier.padding(top = 6.dp)) {
        ActionButton(
            label = label,
            onClick = onClick,
            modifier = Modifier.width(LINK_BUTTON_WIDTH),
            look = ButtonLook.Secondary,
            verticalPadding = 12.dp,
        )
    }
}

private val LINK_BUTTON_WIDTH = 200.dp

/** A heading inside a [DescriptionPanel]: the city's name, left-aligned. */
@Composable
internal fun DescriptionTitle(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
        color = LABEL_CYAN,
    )
}

/** A paragraph of reading text. */
@Composable
internal fun PanelBody(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyLargeMultiline,
        color = BODY_TEXT_COLOR,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/**
 * A hint's text: [PanelBody], but always [HINT_MIN_LINES] tall. The hint panel is placed by its
 * centre, so a panel whose height followed each hint would grow up into the help panel above it;
 * at a fixed height every hint fits and the panel never moves.
 */
@Composable
internal fun HintBody(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyLargeMultiline,
        color = BODY_TEXT_COLOR,
        minLines = HINT_MIN_LINES,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Lines reserved for a hint: room for the longest one in cities.json (~150 characters). */
internal const val HINT_MIN_LINES = 4

/** The small heading above a piece of information on a [DescriptionPanel] ("DID YOU KNOW?"). */
@Composable
internal fun PanelFieldLabel(text: String) {
    FieldLabelText(text, Modifier.padding(top = 14.dp))
}

/** A labelled value on one line of a [DescriptionPanel]: "POPULATION  About 3 million". */
@Composable
internal fun PanelField(label: String, value: String) {
    // Label and value differ in size, so they share a text baseline rather than a box edge.
    Row(modifier = Modifier.padding(top = 14.dp)) {
        FieldLabelText(label, Modifier.alignByBaseline())
        Spacer(modifier = Modifier.width(12.dp))
        // Reads like the panel's body text, not like a stat.
        Text(
            text = value,
            style = PicoTheme.typography.bodyLargeMultiline,
            color = BODY_TEXT_COLOR,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun FieldLabelText(text: String, modifier: Modifier) {
    Text(
        text = text.uppercase(),
        style =
            PicoTheme.typography.labelLarge.copy(
                fontFamily = labelFamily(),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = tracking(1.5.sp),
            ),
        color = ACCENT_BLUE, // Same blue as the panel's "Capital of …" line.
        modifier = modifier,
    )
}

/**
 * A block of [PanelToggle]s in a [DescriptionPanel]: set off from what is above it, with its own
 * switches stacked close — [PANEL_TOGGLE_GAP] apart — so they read as one list of settings rather
 * than separate rows.
 */
@Composable
internal fun PanelToggles(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(PANEL_TOGGLE_GAP),
        content = content,
    )
}

/** The space between two [PanelToggle]s in a [PanelToggles] block. */
private val PANEL_TOGGLE_GAP = 10.dp

/** How much a toggle's switch grows while hovered, so the highlight is unmistakable. */
private const val PANEL_TOGGLE_HOVER_SCALE = 1.18f
private const val PANEL_TOGGLE_HOVER_MILLIS = 150

// The on/off switch: a wide pill with its state written inside, opposite the thumb.
private val ON_OFF_SWITCH_WIDTH = 96.dp
private val ON_OFF_SWITCH_HEIGHT = 40.dp
private val ON_OFF_SWITCH_INSET = 5.dp
private val ON_OFF_THUMB_SIZE = ON_OFF_SWITCH_HEIGHT - ON_OFF_SWITCH_INSET * 2
private val ON_OFF_THUMB_TRAVEL = ON_OFF_SWITCH_WIDTH - ON_OFF_SWITCH_INSET * 2 - ON_OFF_THUMB_SIZE
private val ON_OFF_THUMB_ON_COLOR = Color.White
private val ON_OFF_THUMB_OFF_COLOR = Color(0xFF9AA4B8) // STATUS_LABEL_COLOR, declared further down.

/**
 * A labelled on/off switch on one line of a [DescriptionPanel], inside [PanelToggles]: the label
 * on the left, an [OnOffSwitch] pushed to the right edge.
 *
 * While hovered the switch also grows by [PANEL_TOGGLE_HOVER_SCALE], so the highlight is
 * unmistakable. Only the switch reacts; the row stays as it is.
 */
@Composable
internal fun PanelToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.uppercase(),
            style = settingLabelStyle(),
            color = SETTING_LABEL_COLOR,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier =
                Modifier.spatialHoverEffect { hover ->
                    animation(tween(durationMillis = PANEL_TOGGLE_HOVER_MILLIS)) {
                        scale(if (hover.isActive) PANEL_TOGGLE_HOVER_SCALE else 1f)
                    }
                }
        ) {
            OnOffSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/**
 * A wide pill switch with its state written inside — "ON" beside the thumb on the right, "OFF"
 * beside it on the left. On, it takes [PrimaryButton]'s look; off, the quiet navy of
 * the secondary buttons. [PrimaryButton]'s interaction recipe, the thumb sliding between the ends.
 */
@Composable
private fun OnOffSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val strings = LocalStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val look = if (checked) ButtonLook.Primary else ButtonLook.Secondary
    val thumbX by animateDpAsState(if (checked) ON_OFF_THUMB_TRAVEL else 0.dp, label = "thumb")
    Box(
        modifier =
            Modifier.size(ON_OFF_SWITCH_WIDTH, ON_OFF_SWITCH_HEIGHT)
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .buttonGlass(look, ON_OFF_SWITCH_HEIGHT / 2)
                .spatialHoverEffect()
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(ON_OFF_SWITCH_INSET),
    ) {
        // The state's word fills the side the thumb has left.
        Box(
            modifier =
                Modifier.fillMaxHeight()
                    .width(ON_OFF_THUMB_TRAVEL)
                    .align(if (checked) Alignment.CenterStart else Alignment.CenterEnd),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (checked) strings.on else strings.off,
                style =
                    PicoTheme.typography.bodyMedium.copy(
                        fontFamily = labelFamily(),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = tracking(1.sp),
                    ),
                color = BUTTON_TEXT_COLOR,
                maxLines = 1,
            )
        }
        Box(
            modifier =
                Modifier.padding(start = thumbX)
                    .size(ON_OFF_THUMB_SIZE)
                    .clip(CircleShape)
                    .background(if (checked) ON_OFF_THUMB_ON_COLOR else ON_OFF_THUMB_OFF_COLOR)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Status bar (score)
// ---------------------------------------------------------------------------------------------

// Each section of the bars is as wide as its content needs (the title-large sans in capitals,
// values up to four digits), so a bar is no longer than it has to be. Widen one here if its text
// is clipped.
private val STATUS_SCORE_WIDTH = 190.dp
private val STATUS_BEST_WIDTH = 270.dp
private val STATUS_BAR_PADDING_H = 26.dp

/** The score bar: score and best score, one divider between them. */
internal val STATUS_BAR_WIDTH = STATUS_BAR_PADDING_H * 2 + STATUS_SCORE_WIDTH + STATUS_BEST_WIDTH + 1.dp

/** How far the score section's centre sits from the score bar's centre (negative: to the left). */
internal val STATUS_SCORE_CENTER_X = -STATUS_BAR_WIDTH / 2 + STATUS_BAR_PADDING_H + STATUS_SCORE_WIDTH / 2

// The lives bar: its label, then one slot per life. The slots are where the 3D hearts stand, so
// the scene places them from [livesSlotCenterX] — keep the two in step.
private val LIVES_LABEL_WIDTH = 116.dp
private val LIFE_SLOT_SIZE = 42.dp
private val LIFE_SLOT_GAP = 8.dp
private val LIFE_EMPTY_GLYPH_SIZE = 30.sp

/** The lives bar's width for [maxLives] slots. */
internal fun livesBarWidth(maxLives: Int): Dp =
    STATUS_BAR_PADDING_H * 2 + LIVES_LABEL_WIDTH + LIFE_SLOT_SIZE * maxLives + LIFE_SLOT_GAP * (maxLives - 1)

/** How far life slot [index]'s centre sits from the lives bar's centre (positive: to the right). */
internal fun livesSlotCenterX(index: Int, maxLives: Int): Dp =
    -livesBarWidth(maxLives) / 2 + STATUS_BAR_PADDING_H + LIVES_LABEL_WIDTH +
        (LIFE_SLOT_SIZE + LIFE_SLOT_GAP) * index + LIFE_SLOT_SIZE / 2

/** How wide a 3D heart stands in its slot: a little narrower than the slot, so neighbours never touch. */
internal val LIFE_HEART_WIDTH = 38.dp

internal val STATUS_BAR_DIVIDER_HEIGHT = 32.dp
internal val STATUS_LABEL_COLOR = LABEL_CYAN
internal val STATUS_VALUE_COLOR = Color.White
private val STATUS_DIVIDER_COLOR = Color.White.copy(alpha = 0.22f)
internal val STATUS_SCORE_COLOR = Color(0xFF3FD2B0)
internal val STREAK_COLOR = Color(0xFFFFD84A)

/**
 * The streak callout's fixed width, its text drawn from the left edge, so the scene knows where
 * that edge is and can line it up with the "+♥" below.
 */
internal val STREAK_BADGE_WIDTH = 320.dp
internal val LIFE_FULL_COLOR = Color(0xFFE0524A)
internal val LIFE_EMPTY_COLOR = Color(0xFF3A3F4B)

/** Both bars' height: one line of their title-large text and its padding. Fixed, so a 3D plate can match it. */
internal val STATUS_BAR_HEIGHT = 72.dp

/**
 * A compact single-row bar in the [PromptPanel] colourway, [width] wide and [STATUS_BAR_HEIGHT]
 * tall: the score bar ([StatusScore], [StatusBarDivider], [StatusBestScore]) or the lives bar
 * ([StatusLives]). Without [glass] it is only its content, for a bar whose glass is a 3D plate
 * behind it ([glassPlateBitmap]).
 */
@Composable
internal fun StatusBar(
    width: Dp = STATUS_BAR_WIDTH,
    glass: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier.width(width)
                .height(STATUS_BAR_HEIGHT)
                .then(
                    if (glass) Modifier.panelGlass() else Modifier
                )
                .padding(horizontal = STATUS_BAR_PADDING_H),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The thin vertical rule between two sections of a [StatusBar]. */
@Composable
internal fun StatusBarDivider() {
    Box(
        modifier =
            Modifier.width(1.dp).height(STATUS_BAR_DIVIDER_HEIGHT).background(STATUS_DIVIDER_COLOR)
    )
}

/** The current score, as the first section of a [StatusBar], its value in the score green. */
@Composable
internal fun StatusScore(label: String, value: Int) =
    StatusStat(label, value.toString(), STATUS_SCORE_WIDTH, highlight = true)

/** The best score, as the second section of a [StatusBar]. */
@Composable
internal fun StatusBestScore(label: String, value: Int) =
    StatusStat(label, value.toString(), STATUS_BEST_WIDTH, highlight = false)

/**
 * One "LABEL: value" section of a [StatusBar]: the label in capitals in [LABEL_CYAN], the value in
 * white — or, with [highlight], the score green — in tabular figures.
 */
@Composable
private fun StatusStat(label: String, value: String, width: Dp, highlight: Boolean) =
    StatusSection(label, value, if (highlight) STATUS_SCORE_COLOR else STATUS_VALUE_COLOR, Modifier.width(width))

/**
 * The collection bar (Collector mode), in place of the score and lives bars and as wide as both
 * together ([width]): how many capitals are collected, then how many of them are gold.
 */
@Composable
internal fun CollectionBar(width: Dp, content: @Composable RowScope.() -> Unit) =
    StatusBar(width = width, content = content)

/** The collection bar's first half: "COLLECTED 37 / 230", in the score green. */
@Composable
internal fun RowScope.StatusCollected(label: String, value: String) =
    StatusSection(label, value, STATUS_SCORE_COLOR, Modifier.weight(1f))

/** The collection bar's second half: "GOLD 5", in gold. */
@Composable
internal fun RowScope.StatusGold(label: String, value: Int) =
    StatusSection(label, value.toString(), COLLECTION_GOLD_COLOR, Modifier.weight(1f))

/**
 * How far the "collected" section's centre sits from the centre of a [CollectionBar] [width] wide
 * (negative: to the left) — where a collected capital's "+1" lands.
 */
internal fun collectedSectionCenterX(width: Dp): Dp =
    -width / 2 + STATUS_BAR_PADDING_H + (width - STATUS_BAR_PADDING_H * 2 - 1.dp) / 4

@Composable
private fun StatusSection(label: String, value: String, valueColor: Color, modifier: Modifier) {
    val style = statusTextStyle()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label.uppercase() + " ", style = style, color = STATUS_LABEL_COLOR, maxLines = 1, softWrap = false)
        Text(
            text = value,
            maxLines = 1,
            softWrap = false,
            style = style.copy(fontWeight = FontWeight.Bold, color = Color.Unspecified),
            color = valueColor,
        )
    }
}

/** The bars' text: title-large, semibold, in capitals spaced a little, tabular figures. */
@Composable
private fun statusTextStyle(): TextStyle =
    PicoTheme.typography.titleLarge.copy(
        fontFamily = labelFamily(),
        fontWeight = FontWeight.SemiBold,
        letterSpacing = tracking(1.sp),
        fontFeatureSettings = TABULAR_FIGURES,
    )

/**
 * The lives bar's content: [label], then one slot per life. With [heartsIn3D] the slots stay
 * empty — a 3D heart stands in each, in front of the bar, red or spent (LivesHearts.kt); without,
 * a red heart for each life held and a dimmed one for each lost.
 */
@Composable
internal fun StatusLives(label: String, lives: Int, maxLives: Int, heartsIn3D: Boolean) {
    val style = statusTextStyle()
    Text(
        text = label.uppercase(),
        style = style,
        color = STATUS_LABEL_COLOR,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.width(LIVES_LABEL_WIDTH),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(LIFE_SLOT_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(maxLives) { i ->
            val full = i < lives
            Box(modifier = Modifier.size(LIFE_SLOT_SIZE), contentAlignment = Alignment.Center) {
                if (!heartsIn3D) {
                    Text(
                        text = "♥",
                        style = style.copy(fontSize = LIFE_EMPTY_GLYPH_SIZE),
                        color = if (full) LIFE_FULL_COLOR else LIFE_EMPTY_COLOR,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * The main call-to-action ("PLAY", "NEXT CAPITAL"). Every tappable thing follows this
 * interaction recipe — z offset for depth, clip first, hover before click, press glow and haptics —
 * here in the 3D title's cyan, so it reads as the main action.
 */
@Composable
internal fun PrimaryButton(
    label: String,
    onClick: () -> Unit,
    large: Boolean = false,
    enabled: Boolean = true,
) =
    ActionButton(
        label = label,
        onClick = onClick,
        modifier = Modifier.width(if (large) PRIMARY_BUTTON_LARGE_WIDTH else PRIMARY_BUTTON_WIDTH),
        look = ButtonLook.Primary,
        large = large,
        enabled = enabled,
    )

/**
 * The one interaction recipe behind every text button: [modifier] sizes it, then z offset for depth,
 * its glass in one of the [ButtonLook]s ([buttonGlass], which clips first), hover before click, press glow and haptics.
 */
@Composable
private fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    look: ButtonLook,
    large: Boolean = false,
    enabled: Boolean = true,
    // The language the label is written in, when it is not the interface's: its own font.
    labelLanguage: AppLanguage? = null,
    verticalPadding: Dp = if (large) 28.dp else 22.dp,
    // A label that is a symbol rather than a word (the step buttons' − / +) is drawn larger.
    symbolSize: TextUnit = TextUnit.Unspecified,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .offset(z = FLOATING_CARD_Z_OFFSET)
                // Disabled: dimmed, with no hover highlight and no click.
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .buttonGlass(look, PRIMARY_BUTTON_CORNER_RADIUS)
                .then(if (enabled) Modifier.spatialHoverEffect() else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.uppercase(),
            style =
                (if (large) PicoTheme.typography.titleLarge else PicoTheme.typography.titleMedium).copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing =
                        tracking(if (large) 3.sp else 2.sp, labelLanguage ?: LocalAppLanguage.current),
                    fontFamily = labelLanguage?.fontFamily ?: PicoTheme.typography.titleMedium.fontFamily,
                ).let { if (symbolSize.isSpecified) it.copy(fontSize = symbolSize, lineHeight = symbolSize) else it },
            color = BUTTON_TEXT_COLOR,
            textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Confirmation (leave experience)
// ---------------------------------------------------------------------------------------------

private val CONFIRM_BUTTON_GAP = 16.dp

/** A [PromptPanel]'s question, centred and white ("Leave the experience?"). */
@Composable
internal fun ConfirmTitle(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        textAlign = TextAlign.Center,
    )
}

/**
 * The two answers at the bottom of a confirmation, side by side and equally wide: backing out on the
 * left, the confirming choice on the right — in red when it ends or erases something
 * ([destructive]), otherwise in the [PrimaryButton]'s blue.
 */
@Composable
internal fun ConfirmActions(
    cancelLabel: String,
    onCancel: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    destructive: Boolean = true,
    // A third answer between the two, in red, that goes ahead while giving something up ("Don't
    // save"); the confirming one is then the blue, keeping one.
    discardLabel: String? = null,
    onDiscard: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(CONFIRM_BUTTON_GAP),
    ) {
        ActionButton(
            label = cancelLabel,
            onClick = onCancel,
            modifier = Modifier.weight(1f),
            look = ButtonLook.Secondary,
        )
        if (discardLabel != null) {
            ActionButton(
                label = discardLabel,
                onClick = onDiscard,
                modifier = Modifier.weight(1f),
                look = ButtonLook.Danger,
            )
        }
        val red = destructive && discardLabel == null
        ActionButton(
            label = confirmLabel,
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
            look = if (red) ButtonLook.Danger else ButtonLook.Primary,
        )
    }
}

/** A [DialogPanel] wide enough for three [ConfirmActions] side by side. */
@Composable
internal fun WideConfirmPanel(content: @Composable ColumnScope.() -> Unit) =
    PromptColumn(WIDE_CONFIRM_PANEL_WIDTH, content, DIALOG_PANEL_PADDING)

private val WIDE_CONFIRM_PANEL_WIDTH = 780.dp

// ---------------------------------------------------------------------------------------------
// Intro
// ---------------------------------------------------------------------------------------------

/** The intro's choices under the 3D title, side by side: one large [PrimaryButton] per game mode. */
@Composable
internal fun IntroButtons(content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(INTRO_BUTTON_GAP),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private val INTRO_BUTTON_GAP = 28.dp

// ---------------------------------------------------------------------------------------------
// Collection (Collector mode)
// ---------------------------------------------------------------------------------------------

/** The rows of a collection's progress, one per continent, in a [DialogPanel]. */
@Composable
internal fun CollectionRows(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/**
 * One continent's progress: its name and "12 / 52" on one line, and beneath a bar filled for what is
 * collected — the gold ones first, in gold, then the rest in the score green.
 */
@Composable
internal fun CollectionRow(label: String, value: String, found: Int, gold: Int, total: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel(label, Modifier.weight(1f))
            Text(
                text = value,
                style = settingLabelStyle().copy(fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR_FIGURES),
                color = STATUS_VALUE_COLOR,
            )
        }
        val shape = RoundedCornerShape(COLLECTION_BAR_HEIGHT / 2)
        Row(
            modifier =
                Modifier.fillMaxWidth().height(COLLECTION_BAR_HEIGHT).clip(shape).background(COLLECTION_TRACK_COLOR)
        ) {
            val share = { n: Int -> if (total > 0) n.toFloat() / total else 0f }
            if (gold > 0) Box(Modifier.fillMaxHeight().weight(share(gold)).background(COLLECTION_GOLD_COLOR))
            if (found > gold) Box(Modifier.fillMaxHeight().weight(share(found - gold)).background(STATUS_SCORE_COLOR))
            if (found < total) Spacer(Modifier.weight(share(total - found)))
        }
    }
}

private val COLLECTION_BAR_HEIGHT = 8.dp
private val COLLECTION_TRACK_COLOR = Color.White.copy(alpha = 0.12f)

// ---------------------------------------------------------------------------------------------
// Choices (settings)
// ---------------------------------------------------------------------------------------------

/** One choice among a few, side by side and equally wide, in a [PromptPanel]: [ChoiceButton]s. */
@Composable
internal fun ChoiceButtons(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(CONFIRM_BUTTON_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabel(label)
        content()
    }
}

/** The name of one setting, at the start of its line: [ChoiceButtons], [VolumeSlider]. */
@Composable
private fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = settingLabelStyle(),
        color = SETTING_LABEL_COLOR,
        modifier = modifier,
    )
}

/** The settings' names: small semibold capitals, spaced a little. */
@Composable
private fun settingLabelStyle(): TextStyle =
    PicoTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = tracking(1.sp))

private val SETTING_LABEL_COLOR = Color(0xFFC9CED8)

/** The [VolumeSlider]s of a settings panel, stacked under its [ChoiceButtons]. */
@Composable
internal fun VolumeSliders(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )
}

/**
 * A volume control: its label and the level as a percentage on one line, SpatialUI's own [Slider]
 * across the full width beneath. [value] is 0–1; [onValueChangeFinished] fires once it is let go.
 */
@Composable
internal fun VolumeSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    LabeledSlider(
        label = label,
        valueText = "${(value * 100).roundToInt()}%",
        value = value,
        valueRange = 0f..1f,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
    )
}

/**
 * A slider on a [DescriptionPanel], set off from what is above it like [PanelToggles]: its label
 * and [valueText] (none when null) on one line, the slider across the full width beneath.
 * [onValueChangeFinished] fires once it is let go.
 */
@Composable
internal fun PanelSlider(
    label: String,
    valueText: String?,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Box(modifier = Modifier.padding(top = 14.dp)) {
        LabeledSlider(label, valueText, value, valueRange, onValueChange, onValueChangeFinished)
    }
}

/**
 * A [VolumeSlider]-like control that also moves one step at a time: a [StepButton] "−" before the
 * slider and a "+" after it. A null [onStepDown] / [onStepUp] disables that button (at the end of
 * the range). [onValueChangeFinished] fires once the slider is let go.
 */
@Composable
internal fun SteppedSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onStepDown: (() -> Unit)?,
    onStepUp: (() -> Unit)?,
) {
    LabeledSlider(label, valueText, value, valueRange, onValueChange, onValueChangeFinished) { slider ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(STEP_BUTTON_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton("−", onStepDown)
            Box(Modifier.weight(1f)) { slider() }
            StepButton("+", onStepUp)
        }
    }
}

/** A small square-ish button beside a [SteppedSlider]: the secondary look, [PrimaryButton]'s recipe. */
@Composable
private fun StepButton(label: String, onClick: (() -> Unit)?) =
    ActionButton(
        label = label,
        onClick = { onClick?.invoke() },
        modifier = Modifier.width(STEP_BUTTON_WIDTH),
        look = ButtonLook.Secondary,
        enabled = onClick != null,
        verticalPadding = STEP_BUTTON_VERTICAL_PADDING,
        symbolSize = STEP_BUTTON_SYMBOL_SIZE,
    )

private val STEP_BUTTON_WIDTH = 64.dp
private val STEP_BUTTON_SYMBOL_SIZE = 26.sp
private val STEP_BUTTON_GAP = 14.dp
private val STEP_BUTTON_VERTICAL_PADDING = 4.dp

/**
 * [VolumeSlider], [PanelSlider] and [SteppedSlider]: a label and its value on one line, SpatialUI's
 * [Slider] beneath — laid out by [sliderRow], which may set things beside it.
 */
@Composable
private fun LabeledSlider(
    label: String,
    valueText: String?,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    sliderRow: @Composable (slider: @Composable () -> Unit) -> Unit = { it() },
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel(label, Modifier.weight(1f))
            if (valueText != null) {
                Text(
                    text = valueText,
                    style =
                        PicoTheme.typography.bodyLarge.copy(
                            fontFamily = labelFamily(),
                            fontFeatureSettings = TABULAR_FIGURES,
                        ),
                    color = STATUS_VALUE_COLOR,
                )
            }
        }
        sliderRow {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                onValueChangeFinished = onValueChangeFinished,
                modifier = Modifier.fillMaxWidth(),
                colors =
                    SliderDefaults.sliderColors(
                        progressColor = SLIDER_PROGRESS_COLOR,
                        progressHighColor = SLIDER_PROGRESS_HOVER_COLOR,
                    ),
            )
        }
    }
}

/**
 * The filled part of every slider, left of the thumb: the buttons' cyan, the 3D
 * title's. A touch lighter while hovered, as SpatialUI's own slider does.
 */
private val SLIDER_PROGRESS_COLOR = Color(0xFF45BCCD)
private val SLIDER_PROGRESS_HOVER_COLOR = lerp(SLIDER_PROGRESS_COLOR, Color.White, 0.25f)

/**
 * One option of [ChoiceButtons]: the [PrimaryButton]'s look while [selected], the quiet
 * navy otherwise. [labelLanguage] draws a label written in another language than the
 * interface's — a language's own name — in that language's font.
 */
@Composable
internal fun RowScope.ChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    labelLanguage: AppLanguage? = null,
) =
    ActionButton(
        label = label,
        onClick = onClick,
        modifier = Modifier.weight(1f),
        look = if (selected) ButtonLook.Primary else ButtonLook.Secondary,
        labelLanguage = labelLanguage,
        verticalPadding = CHOICE_BUTTON_VERTICAL_PADDING,
    )

/** Above and below a [ChoiceButton]'s label: slimmer than a [PrimaryButton], as options in a row. */
private val CHOICE_BUTTON_VERTICAL_PADDING = 14.dp

/** The single, centred action that closes a [PromptPanel] ("DONE"), a little apart from what is above. */
@Composable
internal fun PanelCloseButton(label: String, onClick: () -> Unit) {
    Box(modifier = Modifier.padding(top = 20.dp)) { PrimaryButton(label = label, onClick = onClick) }
}

/**
 * A lesser action at the bottom of a panel, above its [PanelCloseButton]: the [PrimaryButton]'s
 * size and recipe in the secondary look.
 */
@Composable
internal fun PanelSecondaryButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(modifier = Modifier.padding(top = 20.dp)) {
        ActionButton(
            label = label,
            onClick = onClick,
            modifier = Modifier.width(PRIMARY_BUTTON_WIDTH),
            look = ButtonLook.Secondary,
            enabled = enabled,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// The round buttons beside the move bar (the bar itself is 3D, see MoveBar.kt)
// ---------------------------------------------------------------------------------------------

/** Diameter of a [FloatingIconButton]. The move bar itself is 3D, in [MOVE_BAR_COLOR]. */
internal val FLOATING_BUTTON_SIZE = 80.dp
private val FLOATING_BUTTON_GAP = 10.dp
private val FLOATING_ICON_SIZE = 36.dp
internal val FLOATING_ICON_COLOR = STATUS_VALUE_COLOR

/** The full width of the three [FloatingIconButton]s right of the move bar (menu, settings, leave). */
internal val FLOATING_BUTTONS_WIDTH = FLOATING_BUTTON_SIZE * 3 + FLOATING_BUTTON_GAP * 2

/** [FloatingIconButton]s side by side, with nothing behind them: each floats on its own. */
@Composable
internal fun FloatingButtons(content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(FLOATING_BUTTON_GAP),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A free-floating round button — the panels' glass on a circle, then [PrimaryButton]'s
 * interaction recipe. [icon] is a white vector drawable, tinted here.
 */
@Composable
internal fun FloatingIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier.size(FLOATING_BUTTON_SIZE)
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .panelGlass(corner = FLOATING_BUTTON_SIZE / 2, small = true)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = FLOATING_ICON_COLOR,
            modifier = Modifier.size(FLOATING_ICON_SIZE),
        )
    }
}

/**
 * The small, spaced-out lead-in above a [PanelHeadline] ("FIND THE CAPITAL"). Centred by default;
 * pass `centered = false` on left-aligned panels so a wrapped second line lines up too.
 */
@Composable
internal fun PanelEyebrow(text: String, centered: Boolean = true, success: Boolean = false) {
    Text(
        text = text.uppercase(),
        style =
            PicoTheme.typography.bodyLarge.copy(
                fontFamily = labelFamily(),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = tracking(2.sp),
            ),
        // `success` marks a win: the score's green instead of the usual blue.
        color = if (success) STATUS_SCORE_COLOR else ACCENT_BLUE,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
}

/** The large word a panel is about — on the quiz panel, the city to find. */
@Composable
internal fun PanelHeadline(text: String) {
    Text(
        text = text,
        style =
            PicoTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.Bold,
                brush = Brush.horizontalGradient(HEADLINE_GRADIENT),
            ),
        textAlign = TextAlign.Center,
    )
}

/** A small, bold, spaced-out label in one colour — the shared look of the tags below. */
@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text = text.uppercase(),
        style =
            PicoTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = tracking(3.sp),
            ),
        color = color,
        textAlign = TextAlign.Center,
    )
}

/** How hard the question is ("HARD · 10 PTS"): [label], in [difficulty]'s colour. */
@Composable
internal fun DifficultyTag(label: String, difficulty: Difficulty) {
    Tag(label, difficulty.color())
}

/** [this] difficulty's colour — on the tags here, and on the pins on the globe (GlobePins.kt). */
internal fun Difficulty.color(): Color =
    when (this) {
        Difficulty.Easy -> DIFFICULTY_EASY_COLOR
        Difficulty.Medium -> DIFFICULTY_MEDIUM_COLOR
        Difficulty.Hard -> DIFFICULTY_HARD_COLOR
    }

/** A heavy drop shadow for text floating with no panel behind it, so it reads against any room. */
internal val TITLE_TEXT_SHADOW =
    Shadow(color = Color.Black.copy(alpha = 0.6f), offset = Offset(0f, 4f), blurRadius = 12f)

/**
 * Room left round a free-floating badge so its [TITLE_TEXT_SHADOW] (4 px down, 12 px blur) fits
 * inside the panel, which wraps its content. Kept tight: the panel's whole rectangle, transparent
 * parts included, covers what is drawn after it behind (see RenderOrder.kt).
 */
private val BADGE_SHADOW_ROOM = 12.dp

/**
 * Points just won ("+10"), floating free — no panel behind it, always in the score's green, with
 * a drop shadow so it reads against the globe.
 */
@Composable
internal fun PointsBadge(text: String) = FloatingBadge(text, STATUS_SCORE_COLOR)

/** A life just lost ("−♥") or earned back ("+♥"): the same floating look as [PointsBadge], in the hearts' red. */
@Composable
internal fun LifeBadge(text: String) = FloatingBadge(text, LIFE_FULL_COLOR)

/**
 * A life earned back ("+♥"): a [LifeBadge] that reports its drawn width through [onWidth], so the
 * streak callout above can line up with its left edge.
 */
@Composable
internal fun LifeGainedBadge(text: String, onWidth: (Dp) -> Unit) {
    val density = LocalDensity.current
    FloatingBadge(text, LIFE_FULL_COLOR, Modifier.onSizeChanged { onWidth(with(density) { it.width.toDp() }) })
}

/**
 * A streak being celebrated ("5 IN A ROW!"), in yellow, well smaller than the numbers, drawn from
 * the left of [STREAK_BADGE_WIDTH]. Its fade is the panel's motion, not drawn here.
 */
@Composable
internal fun StreakBadge(text: String) {
    // The room is the same on every side, so the text box stays centred where the scene expects it.
    Box(Modifier.padding(BADGE_SHADOW_ROOM)) {
        Box(Modifier.width(STREAK_BADGE_WIDTH), contentAlignment = Alignment.CenterStart) {
            Text(
                text = text,
                style =
                    PicoTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        shadow = TITLE_TEXT_SHADOW,
                    ),
                color = STREAK_COLOR,
            )
        }
    }
}

@Composable
private fun FloatingBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    // [modifier] stays on the text, so a reported width (the "+♥") is the text's, not the room's.
    Box(Modifier.padding(BADGE_SHADOW_ROOM)) {
        Text(
            text = text,
            modifier = modifier,
            style =
                PicoTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = TITLE_TEXT_SHADOW,
                ),
            color = color,
        )
    }
}

/** "7 hits · 3 misses": a game's guesses, [hits] in green and [misses] in red. */
@Composable
internal fun HitMissTally(hits: String, misses: String) {
    val mono = PicoTheme.typography.bodyLarge.copy(fontFamily = labelFamily())
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = hits, style = mono, color = ResultKind.Hit.accent)
        Text(text = "  ·  ", style = mono, color = STATUS_LABEL_COLOR)
        Text(text = misses, style = mono, color = ResultKind.Miss.accent)
    }
}

/** "2 hints used", under the [HitMissTally], in the accent's light blue. */
@Composable
internal fun HintTally(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyLarge.copy(fontFamily = labelFamily()),
        color = ACCENT_TURQUOISE,
        textAlign = TextAlign.Center,
    )
}

/** Marks a score that beat the previous best: right under the points, bold, in the score's green. */
@Composable
internal fun NewBestTag(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = STATUS_SCORE_COLOR,
        textAlign = TextAlign.Center,
    )
}

/** A short, dim line of guidance at the bottom of a panel. */
@Composable
internal fun PanelHint(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyMedium.copy(letterSpacing = tracking(1.sp)),
        color = HINT_TEXT_COLOR,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 18.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// First-use tips
// ---------------------------------------------------------------------------------------------

/** Where a [TipSign]'s arrow points: nowhere, or left (the globe, from its right). */
internal enum class TipPointer { None, Left }

/** Between a tip's text and its confirm button. */
private val TIP_CONFIRM_GAP = 20.dp

/** Width of a [TipSign]'s card, arrow not included. */
internal val TIP_SIGN_WIDTH = 440.dp

/** The tips' colour: the accent's light blue, as on the city's name in the prompt. */
private val TIP_COLOR = ACCENT_TURQUOISE
private val TIP_BORDER_WIDTH = 3.dp

/** Half a blink: from full glow down to [TIP_BLINK_LOW] (or back), in ms. */
private const val TIP_BLINK_MILLIS = 480

/** How far the border and the arrow fade at the bottom of a blink, 0–1. */
private const val TIP_BLINK_LOW = 0.2f

/** How much of [TIP_COLOR] tints the card's backdrop at the top of a blink. */
private const val TIP_BACKDROP_FLASH = 0.18f

/** How far the arrow nudges towards what it points at, once per blink. */
private val TIP_ARROW_NUDGE = 12.dp
private val TIP_ARROW_GAP = 14.dp

/**
 * A blinking sign that walks the player through their first game: a dark card with [text], its
 * light-blue outline (and a touch of its backdrop) pulsing, and an arrow towards [pointer] that blinks
 * and nudges the same way. The card follows the panel recipe (clip → material → tint → padding).
 * With [confirmLabel], a tip that asks nothing of the globe ends on a button the player presses
 * once they have read it.
 */
@Composable
internal fun TipSign(
    text: String,
    pointer: TipPointer,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
) {
    val blink = rememberInfiniteTransition(label = "tip blink")
    val glow by
        blink.animateFloat(
            initialValue = 1f,
            targetValue = TIP_BLINK_LOW,
            animationSpec =
                infiniteRepeatable(
                    animationTween(TIP_BLINK_MILLIS, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse,
                ),
            label = "glow",
        )
    val card: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TIP_CONFIRM_GAP),
            modifier =
                Modifier.width(TIP_SIGN_WIDTH)
                    .panelGlass(
                        tint = lerp(PROMPT_PANEL_BACKDROP, TIP_COLOR, TIP_BACKDROP_FLASH * glow).copy(alpha = 0.92f),
                        edge = lerp(PROMPT_PANEL_BORDER, TIP_COLOR, glow),
                        edgeWidth = TIP_BORDER_WIDTH,
                    )
                    .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Text(
                text = text,
                style = PicoTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = STATUS_VALUE_COLOR,
                textAlign = TextAlign.Center,
            )
            if (confirmLabel != null) PrimaryButton(label = confirmLabel, onClick = onConfirm)
        }
    }
    val density = LocalDensity.current
    val arrow: @Composable () -> Unit = {
        Text(
            text = "←",
            style = PicoTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = TIP_COLOR,
            modifier =
                Modifier.graphicsLayer {
                    alpha = glow
                    // Bright and nudged forward together, so it reads as pointing.
                    val nudge = with(density) { TIP_ARROW_NUDGE.toPx() } * glow
                    translationX = -nudge
                },
        )
    }
    when (pointer) {
        TipPointer.None -> card()
        TipPointer.Left ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TIP_ARROW_GAP),
                // Room for the nudge, so the arrow never leaves the panel.
                modifier = Modifier.padding(start = TIP_ARROW_NUDGE),
            ) {
                arrow()
                card()
            }
    }
}

// ---------------------------------------------------------------------------------------------
// Result cards (hit / miss)
// ---------------------------------------------------------------------------------------------

/** The two outcomes of a guess. Each carries its own accent and backdrop. */
internal enum class ResultKind(val accent: Color, val backdrop: Color) {
    Hit(accent = Color(0xFF3FD2B0), backdrop = Color(0xFF12302A)),
    Miss(accent = Color(0xFFE0524A), backdrop = Color(0xFF3F1010)),
}

internal val RESULT_PANEL_WIDTH = 240.dp
internal val RESULT_BORDER_WIDTH = 3.dp
internal val DISTANCE_TEXT_COLOR = Color(0xFF9AA4B8)

/**
 * The surface of a hit/miss result: the glass recipe (clip → material → tint → padding), with a
 * strong tinted backdrop and an accent outline, so the outcome reads at a glance. Display only — moving on is
 * the Next button's job.
 */
@Composable
internal fun ResultCard(
    kind: ResultKind,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier.width(RESULT_PANEL_WIDTH)
                .panelGlass(
                    tint = kind.backdrop.copy(alpha = 0.85f),
                    edge = kind.accent,
                    edgeWidth = RESULT_BORDER_WIDTH,
                )
                .padding(24.dp, 30.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** Font size of [ResultEmoji], the illustration at the top of a [ResultCard]. */
internal val RESULT_EMOJI_SIZE = 52.sp

/**
 * An emoji as the illustration at the top of a [ResultCard] — drawn by the device's emoji font,
 * so it needs no asset. In its own colours, so no colour is set.
 */
@Composable
internal fun ResultEmoji(emoji: String) {
    Text(
        text = emoji,
        style =
            PicoTheme.typography.displayLarge.copy(
                fontSize = RESULT_EMOJI_SIZE,
                lineHeight = RESULT_EMOJI_SIZE * 1.2f,
            ),
        textAlign = TextAlign.Center,
    )
}

/** "HIT!" / "MISS", in the outcome's accent. */
@Composable
internal fun ResultTitle(text: String, kind: ResultKind) {
    Text(
        text = text,
        style = PicoTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
        color = kind.accent,
        textAlign = TextAlign.Center,
    )
}

/** How far the guess landed from the city, e.g. "3,578 km away". */
@Composable
internal fun DistanceLabel(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyLarge.copy(fontFamily = labelFamily()),
        color = DISTANCE_TEXT_COLOR,
        textAlign = TextAlign.Center,
    )
}
