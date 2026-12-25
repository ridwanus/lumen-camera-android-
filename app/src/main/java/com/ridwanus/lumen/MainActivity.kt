package com.ridwanus.lumen

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.StreamConfigurationMap
import android.graphics.ImageFormat
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Button
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            ) {
                scanCameras()
            } else {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.CAMERA),
                    CAMERA_PERMISSION_REQUEST
                )
            }
        }

        exportButton.setOnClickListener { exportReport() }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                scanCameras()
            } else {
                statusText.text = "Camera permission is required to inspect camera characteristics."
            }
        }
    }

    private fun scanCameras() {
        statusText.text = "Scanning Camera2 characteristics..."
        exportButton.isEnabled = false

        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val cameras = JSONArray()
            val text = StringBuilder()

            manager.cameraIdList.forEachIndexed { index, cameraId ->
                val c = manager.getCameraCharacteristics(cameraId)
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

                val capabilities = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                    ?: intArrayOf()
                val capabilityNames = capabilities.map { capabilityName(it) }
                val pixelArray = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val activeArray = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                val focalLengths = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val physicalSize = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val iso = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val exposure = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val maxZoom = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
                val afModes = c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                val flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
                val outputSizes = map?.getOutputSizes(ImageFormat.JPEG)?.sortedByDescending {
                    it.width.toLong() * it.height.toLong()
                } ?: emptyList()
                val rawSizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.sortedByDescending {
                    it.width.toLong() * it.height.toLong()
                } ?: emptyList()
                val yuvSizes = map?.getOutputSizes(ImageFormat.YUV_420_888)?.sortedByDescending {
                    it.width.toLong() * it.height.toLong()
                } ?: emptyList()
                val fpsRanges = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)

                val item = JSONObject().apply {
                    put("cameraId", cameraId)
                    put("lensFacing", facing)
                    put("hardwareLevel", level)
                    put("pixelArray", pixelArray?.let { "${it.width}x${it.height}" } ?: JSONObject.NULL)
                    put("activeArray", activeArray?.let { "${it.width()}x${it.height()}" } ?: JSONObject.NULL)
                    put("sensorPhysicalSizeMm", physicalSize?.let { "${it.width}x${it.height}" } ?: JSONObject.NULL)
                    put("focalLengthsMm", jsonArray(focalLengths?.toList() ?: emptyList()))
                    put("maxDigitalZoom", maxZoom ?: JSONObject.NULL)
                    put("isoRange", iso?.let { "${it.lower}..${it.upper}" } ?: JSONObject.NULL)
                    put("exposureTimeNs", exposure?.let { "${it.lower}..${it.upper}" } ?: JSONObject.NULL)
                    put("flashAvailable", flash)
                    put("autofocusModes", jsonArray((afModes ?: intArrayOf()).map { afName(it) }))
                    put("capabilities", jsonArray(capabilityNames))
                    put("jpegOutputSizes", sizesJson(outputSizes))
                    put("rawOutputSizes", sizesJson(rawSizes))
                    put("yuvOutputSizes", sizesJson(yuvSizes))
                    put("fpsRanges", jsonArray((fpsRanges ?: emptyArray()).map { "${it.lower}-${it.upper}" }))
                    put("physicalCameraIds", jsonArray(c.physicalCameraIds.toList()))
                }
                cameras.put(item)

                text.append("CAMERA ${index + 1}  •  ID ${cameraId}\n")
                text.append("Facing: ${facing}   |   Hardware: ${level}\n")
                text.append("Pixel array: ${pixelArray?.let { "${it.width} × ${it.height}" } ?: "N/A"}\n")
                text.append("Max digital zoom: ${maxZoom ?: "N/A"}x\n")
                text.append("Focal lengths: ${focalLengths?.joinToString() ?: "N/A"} mm\n")
                text.append("ISO: ${iso?.let { "${it.lower}–${it.upper}" } ?: "N/A"}\n")
                text.append("Exposure ns: ${exposure?.let { "${it.lower}–${it.upper}" } ?: "N/A"}\n")
                text.append("Flash: ${flash}   |   RAW: ${rawSizes.isNotEmpty()}\n")
                text.append("Capabilities: ${capabilityNames.joinToString().ifBlank { "None reported" }}\n")
                text.append("JPEG sizes: ${outputSizes.take(8).joinToString { "${it.width}x${it.height}" }}\n")
                text.append("RAW sizes: ${rawSizes.take(5).joinToString { "${it.width}x${it.height}" }.ifBlank { "Not exposed" }}\n")
                text.append("FPS ranges: ${(fpsRanges ?: emptyArray()).joinToString()}\n")
                text.append("Physical IDs: ${c.physicalCameraIds.joinToString().ifBlank { "None exposed" }}\n")
                text.append("\n")
            }

            reportJson = JSONObject().apply {
                put("app", "LUMEN Diagnostic")
                put("version", "0.1.0")
                put("deviceModel", android.os.Build.MODEL)
                put("deviceManufacturer", android.os.Build.MANUFACTURER)
                put("androidVersion", android.os.Build.VERSION.RELEASE)
                put("sdkInt", android.os.Build.VERSION.SDK_INT)
                put("cameraCount", cameras.length())
                put("cameras", cameras)
            }

            reportText.text = if (cameras.length() == 0) "No Camera2 devices reported." else text.toString()
            statusText.text = "Scan complete • ${cameras.length()} camera ID(s) found"
            exportButton.isEnabled = true
        } catch (e: Exception) {
            statusText.text = "Scan failed: ${e.javaClass.simpleName}"
            reportText.text = e.message ?: "Unknown Camera2 error"
        }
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
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR -> "ULTRA_HIGH_RESOLUTION_SENSOR"
        else -> "CAPABILITY_$value"
    }

    private fun afName(value: Int): String = when (value) {
        CameraMetadata.CONTROL_AF_MODE_OFF -> "OFF"
        CameraMetadata.CONTROL_AF_MODE_AUTO -> "AUTO"
        CameraMetadata.CONTROL_AF_MODE_MACRO -> "MACRO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO -> "CONTINUOUS_VIDEO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE -> "CONTINUOUS_PICTURE"
        CameraMetadata.CONTROL_AF_MODE_EDOF -> "EDOF"
        else -> "UNKNOWN_$value"
    }

    private fun sizesJson(sizes: List<android.util.Size>): JSONArray =
        jsonArray(sizes.map { "${it.width}x${it.height}" })

    private fun jsonArray(values: List<Any>): JSONArray {
        val array = JSONArray()
        values.forEach { array.put(it) }
        return array
    }

    private fun exportReport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "lumen-camera-report.json")
        }
        startActivityForResult(intent, CREATE_REPORT_REQUEST)
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CREATE_REPORT_REQUEST && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(reportJson.toString(2))
                }
                statusText.text = "JSON report exported successfully."
            } catch (e: Exception) {
                statusText.text = "Export failed: ${e.message}"
            }
        }
    }
}
