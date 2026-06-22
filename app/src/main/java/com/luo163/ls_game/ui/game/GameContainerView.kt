package com.luo163.ls_game.ui.game

import android.content.Context
import android.widget.FrameLayout
import com.luo163.ls_game.engine.GameInput
import com.luo163.ls_game.engine.GameSurfaceView

/** 承载 GLSurfaceView 的容器（触摸由上层 Compose HUD 处理）。 */
class GameContainerView(
    context: Context,
    input: GameInput,
) : FrameLayout(context) {

    init {
        val surfaceView = GameSurfaceView(context, input)
        // 不置顶 GL 层，否则 Compose HUD（时间等）会被挡住
        addView(surfaceView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
}
