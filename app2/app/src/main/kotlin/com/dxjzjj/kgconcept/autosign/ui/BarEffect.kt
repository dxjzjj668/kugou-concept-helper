package com.dxjzjj.kgconcept.autosign.ui

/**
 * How the floating bars render their backdrop.
 *
 * Plain blur only softens what is underneath; liquid glass adds the layered
 * blend colours, noise and edge highlight that make it read like glass rather
 * than a frosted panel.
 */
enum class BarEffect(val label: String, val summary: String) {
    None(
        "无",
        "底栏用实心卡片，不处理下方内容"),
    Blur(
        "模糊",
        "对下方内容做实时高斯模糊，再叠一层半透背景"),
    LiquidGlass(
        "液态玻璃",
        "模糊 + 多层混合色 + 噪点 + 边缘高光，玻璃质感更强"),
    ;

    val needsRenderEffect: Boolean
        get() = this != None

    companion object {
        fun of(name: String?): BarEffect =
            entries.firstOrNull { it.name == name } ?: LiquidGlass
    }
}
