package com.ridwanus.lumen

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.widget.Button
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var reportText: TextView
    private lateinit var exportButton: Button
    private var reportJson = JSONObject()

    companion object {
        private const val CAMERA_PERMISSION_REQUEST = 100
        private const val CREATE_REPORT_REQUEST = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        statusText = findViewById(R.id.statusText)
        reportText = findViewById(R.id.reportText)
        exportButton = findViewById(R.id.exportButton)

        findViewById<Button>(R.id.scanButton).setOnClickListener {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                scanCameras()
            } else {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_REQUEST)
            }
        }
        exportButton.setOnClickListener { exportReport() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) scanCameras()
            else statusText.text = "Camera permission is required."
        }
    }

    private fun scanCameras() {
        statusText.text = "Running deep Camera2 inspection..."
        exportButton.isEnabled = false
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val cameras = JSONArray()
            val screen = StringBuilder()
            val ids = manager.cameraIdList
            ids.forEachIndexed { index, id ->
                val c = manager.getCameraCharacteristics(id)
                val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                    CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }
                val level = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }
                val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
                val capNames = caps.map { capabilityName(it) }
                val pixel = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val physicalSize = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val iso = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val exposure = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val zoom = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
                val af = c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
                val flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
                val jpeg = sortedSizes(map?.getOutputSizes(ImageFormat.JPEG))
                val raw = sortedSizes(map?.getOutputSizes(ImageFormat.RAW_SENSOR))
                val yuv = sortedSizes(map?.getOutputSizes(ImageFormat.YUV_420_888))
                val jpegHigh = sortedSizes(highResSizes(map, ImageFormat.JPEG))
                val rawHigh = sortedSizes(highResSizes(map, ImageFormat.RAW_SENSOR))
                val fps = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                val apertures = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                val minFocus = c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                val opticalStab = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                val videoStab = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
                val sensorOrientation = c.get(CameraCharacteristics.SENSOR_ORIENTATION)
                val timestampSource = c.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
                val physicalIds = if (Build.VERSION.SDK_INT >= 28) c.physicalCameraIds.toList() else emptyList()
                val ultraHighRes = Build.VERSION.SDK_INT >= 31 &&
                    caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)
                val vendorKeys = if (Build.VERSION.SDK_INT >= 28) {
                    c.keys.map { it.name }.filter { it.contains(".") || it.startsWith("com") }.distinct().sorted()
                } else emptyList()
                val pixelCount = pixel?.let { it.width.toLong() * it.height.toLong() } ?: 0L

                val item = JSONObject().apply {
                    put("cameraId", id)
                    put("lensFacing", facing)
                    put("hardwareLevel", level)
                    put("pixelArray", pixel?.let { "${it.width}x${it.height}" } ?: JSONObject.NULL)
                    put("pixelArrayMegapixels", if (pixelCount > 0) pixelCount / 1_000_000.0 else JSONObject.NULL)
                    put("activeArray", active?.let { "${it.width()}x${it.height()}" } ?: JSONObject.NULL)
                    put("sensorPhysicalSizeMm", physicalSize?.let { "${it.width}x${it.height}" } ?: JSONObject.NULL)
                    put("focalLengthsMm", jsonArray(focal?.map { it.toDouble() } ?: emptyList()))
                    put("apertures", jsonArray(apertures?.map { it.toDouble() } ?: emptyList()))
                    put("minimumFocusDistanceDiopters", minFocus ?: JSONObject.NULL)
                    put("maxDigitalZoom", zoom ?: JSONObject.NULL)
                    put("isoRange", iso?.let { "${it.lower}..${it.upper}" } ?: JSONObject.NULL)
                    put("exposureTimeRangeNs", exposure?.let { "${it.lower}..${it.upper}" } ?: JSONObject.NULL)
                    put("flashAvailable", flash)
                    put("autofocusModes", jsonArray(af.map { afName(it) }))
                    put("capabilities", jsonArray(capNames))
                    put("ultraHighResolutionSensorCapability", ultraHighRes)
                    put("jpegOutputSizes", sizesJson(jpeg))
                    put("jpegHighResolutionOutputSizes", sizesJson(jpegHigh))
                    put("rawOutputSizes", sizesJson(raw))
                    put("rawHighResolutionOutputSizes", sizesJson(rawHigh))
                    put("yuvOutputSizes", sizesJson(yuv))
                    put("fpsRanges", jsonArray((fps ?: emptyArray()).map { "${it.lower}-${it.upper}" }))
                    put("physicalCameraIds", jsonArray(physicalIds))
                    put("opticalStabilizationModes", jsonArray((opticalStab ?: intArrayOf()).map { it }))
                    put("videoStabilizationModes", jsonArray((videoStab ?: intArrayOf()).map { it }))
                    put("sensorOrientationDegrees", sensorOrientation ?: JSONObject.NULL)
                    put("timestampSource", timestampSource ?: JSONObject.NULL)
                    put("vendorMetadataKeyNames", jsonArray(vendorKeys))
                    put("highResolutionJpegMaxMegapixels", maxMegapixels(jpegHigh))
                    put("highResolutionRawMaxMegapixels", maxMegapixels(rawHigh))
                    put("standardJpegMaxMegapixels", maxMegapixels(jpeg))
                    put("standardRawMaxMegapixels", maxMegapixels(raw))
                }
                cameras.put(item)

                screen.append("CAMERA ${index + 1} • ID ${id} • ${facing}\n")
                screen.append("Hardware level: ${level}\n")
                screen.append("Pixel array: ${pixel?.let { "${it.width}x${it.height}" } ?: "N/A"} (${String.format("%.2f", pixelCount / 1_000_000.0)} MP)\n")
                screen.append("108 MP pixel array match: ${if (pixelCount >= 100_000_000L) "YES" else "NO / NOT EXPOSED"}\n")
                screen.append("Ultra-high-resolution capability: ${ultraHighRes}\n")
                screen.append("JPEG standard max: ${formatMax(jpeg)} MP\n")
                screen.append("JPEG high-res max: ${formatMax(jpegHigh)} MP\n")
                screen.append("RAW standard max: ${formatMax(raw)} MP\n")
                screen.append("RAW high-res max: ${formatMax(rawHigh)} MP\n")
                screen.append("Focal length: ${focal?.joinToString() ?: "N/A"} mm • Aperture: ${apertures?.joinToString() ?: "N/A"}\n")
                screen.append("ISO: ${iso?.let { "${it.lower}–${it.upper}" } ?: "N/A"} • Max zoom: ${zoom ?: "N/A"}x\n")
                screen.append("Exposure: ${exposure?.let { "${it.lower}–${it.upper}" } ?: "N/A"} ns\n")
                screen.append("AF: ${af.joinToString { afName(it) }} • Flash: ${flash}\n")
                screen.append("Capabilities: ${capNames.joinToString()}\n")
                screen.append("Physical camera IDs: ${physicalIds.joinToString().ifBlank { "None exposed" }}\n")
                screen.append("Vendor metadata keys: ${vendorKeys.size} found\n")
                if (vendorKeys.isNotEmpty()) screen.append(vendorKeys.take(12).joinToString() + "\n")
                screen.append("FPS: ${(fps ?: emptyArray()).joinToString()}\n\n")
            }

            val concurrentSets = if (Build.VERSION.SDK_INT >= 30) {
                try { manager.concurrentCameraIds.map { set -> set.joinToString(",") } } catch (_: Exception) { emptyList() }
            } else emptyList()

            reportJson = JSONObject().apply {
                put("app", "LUMEN Diagnostic")
                put("version", "0.2.0")
                put("deviceModel", Build.MODEL)
                put("deviceManufacturer", Build.MANUFACTURER)
                put("device", Build.DEVICE)
                put("androidVersion", Build.VERSION.RELEASE)
                put("sdkInt", Build.VERSION.SDK_INT)
                put("cameraCount", cameras.length())
                put("cameraIds", jsonArray(ids.toList()))
                put("concurrentCameraIdSets", jsonArray(concurrentSets))
                put("cameras", cameras)
                put("interpretation", "Camera2 metadata only. Vendor/private camera modes may not be exposed to third-party apps.")
            }

            screen.append("DEVICE SUMMARY\n")
            screen.append("Camera IDs: ${ids.joinToString()}\n")
            screen.append("Concurrent camera sets: ${concurrentSets.joinToString().ifBlank { "Not reported" }}\n")
            screen.append("\nNOTE: A 12 MP Camera2 pixel array does not prove the physical 108 MP sensor is only 12 MP. Xiaomi may expose a separate vendor high-resolution capture path.")
            reportText.text = screen.toString()
            statusText.text = "Deep inspection complete • ${cameras.length()} Camera2 ID(s)"
            exportButton.isEnabled = true
        } catch (e: Exception) {
            statusText.text = "Inspection failed: ${e.javaClass.simpleName}"
            reportText.text = e.message ?: "Unknown Camera2 error"
        }
    }

    private fun highResSizes(map: android.hardware.camera2.params.StreamConfigurationMap?, format: Int): Array<Size> {
        return try { map?.getHighResolutionOutputSizes(format) ?: emptyArray() } catch (_: Exception) { emptyArray() }
    }

    private fun sortedSizes(input: Array<Size>?): List<Size> =
        input?.sortedByDescending { it.width.toLong() * it.height.toLong() } ?: emptyList()

    private fun maxMegapixels(sizes: List<Size>): Double =
        sizes.firstOrNull()?.let { it.width.toLong() * it.height.toLong() / 1_000_000.0 } ?: 0.0

    private fun formatMax(sizes: List<Size>): String =
        String.format(Locale.US, "%.2f", maxMegapixels(sizes))

    private fun sizesJson(sizes: List<Size>) = jsonArray(sizes.map { "${it.width}x${it.height}" })

    private fun jsonArray(values: List<Any>): JSONArray {
        val result = JSONArray()
        values.forEach { result.put(it) }
        return result
    }

    private fun capabilityName(value: Int): String = when (value) {
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE -> "BACKWARD_COMPATIBLE"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR -> "MANUAL_SENSOR"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING -> "MANUAL_POST_PROCESSING"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW -> "RAW"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_PRIVATE_REPROCESSING -> "PRIVATE_REPROCESSING"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_READ_SENSOR_SETTINGS -> "READ_SENSOR_SETTINGS"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE -> "BURST_CAPTURE"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_YUV_REPROCESSING -> "YUV_REPROCESSING"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT -> "DEPTH_OUTPUT"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA -> "LOGICAL_MULTI_CAMERA"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME -> "MONOCHROME"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_SECURE_IMAGE_DATA -> "SECURE_IMAGE_DATA"
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_SYSTEM_CAMERA -> "SYSTEM_CAMERA"
        else -> "CAPABILITY_${value}"
    }

    private fun afName(value: Int): String = when (value) {
        CameraMetadata.CONTROL_AF_MODE_OFF -> "OFF"
        CameraMetadata.CONTROL_AF_MODE_AUTO -> "AUTO"
        CameraMetadata.CONTROL_AF_MODE_MACRO -> "MACRO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO -> "CONTINUOUS_VIDEO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE -> "CONTINUOUS_PICTURE"
        CameraMetadata.CONTROL_AF_MODE_EDOF -> "EDOF"
        else -> "UNKNOWN_${value}"
    }

    private fun exportReport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "lumen-camera-report-v0.2.json")
        }
        startActivityForResult(intent, CREATE_REPORT_REQUEST)
    }

    @Deprecated("Retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CREATE_REPORT_REQUEST && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(reportJson.toString(2)) }
                statusText.text = "JSON report exported successfully."
            } catch (e: Exception) {
                statusText.text = "Export failed: ${e.message}"
            }
        }
    }
}
