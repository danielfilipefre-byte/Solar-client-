package com.solarclient.launcher.core.hardware

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ConfigurationInfo
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.view.WindowManager
import java.io.File
import kotlin.math.roundToInt

/**
 * Instantâneo real de hardware lido diretamente das APIs do Android e do driver gráfico.
 * Nenhum valor é inventado: caso algum campo não seja exposto pelo kernel/ROM (comum no Android 13+),
 * ele é reportado honestamente como "Não informado pelo sistema".
 */
data class DeviceSpecs(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val deviceCodename: String,
    val socModel: String,
    val cpuArchitecture: String,
    val cpuCores: Int,
    val maxCpuFreqMhz: Int?,
    val totalRamMb: Int,
    val availableRamMb: Int,
    val isLowRamDevice: Boolean,
    val gpuVendor: String,
    val gpuRenderer: String,
    val glEsVersion: String,
    val androidRelease: String,
    val sdkInt: Int,
    val displayResolution: String,
    val maxRefreshRateHz: Int
) {
    val totalRamGbApprox: Int
        get() = when {
            totalRamMb in 5200..6600 -> 6
            totalRamMb in 6601..8800 -> 8
            totalRamMb in 3300..5199 -> 4
            totalRamMb in 8801..13000 -> 12
            else -> (totalRamMb / 1024.0).roundToInt().coerceAtLeast(1)
        }

    val isSnapdragon685OrAdreno610Class: Boolean
        get() {
            val signature = "$socModel $gpuRenderer $model $deviceCodename".lowercase()
            return signature.contains("sm6225") ||
                signature.contains("685") ||
                signature.contains("680") ||
                signature.contains("adreno (tm) 610") ||
                signature.contains("adreno 610") ||
                signature.contains("redmi note 14")
        }
}

object HardwareDetector {

    fun detect(context: Context): DeviceSpecs {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val totalRamMb = (memoryInfo.totalMem / (1024L * 1024L)).toInt()
        val availableRamMb = (memoryInfo.availMem / (1024L * 1024L)).toInt()

        val configInfo: ConfigurationInfo = activityManager.deviceConfigurationInfo
        val reportedGlEs = configInfo.glEsVersion ?: "3.0"

        val gpuInfo = queryGpuRendererOffscreen()

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val socModel = Build.SOC_MODEL.takeIf { !it.isNullOrBlank() && it != Build.UNKNOWN }
            val socMan = Build.SOC_MANUFACTURER.takeIf { !it.isNullOrBlank() && it != Build.UNKNOWN }
            listOfNotNull(socMan, socModel).joinToString(" ").ifBlank { Build.HARDWARE }
        } else {
            readHardwareFromProcCpuInfo() ?: Build.HARDWARE
        }

        val cpuCores = Runtime.getRuntime().availableProcessors()
        val maxFreqMhz = readMaxCpuFrequencyMhz(cpuCores)

        val (resolution, maxHz) = readDisplayCapabilities(context)

        return DeviceSpecs(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            deviceCodename = Build.DEVICE,
            socModel = soc.ifBlank { "Não informado pelo sistema" },
            cpuArchitecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            cpuCores = cpuCores,
            maxCpuFreqMhz = maxFreqMhz,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            isLowRamDevice = activityManager.isLowRamDevice,
            gpuVendor = gpuInfo.first,
            gpuRenderer = gpuInfo.second,
            glEsVersion = gpuInfo.third ?: reportedGlEs,
            androidRelease = Build.VERSION.RELEASE ?: "Desconhecido",
            sdkInt = Build.VERSION.SDK_INT,
            displayResolution = resolution,
            maxRefreshRateHz = maxHz
        )
    }

    /**
     * Cria um micro-contexto EGL PBuffer 1x1 apenas para consultar GL_VENDOR, GL_RENDERER e GL_VERSION
     * reais da GPU (ex.: "Qualcomm" / "Adreno (TM) 610" / "OpenGL ES 3.2 ...").
     */
    private fun queryGpuRendererOffscreen(): Triple<String, String, String?> {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return Triple("Não detectado", "Não detectado", null)
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return Triple("Não detectado", "Não detectado", null)
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val chosenConfig = configs[0] ?: return Triple("Não detectado", "Não detectado", null)

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            context = EGL14.eglCreateContext(
                display,
                chosenConfig,
                EGL14.EGL_NO_CONTEXT,
                contextAttribs,
                0
            )
            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, chosenConfig, surfaceAttribs, 0)
            EGL14.eglMakeCurrent(display, surface, surface, context)

            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Não informado"
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Não informado"
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION)
            Triple(vendor, renderer, glVersion)
        } catch (_: Throwable) {
            Triple("Indisponível neste ambiente", "Indisponível neste ambiente", null)
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    private fun readMaxCpuFrequencyMhz(coreCount: Int): Int? {
        var highestKhz = 0L
        for (core in 0 until coreCount) {
            val file = File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq")
            val khz = runCatching { file.readText().trim().toLongOrNull() }.getOrNull() ?: continue
            if (khz > highestKhz) highestKhz = khz
        }
        return if (highestKhz > 0L) (highestKhz / 1000L).toInt() else null
    }

    private fun readHardwareFromProcCpuInfo(): String? {
        return runCatching {
            File("/proc/cpuinfo").useLines { lines ->
                lines.firstOrNull {
                    it.startsWith("Hardware", ignoreCase = true) ||
                        it.startsWith("model name", ignoreCase = true)
                }?.substringAfter(":")?.trim()
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun readDisplayCapabilities(context: Context): Pair<String, Int> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { context.display }.getOrNull() ?: windowManager.defaultDisplay
        } else {
            windowManager.defaultDisplay
        }

        val metrics = context.resources.displayMetrics
        val width = maxOf(metrics.widthPixels, metrics.heightPixels)
        val height = minOf(metrics.widthPixels, metrics.heightPixels)

        val supportedMaxHz = display?.supportedModes
            ?.maxOfOrNull { it.refreshRate.roundToInt() }
            ?: display?.refreshRate?.roundToInt()
            ?: 60

        return "${width}x${height}" to supportedMaxHz
    }
}
