package kere.scene

/** What the scene draws. It holds sizes and positions only. Words and rupees stay in the app. */
data class SceneContent(
    val level: Float,
    val paceLevel: Float,
    val lamps: List<LampItem>,
    val boats: List<BoatItem>,
    val floats: List<FloatItem>,
)

data class LampItem(val id: String, val daysAway: Int, val flameHeight: Float)

data class BoatItem(val id: String)

data class FloatItem(val id: String, val slot: Int, val radius: Float)

/** One moment of the scene, ready to draw. */
class FrameState(
    val camera: CameraPose,
    val seconds: Float,
    val level: Float,
    val paceLevel: Float,
    /** Top of the lighter band a plan would add. Equal to [level] when there is no plan. */
    val bandLevel: Float,
    val mist: Float,
    val tiltSlope: Float,
    val waterline: Float,
    val underwaterLight: Float,
    val light: Light,
    /** True when the water has no waves: reduced motion or battery saver. */
    val flatWater: Boolean,
    val lamps: List<PlacedLamp>,
    val boats: List<PlacedBoat>,
    val floats: List<PlacedFloat>,
    val drops: List<PlacedDrop>,
    val ripple: Ripple?,
)

class PlacedLamp(val id: String, val position: Vec3, val flameHeight: Float)
class PlacedBoat(val id: String, val position: Vec3, val turn: Float, val roll: Float)
class PlacedFloat(
    val id: String,
    val centre: Vec3,
    val radius: Float,
    /** 0 while hidden in dark water, 1 when fully arrived. */
    val arrival: Float,
    /** True when a kept plan has left a plaster ring on the cord. */
    val ring: Boolean,
)
class PlacedDrop(val position: Vec3, val radius: Float)
class Ripple(val x: Float, val z: Float, val progress: Float, val radius: Float)
