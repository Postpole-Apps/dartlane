package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardCodeTest {
    @Test fun roundTrips() {
        for (code in listOf(CHAIN, DEADLOCK)) assertEquals(code, BoardCode.encode(board(code)))
    }

    private fun err(text: String) = (BoardCode.decode(text) as DecodeResult.Error).reason

    @Test fun errors() {
        assertEquals(DecodeError.BAD_VERSION, err("v2;4x4;1,0,0,R,1"))
        assertEquals(DecodeError.BAD_SIZE, err("v1;4by4;1,0,0,R,1"))
        assertEquals(DecodeError.BAD_DART, err("v1;4x4;1,0,0,X,1"))
        assertEquals(DecodeError.EMPTY, err(""))
    }

    @Test fun trimsWhitespace() {
        assertTrue(BoardCode.decode("  $CHAIN\n") is DecodeResult.Ok)
    }

    @Test fun neverThrows() {
        val rng = SplitMix64(7)
        val alphabet = "v1;x|,UDLR0123456789 -"
        repeat(1000) {
            val s = String(CharArray(rng.nextInt(40)) { alphabet[rng.nextInt(alphabet.length)] })
            BoardCode.decode(s)
            BoardCode.decode("v1;4x4;$s")
        }
    }
}
