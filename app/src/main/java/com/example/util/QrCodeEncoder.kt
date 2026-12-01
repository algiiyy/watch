package com.example.util

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level L).
 * Supports Version 3 (29x29, up to 53 bytes) and Version 4 (33x33, up to 78 bytes).
 */
object QrCodeEncoder {

  data class QrMatrix(val size: Int, val modules: BooleanArray) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]
  }

  private val GF_EXP = IntArray(512)
  private val GF_LOG = IntArray(256)

  init {
    var x = 1
    for (i in 0 until 255) {
      GF_EXP[i] = x
      GF_LOG[x] = i
      x = x shl 1
      if (x >= 256) x = x xor 0x11D
    }
    for (i in 255 until 512) {
      GF_EXP[i] = GF_EXP[i - 255]
    }
  }

  private fun gfMul(a: Int, b: Int): Int =
    if (a == 0 || b == 0) 0 else GF_EXP[GF_LOG[a] + GF_LOG[b]]

  private fun rsGeneratorPoly(degree: Int): IntArray {
    var poly = intArrayOf(1)
    for (i in 0 until degree) {
      val next = IntArray(poly.size + 1)
      val factor = GF_EXP[i]
      for (j in poly.indices) {
        next[j] = next[j] xor poly[j]
        next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
      }
      poly = next
    }
    return poly
  }

  private fun rsComputeEc(data: IntArray, ecCount: Int): IntArray {
    val gen = rsGeneratorPoly(ecCount)
    val work = IntArray(data.size + ecCount)
    System.arraycopy(data, 0, work, 0, data.size)
    for (i in data.indices) {
      val coef = work[i]
      if (coef != 0) {
        for (j in 1 until gen.size) {
          work[i + j] = work[i + j] xor gfMul(gen[j], coef)
        }
      }
    }
    return work.copyOfRange(data.size, data.size + ecCount)
  }

  fun encode(text: String): QrMatrix {
    val bytes = text.toByteArray(Charsets.UTF_8)
    val (version, size, dataCapacity, ecCount, alignCenter) =
      when {
        bytes.size <= 53 -> VersionSpec(3, 29, 55, 15, 22)
        bytes.size <= 78 -> VersionSpec(4, 33, 80, 20, 26)
        else -> {
          val truncated = bytes.copyOf(78)
          return encodeBytes(truncated, VersionSpec(4, 33, 80, 20, 26))
        }
      }
    return encodeBytes(bytes, VersionSpec(version, size, dataCapacity, ecCount, alignCenter))
  }

  private data class VersionSpec(
    val version: Int,
    val size: Int,
    val dataCodewords: Int,
    val ecCodewords: Int,
    val alignCenter: Int,
  )

  private fun encodeBytes(bytes: ByteArray, spec: VersionSpec): QrMatrix {
    val bits = ArrayList<Int>(spec.dataCodewords * 8)
    fun appendBits(value: Int, count: Int) {
      for (i in count - 1 downTo 0) {
        bits.add((value ushr i) and 1)
      }
    }

    // Mode indicator: Byte = 0100
    appendBits(0b0100, 4)
    appendBits(bytes.size, 8)
    for (b in bytes) {
      appendBits(b.toInt() and 0xFF, 8)
    }

    val maxDataBits = spec.dataCodewords * 8
    val terminator = minOf(4, maxDataBits - bits.size)
    repeat(terminator) { bits.add(0) }
    while (bits.size % 8 != 0) bits.add(0)

    var padToggle = true
    while (bits.size < maxDataBits) {
      appendBits(if (padToggle) 0xEC else 0x11, 8)
      padToggle = !padToggle
    }

    val dataCodewords = IntArray(spec.dataCodewords) { idx ->
      var v = 0
      for (b in 0 until 8) {
        v = (v shl 1) or bits[idx * 8 + b]
      }
      v
    }

    val ecCodewords = rsComputeEc(dataCodewords, spec.ecCodewords)
    val allCodewords = IntArray(dataCodewords.size + ecCodewords.size)
    System.arraycopy(dataCodewords, 0, allCodewords, 0, dataCodewords.size)
    System.arraycopy(ecCodewords, 0, allCodewords, dataCodewords.size, ecCodewords.size)

    val size = spec.size
    val isFunction = BooleanArray(size * size)
    val baseModules = BooleanArray(size * size)

    fun setFunctionModule(x: Int, y: Int, black: Boolean) {
      baseModules[y * size + x] = black
      isFunction[y * size + x] = true
    }

    fun drawFinder(topX: Int, topY: Int) {
      for (dy in -1..7) {
        for (dx in -1..7) {
          val x = topX + dx
          val y = topY + dy
          if (x !in 0 until size || y !in 0 until size) continue
          val dist = maxOf(kotlin.math.abs(dx - 3), kotlin.math.abs(dy - 3))
          setFunctionModule(x, y, dist != 2 && dist != 4)
        }
      }
    }

    drawFinder(0, 0)
    drawFinder(size - 7, 0)
    drawFinder(0, size - 7)

    // Timing patterns
    for (i in 8 until size - 8) {
      val black = i % 2 == 0
      setFunctionModule(i, 6, black)
      setFunctionModule(6, i, black)
    }

    // Alignment pattern
    val ac = spec.alignCenter
    for (dy in -2..2) {
      for (dx in -2..2) {
        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
        setFunctionModule(ac + dx, ac + dy, dist != 1)
      }
    }

    // Dark module & reserve format info areas
    setFunctionModule(8, size - 8, true)
    for (i in 0..8) {
      if (i != 6) {
        isFunction[8 * size + i] = true
        isFunction[i * size + 8] = true
      }
    }
    for (i in 0..7) {
      isFunction[8 * size + (size - 1 - i)] = true
      if (i < 7) isFunction[(size - 1 - i) * size + 8] = true
    }

    // Place data bits in zig-zag columns
    var bitIdx = 0
    val totalBits = allCodewords.size * 8
    var right = size - 1
    while (right >= 1) {
      if (right == 6) right--
      for (vert in 0 until size) {
        for (j in 0..1) {
          val x = right - j
          val upward = ((right + 1) and 2) == 0
          val y = if (upward) size - 1 - vert else vert
          if (!isFunction[y * size + x] && bitIdx < totalBits) {
            val cw = allCodewords[bitIdx ushr 3]
            val bit = ((cw ushr (7 - (bitIdx and 7))) and 1) != 0
            baseModules[y * size + x] = bit
            bitIdx++
          }
        }
      }
      right -= 2
    }

    // Evaluate masks 0..7 and pick lowest penalty
    var bestMask = 0
    var bestPenalty = Int.MAX_VALUE
    var bestGrid = baseModules

    for (mask in 0 until 8) {
      val grid = baseModules.copyOf()
      for (y in 0 until size) {
        for (x in 0 until size) {
          if (!isFunction[y * size + x]) {
            val invert =
              when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> ((y / 2) + (x / 3)) % 2 == 0
                5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
              }
            if (invert) grid[y * size + x] = !grid[y * size + x]
          }
        }
      }
      applyFormatBits(grid, size, mask)
      val penalty = computePenalty(grid, size)
      if (penalty < bestPenalty) {
        bestPenalty = penalty
        bestMask = mask
        bestGrid = grid
      }
    }

    // Ensure format bits match bestMask
    applyFormatBits(bestGrid, size, bestMask)
    return QrMatrix(size = size, modules = bestGrid)
  }

  private fun applyFormatBits(grid: BooleanArray, size: Int, mask: Int) {
    // EC Level L = 01
    val data = (0b01 shl 3) or mask
    var rem = data shl 10
    for (i in 14 downTo 10) {
      if (((rem ushr i) and 1) != 0) {
        rem = rem xor (0x537 shl (i - 10))
      }
    }
    val bits = ((data shl 10) or rem) xor 0x5412

    for (i in 0..5) grid[i * size + 8] = ((bits ushr i) and 1) != 0
    grid[7 * size + 8] = ((bits ushr 6) and 1) != 0
    grid[8 * size + 8] = ((bits ushr 7) and 1) != 0
    grid[8 * size + 7] = ((bits ushr 8) and 1) != 0
    for (i in 9..14) grid[8 * size + (14 - i)] = ((bits ushr i) and 1) != 0

    for (i in 0..7) grid[8 * size + (size - 1 - i)] = ((bits ushr i) and 1) != 0
    for (i in 8..14) grid[(size - 15 + i) * size + 8] = ((bits ushr i) and 1) != 0
  }

  private fun computePenalty(grid: BooleanArray, size: Int): Int {
    var penalty = 0
    for (y in 0 until size) {
      var runColor = grid[y * size]
      var runLen = 1
      for (x in 1 until size) {
        val c = grid[y * size + x]
        if (c == runColor) {
          runLen++
          if (runLen == 5) penalty += 3 else if (runLen > 5) penalty += 1
        } else {
          runColor = c
          runLen = 1
        }
      }
    }
    for (x in 0 until size) {
      var runColor = grid[x]
      var runLen = 1
      for (y in 1 until size) {
        val c = grid[y * size + x]
        if (c == runColor) {
          runLen++
          if (runLen == 5) penalty += 3 else if (runLen > 5) penalty += 1
        } else {
          runColor = c
          runLen = 1
        }
      }
    }
    for (y in 0 until size - 1) {
      for (x in 0 until size - 1) {
        val c = grid[y * size + x]
        if (
          c == grid[y * size + x + 1] &&
            c == grid[(y + 1) * size + x] &&
            c == grid[(y + 1) * size + x + 1]
        ) {
          penalty += 3
        }
      }
    }
    return penalty
  }
}
