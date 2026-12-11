package org.odclcslkrpb5k.robots.core

/**
 * A picture as rows of characters, one per pixel, each looked up in a palette ('.' is clear). The
 * game's art is these grids and nothing else: original by construction, tiny, and checked by a test
 * (every row the same width, every character a color).
 */
class Sprite(val name: String, val rows: List<String>) {
    val width: Int = rows.firstOrNull()?.length ?: 0
    val height: Int = rows.size

    /** ARGB per pixel, row by row, with [palette]. */
    fun pixels(palette: Map<Char, Int>): IntArray =
        IntArray(width * height) { i -> palette.getValue(rows[i / width][i % width]) }
}

/** Every picture in the game, and their colors. */
object Sprites {
    /** The colors every sprite may use; a robot's 'C' and 'D' come from its [Paint]. */
    val BASE: Map<Char, Int> =
        mapOf(
            '.' to 0x00000000,
            'W' to 0xFFFFFFFF.toInt(),
            'K' to 0xFF212121.toInt(), // outline
            'E' to 0xFF101010.toInt(), // visor
            'G' to 0xFF9E9E9E.toInt(), // legs
            'C' to 0xFFE53935.toInt(),
            'D' to 0xFFB71C1C.toInt(),
            'B' to 0xFF8D6E63.toInt(), // wood
            'S' to 0xFFB0BEC5.toInt(), // steel
            'Y' to 0xFFFFD54F.toInt(), // gold
            'O' to 0xFFF57F17.toInt(), // gold's edge
            'A' to 0xFF00E5FF.toInt(), // shield
        )

    /** A robot's body color and its shade, by [Paint]. */
    fun colors(paint: Paint): Pair<Int, Int> =
        when (paint) {
            Paint.RED -> 0xFFE53935.toInt() to 0xFFB71C1C.toInt()
            Paint.GREEN -> 0xFF43A047.toInt() to 0xFF1B5E20.toInt()
            Paint.BLUE -> 0xFF1E88E5.toInt() to 0xFF0D47A1.toInt()
        }

    /** The palette a robot of [paint] is drawn with. */
    fun palette(paint: Paint): Map<Char, Int> {
        val (body, shade) = colors(paint)
        return BASE + mapOf('C' to body, 'D' to shade)
    }

    /** The visor's row in a robot's picture, and its first and last column. */
    const val EYE_ROW: Int = 3
    const val EYE_FROM: Int = 2
    const val EYE_TO: Int = 9

    /** The player standing: a little person, all white. */
    val PLAYER_STAND: Sprite =
        Sprite(
            "player_stand",
            listOf(
                "...WWW..",
                "..WWWWW.",
                "..WWWWW.",
                "...WWW..",
                "....W...",
                ".WWWWWW.",
                "W.WWWW.W",
                "W.WWWW.W",
                "W.WWWW.W",
                "..WWWW..",
                "..W..W..",
                "..W..W..",
                "..W..W..",
                "..W..W..",
                "..W..W..",
                ".WW..WW.",
            ),
        )

    /** The player mid-step: the left foot lifted, the left arm forward. */
    val PLAYER_STEP_A: Sprite =
        Sprite(
            "player_step_a",
            listOf(
                "...WWW..",
                "..WWWWW.",
                "..WWWWW.",
                "...WWW..",
                "....W...",
                ".WWWWWW.",
                "W.WWWW..",
                "W.WWWW.W",
                "..WWWW.W",
                "..WWWW..",
                "..W..W..",
                "..W..W..",
                ".WW..W..",
                ".....W..",
                ".....W..",
                ".....WW.",
            ),
        )

    /** The player mid-step: the right foot lifted, the right arm forward. */
    val PLAYER_STEP_B: Sprite =
        Sprite(
            "player_step_b",
            listOf(
                "...WWW..",
                "..WWWWW.",
                "..WWWWW.",
                "...WWW..",
                "....W...",
                ".WWWWWW.",
                "..WWWW.W",
                "W.WWWW.W",
                "W.WWWW..",
                "..WWWW..",
                "..W..W..",
                "..W..W..",
                "..W..WW.",
                "..W.....",
                "..W.....",
                ".WW.....",
            ),
        )

    /**
     * A robot standing: a dome head with a visor its eye scans along (row [EYE_ROW], drawn by the
     * screen), a wide body, stiff legs. C and D take the robot's color.
     */
    val ROBOT_STAND: Sprite =
        Sprite(
            "robot_stand",
            listOf(
                "....KKKK....",
                "..KKCCCCKK..",
                ".KCCCCCCCCK.",
                ".KEEEEEEEEK.",
                ".KCCCCCCCCK.",
                "KKKKKKKKKKKK",
                "KCDCCCCCCDCK",
                "KCDCKKKKCDCK",
                "KCDCKCCKCDCK",
                "KCDCKKKKCDCK",
                "KCDCCCCCCDCK",
                "KKKKKKKKKKKK",
                "..KG....GK..",
                "..KG....GK..",
                "..KG....GK..",
                ".KKKK..KKKK.",
            ),
        )

