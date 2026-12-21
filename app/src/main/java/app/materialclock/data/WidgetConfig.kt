package app.materialclock.data

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.materialclock.R
import app.materialclock.ui.theme.Palette

/** Một tùy chọn có nhãn lấy từ tài nguyên chuỗi, nên dịch được theo ngôn ngữ máy. */
interface Labeled {
    @get:StringRes
    val labelRes: Int
}

/** Nhãn đã dịch. Chỉ gọi được trong hàm Composable. */
val Labeled.label: String
    @Composable get() = stringResource(labelRes)

/**
 * One placed widget's configuration, keyed by its `appWidgetId`.
 *
 * Every field has a default that produces a working clock. A record written by a newer build, or a
 * corrupt one, has to degrade to a plain circle inside a `BroadcastReceiver`. Throwing would leave
 * a dead rectangle on the home screen that the user has no way to fix.
 */
data class WidgetConfig(
    /* ── Face ───────────────────────────────────────────────────────────────────────────── */
    val shape: FaceShape = FaceShape.CIRCLE,
    /** Only read when [shape] is [FaceShape.PILL]. */
    val pillOrientation: PillOrientation = PillOrientation.HORIZONTAL,
    /** Uniform by default: a circle stays a circle, in the editor tiles and on a wide widget alike. */
    val fit: FitMode = FitMode.UNIFORM,
    val faceFill: FaceFill = FaceFill.CONTAINER,
    val outline: OutlineStyle = OutlineStyle.NONE,

    /* ── Hands ──────────────────────────────────────────────────────────────────────────── */
    val hourHand: HandStyle = HandStyle.BATON,
    val minuteHand: HandStyle = HandStyle.BATON,
    val secondHand: HandStyle = HandStyle.OFF,
    val centrePin: Boolean = true,

    /* ── Indices ────────────────────────────────────────────────────────────────────────── */
    val numerals: NumeralSystem = NumeralSystem.ARABIC,
    val indexSet: IndexSet = IndexSet.QUARTERS,
    val minorIndices: MinorIndex = MinorIndex.DOTS,
    val numeralSize: NumeralSize = NumeralSize.MEDIUM,
    val numeralLayout: NumeralLayout = NumeralLayout.CIRCLE_UPRIGHT,
    val numeralWidth: NumeralWidth = NumeralWidth.NORMAL,
    val numeralWeight: NumeralWeight = NumeralWeight.MEDIUM,
    val numeralRound: NumeralRound = NumeralRound.NONE,

    /* ── Date ───────────────────────────────────────────────────────────────────────────── */
    val date: DateMode = DateMode.NONE,
    val datePosition: DatePosition = DatePosition.FOUR_THIRTY,

    /* ── Colour ─────────────────────────────────────────────────────────────────────────── */
    val colour: ColourSource = ColourSource.FOLLOW_APP,
    /** Only read when [colour] is [ColourSource.PALETTE]. */
    val palette: Palette = Palette.CONCEPT,
)

/**
 * The face outline.
 *
 * The first four are **parametric**: rebuilt at the widget's own aspect ratio, so their corners
 * stay circular in a box that is not square. The rest are Material's baked point lists, fitted by
 * `ShapeFit.fillRect`, which necessarily turns circular corners into ellipses when the widget is
 * not square. That is not a defect to fix: a fixed point list cannot both fill a non-square box and
 * keep its roundings circular, which is exactly why the four common shapes are parametric and why
 * [FitMode.UNIFORM] exists.
 *
 * [MATERIAL_PILL] is Material's own `Pill`, and it is *not* a stadium; measured, it is a
 * 45°-tilted capsule on a square bounding box. It is offered under an honest name; real pills come
 * from [PILL], which is built from `RoundedPolygon.pill`.
 */
enum class FaceShape(@StringRes override val labelRes: Int, val parametric: Boolean = false) : Labeled {
    CIRCLE(R.string.shape_circle, true),
    ROUNDED_SQUARE(R.string.shape_rounded_square, true),
    SQUARE_SHARP(R.string.shape_square, true),
    PILL(R.string.shape_pill, true),

