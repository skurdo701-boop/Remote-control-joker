package com.remote.universal.ir

import android.content.Context
import android.hardware.ConsumerIrManager

class IrTransmitter(context: Context) {
    private val irManager =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    fun hasIrEmitter(): Boolean = irManager?.hasIrEmitter() == true

    fun sendRawPattern(frequency: Int, pattern: IntArray): Boolean {
        val manager = irManager ?: return false
        if (!manager.hasIrEmitter()) return false
        manager.transmit(frequency, pattern)
        return true
    }

    fun sendNecCommand(address: Int, command: Int): Boolean {
        val manager = irManager ?: return false
        if (!manager.hasIrEmitter()) return false
        val pattern = buildNecPattern(address, command)
        manager.transmit(38000, pattern)
        return true
    }

    fun sendAcState(
        protocol: AcProtocol,
        powerOn: Boolean,
        tempC: Int,
        mode: AcMode,
        fanSpeed: Int,
        swing: Boolean
    ): Boolean {
        val manager = irManager ?: return false
        if (!manager.hasIrEmitter()) return false

        val pattern = when (protocol) {
            AcProtocol.GREE -> buildGreePattern(powerOn, tempC, mode, fanSpeed, swing)
            AcProtocol.MIDEA -> buildMideaPattern(powerOn, tempC, mode, fanSpeed)
            AcProtocol.AUX -> buildAuxPattern(powerOn, tempC, mode, fanSpeed, swing)
            AcProtocol.HISENSE -> buildHisensePattern(powerOn, tempC, mode, fanSpeed, swing)
            AcProtocol.TCL -> buildTclPattern(powerOn, tempC, mode, fanSpeed, swing)
            AcProtocol.HAIER -> buildHaierPattern(powerOn, tempC, mode, fanSpeed)
            AcProtocol.LG -> buildLgPattern(powerOn, tempC, mode, fanSpeed)
            AcProtocol.SAMSUNG -> buildSamsungAcPattern(powerOn, tempC, mode, fanSpeed)
            AcProtocol.DAIKIN -> buildDaikinPattern(powerOn, tempC, mode, fanSpeed)
        }
        manager.transmit(38000, pattern)
        return true
    }

    private fun buildNecPattern(address: Int, command: Int): IntArray {
        val list = ArrayList<Int>(68)
        list.add(9000)
        list.add(4500)
        val addrHigh = (address shr 8) and 0xFF
        val addrLow = address and 0xFF
        val cmdInv = command.inv() and 0xFF
        val bytes = intArrayOf(addrHigh, addrLow, command and 0xFF, cmdInv)
        for (b in bytes) {
            for (bit in 0 until 8) {
                list.add(560)
                list.add(if ((b shr bit) and 1 == 1) 1690 else 560)
            }
        }
        list.add(560)
        return list.toIntArray()
    }

    private fun encodeLsbBytes(
        list: MutableList<Int>,
        bytes: IntArray,
        markUs: Int,
        oneSpaceUs: Int,
        zeroSpaceUs: Int
    ) {
        for (b in bytes) {
            for (bit in 0 until 8) {
                list.add(markUs)
                list.add(if ((b shr bit) and 1 == 1) oneSpaceUs else zeroSpaceUs)
            }
        }
    }

