package com.fosterbarnes.rngesus

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun length() = sqrt(dot(this))
    fun normalized() = times(1f / length())
}

/** Row-major 3x3 rotation matrix. */
class Mat3(val m: FloatArray) {

    operator fun times(v: Vec3) = Vec3(
        m[0] * v.x + m[1] * v.y + m[2] * v.z,
        m[3] * v.x + m[4] * v.y + m[5] * v.z,
        m[6] * v.x + m[7] * v.y + m[8] * v.z
    )

    operator fun times(o: Mat3): Mat3 {
        val r = FloatArray(9)
        multiplyInto(o, r)
        return Mat3(r)
    }

    /** Writes this * o into [dest] (9 floats). Dest must not alias [m] or [o.m]. */
    fun multiplyInto(o: Mat3, dest: FloatArray) {
        val a = m
        val b = o.m
        for (row in 0..2) {
            val r0 = row * 3
            dest[r0] = a[r0] * b[0] + a[r0 + 1] * b[3] + a[r0 + 2] * b[6]
            dest[r0 + 1] = a[r0] * b[1] + a[r0 + 1] * b[4] + a[r0 + 2] * b[7]
            dest[r0 + 2] = a[r0] * b[2] + a[r0 + 1] * b[5] + a[r0 + 2] * b[8]
        }
    }

    fun transposed() = Mat3(
        floatArrayOf(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8])
    )

    companion object {
        fun fromRows(r0: Vec3, r1: Vec3, r2: Vec3) = Mat3(
            floatArrayOf(r0.x, r0.y, r0.z, r1.x, r1.y, r1.z, r2.x, r2.y, r2.z)
        )

        fun axisAngle(axis: Vec3, degrees: Float): Mat3 {
            val a = axis.normalized()
            val rad = Math.toRadians(degrees.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val t = 1f - c
            return Mat3(
                floatArrayOf(
                    t * a.x * a.x + c, t * a.x * a.y - s * a.z, t * a.x * a.z + s * a.y,
                    t * a.x * a.y + s * a.z, t * a.y * a.y + c, t * a.y * a.z - s * a.x,
                    t * a.x * a.z - s * a.y, t * a.y * a.z + s * a.x, t * a.z * a.z + c
                )
            )
        }
    }
}

/**
 * One flat face of a die. `up` and `right` are in-plane unit vectors used to
 * orient pips/numbers. On triangles, `up` points toward an apex and `right`
 * runs along the opposite edge so the number baseline matches that base.
 * `inradius` is the distance from the face center to its nearest edge.
 */
class DieFace(
    val indices: IntArray,
    val value: Int,
    val center: Vec3,
    val normal: Vec3,
    val up: Vec3,
    val right: Vec3,
    val inradius: Float
)

/** Convex die mesh with circumradius ~1. Any face count works as long as faces are flat. */
class DieMesh(val vertices: List<Vec3>, val faces: List<DieFace>) {
    val sides get() = faces.size
    private val byValue: Array<DieFace?> = run {
        val max = faces.maxOf { it.value }
        val arr = arrayOfNulls<DieFace>(max + 1)
        for (f in faces) arr[f.value] = f
        arr
    }

    fun faceForValue(value: Int) =
        byValue.getOrNull(value) ?: error("no face for value $value")
}