    ARCH(R.string.shape_arch),
    ARROW(R.string.opt_arrow),
    BOOM(R.string.shape_boom),
    BUN(R.string.shape_bun),
    BURST(R.string.shape_burst),
    CLAM_SHELL(R.string.shape_clam_shell),
    CLOVER_4(R.string.shape_clover_4),
    CLOVER_8(R.string.shape_clover_8),
    COOKIE_4(R.string.shape_cookie_4),
    COOKIE_6(R.string.shape_cookie_6),
    COOKIE_7(R.string.shape_cookie_7),
    COOKIE_9(R.string.shape_cookie_9),
    COOKIE_12(R.string.shape_cookie_12),
    DIAMOND(R.string.opt_diamond),
    FAN(R.string.shape_fan),
    FLOWER(R.string.shape_flower),
    GEM(R.string.shape_gem),
    GHOSTISH(R.string.shape_ghostish),
    HEART(R.string.shape_heart),
    MATERIAL_PILL(R.string.shape_material_pill),
    OVAL(R.string.shape_oval),
    PENTAGON(R.string.shape_pentagon),
    PIXEL_CIRCLE(R.string.shape_pixel_circle),
    PIXEL_TRIANGLE(R.string.shape_pixel_triangle),
    PUFFY(R.string.shape_puffy),
    PUFFY_DIAMOND(R.string.shape_puffy_diamond),
    SEMI_CIRCLE(R.string.shape_semi_circle),
    SLANTED(R.string.shape_slanted),
    SOFT_BOOM(R.string.shape_soft_boom),
    SOFT_BURST(R.string.shape_soft_burst),
    SQUIRCLE(R.string.shape_squircle),
    SUNNY(R.string.shape_sunny),
    TRIANGLE(R.string.shape_triangle),
    VERY_SUNNY(R.string.shape_very_sunny),
}

/**
 * [DIAGONAL] is the *inscribed* diagonal stadium: it touches all four edges with no distortion at
 * all, because it is built by rotating a true pill rather than by stretching one.
 *
 * Its angle is `atan2(H/2 − r, W/2 − r)`, which on a wide widget is 12–18°, not 45°. That is not an
 * approximation. A 45° stadium's bounding box is always square, so "45° *and* fills a non-square
 * box" is geometrically impossible. The stretched impression of one is [FaceShape.MATERIAL_PILL].
 */
enum class PillOrientation(@StringRes override val labelRes: Int) : Labeled {
    HORIZONTAL(R.string.pill_horizontal),
    VERTICAL(R.string.pill_vertical),
    DIAGONAL(R.string.pill_diagonal),
}

/**
 * Labels are terse on purpose: these sit in a connected button group where three or four share the
 * screen's width, and anything much longer ellipsises into uselessness.
 */
enum class FitMode(@StringRes override val labelRes: Int) : Labeled {
    /** Independent x and y scale onto the exact ink bounds. Always fills; distorts by sx/sy. */
    STRETCH(R.string.fit_stretch),
    /** One scale for both axes, centred. Corners stay circular; leaves a gap on one axis. */
    UNIFORM(R.string.fit_uniform),
}

/**
 * Whether the face carries a filled container behind the dial.
 *
 * Two values, not three. An earlier `OUTLINE_ONLY` did exactly what [NONE] does, because the
 * stroke has always come from [OutlineStyle], which is an independent control. That made it a
 * third button that changed nothing. An outlined face is `NONE` plus a stroke.
 */
enum class FaceFill(@StringRes override val labelRes: Int) : Labeled {
    NONE(R.string.opt_none),
    CONTAINER(R.string.fill_solid),
}

/** Stroke width as a fraction of the face's minimum radius. */
enum class OutlineStyle(@StringRes override val labelRes: Int, val widthR: Float) : Labeled {
    NONE(R.string.opt_none, 0f),
    HAIRLINE(R.string.outline_hairline, 0.008f),
    THIN(R.string.opt_thin, 0.016f),
    THICK(R.string.outline_thick, 0.032f),
}

/**
 * A hand's shape, or its absence.
 *
 * [OFF] for the hour and minute hands is drawn as a fully transparent icon rather than left unset:
 * `AnalogClock.setHourHand`/`setMinuteHand` are `@NonNull` and `onDraw` dereferences them without
 * checking. Only the second hand may legally be null, and passing null there is also what stops
 * the host's 1 Hz tick, which is the behaviour wanted.
 */
enum class HandStyle(@StringRes override val labelRes: Int) : Labeled {
    OFF(R.string.opt_off),
    BATON(R.string.hand_baton),
    TAPER(R.string.hand_taper),
    NEEDLE(R.string.hand_needle),
    OUTLINE(R.string.opt_outline),
    DIAMOND(R.string.opt_diamond),
    /** A hairline with a disc near the tip: the counterpoise seconds hand of a chronograph. */
    BALL(R.string.hand_ball),
    /** Disc at the very tip, no overhang: the Braun/Rams seconds hand. */
    DOT(R.string.opt_dot),
    /** A stick that stops short, with an open ring at the end. */
    RING(R.string.opt_ring),
    /** Pointed leaf, widest near the middle (the dress-watch hand). */
    LEAF(R.string.hand_leaf),
    /** Straight stick with a triangular arrowhead. */
    ARROW(R.string.opt_arrow),
}

