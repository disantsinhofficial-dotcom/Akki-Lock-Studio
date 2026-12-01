package com.example.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

class AkkiWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine {
        return AkkiWallpaperEngine()
    }

    inner class AkkiWallpaperEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var touchX = 0f
        private var touchY = 0f
        private val paint = Paint().apply {
            color = Color.CYAN
            textSize = 64f
            isAntiAlias = true
        }

        private val drawRunnable = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) {
                    handler.postDelayed(this, 1000L / 30L) // 30 FPS for battery efficiency
                }
            }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) {
                handler.post(drawRunnable)
            } else {
                handler.removeCallbacks(drawRunnable)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            handler.removeCallbacks(drawRunnable)
        }

        override fun onTouchEvent(event: android.view.MotionEvent) {
            if (event.action == android.view.MotionEvent.ACTION_DOWN || event.action == android.view.MotionEvent.ACTION_MOVE) {
                touchX = event.x
                touchY = event.y
            }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    // Draw neon background gradient / grid
                    canvas.drawColor(Color.parseColor("#0A0B10"))
                    
                    // Draw neon grid lines or center element
                    val bgPaint = Paint().apply {
                        color = Color.parseColor("#1E2030")
                        strokeWidth = 2f
                    }
                    val w = canvas.width.toFloat()
                    val h = canvas.height.toFloat()
                    for (i in 0..w.toInt() step 100) {
                        canvas.drawLine(i.toFloat(), 0f, i.toFloat(), h, bgPaint)
                    }
                    for (j in 0..h.toInt() step 100) {
                        canvas.drawLine(0f, j.toFloat(), w, j.toFloat(), bgPaint)
                    }

                    // Render Akki Studio live wallpaper title & clock
                    paint.color = Color.parseColor("#00F0FF")
                    canvas.drawText("AKKI LOCK STUDIO", 80f, 200f, paint)

                    paint.color = Color.parseColor("#BD00FF")
                    paint.textSize = 120f
                    val timeStr = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                    canvas.drawText(timeStr, 80f, 350f, paint)

                    paint.textSize = 48f
                    paint.color = Color.WHITE
                    canvas.drawText("Live Wallpaper Active • Tap to interact", 80f, 450f, paint)

                    if (touchX > 0f) {
                        val touchPaint = Paint().apply {
                            color = Color.parseColor("#00F0FF")
                            style = Paint.Style.STROKE
                            strokeWidth = 8f
                        }
                        canvas.drawCircle(touchX, touchY, 60f, touchPaint)
                    }
                }
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                    }
                }
            }
        }
    }
}