    private fun buildMideaPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int): IntArray {
        val tempCode = mapOf(
            17 to 0, 18 to 1, 19 to 3, 20 to 2, 21 to 6, 22 to 7, 23 to 5,
            24 to 4, 25 to 12, 26 to 13, 27 to 9, 28 to 8, 29 to 10, 30 to 11
        )[tempC.coerceIn(17, 30)] ?: 7
        val fanByte = when (fanSpeed.coerceIn(0, 3)) {
            0 -> 0xBF
            1 -> 0x9F
            2 -> 0x5F
            else -> 0x3F
        }
        val modeBits = when (mode) {
            AcMode.COOL -> 0x00
            AcMode.DRY -> 0x04
            AcMode.AUTO -> 0x08
            AcMode.HEAT -> 0x0C
            AcMode.FAN -> 0x04
        }
        val b0 = 0xB2
        val b1 = if (powerOn) fanByte else 0x7B
        val b2 = if (powerOn) ((tempCode shl 4) or modeBits) and 0xFF else 0xE0
        val bytes = intArrayOf(b0, b0.inv() and 0xFF, b1, b1.inv() and 0xFF, b2, b2.inv() and 0xFF)
        val list = ArrayList<Int>(220)
        // Midea RG10B / OEM expects the 48-bit frame repeated twice
        repeat(2) { idx ->
            list.add(4500); list.add(4500)
            encodeLsbBytes(list, bytes, 560, 1680, 560)
            list.add(560)
            if (idx == 0) list.add(5220)
        }
        return list.toIntArray()
    }

    private fun buildHisensePattern(
        powerOn: Boolean,
        tempC: Int,
        mode: AcMode,
        fanSpeed: Int,
        swing: Boolean
    ): IntArray {
        // Hisense / Kelon DG11J1 14-byte protocol
        val tempBits = (tempC.coerceIn(16, 30) - 16) and 0x0F
        val modeBits = when (mode) {
            AcMode.HEAT -> 0x00
            AcMode.COOL -> 0x02
            AcMode.DRY -> 0x03
            AcMode.FAN -> 0x01
            AcMode.AUTO -> 0x04
        }
        val b0 = 0x83
        val b1 = 0x06
        val b2 = (fanSpeed.coerceIn(0, 3) shl 4) or (if (powerOn) 0x04 else 0x00)
        val b3 = (tempBits shl 4) or modeBits
        val b6 = if (swing) 0x01 else 0x00
        val payload = intArrayOf(b0, b1, b2, b3, 0x00, 0x00, b6, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        var xor = 0
        for (i in 2 until payload.size) xor = xor xor payload[i]
        val list = ArrayList<Int>(240)
        list.add(9000); list.add(4500)
        encodeLsbBytes(list, payload + (xor and 0xFF), 560, 1690, 560)
        list.add(560)
        return list.toIntArray()
    }

    private fun buildTclPattern(
        powerOn: Boolean,
        tempC: Int,
        mode: AcMode,
        fanSpeed: Int,
        swing: Boolean
    ): IntArray {
        val tempNib = (31 - tempC.coerceIn(16, 31)) and 0x0F
        val modeBits = when (mode) {
            AcMode.AUTO -> 0x08
            AcMode.COOL -> 0x03
            AcMode.DRY -> 0x02
            AcMode.FAN -> 0x07
            AcMode.HEAT -> 0x01
        }
        val b5 = if (powerOn) 0x24 else 0x20
        val b6 = modeBits
        val b7 = tempNib
        val b8 = (fanSpeed.coerceIn(0, 3) and 0x07) or (if (swing) 0x38 else 0x00)
        val payload = intArrayOf(0x23, 0xCB, 0x26, 0x01, 0x00, b5, b6, b7, b8, 0x00, 0x00, 0x00, 0x00)
        val checksum = payload.sum() and 0xFF
        val list = ArrayList<Int>(240)
        list.add(3000); list.add(1650)
        encodeLsbBytes(list, payload + checksum, 500, 1050, 325)
        list.add(500)
        return list.toIntArray()
    }

    private fun buildGreePattern(
        powerOn: Boolean,
        tempC: Int,
        mode: AcMode,
        fanSpeed: Int,
        swing: Boolean
    ): IntArray {
        val clampedTemp = (tempC.coerceIn(16, 30) - 16) and 0x0F
        val powerBit = if (powerOn) 0x08 else 0x00
        val modeBits = mode.code and 0x07
        val fanBits = (fanSpeed.coerceIn(0, 3) shl 4)
        val b0 = modeBits or powerBit or fanBits or (if (swing) 0x40 else 0x00)
        val b1 = clampedTemp
        val b2 = 0x20
        val b3 = 0x50
        val checksum = ((b0 and 0x0F) + (b1 and 0x0F) + (b2 and 0x0F) + (b3 and 0x0F) + 10) and 0x0F
        val b7 = (checksum shl 4)

        val list = ArrayList<Int>(160)
        list.add(9000); list.add(4500)
        encodeLsbBytes(list, intArrayOf(b0, b1, b2, b3), 620, 1660, 540)
        list.add(620); list.add(540); list.add(620); list.add(1660); list.add(620); list.add(540)
        list.add(620); list.add(19980)
        encodeLsbBytes(list, intArrayOf(0x00, 0x00, 0x00, b7), 620, 1660, 540)
        list.add(620)
        return list.toIntArray()
    }

    private fun buildLgPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int): IntArray {
        val tempNib = (tempC.coerceIn(18, 30) - 15) and 0x0F
        val header = 0x88
        val cmd = if (!powerOn) 0xC0 else (0x00 or (mode.code and 0x07))
        val data = ((tempNib shl 4) or (fanSpeed.coerceIn(0, 3))) and 0xFF
        val sum = ((header shr 4) + (header and 0x0F) + (cmd shr 4) + (cmd and 0x0F) + (data shr 4) + (data and 0x0F)) and 0x0F
        val list = ArrayList<Int>(64)
        list.add(8000); list.add(4000)
        encodeLsbBytes(list, intArrayOf(header, cmd, (data and 0xF0) or sum), 550, 1650, 550)
        list.add(550)
        return list.toIntArray()
    }

    private fun buildSamsungAcPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int): IntArray {
        val tempBits = (tempC.coerceIn(16, 30) - 16) and 0x0F
        val b0 = 0x02
        val b1 = 0x92
        val b2 = 0x0F
        val b3 = if (powerOn) 0x00 else 0xC0
        val b5 = (tempBits shl 4) or (mode.code and 0x0F)
        val b6 = (fanSpeed.coerceIn(0, 3) shl 5)
        val list = ArrayList<Int>(140)
        list.add(3000); list.add(9000)
        encodeLsbBytes(list, intArrayOf(b0, b1, b2, b3, 0x00, b5, b6), 500, 1500, 500)
        list.add(500)
        return list.toIntArray()
    }

    private fun buildAuxPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int, swing: Boolean): IntArray {
        val tempBits = (tempC.coerceIn(16, 32) - 8) and 0x1F
        val b0 = 0xC3
        val b1 = (tempBits shl 3) or (if (swing) 0x00 else 0x07)
        val b4 = (fanSpeed.coerceIn(0, 3) shl 5)
        val b6 = (mode.code shl 5)
        val b9 = if (powerOn) 0x20 else 0x00
        val payload = intArrayOf(b0, b1, 0x00, 0x00, b4, 0x00, b6, 0x00, 0x00, b9, 0x00, 0x00)
        val checksum = payload.sum() and 0xFF
        val list = ArrayList<Int>(220)
        list.add(9000); list.add(4500)
        encodeLsbBytes(list, payload + checksum, 550, 1650, 550)
        list.add(550)
        return list.toIntArray()
    }

    private fun buildHaierPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int): IntArray {
        val tempBits = (tempC.coerceIn(16, 30) - 16) and 0x0F
        val b0 = 0xA6
        val b1 = (tempBits shl 4)
        val b4 = if (powerOn) 0x40 else 0x00
        val b5 = (fanSpeed.coerceIn(0, 3) shl 5)
        val b7 = (mode.code shl 5)
        val payload = intArrayOf(b0, b1, 0x00, 0x00, b4, b5, 0x00, b7, 0x00, 0x00, 0x00, 0x00)
        val checksum = payload.sum() and 0xFF
        val list = ArrayList<Int>(220)
        list.add(3000); list.add(3000); list.add(3000); list.add(4500)
        encodeLsbBytes(list, payload + checksum, 550, 1650, 550)
        list.add(550)
        return list.toIntArray()
    }

    private fun buildDaikinPattern(powerOn: Boolean, tempC: Int, mode: AcMode, fanSpeed: Int): IntArray {
        val tempByte = (tempC.coerceIn(18, 30) * 2) and 0xFF
        val b5 = ((mode.code and 0x07) shl 4) or (if (powerOn) 0x01 else 0x00)
        val b8 = when (fanSpeed) {
            0 -> 0xA0
            1 -> 0x30
            2 -> 0x50
            else -> 0x70
        }
        val frame = intArrayOf(0x11, 0xDA, 0x27, 0x00, 0x00, b5, tempByte, 0x00, b8, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0xC0)
        val checksum = frame.sum() and 0xFF
        val list = ArrayList<Int>(280)
        list.add(3400); list.add(1750)
        encodeLsbBytes(list, frame + checksum, 420, 1300, 420)
        list.add(420)
        return list.toIntArray()
    }
}
