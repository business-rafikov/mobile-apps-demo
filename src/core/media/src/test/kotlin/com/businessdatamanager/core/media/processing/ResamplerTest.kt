package com.businessdatamanager.core.media.processing

import org.junit.Assert.assertEquals
import org.junit.Test

class ResamplerTest {
    @Test
    fun largeBlocksOfAHighRateAreHalved() {
        val resampler = AudioReencoder.Resampler(from = 96_000, to = 48_000)

        assertEquals(BLOCK / 2, resampler.process(ShortArray(BLOCK)).size)
    }

    private companion object {
        /** A block of this size times the rate does not fit an `Int`. */
        const val BLOCK = 65_536
    }
}