private fun buildFace(vertices: List<Vec3>, indices: IntArray, value: Int): DieFace {
    var center = Vec3(0f, 0f, 0f)
    for (i in indices) center += vertices[i]
    center *= 1f / indices.size

    var normal = (vertices[indices[1]] - vertices[indices[0]])
        .cross(vertices[indices[2]] - vertices[indices[0]]).normalized()
    if (normal.dot(center) < 0f) normal *= -1f

    val (up, right) = if (indices.size == 3) {
        // Number baseline sits on one edge (like a real d20): apex at the "top",
        // base edge opposite it. Prefer the apex with the largest mesh Y so the
        // choice is stable across faces.
        var apexIdx = 0
        for (i in 1..2) {
            val a = vertices[indices[i]]
            val b = vertices[indices[apexIdx]]
            if (a.y > b.y + 1e-5f ||
                (abs(a.y - b.y) <= 1e-5f && a.x > b.x + 1e-5f) ||
                (abs(a.y - b.y) <= 1e-5f && abs(a.x - b.x) <= 1e-5f && a.z > b.z)
            ) apexIdx = i
        }
        val apex = vertices[indices[apexIdx]]
        val baseA = vertices[indices[(apexIdx + 1) % 3]]
        val baseB = vertices[indices[(apexIdx + 2) % 3]]
        val toApex = apex - (baseA + baseB) * 0.5f
        val up = (toApex - normal * toApex.dot(normal)).normalized()
        var right = up.cross(normal)
        // Keep reading left→right along the base edge.
        if (right.dot(baseB - baseA) < 0f) right *= -1f
        up to right
    } else {
        val ref = if (abs(normal.y) > 0.9f) Vec3(0f, 0f, 1f) else Vec3(0f, 1f, 0f)
        val up = (ref - normal * ref.dot(normal)).normalized()
        up to up.cross(normal)
    }

    val inradius = indices.indices.minOf { i ->
        val a = vertices[indices[i]]
        val b = vertices[indices[(i + 1) % indices.size]]
        ((a + b) * 0.5f - center).length()
    }
    return DieFace(indices, value, center, normal, up, right, inradius)
}

const val MIN_DIE_SIDES = 3
const val MAX_DIE_SIDES = 50

/** Mesh for an N-sided die (3–50). D6/D20 use classic solids; D3 is a paired cube. */
fun dieMesh(sides: Int, shapeSeed: Int = 0): DieMesh {
    val n = sides.coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES)
    val base = when {
        n == 3 -> d3Mesh()
        n == 4 -> tetrahedronMesh()
        n == 6 -> d6Mesh()
        n == 20 -> d20Mesh()
        n % 2 == 0 -> bipyramidMesh(n)
        else -> convexDieMesh(n)
    }
    return if (shapeSeed == 0) base else warpDieMesh(base, shapeSeed)
}

/**
 * Randomize by nudging each face plane in/out, then rebuilding the convex
 * solid as the intersection of those half-spaces. Always stays a closed
 * convex die — just with uneven face sizes.
 *
 * High face counts have nearly parallel neighbors, so the offset spread
 * shrinks with F; if a try collapses a face we retry milder until it sticks.
 */
