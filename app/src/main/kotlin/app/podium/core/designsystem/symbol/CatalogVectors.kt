package app.podium.core.designsystem.symbol

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Imported SVG geometry. The brush is an alpha mask tinted by [Symbol] at draw time. */
internal fun catalogVector(symbol: PodiumSymbol, filled: Boolean, weight: Int): ImageVector? {
    val artwork = if (symbol == PodiumSymbol.Favorite && filled) PodiumSymbol.FavoriteFilled else symbol
    val builder = ImageVector.Builder("Podium${symbol.name}", 24.dp, 24.dp, 24f, 24f)
    val mask = SolidColor(Color.White)
    // Preserve SVG weights at 500, with a small adjustment for caller-supplied outline weights.
    val strokeFactor = 1f + (weight.coerceIn(400, 700) - 500) / 1800f

    fun ink(
        path: String,
        width: Float = 0f,
        filled: Boolean = width == 0f,
        cap: StrokeCap = StrokeCap.Butt,
        join: StrokeJoin = StrokeJoin.Miter,
        miter: Float = 4f,
        fillType: PathFillType = PathFillType.NonZero,
    ) {
        builder.addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            pathFillType = fillType,
            fill = if (filled) mask else null,
            stroke = if (width > 0f) mask else null,
            strokeLineWidth = width * strokeFactor,
            strokeLineCap = cap,
            strokeLineJoin = join,
            strokeLineMiter = miter,
        )
    }

    // Fit the measured ink bounds into a functional size tier using uniform scale.
    fun glyph(scale: Float, x: Float, y: Float, paths: () -> Unit) {
        builder.addGroup(scaleX = scale, scaleY = scale, translationX = x, translationY = y)
        paths()
        builder.clearGroup()
    }

    when (artwork) {
        // play.svg
        PodiumSymbol.Play -> glyph(0.04891278f, -0.52252705f, -0.52163195f) {
            ink(
                "M133 440a35.37 35.37 0 0 1-17.5-4.67c-12-6.8-19.46-20-19.46-34.33V111c0-14.37 7.46-27.53 19.46-34.33a35.13 35." +
                "13 0 0 1 35.77.45l247.85 148.36a36 36 0 0 1 0 61l-247.89 148.4A35.5 35.5 0 0 1 133 440",
            )
        }
        // pause.svg
        PodiumSymbol.Pause -> glyph(0.05113636f, -1.09090909f, -1.09090909f) {
            ink(
                "M208 432h-48a16 16 0 0 1-16-16V96a16 16 0 0 1 16-16h48a16 16 0 0 1 16 16v320a16 16 0 0 1-16 16M352 432h-48a16 " +
                "16 0 0 1-16-16V96a16 16 0 0 1 16-16h48a16 16 0 0 1 16 16v320a16 16 0 0 1-16 16",
            )
        }
        // play-back.svg
        PodiumSymbol.Previous -> glyph(0.04375346f, 0.79819007f, 0.79801943f) {
            ink(
                "m30.71 229.47 188.87-113a30.54 30.54 0 0 1 31.09-.39 33.74 33.74 0 0 1 16.76 29.47v79.05l180.72-108.16a30.54 3" +
                "0.54 0 0 1 31.09-.39A33.74 33.74 0 0 1 496 145.52v221A33.73 33.73 0 0 1 479.24 396a30.54 30.54 0 0 1-31.09-.39" +
                "L267.43 287.4v79.08A33.73 33.73 0 0 1 250.67 396a30.54 30.54 0 0 1-31.09-.39l-188.87-113a31.27 31.27 0 0 1 0-5" +
                "3Z",
            )
        }
        // play-forward.svg
        PodiumSymbol.Next -> glyph(0.04375355f, 0.80000875f, 0.79799609f) {
            ink(
                "m481.29 229.47-188.87-113a30.54 30.54 0 0 0-31.09-.39 33.74 33.74 0 0 0-16.76 29.47v79.05L63.85 116.44a30.54 3" +
                "0.54 0 0 0-31.09-.39A33.74 33.74 0 0 0 16 145.52v221A33.74 33.74 0 0 0 32.76 396a30.54 30.54 0 0 0 31.09-.39L2" +
                "44.57 287.4v79.08A33.74 33.74 0 0 0 261.33 396a30.54 30.54 0 0 0 31.09-.39l188.87-113a31.27 31.27 0 0 0 0-53Z",
            )
        }
        // shuffle.svg
        PodiumSymbol.Shuffle, PodiumSymbol.ShuffleOn -> glyph(0.04807704f, -0.30769786f, -0.30772189f) {
            ink("m400 304 48 48-48 48M400 112l48 48-48 48M64 352h85.19a80 80 0 0 0 66.56-35.62L256 256", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M64 160h85.19a80 80 0 0 1 66.56 35.62l80.5 120.76A80 80 0 0 0 362.81 352H416M416 160h-53.19a80 80 0 0 0-66.56 35.62L288 208", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // repeat.svg
        PodiumSymbol.Repeat -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("m17 2 4 4-4 4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M3 11v-1a4 4 0 0 1 4-4h14", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("m7 22-4-4 4-4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M21 13v1a4 4 0 0 1-4 4H3", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // repeat-1.svg
        PodiumSymbol.RepeatOne -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("m17 2 4 4-4 4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M3 11v-1a4 4 0 0 1 4-4h14", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("m7 22-4-4 4-4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M21 13v1a4 4 0 0 1-4 4H3", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M11 10h1v4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // favorite.svg
        PodiumSymbol.Favorite -> glyph(0.04807461f, -0.30709581f, -0.30661987f) {
            ink(
                "M352.92 80C288 80 256 144 256 144s-32-64-96.92-64c-52.76 0-94.54 44.14-95.08 96.81-1.1 109.33 86.73 187.08 183" +
                " 252.42a16 16 0 0 0 18 0c96.26-65.34 184.09-143.09 183-252.42-.54-52.67-42.32-96.81-95.08-96.81", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round,
            )
        }
        // favoritefilled.svg
        PodiumSymbol.FavoriteFilled -> glyph(0.04807438f, -0.30703665f, -0.30704145f) {
            ink(
                "M256 448a32 32 0 0 1-18-5.57c-78.59-53.35-112.62-89.93-131.39-112.8-40-48.75-59.15-98.8-58.61-153C48.63 114.52" +
                " 98.46 64 159.08 64c44.08 0 74.61 24.83 92.39 45.51a6 6 0 0 0 9.06 0C278.31 88.81 308.84 64 352.92 64c60.62 0 " +
                "110.45 50.52 111.08 112.64.54 54.21-18.63 104.26-58.61 153-18.77 22.87-52.8 59.45-131.39 112.8a32 32 0 0 1-18 " +
                "5.56",
            )
        }
        // lyricss.svg
        PodiumSymbol.Lyrics -> glyph(0.90909091f, 1.09090909f, 0.64086364f) {
            ink("M14 14a2 2 0 0 0 2-2V8h-2", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M22 17a2 2 0 0 1-2 2H6.828a2 2 0 0 0-1.414.586l-2.202 2.202A.71.71 0 0 1 2 21.286V5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M8 14a2 2 0 0 0 2-2V8H8", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // queue.svg
        PodiumSymbol.Queue -> glyph(1f, -0.5f, -1.00005f) {
            ink("M16,20q-1.25,0-2.13-0.88T13,17t0.88-2.13T16,14q0.28,0 0.53,0.04T17,14.2V6h5V8H19v9q0,1.25-0.88,2.13T16,20ZM3,16V14h8v2H3Zm0-4V10H15v2H3ZM3,8V6H15V8H3Z")
        }
        // morel.svg
        PodiumSymbol.More -> glyph(0.04567308f, 0.30769231f, 0.30769231f) {
            ink("M208 256A48 48 0 1 0 304 256A48 48 0 1 0 208 256Z")
            ink("M368 256A48 48 0 1 0 464 256A48 48 0 1 0 368 256Z")
            ink("M48 256A48 48 0 1 0 144 256A48 48 0 1 0 48 256Z")
        }
        // volume-down.svg
        PodiumSymbol.VolumeDown -> glyph(0.04994163f, -0.78505746f, -0.78522227f) {
            ink(
                "M296 416.19a23.92 23.92 0 0 1-14.21-4.69l-.66-.51-91.46-75H120a24 24 0 0 1-24-24V200a24 24 0 0 1 24-24h69.65l9" +
                "1.46-75 .66-.51A24 24 0 0 1 320 119.83v272.34a24 24 0 0 1-24 24ZM384 336a16 16 0 0 1-14.29-23.18c9.49-18.9 14." +
                "3-38 14.3-56.82 0-19.36-4.66-37.92-14.25-56.73a16 16 0 0 1 28.5-14.54C410.2 208.16 416 231.47 416 256c0 23.83-" +
                "6 47.78-17.7 71.18A16 16 0 0 1 384 336",
            )
        }
        // volume-up.svg
        PodiumSymbol.VolumeUp -> glyph(0.04464286f, 0.57142857f, 0.57169196f) {
            ink(
                "M232 416a23.88 23.88 0 0 1-14.2-4.68 8 8 0 0 1-.66-.51L125.76 336H56a24 24 0 0 1-24-24V200a24 24 0 0 1 24-24h6" +
                "9.75l91.37-74.81a8 8 0 0 1 .66-.51A24 24 0 0 1 256 120v272a24 24 0 0 1-24 24M320 336a16 16 0 0 1-14.29-23.19c9" +
                ".49-18.87 14.3-38 14.3-56.81 0-19.38-4.66-37.94-14.25-56.73a16 16 0 0 1 28.5-14.54C346.19 208.12 352 231.44 35" +
                "2 256c0 23.86-6 47.81-17.7 71.19A16 16 0 0 1 320 336",
            )
            ink(
                "M368 384a16 16 0 0 1-13.86-24C373.05 327.09 384 299.51 384 256c0-44.17-10.93-71.56-29.82-103.94a16 16 0 0 1 27" +
                ".64-16.12C402.92 172.11 416 204.81 416 256c0 50.43-13.06 83.29-34.13 120a16 16 0 0 1-13.87 8",
            )
            ink(
                "M416 432a16 16 0 0 1-13.39-24.74C429.85 365.47 448 323.76 448 256c0-66.5-18.18-108.62-45.49-151.39a16 16 0 1 1" +
                " 27-17.22C459.81 134.89 480 181.74 480 256c0 64.75-14.66 113.63-50.6 168.74A16 16 0 0 1 416 432",
            )
        }
        // note.svg
        PodiumSymbol.Note -> glyph(0.04464236f, 0.5715963f, 0.5716588f) {
            ink(
                "M421.84 37.37a25.86 25.86 0 0 0-22.6-4.46L199.92 86.49A32.3 32.3 0 0 0 176 118v226c0 6.74-4.36 12.56-11.11 14." +
                "83l-.12.05-52 18C92.88 383.53 80 402 80 423.91a55.54 55.54 0 0 0 23.23 45.63A54.78 54.78 0 0 0 135.34 480a55.8" +
                " 55.8 0 0 0 17.75-2.93l.38-.13 21.84-7.94A47.84 47.84 0 0 0 208 423.91v-212c0-7.29 4.77-13.21 12.16-15.07l.21-" +
                ".06L395 150.14a4 4 0 0 1 5 3.86v141.93c0 6.75-4.25 12.38-11.11 14.68l-.25.09-50.89 18.11A49.09 49.09 0 0 0 304" +
                " 375.92a55.67 55.67 0 0 0 23.23 45.8 54.63 54.63 0 0 0 49.88 7.35l.36-.12 21.84-7.95A47.83 47.83 0 0 0 432 375" +
                ".92V58a25.74 25.74 0 0 0-10.16-20.63",
            )
        }
        // album.svg
        PodiumSymbol.Album -> glyph(0.04448804f, 0.61106996f, 0.61106996f) {
            ink("M256 176a80 80 0 1 0 80 80 80.09 80.09 0 0 0-80-80m0 112a32 32 0 1 1 32-32 32 32 0 0 1-32 32")
            ink("M414.39 97.61A224 224 0 1 0 97.61 414.39 224 224 0 1 0 414.39 97.61M256 368a112 112 0 1 1 112-112 112.12 112.12 0 0 1-112 112")
        }
        // person.svg
        PodiumSymbol.Person, PodiumSymbol.Artist -> glyph(0.04464286f, 0.57121429f, 0.57142857f) {
            ink("M256 32a100 108 0 1 0 0 216 100 108 0 1 0 0-216Z")
            ink("M256 280C141 280 56 352 48 434Q44 464 76 464H436Q468 464 464 434C456 352 371 280 256 280Z")
        }
        // search.svg
        PodiumSymbol.Search -> glyph(0.04818685f, -0.31296877f, -0.31296877f) {
            ink(
                "M456.69 421.39 362.6 327.3a173.8 173.8 0 0 0 34.84-104.58C397.44 126.38 319.06 48 222.72 48S48 126.38 48 222.7" +
                "2s78.38 174.72 174.72 174.72A173.8 173.8 0 0 0 327.3 362.6l94.09 94.09a25 25 0 0 0 35.3-35.3M97.92 222.72a124." +
                "8 124.8 0 1 1 124.8 124.8 124.95 124.95 0 0 1-124.8-124.8",
            )
        }
        // playlist.svg
        PodiumSymbol.PlaylistPlay -> glyph(1f, 0f, 0f) {
            ink(
                "M12.5,15q1.05,0 1.78-0.73T15,12.5V7h3V5H14v5.5q-0.32-0.25-0.7-0.38T12.5,10q-1.05,0-1.77,0.72T10,12.5t0.73,1.77" +
                "T12.5,15ZM8,18q-0.82,0-1.41-0.59T6,16V4Q6,3.17 6.59,2.59T8,2H20q0.83,0 1.41,0.59T22,4V16q0,0.82-0.59,1.41T20,1" +
                "8H8Zm0-2H20V4H8V16ZM4,22q-0.82,0-1.41-0.59T2,20V6H4V20H18v2H4ZM8,4V16V4Z",
            )
        }
        // chevronleft.svg
        PodiumSymbol.ChevronLeft -> glyph(0.04577776f, 0.28084658f, 0.28150578f) {
            ink("M320 112L176 256 320 400", width = 48f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // chevronrigth..svg
        PodiumSymbol.ChevronRight -> glyph(0.04577776f, 0.28093814f, 0.28029725f) {
            ink("m190.06 414 163.12-139.78a24 24 0 0 0 0-36.44L190.06 98c-15.57-13.34-39.62-2.28-39.62 18.22v279.6c0 20.5 24.05 31.56 39.62 18.18")
        }
        // check.svg
        PodiumSymbol.Check -> glyph(0.04829545f, -0.36363636f, -0.36361222f) {
            ink("M416 128 192 384l-96-96", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // close.svg
        PodiumSymbol.Close -> glyph(0.05513024f, -2.11331285f, -2.11331285f) {
            ink("m289.94 256 95-95A24 24 0 0 0 351 127l-95 95-95-95a24 24 0 0 0-34 34l95 95-95 95a24 24 0 1 0 34 34l95-95 95 95a24 24 0 0 0 34-34Z")
        }
        // draghandle.svg
        PodiumSymbol.DragHandle -> glyph(0.04829545f, -0.36363636f, -0.36363636f) {
            ink("M102 256h308M102 176h308M102 336h308", width = 44f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // settings.svg
        PodiumSymbol.Settings -> glyph(0.04807692f, -0.30768269f, -0.30764423f) {
            ink(
                "M464 249.93a10.58 10.58 0 0 0-9.36-9.94L429 235.84a5.42 5.42 0 0 1-4.5-4.67c-.49-3.15-1-6.42-1.7-9.52a5.52 5.5" +
                "2 0 0 1 2.63-5.85l22.78-12.65a10.35 10.35 0 0 0 5-12.83l-3.95-10.9a10.32 10.32 0 0 0-12.13-6.51l-25.55 5a5.51 " +
                "5.51 0 0 1-5.82-2.81c-1.49-2.79-3.11-5.63-4.8-8.42a5.6 5.6 0 0 1 .44-6.5l17-19.64a10.42 10.42 0 0 0 .39-13.76l" +
                "-7.42-8.91a10.24 10.24 0 0 0-13.58-2l-22.37 13.43a5.39 5.39 0 0 1-6.39-.63c-2.47-2.17-5-4.26-7.37-6.19a5.45 5." +
                "45 0 0 1-1.72-6.21l9.26-24.4a10.35 10.35 0 0 0-4.31-13.07l-10.09-5.89a10.3 10.3 0 0 0-13.45 2.83L325 96.28a4.6" +
                " 4.6 0 0 1-5.6 1.72c-.61-.25-5.77-2.36-9.78-3.7a5.42 5.42 0 0 1-3.74-5.23l.39-26.07a10.48 10.48 0 0 0-8.57-10." +
                "88l-11.45-2a10.45 10.45 0 0 0-11.75 7.17L266 82.1a5.46 5.46 0 0 1-5.36 3.65h-9.75a5.5 5.5 0 0 1-5.3-3.67l-8.46" +
                "-24.67a10.46 10.46 0 0 0-11.77-7.25l-11.47 2a10.46 10.46 0 0 0-8.56 10.79l.4 26.16a5.45 5.45 0 0 1-3.86 5.25c-" +
                "2.29.89-7.26 2.79-9.52 3.63-2 .72-4.18-.07-5.94-2.1l-16.26-20A10.3 10.3 0 0 0 156.69 73l-10.06 5.83A10.36 10.3" +
                "6 0 0 0 142.31 92l9.25 24.34a5.54 5.54 0 0 1-1.7 6.23c-2.43 2-4.92 4-7.4 6.22a5.38 5.38 0 0 1-6.35.64L114 115." +
                "74a10.4 10.4 0 0 0-13.61 2L93 126.63a10.31 10.31 0 0 0 .37 13.75L110.45 160a5.42 5.42 0 0 1 .45 6.45c-1.71 2.7" +
                "2-3.34 5.58-4.82 8.44a5.53 5.53 0 0 1-5.86 2.82l-25.51-4.93a10.34 10.34 0 0 0-12.14 6.51l-4 10.88a10.38 10.38 " +
                "0 0 0 5 12.85l22.78 12.65a5.39 5.39 0 0 1 2.65 5.92l-.24 1.27c-.52 2.79-1 5.43-1.46 8.24a5.48 5.48 0 0 1-4.46 " +
                "4.64l-25.69 4.15A10.42 10.42 0 0 0 48 250.16v11.58A10.26 10.26 0 0 0 57.16 272l25.68 4.14a5.41 5.41 0 0 1 4.5 " +
                "4.67c.49 3.16 1 6.42 1.7 9.52a5.52 5.52 0 0 1-2.63 5.85l-22.77 12.67a10.35 10.35 0 0 0-5 12.83l4 10.9a10.33 10" +
                ".33 0 0 0 12.13 6.51l25.55-4.95a5.49 5.49 0 0 1 5.82 2.81c1.5 2.8 3.11 5.63 4.8 8.42a5.58 5.58 0 0 1-.44 6.5l-" +
                "17 19.63a10.41 10.41 0 0 0-.5 13.77l7.41 8.91a10.23 10.23 0 0 0 13.58 2l22.37-13.43a5.39 5.39 0 0 1 6.39.63c2." +
                "48 2.17 5 4.26 7.37 6.19a5.47 5.47 0 0 1 1.73 6.21l-9.27 24.4a10.35 10.35 0 0 0 4.31 13.07l10.11 5.84a10.3 10." +
                "3 0 0 0 13.45-2.82L187 415.92c1.4-1.73 3.6-2.5 5.23-1.84 3.48 1.44 5.81 2.25 9.94 3.63a5.44 5.44 0 0 1 3.75 5." +
                "23l-.4 26.05a10.5 10.5 0 0 0 8.57 10.88l11.45 2a10.43 10.43 0 0 0 11.75-7.17l8.5-24.77a5.45 5.45 0 0 1 5.36-3." +
                "65h9.75a5.49 5.49 0 0 1 5.3 3.67l8.47 24.67a10.48 10.48 0 0 0 10 7.41 9.7 9.7 0 0 0 1.78-.16l11.47-2a10.46 10." +
                "46 0 0 0 8.56-10.79l-.4-26.16a5.43 5.43 0 0 1 3.75-5.2c3.84-1.29 6.54-2.33 8.91-3.25l.6-.23c3.1-1.07 4.6.23 5." +
                "47 1.31l16.75 20.63A10.3 10.3 0 0 0 355 439l10.07-5.83a10.35 10.35 0 0 0 4.31-13.1l-9.24-24.34a5.52 5.52 0 0 1" +
                " 1.69-6.23c2.43-2 4.92-4 7.4-6.22a5.39 5.39 0 0 1 6.38-.62l22.39 13.4a10.39 10.39 0 0 0 13.61-2l7.4-8.9a10.31 " +
                "10.31 0 0 0-.37-13.75l-17.06-19.67a5.42 5.42 0 0 1-.45-6.45c1.71-2.71 3.34-5.57 4.82-8.44a5.55 5.55 0 0 1 5.86" +
                "-2.82l25.48 4.97a10.34 10.34 0 0 0 12.14-6.51l3.95-10.88a10.37 10.37 0 0 0-5-12.84l-22.8-12.67a5.4 5.4 0 0 1-2" +
                ".61-5.89l.24-1.27c.52-2.79 1-5.43 1.46-8.24a5.48 5.48 0 0 1 4.46-4.64l25.69-4.14a10.43 10.43 0 0 0 9.18-10.28z" +
                "m-282.45 94a15.8 15.8 0 0 1-25.47 2.66 135.06 135.06 0 0 1 .42-181.65 15.81 15.81 0 0 1 25.5 2.77l45.65 80.35a" +
                "15.85 15.85 0 0 1 0 15.74ZM256 391.11a134.8 134.8 0 0 1-28.31-3 15.81 15.81 0 0 1-10.23-23.36l46-80a15.79 15.7" +
                "9 0 0 1 13.7-7.93h92.14a15.8 15.8 0 0 1 15.1 20.53c-17.49 54.32-68.4 93.76-128.4 93.76m7.51-163.9L218 147.07a1" +
                "5.81 15.81 0 0 1 10.31-23.3 134 134 0 0 1 27.69-2.88c60 0 110.91 39.44 128.37 93.79a15.8 15.8 0 0 1-15.1 20.53" +
                "h-92a15.78 15.78 0 0 1-13.76-8",
            )
        }
        // power.svg
        PodiumSymbol.Power -> glyph(0.04807692f, -0.30769231f, -0.30769231f) {
            ink(
                "M256 464c-114.69 0-208-93.47-208-208.35 0-62.45 27.25-121 74.76-160.55a22 22 0 1 1 28.17 33.8C113.48 160.1 92 " +
                "206.3 92 255.65 92 346.27 165.57 420 256 420s164-73.73 164-164.35A164 164 0 0 0 360.17 129a22 22 0 1 1 28-33.9" +
                "2A207.88 207.88 0 0 1 464 255.65C464 370.53 370.69 464 256 464",
            )
            ink("M256 272a22 22 0 0 1-22-22V70a22 22 0 0 1 44 0v180a22 22 0 0 1-22 22")
        }
        // palette.svg
        PodiumSymbol.Palette -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M13 6.5A0.5 0.5 0 1 0 14 6.5A0.5 0.5 0 1 0 13 6.5Z", width = 2f, filled = true, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M17 10.5A0.5 0.5 0 1 0 18 10.5A0.5 0.5 0 1 0 17 10.5Z", width = 2f, filled = true, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M6 12.5A0.5 0.5 0 1 0 7 12.5A0.5 0.5 0 1 0 6 12.5Z", width = 2f, filled = true, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M8 7.5A0.5 0.5 0 1 0 9 7.5A0.5 0.5 0 1 0 8 7.5Z", width = 2f, filled = true, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // text.svg
        PodiumSymbol.TextFields -> glyph(0.04375f, 0.8f, 0.79993437f) {
            ink("m32 415.5 120-320 120 320M230 303.5H74M326 239.5c12.19-28.69 41-48 74-48h0c46 0 80 32 80 80v144", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M320 358.5c0 36 26.86 58 60 58 54 0 100-27 100-106v-15c-20 0-58 1-92 5-32.77 3.86-68 19-68 58", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // equalizer.svg
        PodiumSymbol.Equalizer -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("M2 10v3", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M6 6v11", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M10 3v18", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M14 8v7", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M18 5v13", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M22 10v3", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // headphone.svg
        PodiumSymbol.Headphones -> glyph(0.04464286f, 0.57142857f, 0.57142857f) {
            ink(
                "M411.16 97.46C368.43 55.86 311.88 32 256 32S143.57 55.86 100.84 97.46C56.45 140.67 32 197 32 256c0 26.67 8.75 " +
                "61.09 32.88 125.55S137 473 157.27 477.41c5.81 1.27 12.62 2.59 18.73 2.59a60.06 60.06 0 0 0 30-8l14-8c15.07-8.8" +
                "2 19.47-28.13 10.8-43.35l-86.92-152.57a31.73 31.73 0 0 0-43.57-11.76l-13.69 8a56.5 56.5 0 0 0-14 11.59 4 4 0 0" +
                " 1-7-2A115 115 0 0 1 64 256c0-50.31 21-98.48 59.16-135.61C160 84.55 208.39 64 256 64s96 20.55 132.84 56.39C427" +
                " 157.52 448 205.69 448 256a115 115 0 0 1-1.68 17.91 4 4 0 0 1-7 2 56.5 56.5 0 0 0-14-11.59l-13.69-8a31.73 31.7" +
                "3 0 0 0-43.57 11.76L281.2 420.65c-8.67 15.22-4.27 34.53 10.8 43.35l14 8a60.06 60.06 0 0 0 30 8c6.11 0 12.92-1." +
                "32 18.73-2.59C375 473 423 446 447.12 381.55S480 282.67 480 256c0-59-24.45-115.33-68.84-158.54",
            )
        }
        // speaker.svg
        PodiumSymbol.Speaker -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("M6 2H18A2 2 0 0 1 20 4V20A2 2 0 0 1 18 22H6A2 2 0 0 1 4 20V4A2 2 0 0 1 6 2Z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M12 6h.01", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M8 14A4 4 0 1 0 16 14A4 4 0 1 0 8 14Z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M12 14h.01", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // audiooutput.svg
        PodiumSymbol.AudioOutput -> glyph(0.04102628f, 1.49726219f, 1.49727175f) {
            ink("M224 256.02A32 32 0 1 0 288 256.02A32 32 0 1 0 224 256.02Z")
            ink("M184.25 192.25a96 96 0 0 0 0 127.52M327.77 319.77a96 96 0 0 0 0-127.52M133.28 141.28a168 168 0 0 0 0 229.44M378.72 370.72a168 168 0 0 0 0-229.44", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M435 416a240.34 240.34 0 0 0 0-320M77 96a240.34 240.34 0 0 0 0 320", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // error.svg
        PodiumSymbol.Error -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("M2 12A10 10 0 1 0 22 12A10 10 0 1 0 2 12Z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M12 8L12 12", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M12 16L12.01 16", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // offline.svg
        PodiumSymbol.Offline -> glyph(0.04101562f, 1.5f, 1.5f) {
            ink(
                "M93.72 183.25C49.49 198.05 16 233.1 16 288c0 66 54 112 120 112h184.37M467.82 377.74C485.24 363.3 496 341.61 49" +
                "6 312c0-59.82-53-85.76-96-88-8.89-89.54-71-144-144-144-26.16 0-48.79 6.93-67.6 18.14", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round,
            )
            ink("M448 448 64 64", width = 32f, cap = StrokeCap.Round, miter = 10f)
        }
        // lock.svg
        PodiumSymbol.Lock -> glyph(0.90909091f, 1.09090909f, 1.09090909f) {
            ink("M11 16A1 1 0 1 0 13 16A1 1 0 1 0 11 16Z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M5 10H19A2 2 0 0 1 21 12V20A2 2 0 0 1 19 22H5A2 2 0 0 1 3 20V12A2 2 0 0 1 5 10Z", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M7 10V7a5 5 0 0 1 10 0v3", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // backspace.svg
        PodiumSymbol.Backspace -> glyph(0.04788469f, 0.54764288f, -0.25848158f) {
            ink(
                "M135.19 390.14a28.8 28.8 0 0 0 21.68 9.86h246.26A29 29 0 0 0 432 371.13V140.87A29 29 0 0 0 403.13 112H156.87a2" +
                "8.84 28.84 0 0 0-21.67 9.84L46.33 256l88.86 134.11Z", width = 32f, join = StrokeJoin.Round,
            )
            ink("M336.67 192.33 206.66 322.34M336.67 322.34 206.66 192.33M336.67 192.33 206.66 322.34M336.67 322.34 206.66 192.33", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // shift.svg
        PodiumSymbol.Shift -> glyph(1.07645523f, -0.91744127f, -0.60554913f) {
            ink(
                "M9 19a1 1 0 0 0 1 1h4a1 1 0 0 0 1-1v-6a1 1 0 0 1 1-1h3.293a.707.707 0 0 0 .5-1.207l-7.086-7.086a1 1 0 0 0-1.41" +
                "4 0l-7.086 7.086a.707.707 0 0 0 .5 1.207H8a1 1 0 0 1 1 1z", width = 2f, filled = filled, cap = StrokeCap.Round, join = StrokeJoin.Round,
            )
        }
        // capslock.svg
        PodiumSymbol.CapsLock -> glyph(1.08144936f, -0.97738149f, -0.71039327f) {
            ink(
                "M14 16a1 1 0 0 0 1-1v-2a1 1 0 0 1 1-1h3.293a.707.707 0 0 0 .5-1.207l-6.939-6.939a1.207 1.207 0 0 0-1.708 0l-6." +
                "94 6.94a.707.707 0 0 0 .5 1.206H8a1 1 0 0 1 1 1v2a1 1 0 0 0 1 1z", width = 2f, filled = filled, cap = StrokeCap.Round, join = StrokeJoin.Round,
            )
            ink("M9 20h6", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // intro.svg
        PodiumSymbol.Return -> glyph(1.05555556f, -0.66666667f, -0.66666667f) {
            ink("M20 4v7a4 4 0 0 1-4 4H4", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("m9 10-5 5 5 5", width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        // outmute.svg
        PodiumSymbol.VolumeMuted -> glyph(0.04464286f, 0.57142857f, 0.57142857f) {
            ink("M416 432 64 80", width = 32f, cap = StrokeCap.Round, miter = 10f)
            ink(
                "M243.33 98.86a23.89 23.89 0 0 0-25.55 1.82l-.66.51-28.52 23.35a8 8 0 0 0-.59 11.85l54.33 54.33a8 8 0 0 0 13.66" +
                "-5.66v-64.49a24.51 24.51 0 0 0-12.67-21.71M251.33 335.29 96.69 180.69A16 16 0 0 0 85.38 176H56a24 24 0 0 0-24 " +
                "24v112a24 24 0 0 0 24 24h69.76l92 75.31a23.9 23.9 0 0 0 25.87 1.69A24.51 24.51 0 0 0 256 391.45v-44.86a16 16 0" +
                " 0 0-4.67-11.3M352 256c0-24.56-5.81-47.87-17.75-71.27a16 16 0 1 0-28.5 14.55C315.34 218.06 320 236.62 320 256q" +
                "0 4-.31 8.13a8 8 0 0 0 2.32 6.25l14.36 14.36a8 8 0 0 0 13.55-4.31A146 146 0 0 0 352 256M416 256c0-51.18-13.08-" +
                "83.89-34.18-120.06a16 16 0 0 0-27.64 16.12C373.07 184.44 384 211.83 384 256c0 23.83-3.29 42.88-9.37 60.65a8 8 " +
                "0 0 0 1.9 8.26L389 337.4a8 8 0 0 0 13.13-2.79C411 311.76 416 287.26 416 256",
            )
            ink(
                "M480 256c0-74.25-20.19-121.11-50.51-168.61a16 16 0 1 0-27 17.22C429.82 147.38 448 189.5 448 256c0 46.19-8.43 8" +
                "0.27-22.43 110.53a8 8 0 0 0 1.59 9l11.92 11.92a8 8 0 0 0 12.92-2.16C471.6 344.9 480 305 480 256",
            )
        }
        // bluetooth.svg
        PodiumSymbol.Bluetooth -> glyph(0.04605253f, 0.21918702f, 0.21079164f) {
            ink(
                "M388 160.77a20 20 0 0 0-5.85-14.91l-112-112A20 20 0 0 0 236 48v164.52l-79-67.71a20 20 0 0 0-26 30.38L225.27 25" +
                "6 131 336.81a20 20 0 1 0 26 30.38l79-67.71V464a20 20 0 0 0 34.14 14.14l112-112a20 20 0 0 0-1.14-29.33L286.73 2" +
                "56 381 175.19a20 20 0 0 0 7-14.42m-49.42 192.36L276 415.72V299.49ZM276 212.52V96.28l62.59 62.59Z",
            )
        }
        // outphone.svg
        PodiumSymbol.PhoneOutput -> glyph(0.04101562f, 1.5f, 1.5f) {
            ink("M176 16H336A48 48 0 0 1 384 64V448A48 48 0 0 1 336 496H176A48 48 0 0 1 128 448V64A48 48 0 0 1 176 16Z", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink("M176 16h24a8 8 0 0 1 8 8h0a16 16 0 0 0 16 16h64a16 16 0 0 0 16-16h0a8 8 0 0 1 8-8h24", width = 32f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        else -> return null
    }
    return builder.build()
}
