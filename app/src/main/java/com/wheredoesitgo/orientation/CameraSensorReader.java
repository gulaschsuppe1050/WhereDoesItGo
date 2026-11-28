package com.wheredoesitgo.orientation;

import android.graphics.Rect;
import android.hardware.camera2.CameraCharacteristics;
import android.util.Size;
import android.util.SizeF;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;

import com.wheredoesitgo.orientation.core.CameraSensor;

/** Reads lens and sensor data of the bound camera from Camera2. */
public final class CameraSensorReader{

    private CameraSensorReader(){} //only static methods

    @OptIn(markerClass = ExperimentalCamera2Interop.class)
    @Nullable
    public static CameraSensor read(Camera camera){
        Camera2CameraInfo info = Camera2CameraInfo.from(camera.getCameraInfo());
        float[] focal_lengths = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        SizeF physical_size = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        Size pixel_array = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        Rect active_array = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        Integer orientation = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION);
        if(focal_lengths == null || focal_lengths.length == 0 || physical_size == null || pixel_array == null || active_array == null || orientation == null) return null;

        //the physical size belongs to the full pixel array, the image only uses the active part
        double active_w_mm = physical_size.getWidth() * active_array.width() / (double) pixel_array.getWidth();
        double active_h_mm = physical_size.getHeight() * active_array.height() / (double) pixel_array.getHeight();
        return new CameraSensor(focal_lengths[0], active_w_mm, active_h_mm, orientation);
    }
}