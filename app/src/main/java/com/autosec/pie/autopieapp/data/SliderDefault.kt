package com.autopi.autopieapp.data

import kotlin.math.roundToInt

internal fun CommandExtra.sliderDefaultValue(): String {
    val value = default.split(",").getOrNull(1)?.trim() ?: default
    return if (flags.hasFlag(ExtraFlags.INT)) {
        value.toFloatOrNull()?.roundToInt()?.toString() ?: value
    } else {
        value
    }
}