private fun warpDieMesh(mesh: DieMesh, seed: Int): DieMesh {
    val rng = Random(seed.toLong())
    val fc = mesh.faces.size

    var axis = Vec3(
        rng.nextFloat() - 0.5f,
        rng.nextFloat() - 0.5f,
        rng.nextFloat() - 0.5f
    )
    if (axis.length() < 1e-4f) axis = Vec3(0f, 1f, 0f)
    val rot = Mat3.axisAngle(axis.normalized(), rng.nextFloat() * 360f)

    val normals = Array(fc) { i -> (rot * mesh.faces[i].normal).normalized() }
    val values = IntArray(fc) { mesh.faces[it].value }
    val baseD = FloatArray(fc) { i ->
        abs(mesh.faces[i].normal.dot(mesh.faces[i].center)).coerceAtLeast(0.2f)
    }

    // D6 can take ~0.28; high-N neighbors are nearly parallel so keep it small.
    var spread = (0.28f * 6f / fc).coerceIn(0.025f, 0.28f)
    val eps = 1e-4f
    val d = FloatArray(fc)
    val verts = mutableListOf<Vec3>()
    val vertPlanes = mutableListOf<MutableSet<Int>>()

    fun addVert(p: Vec3, a: Int, b: Int, c: Int) {
        for (i in verts.indices) {
            if ((verts[i] - p).length() < 1e-3f) {
                vertPlanes[i].add(a)
                vertPlanes[i].add(b)
                vertPlanes[i].add(c)
                return
            }
        }
        verts.add(p)
        vertPlanes.add(mutableSetOf(a, b, c))
    }

    fun tryBuild(spreadAmt: Float): Boolean {
        for (i in 0 until fc) {
            d[i] = baseD[i] * (1f - spreadAmt + rng.nextFloat() * (2f * spreadAmt))
        }
        verts.clear()
        vertPlanes.clear()
        for (i in 0 until fc) for (j in i + 1 until fc) for (k in j + 1 until fc) {
            val p = intersectThreePlanes(
                normals[i], d[i], normals[j], d[j], normals[k], d[k]
            ) ?: continue
            if ((0 until fc).all { t -> normals[t].dot(p) <= d[t] + eps }) {
                addVert(p, i, j, k)
            }
        }
        return verts.isNotEmpty() &&
            (0 until fc).all { fi -> vertPlanes.count { fi in it } >= 3 }
    }

    var ok = tryBuild(spread)
    while (!ok && spread > 0.01f) {
        spread *= 0.5f
        ok = tryBuild(spread)
    }
    if (!ok) ok = tryBuild(0.01f)
    check(ok) { "warp failed for $fc faces" }

    val radius = verts.maxOf { it.length() }.coerceAtLeast(1e-6f)
    val scaled = verts.map { it * (1f / radius) }

    val faces = (0 until fc).map { fi ->
        val onPlane = scaled.indices.filter { fi in vertPlanes[it] }
        check(onPlane.size >= 3) { "warped face $fi has ${onPlane.size} verts" }
        val center = onPlane.fold(Vec3(0f, 0f, 0f)) { a, i -> a + scaled[i] } *
            (1f / onPlane.size)
        val nrm = normals[fi]
        val ref = if (abs(nrm.y) > 0.9f) Vec3(1f, 0f, 0f) else Vec3(0f, 1f, 0f)
        val xAxis = (ref - nrm * ref.dot(nrm)).normalized()
        val yAxis = nrm.cross(xAxis)
        val ordered = onPlane.sortedBy { i ->
            val q = scaled[i] - center
            atan2(q.dot(yAxis), q.dot(xAxis))
        }
        buildFace(scaled, ordered.toIntArray(), values[fi])
    }
    return DieMesh(scaled, faces)
}

/** Solve nᵢ·x = dᵢ for three planes. */
private fun intersectThreePlanes(
    n1: Vec3, d1: Float,
    n2: Vec3, d2: Float,
    n3: Vec3, d3: Float
): Vec3? {
    val denom = n1.dot(n2.cross(n3))
    if (abs(denom) < 1e-8f) return null
    return (n2.cross(n3) * d1 + n3.cross(n1) * d2 + n1.cross(n2) * d3) * (1f / denom)
}

fun d6Mesh(): DieMesh {
    val s = 1f / sqrt(3f)
    val v = listOf(
        Vec3(-s, -s, -s), Vec3(s, -s, -s), Vec3(s, s, -s), Vec3(-s, s, -s),
        Vec3(-s, -s, s), Vec3(s, -s, s), Vec3(s, s, s), Vec3(-s, s, s)
    )
    // opposite faces sum to 7, like a real die
    val faces = listOf(
        intArrayOf(4, 5, 6, 7) to 1,
        intArrayOf(0, 1, 2, 3) to 6,
        intArrayOf(3, 2, 6, 7) to 2,
        intArrayOf(0, 1, 5, 4) to 5,
        intArrayOf(1, 2, 6, 5) to 3,
        intArrayOf(0, 3, 7, 4) to 4
    )
    return DieMesh(v, faces.map { (idx, value) -> buildFace(v, idx, value) })
}

/** Physical d3 trick: cube with opposite faces sharing 1 / 2 / 3. */
private fun d3Mesh(): DieMesh {
    val s = 1f / sqrt(3f)
    val v = listOf(
        Vec3(-s, -s, -s), Vec3(s, -s, -s), Vec3(s, s, -s), Vec3(-s, s, -s),
        Vec3(-s, -s, s), Vec3(s, -s, s), Vec3(s, s, s), Vec3(-s, s, s)
    )
    val faces = listOf(
        intArrayOf(4, 5, 6, 7) to 1,
        intArrayOf(0, 1, 2, 3) to 1,
        intArrayOf(3, 2, 6, 7) to 2,
        intArrayOf(0, 1, 5, 4) to 2,
        intArrayOf(1, 2, 6, 5) to 3,
        intArrayOf(0, 3, 7, 4) to 3
    )
    return DieMesh(v, faces.map { (idx, value) -> buildFace(v, idx, value) })
}