enum class NumeralSystem(@StringRes override val labelRes: Int) : Labeled {
    ARABIC(R.string.numerals_arabic),
    /** Dial convention: `IIII` at four, `IX` at nine. Composed from ASCII I/V/X. */
    ROMAN(R.string.numerals_roman),
    /** U+0660–0669, from the bundled Noto Sans Arabic subset. */
    EASTERN_ARABIC(R.string.numerals_eastern),
    NONE(R.string.opt_none),
}

enum class IndexSet(@StringRes override val labelRes: Int, val hours: Set<Int>) : Labeled {
    ALL_TWELVE(R.string.index_all, (1..12).toSet()),
    QUARTERS(R.string.index_quarters, setOf(12, 3, 6, 9)),
    TWELVE_ONLY(R.string.index_twelve, setOf(12)),
    NONE(R.string.opt_none, emptySet()),
}

/**
 * What is drawn at the hour positions [IndexSet] leaves without a numeral.
 *
 * [NONE] means **nothing at all**, not "the default" and not "dots". It is a separate control from
 * the numerals on purpose, so a dial can have four numerals and eight dots, or twelve dots and no
 * numerals; but every "Không" in this editor now leaves the dial genuinely bare.
 */
enum class MinorIndex(@StringRes override val labelRes: Int) : Labeled {
    NONE(R.string.opt_none),
    /** Small filled discs. */
    DOTS(R.string.opt_dots),
    /** Open circles. The same rhythm, a lighter dial. */
    RINGS(R.string.opt_rings),
    TICKS(R.string.minor_ticks),
    TICKS_60(R.string.minor_ticks_60),
}

/** Cap height as a fraction of the face's minimum radius. */
enum class NumeralSize(@StringRes override val labelRes: Int, val capR: Float) : Labeled {
    SMALL(R.string.size_small, 0.10f),
    MEDIUM(R.string.opt_medium, 0.15f),
    LARGE(R.string.size_large, 0.22f),
}

enum class NumeralLayout(@StringRes override val labelRes: Int) : Labeled {
    /** A true circle inside the shape, glyphs upright. Reads as a watch whatever the outline. */
    CIRCLE_UPRIGHT(R.string.shape_circle),
    /** Riding the outline at a constant distance from it, glyphs still upright. */
    SHAPE_UPRIGHT(R.string.layout_shape),
    /**
     * Riding the outline and turned with it, flipped through the lower half so nothing is upside
     * down, which is the traditional Roman treatment.
     */
    SHAPE_ROTATED(R.string.layout_rotated),
}

/**
 * The `wdth` axis, 25–151 on Google Sans Flex.
 *
 * Real width, not a horizontal scale: the axis was drawn, so stems stay their proper thickness
 * instead of being squashed with everything else. No effect on Eastern Arabic (the bundled Noto
 * subset carries `wght` only), so that control is hidden when those numerals are selected.
 */
enum class NumeralWidth(@StringRes override val labelRes: Int, val axis: Float) : Labeled {
    CONDENSED(R.string.width_condensed, 25f),
    NARROW(R.string.width_narrow, 65f),
    NORMAL(R.string.width_normal, 100f),
    WIDE(R.string.width_wide, 125f),
    EXTRA_WIDE(R.string.width_extra_wide, 151f),
}

/** The `wght` axis. The one axis both bundled fonts share. */
enum class NumeralWeight(@StringRes override val labelRes: Int, val axis: Int) : Labeled {
    THIN(R.string.opt_thin, 150),
    LIGHT(R.string.weight_light, 300),
    MEDIUM(R.string.opt_medium, 500),
    BOLD(R.string.weight_bold, 700),
    BLACK(R.string.weight_black, 900),
}

/** The `ROND` axis, 0–100: how far the terminals round off toward a geometric sans. */
enum class NumeralRound(@StringRes override val labelRes: Int, val axis: Float) : Labeled {
    NONE(R.string.round_sharp, 0f),
    SOFT(R.string.round_soft, 50f),
    FULL(R.string.round_full, 100f),
}

enum class DateMode(@StringRes override val labelRes: Int) : Labeled {
    NONE(R.string.opt_none),
    /** Just the day, the way a real watch aperture shows it: "7", never "07". */
    DAY(R.string.date_day),
    DAY_WEEKDAY(R.string.date_weekday),
    FULL(R.string.date_full),
}

/** Ignored for [DateMode.FULL], which is always centred below the pin. */
enum class DatePosition(@StringRes override val labelRes: Int) : Labeled {
    THREE(R.string.datepos_three),
    /** Between two indices, so it costs no numeral, which is why watches put it here. */
    FOUR_THIRTY(R.string.datepos_four_thirty),
    SIX(R.string.datepos_six),
}

enum class ColourSource(@StringRes override val labelRes: Int) : Labeled {
    /** Follows the app's own theme, live: change the palette in Settings and the widget follows. */
    FOLLOW_APP(R.string.colour_app),
    DYNAMIC(R.string.wallpaper),
    PALETTE(R.string.palette),
}
