package promo

import dev.oblac.gart.color.BwColors
import org.jetbrains.skia.Rect

// ---- the camera ----
// one for all the rooms, 90 cm of wall from edge to edge, so these hold everywhere. in px of the picture

const val INCH = 24 * 2.54f  // on the wall, exact. what stands in front of it is closer and looks bigger
const val LINE = 2688f       // where the furniture meets the wall

/**
 * An empty wall to hang a print on. [white] is what a white paper looks like in its light, [things]
 * is what stands on the furniture: the print keeps off.
 */
class Room(val name: String, val white: Int, vararg val things: Rect)

private fun thing(left: Int, top: Int, right: Int, bottom: Int) =
    Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

val rooms = listOf(
    Room("bauhaus", BwColors.stoneWhite, thing(0, 2428, 411, 2789), thing(1746, 2230, 2160, 2764)),
    Room("brutalist", BwColors.cloudDancer, thing(0, 2217, 341, 2764), thing(1813, 2495, 2160, 2773)),
    Room("creative_studio", BwColors.cloudDancer, thing(0, 2665, 411, 2780), thing(1775, 2170, 2160, 2767)),
    Room("dark_luxury", BwColors.pearlWhite, thing(0, 2593, 401, 2762), thing(1742, 2181, 2160, 2761)),
    Room("japandi", BwColors.cementWhite, thing(0, 2311, 417, 2755), thing(1749, 2459, 2160, 2789)),
    Room("mid_century", BwColors.clottedCream, thing(0, 2333, 410, 2781), thing(1742, 2131, 2160, 2766)),
    Room("parisian", BwColors.stoneWhite, thing(0, 2454, 403, 2800), thing(1749, 2417, 2160, 2761)),
)
