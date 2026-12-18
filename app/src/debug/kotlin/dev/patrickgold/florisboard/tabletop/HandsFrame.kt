package dev.patrickgold.florisboard.tabletop

/** MediaPipe image coordinates: x right, y down, z relative to each wrist. */
data class Point3(val x: Float, val y: Float, val z: Float)
data class HandsFrame(val timeMs: Long, val hands: List<List<Point3>>)
