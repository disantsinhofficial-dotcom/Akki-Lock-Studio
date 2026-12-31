package com.example.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.MotionEvent
import com.example.data.AnimationType
import com.example.data.AnimationKeyframe
import com.example.data.ProjectRuntime
import com.example.data.ProjectFlow
import com.example.data.ProjectFlowRuntime
import com.example.data.ProjectFlowExecutor
import com.example.data.ProjectFlowActionHost
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.SharedPreferences
import java.util.Locale

/**
 * Renders the currently saved Akki Lock Studio project as a live wallpaper.
 * GIFs are decoded with Movie and advanced from elapsed real time, so the
 * animation does not depend on a fixed per-frame delay.
 */
class AkkiWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ProjectWallpaperEngine()

    inner class ProjectWallpaperEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val sensorManager by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
        private val motionRuntime = SensorMotionRuntime()
        private var motionSensorsRegistered = false
        private val motionSensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> motionRuntime.updateAccelerometer(event.values[0], event.values[1])
                    Sensor.TYPE_GYROSCOPE -> motionRuntime.updateGyroscope(event.values[0], event.values[1], event.timestamp)
                }
                if (visible && surfaceReady && hasMotionLayers()) {
                    handler.removeCallbacks(frame)
                    handler.post(frame)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        private val flowScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val flowAdapter = Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter<List<ProjectFlow>>(
            Types.newParameterizedType(List::class.java, ProjectFlow::class.java)
        )
        private val forcedAnimationStartTimes = HashMap<String, Long>()
        private var visible = false
        private var surfaceReady = false
        private var startedAt = 0L
        private val triggerStartTimes = HashMap<String, Long>()
        private var activeFormulaGlobals: Map<String, Double> = emptyMap()
        private val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_USER_PRESENT) {
                    activateTrigger("UNLOCK")
                }
            }
        }
        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private val gifMovies = HashMap<String, Movie>()
        private val gifStartTimes = HashMap<String, Long>()
        private val staticBitmaps = HashMap<String, Bitmap>()
        private var currentGifLayer: org.json.JSONObject? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val scheduledFlowTick = object : Runnable {
            override fun run() {
                val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                val flows = runCatching {
                    flowAdapter.fromJson(prefs.getString(KEY_FLOWS, "[]") ?: "[]") ?: emptyList()
                }.getOrDefault(emptyList())
                if (flows.none { it.enabled && (it.trigger == com.example.data.FlowTriggerType.INTERVAL || it.trigger == com.example.data.FlowTriggerType.CRON) }) {
                    return
                }

                val lastRunsJson = runCatching {
                    org.json.JSONObject(prefs.getString(KEY_FLOW_LAST_RUNS, "{}") ?: "{}")
                }.getOrDefault(org.json.JSONObject())
                val lastRuns = buildMap {
                    val keys = lastRunsJson.keys()
                    while (keys.hasNext()) {
                        val id = keys.next()
                        put(id, lastRunsJson.optLong(id, 0L))
                    }
                }
                val now = java.time.ZonedDateTime.now()
                val due = ProjectFlowRuntime.matchingScheduledFlows(
                    flows,
                    ProjectFlowRuntime.Event(
                        now = now,
                        lastTriggeredAtMs = lastRuns,
                        globals = projectGlobals(projectLayers())
                    )
                )
                if (due.isNotEmpty()) {
                    val timestamp = now.toInstant().toEpochMilli()
                    val claimed = due.filter { flow ->
                        val occurrenceKey = ProjectFlowRuntime.scheduledOccurrenceKey(
                            flow,
                            lastRuns[flow.id],
                            now
                        ) ?: return@filter false
                        ProjectFlowRuntime.claimScheduledOccurrence(flow.id, occurrenceKey)
                    }
                    if (claimed.isNotEmpty()) {
                        claimed.forEach { flow -> lastRunsJson.put(flow.id, timestamp) }
                        prefs.edit().putString(KEY_FLOW_LAST_RUNS, lastRunsJson.toString()).apply()
                        claimed.forEach { flow ->
                            flowScope.launch { ProjectFlowExecutor(flowActionHost).execute(flow) }
                        }
                    }
                }
                handler.postDelayed(this, SCHEDULED_FLOW_TICK_MS)
            }
        }

        private val projectPreferencesListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_MANUAL_FLOW_REQUEST) {
                val requestPayload = prefs.getString(KEY_MANUAL_FLOW_REQUEST, null)
                if (!requestPayload.isNullOrBlank()) {
                    prefs.edit().remove(KEY_MANUAL_FLOW_REQUEST).apply()
                    val request = runCatching { org.json.JSONObject(requestPayload) }.getOrNull()
                    val requestId = request?.optString("requestId").orEmpty()
                    val requestedFlowId = request?.optString("flowId").orEmpty()
                    if (request != null && requestedFlowId.isNotBlank() &&
                        ProjectFlowRuntime.claimManualRequest(requestId)
                    ) {
                        val flows = runCatching {
                            flowAdapter.fromJson(prefs.getString(KEY_FLOWS, "[]") ?: "[]") ?: emptyList()
                        }.getOrDefault(emptyList())
                        val flow = ProjectFlowRuntime.matchingFlows(
                            flows,
                            ProjectFlowRuntime.Event(manual = true, globals = projectGlobals(projectLayers()))
                        ).firstOrNull { it.id == requestedFlowId }
                        if (flow != null) flowScope.launch { ProjectFlowExecutor(flowActionHost).execute(flow) }
                    }
                }
            }
            if (key == KEY_FLOWS) {
                handler.post {
                    handler.removeCallbacks(scheduledFlowTick)
                    handler.post(scheduledFlowTick)
                }
            }
            if (key == KEY_LAYERS || key == KEY_GLOBALS ||
                key == KEY_BACKGROUND_ASSET || key == KEY_BACKGROUND_COLOR ||
                key == KEY_MUSIC_TITLE || key == KEY_MUSIC_ARTIST ||
                key == KEY_MUSIC_ALBUM || key == KEY_MUSIC_PLAYING ||
                key == KEY_MUSIC_AVAILABLE
            ) {
                handler.post {
                    if (key == KEY_LAYERS) pruneUnusedAssetCaches()
                    syncMotionSensors()
                    handler.removeCallbacks(frame)
                    if (visible && surfaceReady) handler.post(frame)
                }
            }
        }

        init {
            setTouchEventsEnabled(true)
            getSharedPreferences(PREFS, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(projectPreferencesListener)
            registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
            handler.post(scheduledFlowTick)
        }

        private fun activateTrigger(trigger: String) {
            val now = android.os.SystemClock.uptimeMillis()
            val layers = projectLayers()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                if (layer.optBoolean("isHidden", false)) continue
                if (AnimationTriggerEngine.parse(layer.optString("animationTrigger", "ALWAYS")).name == trigger) {
                    triggerStartTimes[layer.optString("id")] = now
                }
            }
            handler.removeCallbacks(frame)
            if (visible && surfaceReady) handler.post(frame)
        }

        private fun triggerStartTime(layer: org.json.JSONObject, now: Long): Long? {
            val id = layer.optString("id")
            val mode = AnimationTriggerEngine.parse(layer.optString("animationTrigger", "ALWAYS"))
            val eventStart = triggerStartTimes[id]
            val interval = layer.optLong("animationIntervalMs", 60_000L).coerceAtLeast(1_000L)
            return forcedAnimationStartTimes[id] ?: AnimationTriggerEngine.startTime(mode, startedAt, eventStart, now, interval)
        }

        private val flowActionHost = object : ProjectFlowActionHost {
            override suspend fun readGlobal(name: String): String? =
                projectGlobals(projectLayers())[name]?.toString()

            override suspend fun writeGlobal(name: String, value: String) {
                val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                val globals = JSONArray(prefs.getString(KEY_GLOBALS, "[]") ?: "[]")
                var found = false
                for (index in 0 until globals.length()) {
                    val item = globals.optJSONObject(index) ?: continue
                    if (item.optString("name") == name) {
                        item.put("value", value)
                        item.put("formula", "")
                        found = true
                        break
                    }
                }
                if (!found) globals.put(org.json.JSONObject().put("name", name).put("value", value).put("formula", ""))
                prefs.edit().putString(KEY_GLOBALS, globals.toString()).apply()
            }

            override suspend fun setLayerVisibility(layerId: String, visible: Boolean) {
                val layers = projectLayers()
                for (index in 0 until layers.length()) {
                    val layer = layers.optJSONObject(index) ?: continue
                    if (layer.optString("id") == layerId) {
                        layer.put("isHidden", !visible)
                        break
                    }
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LAYERS, layers.toString()).apply()
                handler.removeCallbacks(frame)
                if (visible && surfaceReady) handler.post(frame)
            }

            override suspend fun startAnimation(layerId: String) {
                forcedAnimationStartTimes[layerId] = android.os.SystemClock.uptimeMillis()
                handler.removeCallbacks(frame)
                if (visible && surfaceReady) handler.post(frame)
            }
        }

        private fun executeTouchFlows(layerId: String) {
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val flows = runCatching {
                flowAdapter.fromJson(prefs.getString(KEY_FLOWS, "[]") ?: "[]") ?: emptyList()
            }.getOrDefault(emptyList())
            val event = ProjectFlowRuntime.Event(
                touchedLayerId = layerId,
                globals = projectGlobals(projectLayers())
            )
            ProjectFlowRuntime.matchingFlows(flows, event).forEach { flow ->
                flowScope.launch {
                    ProjectFlowExecutor(flowActionHost).execute(flow)
                }
            }
        }

        private fun hasPendingTimedTriggers(): Boolean {
            val layers = projectLayers()
            val now = android.os.SystemClock.uptimeMillis()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                if (layer.optBoolean("isHidden", false)) continue
                if (AnimationTriggerEngine.parse(layer.optString("animationTrigger", "ALWAYS")) == AnimationTriggerEngine.Mode.TIMED) return true
            }
            return false
        }
        private val frame = object : Runnable {
            override fun run() {
                if (!visible || !surfaceReady) return
                drawProjectFrame()
                when {
                    hasAnimatedLayers() -> handler.postDelayed(this, FRAME_INTERVAL_MS)
                    hasPendingTimedTriggers() -> handler.postDelayed(this, CLOCK_INTERVAL_MS)
                    hasClockLayers() || hasBatteryLayers() || hasWeatherLayers() -> handler.postDelayed(this, CLOCK_INTERVAL_MS)
                    hasCalendarLayers() -> handler.postDelayed(this, CALENDAR_INTERVAL_MS)
                }
            }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(frame)
            syncMotionSensors()
            if (visible) {
                if (startedAt == 0L) startedAt = android.os.SystemClock.uptimeMillis()
                handler.post(frame)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceReady = true
            surfaceWidth = width
            surfaceHeight = height
            syncMotionSensors()
            if (visible) {
                handler.removeCallbacks(frame)
                handler.post(frame)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            surfaceWidth = 0
            surfaceHeight = 0
            handler.removeCallbacks(frame)
            unregisterMotionSensors()
            gifMovies.clear()
            gifStartTimes.clear()
            staticBitmaps.values.forEach { it.recycle() }
            staticBitmaps.clear()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            surfaceReady = false
            handler.removeCallbacks(frame)
            handler.removeCallbacks(scheduledFlowTick)
            unregisterMotionSensors()
            motionRuntime.reset()
            getSharedPreferences(PREFS, MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(projectPreferencesListener)
            runCatching { unregisterReceiver(unlockReceiver) }
            flowScope.cancel()
            forcedAnimationStartTimes.clear()
            triggerStartTimes.clear()
            gifMovies.clear()
            gifStartTimes.clear()
            staticBitmaps.values.forEach { it.recycle() }
            staticBitmaps.clear()
            super.onDestroy()
        }

        /** Drop decoded media for assets no longer referenced by the active project. */
        private fun pruneUnusedAssetCaches() {
            val activeSources = buildSet {
                val layers = projectLayers()
                for (index in 0 until layers.length()) {
                    val layer = layers.optJSONObject(index) ?: continue
                    layer.optString("assetPath").takeIf { it.isNotBlank() }?.let(::add)
                }
                getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString(KEY_BACKGROUND_ASSET, null)
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::add)
            }
            (gifMovies.keys - activeSources).forEach { source ->
                gifMovies.remove(source)
                gifStartTimes.remove(source)
            }
            (staticBitmaps.keys - activeSources).forEach { source ->
                staticBitmaps.remove(source)?.let { bitmap ->
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }

        private fun projectLayers(): JSONArray {
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val json = prefs.getString(KEY_LAYERS, "[]") ?: "[]"
            return try { JSONArray(json) } catch (_: Exception) { JSONArray() }
        }

        /**
         * Mirrors the editor's deterministic stack layout. Ordinary overlap
         * groups deliberately return no overrides and keep authored positions.
         */
        private fun stackPositions(layers: JSONArray): Map<String, Pair<Float, Float>> {
            val grouped = LinkedHashMap<String, MutableList<org.json.JSONObject>>()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                val groupId = layer.optString("groupId", "")
                if (groupId.isNotBlank()) grouped.getOrPut(groupId) { mutableListOf() }.add(layer)
            }
            val positions = LinkedHashMap<String, Pair<Float, Float>>()
            grouped.values.forEach { members ->
                if (members.size < 2) return@forEach
                val first = members.first()
                val orientation = first.optString("groupOrientation", "OVERLAP").uppercase(Locale.ROOT)
                if (orientation != "HORIZONTAL" && orientation != "VERTICAL") return@forEach
                val horizontal = orientation == "HORIZONTAL"
                val spacing = first.optDouble("groupSpacing", 8.0).toFloat().coerceAtLeast(0f)
                var cursorX = first.optDouble("x", 100.0).toFloat()
                var cursorY = first.optDouble("y", 100.0).toFloat()
                members.forEach { member ->
                    positions[member.optString("id")] = cursorX to cursorY
                    if (horizontal) cursorX += member.optDouble("width", 200.0).toFloat().coerceAtLeast(1f) + spacing
                    else cursorY += member.optDouble("height", 100.0).toFloat().coerceAtLeast(1f) + spacing
                }
            }
            return positions
        }

        private fun hasMotionLayers(): Boolean {
            val layers = projectLayers()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                if (!layer.optBoolean("isHidden", false) && layer.optBoolean("motionEnabled", false)) return true
            }
            return false
        }

        private fun syncMotionSensors() {
            val shouldRegister = visible && surfaceReady && hasMotionLayers()
            if (shouldRegister) {
                if (motionSensorsRegistered) return
                val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
                var registered = false
                if (accelerometer != null) registered = sensorManager.registerListener(motionSensorListener, accelerometer, SensorManager.SENSOR_DELAY_GAME) || registered
                if (gyroscope != null) registered = sensorManager.registerListener(motionSensorListener, gyroscope, SensorManager.SENSOR_DELAY_GAME) || registered
                motionSensorsRegistered = registered
            } else {
                unregisterMotionSensors()
            }
        }

        private fun unregisterMotionSensors() {
            if (motionSensorsRegistered) sensorManager.unregisterListener(motionSensorListener)
            motionSensorsRegistered = false
            motionRuntime.reset()
        }

        private fun hasAnimatedLayers(): Boolean {
            val layers = projectLayers()
            val now = android.os.SystemClock.uptimeMillis()
            for (i in 0 until layers.length()) {
                val layer = layers.optJSONObject(i) ?: continue
                if (layer.optBoolean("isHidden", false)) continue
                val triggerMode = AnimationTriggerEngine.parse(layer.optString("animationTrigger", "ALWAYS"))
                if (triggerStartTime(layer, now) == null) {
                    if (triggerMode == AnimationTriggerEngine.Mode.TIMED) continue
                    else continue
                }
                val keyframesJson = layer.optJSONArray("keyframes")
                if (keyframesJson != null) {
                    val keyframes = buildList {
                        for (frameIndex in 0 until keyframesJson.length()) {
                            val item = keyframesJson.optJSONObject(frameIndex) ?: continue
                            add(AnimationKeyframe(
                                timeMs = item.optLong("timeMs", -1L),
                                property = item.optString("property", ""),
                                value = item.optDouble("value", Double.NaN).toFloat(),
                                easing = item.optString("easing", "LINEAR"),
                                bezierX1 = item.optDouble("bezierX1", 0.25).toFloat(),
                                bezierY1 = item.optDouble("bezierY1", 0.1).toFloat(),
                                bezierX2 = item.optDouble("bezierX2", 0.25).toFloat(),
                                bezierY2 = item.optDouble("bezierY2", 1.0).toFloat()
                            ))
                        }
                    }
                    if (ProjectRuntime.hasKeyframeTracks(keyframes)) {
                        val delay = layer.optLong("animationDelay", 0L).coerceAtLeast(0L)
                        val duration = layer.optLong("animationDuration", 2000L).coerceAtLeast(1L)
                        val start = triggerStartTime(layer, now) ?: continue
                        val looping = layer.optBoolean("animationLoop", true) || triggerMode == AnimationTriggerEngine.Mode.LOOP
                        val repeats = layer.optInt("animationRepeatCount", 0).coerceAtLeast(0)
                        if (ProjectRuntime.isAnimationActive(now - start - delay, duration, looping, repeats)) return true
                    }
                }
                val textMode = layer.optString("textAnimationMode", "NONE")
                if (textMode != "NONE" && layer.optString("type") in setOf("TEXT", "MORPHING_TEXT")) {
                    val textStart = triggerStartTime(layer, now) ?: continue
                    val textElapsed = (now - textStart - layer.optLong("animationDelay", 0L)).coerceAtLeast(0L)
                    val textFrame = com.example.data.TextAnimationRuntime.evaluate(
                        layer.optString("textContent", ""),
                        textMode,
                        textElapsed,
                        layer.optLong("animationDuration", 2000L),
                        layer.optLong("textAnimationStaggerMs", 35L)
                    )
                    if (!textFrame.isFinished) return true
                }
                val delay = layer.optLong("animationDelay", 0L).coerceAtLeast(0L)
                when (layer.optString("type")) {
                    "GIF" -> {
                        val source = layer.optString("assetPath", "")
                        if (source.isBlank()) continue
                        val start = triggerStartTime(layer, now) ?: continue
                        val looping = layer.optBoolean("animationLoop", true) || triggerMode == AnimationTriggerEngine.Mode.LOOP
                        val duration = gifMovies[source]?.duration()?.toLong()?.takeIf { it > 0L } ?: 1000L
                        val repeats = layer.optInt("animationRepeatCount", 0).coerceAtLeast(0)
                        if (ProjectRuntime.isAnimationActive(now - start - delay, duration, looping, repeats)) return true
                    }
                }
                val animationName = layer.optString("animationType", "NONE")
                if (animationName != "NONE") {
                    val start = triggerStartTime(layer, now) ?: continue
                    val looping = layer.optBoolean("animationLoop", true) || triggerMode == AnimationTriggerEngine.Mode.LOOP
                    val duration = layer.optLong("animationDuration", 2000L).coerceAtLeast(250L)
                    val repeats = layer.optInt("animationRepeatCount", 0).coerceAtLeast(0)
                    if (ProjectRuntime.isAnimationActive(now - start - delay, duration, looping, repeats)) return true
                }
            }
            return false
        }

        private fun hasClockLayers(): Boolean {
            val layers = projectLayers()
            for (i in 0 until layers.length()) {
                val layer = layers.optJSONObject(i) ?: continue
                if (!layer.optBoolean("isHidden", false) && layer.optString("type") == "CLOCK") return true
            }
            return false
        }
        private fun hasWeatherLayers(): Boolean {
            val layers = projectLayers()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                if (!layer.optBoolean("isHidden", false) && layer.optString("type") == "WEATHER") return true
            }
            return false
        }

        private fun hasCalendarLayers(): Boolean {
            val layers = projectLayers()
            for (index in 0 until layers.length()) {
                val layer = layers.optJSONObject(index) ?: continue
                if (!layer.optBoolean("isHidden", false) && layer.optString("type") == "CALENDAR") return true
            }
            return false
        }

        private fun hasBatteryLayers(): Boolean {
            val layers = projectLayers()
            for (i in 0 until layers.length()) {
                val layer = layers.optJSONObject(i) ?: continue
                if (!layer.optBoolean("isHidden", false) && layer.optString("type") == "BATTERY") return true
            }
            return false
        }

        private fun drawProjectFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    val width = canvas.width.toFloat()
                    val height = canvas.height.toFloat()
                    val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                    val backgroundPath = prefs.getString("background_asset", "") ?: ""
                    if (backgroundPath.isNotBlank()) {
                        drawStaticImage(canvas, backgroundPath, RectF(0f, 0f, width, height))
                    } else {
                        canvas.drawColor(prefs.getInt("background_color", Color.BLACK))
                    }
                    val layers = projectLayers()
                    val save = canvas.save()
                    // Editor coordinates use a 320x640 design space. Scale uniformly to the
                    // actual wallpaper surface while preserving aspect ratio and centering it.
                    val sx = width / DESIGN_WIDTH
                    val sy = height / DESIGN_HEIGHT
                    val designScale = minOf(sx, sy)
                    val dx = (width - DESIGN_WIDTH * designScale) / 2f
                    val dy = (height - DESIGN_HEIGHT * designScale) / 2f
                    canvas.translate(dx, dy)
                    canvas.scale(designScale, designScale)
                    val stackLayout = stackPositions(layers)
                    val formulaGlobals = projectGlobals(layers)
                    activeFormulaGlobals = formulaGlobals
                    for (i in 0 until layers.length()) {
                        val layer = layers.optJSONObject(i) ?: continue
                        if (layer.optBoolean("isHidden", false)) continue
                        if (!ProjectRuntime.isVisible(layer.optString("visibilityFormula", ""), formulaGlobals)) continue
                        val position = stackLayout[layer.optString("id")]
                        if (position != null) {
                            val positionedLayer = org.json.JSONObject(layer.toString())
                            positionedLayer.put("x", position.first)
                            positionedLayer.put("y", position.second)
                            drawLayer(canvas, positionedLayer, DESIGN_WIDTH, DESIGN_HEIGHT)
                        } else {
                            drawLayer(canvas, layer, DESIGN_WIDTH, DESIGN_HEIGHT)
                        }
                    }
                    canvas.restoreToCount(save)
                }
            } catch (_: Exception) {
                // Surface can be recreated by the system while the device sleeps.
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) { }
                }
            }
        }

        private fun drawLayer(canvas: Canvas, layer: org.json.JSONObject, screenW: Float, screenH: Float) {
            val x = layer.optDouble("x", 100.0).toFloat()
            val y = layer.optDouble("y", 100.0).toFloat()
            val w = layer.optDouble("width", 200.0).toFloat().coerceAtLeast(1f)
            val h = layer.optDouble("height", 100.0).toFloat().coerceAtLeast(1f)
            val scale = layer.optDouble("scale", 1.0).toFloat().coerceAtLeast(0.05f)
            val alpha = (layer.optDouble("alpha", 1.0).toFloat().coerceIn(0f, 1f) * 255).toInt()
            val rotation = layer.optDouble("rotation", 0.0).toFloat()
            val type = layer.optString("type", "TEXT")
            val resolvedColor = ProjectRuntime.evaluateColorRules(layer.optString("colorFormula", ""), activeFormulaGlobals)
                ?: layer.optString("colorHex", "#FFFFFFFF")
            val color = parseColor(resolvedColor)
            val nowForLayer = android.os.SystemClock.uptimeMillis()
            val triggerStart = triggerStartTime(layer, nowForLayer)
            val elapsedForLayer = (nowForLayer - (triggerStart ?: nowForLayer) - layer.optLong("animationDelay", 0L)).coerceAtLeast(0L)
            val keyframeDuration = layer.optLong("animationDuration", 2000L).coerceAtLeast(1L)
            val triggerModeForLayer = AnimationTriggerEngine.parse(layer.optString("animationTrigger", "ALWAYS"))
            val keyframeLoop = layer.optBoolean("animationLoop", true) || triggerModeForLayer == AnimationTriggerEngine.Mode.LOOP
            val keyframeRepeatCount = layer.optInt("animationRepeatCount", 0).coerceAtLeast(0)
            val keyframeTime = ProjectRuntime.animationTimeMs(
                elapsedForLayer, keyframeDuration, keyframeLoop, keyframeRepeatCount,
                layer.optBoolean("animationAutoReverse", false) xor layer.optBoolean("animationReverse", false)
            )
            val motionEnabled = layer.optBoolean("motionEnabled", false)
            val motionSensitivity = layer.optDouble("motionSensitivity", 12.0).toFloat().coerceIn(0f, 40f)
            val motionX = if (motionEnabled && motionSensorsRegistered) motionRuntime.offsetX(motionSensitivity) else 0f
            val motionY = if (motionEnabled && motionSensorsRegistered) motionRuntime.offsetY(motionSensitivity) else 0f
            val animatedX = (keyframeValue(layer, "x", keyframeTime) ?: x) + motionX
            val animatedY = (keyframeValue(layer, "y", keyframeTime) ?: y) + motionY
            val animatedScale = keyframeValue(layer, "scale", keyframeTime) ?: scale
            val animatedAlpha = keyframeValue(layer, "alpha", keyframeTime) ?: alpha.toFloat() / 255f
            val animatedRotation = keyframeValue(layer, "rotation", keyframeTime) ?: rotation
            val bounds = RectF(animatedX, animatedY, animatedX + w * animatedScale, animatedY + h * animatedScale)
            val animationName = layer.optString("animationType", "NONE")
            val animationType = runCatching { AnimationType.valueOf(animationName) }.getOrDefault(AnimationType.NONE)
            val duration = layer.optLong("animationDuration", 2000L).coerceAtLeast(250L)
            val animation = LayerAnimationEngine.evaluate(
                animationType,
                elapsedForLayer,
                duration,
                layer.optBoolean("animationLoop", true) || triggerModeForLayer == AnimationTriggerEngine.Mode.LOOP,
                layer.optInt("animationRepeatCount", 0).coerceAtLeast(0),
                layer.optBoolean("animationAutoReverse", false)
            )
            val animatedBounds = RectF(bounds).apply {
                offset(0f, animation.offsetY)
            }
            val save = canvas.save()
            canvas.rotate(animatedRotation + animation.rotation, animatedBounds.centerX(), animatedBounds.centerY())
            canvas.scale(animation.scale, animation.scale, animatedBounds.centerX(), animatedBounds.centerY())
            paint.alpha = (animatedAlpha.coerceIn(0f, 1f) * 255f * animation.alpha).toInt().coerceIn(0, 255)
            paint.color = color
            paint.style = Paint.Style.FILL
            LayerStyleRenderer.preparePaint(paint, layer, animatedBounds, color, paint.alpha)
            val globals = projectGlobals(projectLayers())

            when (type) {
                "GIF" -> {
                    currentGifLayer = layer
                    drawGif(canvas, layer.optString("assetPath", ""), animatedBounds)
                    currentGifLayer = null
                }
                "SHAPE_RECT" -> LayerStyleRenderer.drawRectangle(canvas, animatedBounds, layer, paint)
                "SHAPE_CIRCLE" -> {
                    canvas.drawOval(animatedBounds, paint)
                    LayerStyleRenderer.drawShapeBorder(canvas, animatedBounds, layer, paint, oval = true)
                }
                "SHAPE_PATH" -> SvgPathShapeRenderer.draw(canvas, animatedBounds, layer, paint)
                "MORPHING_TEXT" -> {
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat()
                    paint.textAlign = Paint.Align.CENTER
                    val text = ProjectRuntime.resolveDynamicText(
                        layer.optString("textContent", ""), layer.optString("textFormula", ""), activeFormulaGlobals
                    )
                    val flipped = layer.optBoolean("morphingFlip", false)
                    if (flipped) canvas.scale(1f, -1f, animatedBounds.centerX(), animatedBounds.centerY())
                    val curve = layer.optDouble("morphingCurveDegrees", 0.0).toFloat().coerceIn(-180f, 180f)
                    if (kotlin.math.abs(curve) < 1f) {
                        LayerStyleRenderer.drawStyledTextBlock(
                            canvas, text, animatedBounds, paint, layer,
                            textAnimationMode = layer.optString("textAnimationMode", "NONE"),
                            textAnimationStyle = layer.optString("textAnimationStyle", "FADE"),
                            textAnimationDirection = layer.optString("textAnimationDirection", "UP"),
                            textAnimationElapsedMs = elapsedForLayer,
                            textAnimationDurationMs = keyframeDuration,
                            textAnimationStaggerMs = layer.optLong("textAnimationStaggerMs", 35L)
                        )
                    } else {
                        val path = android.graphics.Path()
                        val oval = RectF(animatedBounds.left, animatedBounds.top, animatedBounds.right, animatedBounds.bottom * 2f)
                        path.addArc(oval, 180f + curve / 2f, -curve)
                        LayerStyleRenderer.drawAnimatedTextOnPath(
                            canvas, text, path, paint, layer,
                            layer.optString("textAnimationMode", "NONE"),
                            layer.optString("textAnimationStyle", "FADE"),
                            layer.optString("textAnimationDirection", "UP"),
                            elapsedForLayer, keyframeDuration,
                            layer.optLong("textAnimationStaggerMs", 35L)
                        )
                    }
                    paint.textAlign = Paint.Align.LEFT
                }
                "CALENDAR" -> {
                    val days = layer.optInt("calendarDaysAhead", 30).coerceIn(1, 365)
                    val limit = layer.optInt("calendarMaxEvents", 5).coerceIn(1, 20)
                    val repository = CalendarEventRepository
                    if (repository.hasReadPermission(this@AkkiWallpaperService)) {
                        val events = repository.peek()
                        repository.refreshAsync(this@AkkiWallpaperService, days, limit) {
                            handler.post {
                                if (visible && surfaceReady) {
                                    handler.removeCallbacks(frame)
                                    handler.post(frame)
                                }
                            }
                        }
                        paint.textSize = layer.optDouble("fontSize", 18.0).toFloat().coerceIn(10f, 48f)
                        val lineHeight = (paint.textSize * 1.45f).coerceAtLeast(14f)
                        val visibleEvents = events.take(limit)
                        LayerStyleRenderer.drawStyledText(canvas, "Upcoming events", animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                        var baseline = animatedBounds.top + paint.textSize + lineHeight
                        visibleEvents.forEach { event ->
                            if (baseline <= animatedBounds.bottom) {
                                val text = CalendarEventFormatter.line(event, includeTime = layer.optBoolean("calendarShowTime", true))
                                LayerStyleRenderer.drawStyledText(canvas, text, animatedBounds.left, baseline, paint, layer)
                                baseline += lineHeight
                            }
                        }
                        if (visibleEvents.isEmpty()) {
                            LayerStyleRenderer.drawStyledText(canvas, "No upcoming events", animatedBounds.left, baseline, paint, layer)
                        }
                    } else {
                        paint.textSize = layer.optDouble("fontSize", 18.0).toFloat().coerceIn(10f, 48f)
                        LayerStyleRenderer.drawStyledText(canvas, "Allow calendar access in editor", animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                    }
                }
                "WEATHER" -> {
                    val latitude = layer.optDouble("weatherLatitude", 0.0).toFloat()
                    val longitude = layer.optDouble("weatherLongitude", 0.0).toFloat()
                    val snapshot = WeatherDataRepository.read(this@AkkiWallpaperService, latitude, longitude)
                    WeatherDataRepository.refresh(this@AkkiWallpaperService, latitude, longitude) {
                        handler.post {
                            if (visible && surfaceReady) {
                                handler.removeCallbacks(frame)
                                handler.post(frame)
                            }
                        }
                    }
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat().coerceIn(12f, 96f)
                    val title = snapshot?.summaryFor(layer.optString("weatherTemperatureUnit", "C")) ?: if (latitude == 0f && longitude == 0f) "Set weather location" else "Loading weather…"
                    LayerStyleRenderer.drawStyledText(canvas, title, animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                    if (snapshot != null && animatedBounds.height() > paint.textSize * 1.6f) {
                        paint.textSize = (paint.textSize * 0.55f).coerceAtLeast(10f)
                        LayerStyleRenderer.drawStyledText(canvas, snapshot.detailsFor(layer.optString("weatherTemperatureUnit", "C"), layer.optString("weatherWindUnit", "KMH")), animatedBounds.left, animatedBounds.top + paint.textSize * 2.2f, paint, layer)
                    }
                }
                "SERIES" -> {
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat()
                    val source = layer.optString("seriesSource", "DATE")
                    val format = layer.optString("seriesFormat", if (source.equals("TIME", true)) "HH:mm" else "dd MMM yyyy")
                    val battery = if (source.equals("BATTERY", true)) registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) else null
                    val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val total = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 0) ?: 0
                    val percentage = if (level >= 0 && total > 0) (level * 100 / total).coerceIn(0, 100) else null
                    val value = com.example.data.SeriesValueFormatter.format(source, format, System.currentTimeMillis(), percentage)
                    LayerStyleRenderer.drawStyledText(canvas, value, animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                }
                "COMPONENT" -> {
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat()
                    val component = layer.optString("componentKind", "BATTERY").uppercase(Locale.ROOT)
                    val value = when (component) {
                        "CLOCK" -> java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
                        "MUSIC" -> {
                            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                            val available = prefs.getBoolean(KEY_MUSIC_AVAILABLE, false)
                            val title = prefs.getString(KEY_MUSIC_TITLE, "").orEmpty()
                            val artist = prefs.getString(KEY_MUSIC_ARTIST, "").orEmpty()
                            val playing = prefs.getBoolean(KEY_MUSIC_PLAYING, false)
                            MusicMetadataFormatter.wallpaperLabel(title, artist, playing, available)
                        }
                        else -> {
                            val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                            val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0) ?: 0
                            val total = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
                            "Battery " + ((level * 100) / total.coerceAtLeast(1)) + "%"
                        }
                    }
                    LayerStyleRenderer.drawStyledText(canvas, value, animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                }
                "CLOCK" -> {
                    paint.textSize = layer.optDouble("fontSize", 72.0).toFloat()
                    paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
                    val now = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
                    LayerStyleRenderer.drawStyledText(canvas, now, animatedBounds.left, animatedBounds.top + paint.textSize, paint, layer)
                }
                "BATTERY" -> {
                    val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val scaleValue = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 0) ?: 0
                    val status = battery?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_UNKNOWN)
                        ?: android.os.BatteryManager.BATTERY_STATUS_UNKNOWN
                    val reading = BatteryStatus.from(level, scaleValue, status)
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat()
                    paint.textAlign = Paint.Align.LEFT
                    LayerStyleRenderer.drawStyledText(
                        canvas,
                        reading.percentage?.let { "$it%" } ?: "—",
                        animatedBounds.left,
                        animatedBounds.top + paint.textSize,
                        paint,
                        layer
                    )
                    if (animatedBounds.height() > paint.textSize * 1.6f) {
                        paint.textSize = (paint.textSize * 0.45f).coerceAtLeast(9f)
                        LayerStyleRenderer.drawStyledText(
                            canvas, reading.stateLabel,
                            animatedBounds.left, animatedBounds.top + paint.textSize * 2.4f,
                            paint, layer
                        )
                    }
                }
                "PROGRESS" -> {
                    val rawMaxValue = layer.optDouble("progressMax", 100.0).toFloat()
                    val maxValue = rawMaxValue.takeIf { it.isFinite() && it > 0f } ?: 1f
                    val formulaValue = layer.optString("formula", "").takeIf { it.isNotBlank() }
                        ?.let { ProjectRuntime.evaluateFormula(it, globals) }?.toFloat()
                    val progressSource = layer.optString("progressSource", "MANUAL")
                    val batteryLevel = if (progressSource == "BATTERY") {
                        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
                        if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
                    } else null
                    val storageUsage = if (progressSource == "STORAGE") runCatching {
                        val stat = android.os.StatFs(filesDir.absolutePath)
                        val total = stat.totalBytes
                        if (total > 0L) (((total - stat.availableBytes).toDouble() / total) * 100.0).toInt().coerceIn(0, 100) else null
                    }.getOrNull() else null
                    val memoryUsage = if (progressSource == "MEMORY") runCatching {
                        val info = android.app.ActivityManager.MemoryInfo()
                        (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(info)
                        if (info.totalMem > 0L) (((info.totalMem - info.availMem).toDouble() / info.totalMem) * 100.0).toInt().coerceIn(0, 100) else null
                    }.getOrNull() else null
                    val liveValue = com.example.data.ProgressLayerStyle.resolveValue(
                        progressSource,
                        layer.optDouble("progressValue", 0.0).toFloat(),
                        batteryLevel,
                        maxValue,
                        storageUsage,
                        memoryUsage
                    )
                    val value = (formulaValue?.toFloat() ?: liveValue).coerceIn(0f, maxValue)
                    val progressColor = parseColor(layer.optString("progressColor", layer.optString("colorHex", "#FFBDBDBD")))
                    val trackColor = parseColor(layer.optString("borderColor", "#55333333"))
                    val stroke = layer.optDouble("borderWidth", 6.0).toFloat().coerceAtLeast(1f)
                    val fraction = com.example.data.ProgressLayerStyle.fraction(value, maxValue)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = stroke
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.color = trackColor
                    if (layer.optString("progressStyle", "LINEAR") == "RADIAL") {
                        val diameter = (minOf(animatedBounds.width(), animatedBounds.height()) - stroke).coerceAtLeast(1f)
                        val insetX = (animatedBounds.width() - diameter) / 2f
                        val insetY = (animatedBounds.height() - diameter) / 2f
                        val arcBounds = RectF(
                            animatedBounds.left + insetX,
                            animatedBounds.top + insetY,
                            animatedBounds.left + insetX + diameter,
                            animatedBounds.top + insetY + diameter
                        )
                        val startAngle = layer.optDouble("progressStartAngle", -90.0).toFloat().coerceIn(-180f, 180f)
                        val sweepAngle = layer.optDouble("progressSweepAngle", 360.0).toFloat().coerceIn(30f, 360f)
                        val direction = if (layer.optBoolean("progressClockwise", true)) 1f else -1f
                        canvas.drawArc(arcBounds, startAngle, direction * sweepAngle, false, paint)
                        paint.color = progressColor
                        canvas.drawArc(arcBounds, startAngle, direction * sweepAngle * fraction, false, paint)
                    } else {
                        val centerY = animatedBounds.centerY()
                        canvas.drawLine(animatedBounds.left, centerY, animatedBounds.right, centerY, paint)
                        paint.color = progressColor
                        canvas.drawLine(animatedBounds.left, centerY,
                            animatedBounds.left + animatedBounds.width() * fraction, centerY, paint)
                    }
                    paint.style = Paint.Style.FILL
                    if (layer.optBoolean("progressShowPercentage", false)) {
                        val previousAlign = paint.textAlign
                        val previousSize = paint.textSize
                        paint.color = progressColor
                        paint.textAlign = Paint.Align.CENTER
                        paint.textSize = (animatedBounds.height() * 0.28f).coerceIn(10f, 24f)
                        val label = com.example.data.ProgressLayerStyle.displayLabel(
                            value,
                            maxValue,
                            layer.optString("progressDisplayMode", "PERCENT"),
                            layer.optString("progressPrefix", ""),
                            layer.optString("progressSuffix", ""),
                            layer.optInt("progressPrecision", 0)
                        )
                        canvas.drawText(
                            label,
                            animatedBounds.centerX(),
                            animatedBounds.bottom - paint.textSize * 0.15f,
                            paint
                        )
                        paint.textAlign = previousAlign
                        paint.textSize = previousSize
                    }
                }
                "ICON" -> {
                    paint.textSize = layer.optDouble("fontSize", 32.0).toFloat()
                    paint.textAlign = Paint.Align.CENTER
                    val glyph = layer.optString("textContent", layer.optString("name", "★"))
                    LayerStyleRenderer.drawStyledText(canvas, glyph, animatedBounds.centerX(), animatedBounds.centerY() + paint.textSize * 0.35f, paint, layer)
                    paint.textAlign = Paint.Align.LEFT
                }
                "IMAGE" -> drawStaticImage(canvas, layer.optString("assetPath", ""), animatedBounds, layer)
                "GROUP_OVERLAP", "GROUP_STACK" -> {
                    // Group container layers are layout metadata; child layers remain separate
                    // entries and are rendered in their normal z-order.
                }
                else -> {
                    paint.textSize = layer.optDouble("fontSize", 24.0).toFloat()
                    val text = layer.optString("textContent", layer.optString("name", ""))
                    val textX = when (paint.textAlign) {
                        Paint.Align.CENTER -> animatedBounds.centerX()
                        Paint.Align.RIGHT -> animatedBounds.right
                        else -> animatedBounds.left
                    }
                    LayerStyleRenderer.drawStyledTextBlock(
                        canvas, text, animatedBounds, paint, layer,
                        letterSpacingPx = layer.optDouble("letterSpacing", 0.0).toFloat(),
                        lineSpacing = layer.optDouble("lineSpacing", 1.0).toFloat(),
                        verticalGravity = layer.optString("gravity", "CENTER"),
                        paragraphSpacingPx = layer.optDouble("paragraphSpacing", 0.0).toFloat(),
                        overflowMode = layer.optString("textOverflowMode", "WRAP"),
                        maxLines = layer.optInt("textMaxLines", 0),
                        minFontSize = layer.optDouble("textMinFontSize", 8.0).toFloat(),
                        textAnimationMode = layer.optString("textAnimationMode", "NONE"),
                        textAnimationStyle = layer.optString("textAnimationStyle", "FADE"),
                        textAnimationDirection = layer.optString("textAnimationDirection", "UP"),
                        textAnimationElapsedMs = elapsedForLayer,
                        textAnimationDurationMs = keyframeDuration,
                        textAnimationStaggerMs = layer.optLong("textAnimationStaggerMs", 35L)
                    )
                }
            }
            canvas.restoreToCount(save)
        }

        private fun projectGlobals(layers: JSONArray): Map<String, Double> {
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val json = prefs.getString(KEY_GLOBALS, "[]") ?: "[]"
            val definitions = linkedMapOf<String, Pair<String, String>>()
            runCatching {
                val globals = JSONArray(json)
                for (index in 0 until globals.length()) {
                    val item = globals.optJSONObject(index) ?: continue
                    val name = item.optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        definitions[name] = item.optString("value", "") to item.optString("formula", "")
                    }
                }
            }
            // Keep projects created before document globals were synchronized working.
            if (definitions.isEmpty()) {
                for (index in 0 until layers.length()) {
                    val layer = layers.optJSONObject(index) ?: continue
                    val name = layer.optString("globalName", "").trim()
                    if (name.isNotEmpty()) {
                        val value = layer.optDouble("progressValue", Double.NaN)
                        if (value.isFinite()) definitions[name] = value.toString() to ""
                    }
                }
            }
            return ProjectRuntime.resolveGlobals(definitions)
        }

        private fun keyframeValue(layer: org.json.JSONObject, property: String, timeMs: Long): Float? {
            val jsonFrames = layer.optJSONArray("keyframes") ?: return null
            if (jsonFrames.length() == 0) return null
            val frames = ArrayList<com.example.data.AnimationKeyframe>(jsonFrames.length())
            for (index in 0 until jsonFrames.length()) {
                val item = jsonFrames.optJSONObject(index) ?: continue
                if (!item.has("timeMs") || !item.has("property") || !item.has("value")) continue
                frames += com.example.data.AnimationKeyframe(
                    timeMs = item.optLong("timeMs"),
                    property = item.optString("property"),
                    value = item.optDouble("value").toFloat(),
                    easing = item.optString("easing", "LINEAR"),
                                bezierX1 = item.optDouble("bezierX1", 0.25).toFloat(),
                                bezierY1 = item.optDouble("bezierY1", 0.1).toFloat(),
                                bezierX2 = item.optDouble("bezierX2", 0.25).toFloat(),
                                bezierY2 = item.optDouble("bezierY2", 1.0).toFloat()
                )
            }
            return ProjectRuntime.keyframeValue(frames, property, timeMs)
        }

        private fun openAsset(source: String) = try {
            val uri = Uri.parse(source)
            if (uri.scheme == "content" || uri.scheme == "file") contentResolver.openInputStream(uri)
            else File(source).takeIf { it.isFile }?.inputStream()
        } catch (_: Exception) { null }

        private fun drawGif(canvas: Canvas, source: String, bounds: RectF) {
            if (source.isBlank()) return
            val movie = gifMovies[source] ?: run {
                val decoded = openAsset(source)?.use { Movie.decodeStream(it) } ?: return
                gifMovies[source] = decoded
                gifStartTimes[source] = android.os.SystemClock.uptimeMillis()
                decoded
            }
            val duration = movie.duration().takeIf { it > 0 } ?: 1000
            val layer = currentGifLayer
            val delay = layer?.optLong("animationDelay", 0L)?.coerceAtLeast(0L) ?: 0L
            val now = android.os.SystemClock.uptimeMillis()
            val triggerStart = layer?.let { triggerStartTime(it, now) } ?: now
            val elapsed = (now - triggerStart - delay).coerceAtLeast(0L)
            val playbackSpeed = layer?.optDouble("gifPlaybackSpeed", 1.0)?.toFloat() ?: 1f
            val scaledElapsed = ProjectRuntime.gifFrameTimeMs(elapsed, playbackSpeed)
            val triggerMode = layer?.let { AnimationTriggerEngine.parse(it.optString("animationTrigger", "ALWAYS")) }
            val shouldLoop = (layer?.optBoolean("animationLoop", true) ?: true) || triggerMode == AnimationTriggerEngine.Mode.LOOP
            val repeatCount = layer?.optInt("animationRepeatCount", 0)?.coerceAtLeast(0) ?: 0
            val autoReverse = layer?.optBoolean("animationAutoReverse", false) ?: false
            val timeline = ProjectRuntime.animationTimeMs(scaledElapsed, duration.toLong(), shouldLoop, repeatCount, autoReverse)
            movie.setTime(timeline.toInt().coerceIn(0, duration))
            val radius = layer?.optDouble("cornerRadius", 0.0)?.toFloat()?.coerceIn(0f, minOf(bounds.width(), bounds.height()) / 2f) ?: 0f
            val save = canvas.save()
            if (radius > 0f) {
                val path = android.graphics.Path().apply {
                    addRoundRect(bounds, radius, radius, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(path)
            } else {
                canvas.clipRect(bounds)
            }
            canvas.translate(bounds.left, bounds.top)
            canvas.scale(bounds.width() / movie.width().coerceAtLeast(1), bounds.height() / movie.height().coerceAtLeast(1))
            movie.draw(canvas, 0f, 0f, paint)
            canvas.restoreToCount(save)

            val borderWidth = layer?.optDouble("borderWidth", 0.0)?.toFloat()?.coerceIn(0f, 100f) ?: 0f
            val borderColor = layer?.optString("borderColor", "")?.let { value ->
                runCatching { android.graphics.Color.parseColor(value) }.getOrNull()
            }
            if (borderWidth > 0f && borderColor != null && borderColor != android.graphics.Color.TRANSPARENT) {
                val previousStyle = paint.style
                val previousColor = paint.color
                val previousStroke = paint.strokeWidth
                val previousShader = paint.shader
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.color = borderColor
                paint.strokeWidth = borderWidth
                val inset = borderWidth / 2f
                val borderBounds = RectF(bounds).apply { inset(inset, inset) }
                val adjustedRadius = (radius - inset).coerceAtLeast(0f)
                if (adjustedRadius > 0f) canvas.drawRoundRect(borderBounds, adjustedRadius, adjustedRadius, paint)
                else canvas.drawRect(borderBounds, paint)
                paint.style = previousStyle
                paint.color = previousColor
                paint.strokeWidth = previousStroke
                paint.shader = previousShader
            }
        }

        private fun drawStaticImage(canvas: Canvas, source: String, bounds: RectF, layer: org.json.JSONObject = org.json.JSONObject()) {
            if (source.isBlank()) return
            val bitmap = staticBitmaps[source] ?: run {
                val decoded = openAsset(source)?.use { BitmapFactory.decodeStream(it) } ?: return
                staticBitmaps[source] = decoded
                decoded
            }
            val radius = layer.optDouble("cornerRadius", 0.0).toFloat()
                .coerceIn(0f, minOf(bounds.width(), bounds.height()) / 2f)
            val save = canvas.save()
            if (radius > 0f) {
                val path = android.graphics.Path().apply {
                    addRoundRect(bounds, radius, radius, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(path)
            }
            canvas.drawBitmap(bitmap, null, bounds, paint)
            canvas.restoreToCount(save)

            val borderWidth = layer.optDouble("borderWidth", 0.0).toFloat().coerceIn(0f, 100f)
            val borderColor = runCatching {
                android.graphics.Color.parseColor(layer.optString("borderColor", ""))
            }.getOrNull()
            if (borderWidth > 0f && borderColor != null && borderColor != android.graphics.Color.TRANSPARENT) {
                val previousStyle = paint.style
                val previousColor = paint.color
                val previousStroke = paint.strokeWidth
                val previousShader = paint.shader
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.color = borderColor
                paint.strokeWidth = borderWidth
                val inset = borderWidth / 2f
                val borderBounds = RectF(bounds).apply { inset(inset, inset) }
                if (radius > 0f) canvas.drawRoundRect(borderBounds, (radius - inset).coerceAtLeast(0f), (radius - inset).coerceAtLeast(0f), paint)
                else canvas.drawRect(borderBounds, paint)
                paint.style = previousStyle
                paint.color = previousColor
                paint.strokeWidth = previousStroke
                paint.shader = previousShader
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            if (event.action != MotionEvent.ACTION_UP) return
            activateTrigger("TAP")
            val layers = projectLayers()
            val surfaceW = surfaceWidth.toFloat().coerceAtLeast(1f)
            val surfaceH = surfaceHeight.toFloat().coerceAtLeast(1f)
            val scale = minOf(surfaceW / DESIGN_WIDTH, surfaceH / DESIGN_HEIGHT)
            val offsetX = (surfaceW - DESIGN_WIDTH * scale) / 2f
            val offsetY = (surfaceH - DESIGN_HEIGHT * scale) / 2f
            val designX = (event.x - offsetX) / scale
            val designY = (event.y - offsetY) / scale
            val stackLayout = stackPositions(layers)
            for (i in layers.length() - 1 downTo 0) {
                val layer = layers.optJSONObject(i) ?: continue
                if (layer.optBoolean("isHidden", false) || layer.optBoolean("isLocked", false)) continue
                val layoutPosition = stackLayout[layer.optString("id")]
                val x = layoutPosition?.first ?: layer.optDouble("x", 100.0).toFloat()
                val y = layoutPosition?.second ?: layer.optDouble("y", 100.0).toFloat()
                val w = layer.optDouble("width", 200.0).toFloat() * layer.optDouble("scale", 1.0).toFloat()
                val h = layer.optDouble("height", 100.0).toFloat() * layer.optDouble("scale", 1.0).toFloat()
                val rotation = layer.optDouble("rotation", 0.0).toFloat()
                if (!LayerTouchHitTest.contains(
                        designX, designY, x, y, x + w, y + h, rotation
                    )
                ) continue
                executeTouchFlows(layer.optString("id"))
                when (layer.optString("touchAction", "NONE")) {
                    "OPEN_URL" -> runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(layer.optString("touchValue"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    }
                    "OPEN_APP" -> runCatching {
                        packageManager.getLaunchIntentForPackage(layer.optString("touchValue"))?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { startActivity(it) }
                    }
                    "PLAY_PAUSE", "NEXT_TRACK", "PREVIOUS_TRACK", "NEXT_PROJECT" -> {
                        MediaTouchActionDispatcher.dispatch(
                            this@AkkiWallpaperService,
                            layer.optString("touchAction", "NONE")
                        )
                    }
                    "TOGGLE_VISIBILITY" -> {
                        val updated = projectLayers()
                        for (j in 0 until updated.length()) {
                            val item = updated.optJSONObject(j) ?: continue
                            if (item.optString("id") == layer.optString("id")) {
                                item.put("isHidden", !item.optBoolean("isHidden", false))
                                break
                            }
                        }
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LAYERS, updated.toString()).apply()
                        handler.removeCallbacks(frame)
                        handler.post(frame)
                    }
                }
                break
            }
        }

        private fun parseColor(value: String): Int = try {
            Color.parseColor(value)
        } catch (_: Exception) {
            Color.WHITE
        }
    }

    companion object {
        const val PREFS = "akki_wallpaper_project"
        const val KEY_LAYERS = "active_layers_json"
        const val KEY_GLOBALS = "active_globals_json"
        const val KEY_FLOWS = "active_flows_json"
        const val KEY_MANUAL_FLOW_REQUEST = "manual_flow_request"
        const val KEY_MUSIC_TITLE = "active_music_title"
        const val KEY_MUSIC_ARTIST = "active_music_artist"
        const val KEY_MUSIC_ALBUM = "active_music_album"
        const val KEY_MUSIC_PLAYING = "active_music_playing"
        const val KEY_MUSIC_AVAILABLE = "active_music_available"
        private const val KEY_BACKGROUND_ASSET = "background_asset"
        private const val KEY_BACKGROUND_COLOR = "background_color"
        private const val FRAME_INTERVAL_MS = 33L
        private const val CLOCK_INTERVAL_MS = 1000L
        private const val CALENDAR_INTERVAL_MS = 60_000L
        private const val SCHEDULED_FLOW_TICK_MS = 1_000L
        private const val KEY_FLOW_LAST_RUNS = "active_flow_last_runs"
        private const val DESIGN_WIDTH = 320f
        private const val DESIGN_HEIGHT = 640f
    }
}
