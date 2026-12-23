// Adapted from Kyant0/AndroidLiquidGlass — https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0).
// Mirrored via KernelSU's compose-miuix-ui example (Apache 2.0).

package com.dxjzjj.kgconcept.autosign.ui.liquid

import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.colorControls

/**
 * Lifts the saturation of whatever is behind the glass.
 *
 * Colourless backdrop blur reads as grey plastic; pushing saturation makes the
 * material pick up the tones it is sitting on, which is the single biggest
 * difference between "frosted panel" and "glass".
 */
fun BackdropEffectScope.vibrancy() {
    colorControls(
        brightness = 0f,
        contrast = 1f,
        saturation = 1.5f,
    )
}