private fun tetrahedronMesh(): DieMesh {
    val v = listOf(
        Vec3(1f, 1f, 1f),
        Vec3(1f, -1f, -1f),
        Vec3(-1f, 1f, -1f),
        Vec3(-1f, -1f, 1f)
    ).map { it.normalized() }
    val faces = listOf(
        intArrayOf(1, 2, 3) to 1,
        intArrayOf(0, 3, 2) to 2,
        intArrayOf(0, 1, 3) to 3,
        intArrayOf(0, 2, 1) to 4
    )
    return DieMesh(v, faces.map { (idx, value) -> buildFace(v, idx, value) })
}

/** Even-faced die: poles + equatorial ring → 2m triangular faces. */
private fun bipyramidMesh(n: Int): DieMesh {
    val m = n / 2
    val raw = mutableListOf(Vec3(0f, 1f, 0f), Vec3(0f, -1f, 0f))
    for (i in 0 until m) {
        val a = 2.0 * PI * i / m
        raw.add(Vec3(cos(a).toFloat(), 0f, sin(a).toFloat()))
    }
    val radius = raw.maxOf { it.length() }
    val v = raw.map { it * (1f / radius) }

    val faceDefs = ArrayList<Pair<IntArray, Int>>(n)
    for (i in 0 until m) {
        val a = 2 + i
        val b = 2 + (i + 1) % m
        faceDefs.add(intArrayOf(0, a, b) to (i + 1))
        faceDefs.add(intArrayOf(1, b, a) to (n - i))
    }
    return DieMesh(v, faceDefs.map { (idx, value) -> buildFace(v, idx, value) })
}

/**
 * Odd-N die: convex hull of N sphere points, then polar dual so each
 * point becomes one face (hull dual always has exactly N faces).
 */
private fun convexDieMesh(n: Int): DieMesh {
    val pts = fibonacciDirs(n)
    val hull = convexHullTris(pts)
    check(hull.isNotEmpty()) { "empty hull for d$n" }

    // Dual vertex per hull triangle via polar dual (keeps each face planar).
    val dualVerts = hull.map { t ->
        var nrm = (pts[t[1]] - pts[t[0]]).cross(pts[t[2]] - pts[t[0]]).normalized()
        if (nrm.dot(pts[t[0]]) < 0f) nrm = nrm * -1f
        val plane = nrm.dot(pts[t[0]]).coerceAtLeast(1e-6f)
        nrm * (1f / plane)
    }
    val radius = dualVerts.maxOf { it.length() }.coerceAtLeast(1e-6f)
    val scaled = dualVerts.map { it * (1f / radius) }
    val values = assignFaceValues(pts)

    val faces = pts.indices.map { vi ->
        val incident = hull.indices.filter { fi ->
            val t = hull[fi]
            t[0] == vi || t[1] == vi || t[2] == vi
        }
        check(incident.size >= 3) { "d$n vertex $vi degree ${incident.size}" }
        val center = incident.fold(Vec3(0f, 0f, 0f)) { a, fi -> a + scaled[fi] } *
            (1f / incident.size)
        val nrm = pts[vi]
        val ref = if (abs(nrm.y) > 0.9f) Vec3(1f, 0f, 0f) else Vec3(0f, 1f, 0f)
        val xAxis = (ref - nrm * ref.dot(nrm)).normalized()
        val yAxis = nrm.cross(xAxis)
        val ordered = incident.sortedBy { fi ->
            val q = scaled[fi] - center
            atan2(q.dot(yAxis), q.dot(xAxis))
        }
        buildFace(scaled, ordered.toIntArray(), values[vi])
    }
    return DieMesh(scaled, faces)
}