    /** A robot's stiff step, one leg. */
    val ROBOT_STEP_A: Sprite =
        Sprite(
            "robot_step_a",
            listOf(
                "....KKKK....",
                "..KKCCCCKK..",
                ".KCCCCCCCCK.",
                ".KEEEEEEEEK.",
                ".KCCCCCCCCK.",
                "KKKKKKKKKKKK",
                "KCDCCCCCCDCK",
                "KCDCKKKKCDCK",
                "KCDCKCCKCDCK",
                "KCDCKKKKCDCK",
                "KCDCCCCCCDCK",
                "KKKKKKKKKKKK",
                "..KG....GK..",
                "..KG.....GK.",
                "..KG.....GK.",
                ".KKKK...KKKK",
            ),
        )

    /** A robot's stiff step, the other leg. */
    val ROBOT_STEP_B: Sprite =
        Sprite(
            "robot_step_b",
            listOf(
                "....KKKK....",
                "..KKCCCCKK..",
                ".KCCCCCCCCK.",
                ".KEEEEEEEEK.",
                ".KCCCCCCCCK.",
                "KKKKKKKKKKKK",
                "KCDCCCCCCDCK",
                "KCDCKKKKCDCK",
                "KCDCKCCKCDCK",
                "KCDCKKKKCDCK",
                "KCDCCCCCCDCK",
                "KKKKKKKKKKKK",
                "..KG....GK..",
                ".KG.....GK..",
                ".KG.....GK..",
                "KKKK...KKKK.",
            ),
        )

    /** The shotgun lying on the floor: two barrels and a wooden stock. */
    val SHOTGUN: Sprite =
        Sprite(
            "shotgun",
            listOf(
                "............",
                "SSSSSSSSSK..",
                "SSSSSSSSSKBB",
                "KKKKKKKKKBBB",
                "......KBBBBB",
                "......KBB...",
            ),
        )

    /** The machine gun lying on the floor: a long barrel, a sight and an ammunition box. */
    val MACHINE_GUN: Sprite =
        Sprite(
            "machine_gun",
            listOf(
                "..SS........",
                "SSSSSSSSSSSK",
                "KKKKSSSSKKBB",
                "...KYK.KBBBB",
                "...KYK..BB..",
                "...KKK......",
            ),
        )

    /** The shield lying on the floor: a glowing badge. */
    val SHIELD_ITEM: Sprite =
        Sprite(
            "shield_item",
            listOf(
                "...AAAAAA...",
                "..AWWWWWWA..",
                "..AWAAAAWA..",
                "..AWAAAAWA..",
                "..AWAAAAWA..",
                "...AWAAWA...",
                "....AWWA....",
                ".....AA.....",
            ),
        )

    /** The best score's trophy, in gold. */
    val TROPHY: Sprite =
        Sprite(
            "trophy",
            listOf(
                ".YYYYYYYYYY.",
                "YYOYYYYYYOYY",
                "Y.OYYYYYYO.Y",
                "Y..OYYYYO..Y",
                ".Y.OYYYYO.Y.",
                "..YOYYYYOY..",
                "....OYYO....",
                ".....YY.....",
                ".....YY.....",
                "...OOOOOO...",
                "...YYYYYY...",
                "..OOOOOOOO..",
            ),
        )

    val PLAYER: List<Sprite> = listOf(PLAYER_STAND, PLAYER_STEP_A, PLAYER_STAND, PLAYER_STEP_B)
    val ROBOT: List<Sprite> = listOf(ROBOT_STAND, ROBOT_STEP_A, ROBOT_STAND, ROBOT_STEP_B)
    val ALL: List<Sprite> =
        listOf(
            PLAYER_STAND,
            PLAYER_STEP_A,
            PLAYER_STEP_B,
            ROBOT_STAND,
            ROBOT_STEP_A,
            ROBOT_STEP_B,
            SHOTGUN,
            MACHINE_GUN,
            SHIELD_ITEM,
            TROPHY,
        )

    /** Each item's picture, by [Item]: a `when`, so an item without one does not compile. */
    fun of(item: Item): Sprite =
        when (item) {
            Item.SHOTGUN -> SHOTGUN
            Item.MACHINE_GUN -> MACHINE_GUN
            Item.SHIELD -> SHIELD_ITEM
        }
}
