package com.luo163.ls_game.engine

import android.content.Context
import android.opengl.GLSurfaceView
import com.luo163.ls_game.engine.GameInput

class GameSurfaceView(
    context: Context,
    input: GameInput,
) : GLSurfaceView(context) {

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        isFocusable = true
        isFocusableInTouchMode = true
        setRenderer(VoxelRenderer(input))
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}