/** Triangular faces of the convex hull of points (origin must sit inside). */
private fun convexHullTris(pts: List<Vec3>): List<IntArray> {
    val n = pts.size
    val faces = ArrayList<IntArray>()
    for (i in 0 until n) for (j in i + 1 until n) for (k in j + 1 until n) {
        var normal = (pts[j] - pts[i]).cross(pts[k] - pts[i])
        if (normal.length() < 1e-8f) continue
        normal = normal.normalized()
        val mid = (pts[i] + pts[j] + pts[k]) * (1f / 3f)
        if (normal.dot(mid) < 0f) normal *= -1f
        val plane = normal.dot(pts[i])
        var ok = true
        for (t in 0 until n) {
            if (t == i || t == j || t == k) continue
            if (normal.dot(pts[t]) > plane + 1e-5f) {
                ok = false
                break
            }
        }
        if (!ok) continue
        // CCW when viewed from outside
        val winding = normal.dot((pts[j] - pts[i]).cross(pts[k] - pts[i]))
        faces.add(if (winding >= 0f) intArrayOf(i, j, k) else intArrayOf(i, k, j))
    }
    return faces
}

/** Unit directions via a Fibonacci spiral (band centers — no exact poles). */
private fun fibonacciDirs(n: Int): List<Vec3> {
    val golden = PI * (3.0 - sqrt(5.0))
    return List(n) { i ->
        val y = 1.0 - (i + 0.5) / n * 2.0
        val r = sqrt((1.0 - y * y).coerceAtLeast(0.0))
        val theta = golden * i
        Vec3((cos(theta) * r).toFloat(), y.toFloat(), (sin(theta) * r).toFloat()).normalized()
    }
}

/** Pair opposite faces to sum to n+1 when possible; always uses each of 1..n once. */
private fun assignFaceValues(normals: List<Vec3>): IntArray {
    val n = normals.size
    val values = IntArray(n)
    val used = BooleanArray(n)
    var lo = 1
    var hi = n
    for (i in 0 until n) {
        if (used[i]) continue
        var best = -1
        var bestDot = 2f
        for (j in i + 1 until n) {
            if (used[j]) continue
            val dot = normals[i].dot(normals[j])
            if (dot < bestDot) {
                bestDot = dot
                best = j
            }
        }
        if (best >= 0 && bestDot < -0.15f && lo < hi) {
            values[i] = lo++
            values[best] = hi--
            used[i] = true
            used[best] = true
        } else {
            values[i] = lo++
            used[i] = true
        }
    }
    for (i in 0 until n) {
        if (!used[i]) values[i] = lo++
    }
    return values
}

fun d20Mesh(): DieMesh {
    val p = (1f + sqrt(5f)) / 2f
    val v = listOf(
        Vec3(-1f, p, 0f), Vec3(1f, p, 0f), Vec3(-1f, -p, 0f), Vec3(1f, -p, 0f),
        Vec3(0f, -1f, p), Vec3(0f, 1f, p), Vec3(0f, -1f, -p), Vec3(0f, 1f, -p),
        Vec3(p, 0f, -1f), Vec3(p, 0f, 1f), Vec3(-p, 0f, -1f), Vec3(-p, 0f, 1f)
    ).map { it.normalized() }

    var edge = Float.MAX_VALUE
    for (i in v.indices) for (j in i + 1 until v.size) {
        edge = minOf(edge, (v[i] - v[j]).length())
    }
    val limit = edge * 1.1f

    val tris = mutableListOf<IntArray>()
    for (i in v.indices) for (j in i + 1 until v.size) for (k in j + 1 until v.size) {
        if ((v[i] - v[j]).length() < limit &&
            (v[j] - v[k]).length() < limit &&
            (v[i] - v[k]).length() < limit
        ) tris.add(intArrayOf(i, j, k))
    }

    // opposite faces sum to 21, like a real d20
    val centers = tris.map { t -> (v[t[0]] + v[t[1]] + v[t[2]]) * (1f / 3f) }
    val values = IntArray(tris.size)
    var next = 1
    for (i in tris.indices) {
        if (values[i] != 0) continue
        val opp = centers.indices.first { (centers[it] + centers[i]).length() < 0.01f }
        values[i] = next
        values[opp] = 21 - next
        next++
    }
    return DieMesh(v, tris.mapIndexed { i, t -> buildFace(v, t, values[i]) })
}
