package com.wheredoesitgo.orientation;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import com.wheredoesitgo.orientation.core.Rotation;

/** Delivers the Android rotation vector as a core Rotation. */
public class RotationSensor implements SensorEventListener{

    public interface Listener{
        void onRotation(Rotation rotation, int accuracy);
    }

    private final SensorManager sensor_manager;
    private final Sensor rotation_sensor; //null if the device has none
    private final Listener listener;

    public RotationSensor(Context context, Listener listener){
        sensor_manager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        rotation_sensor = sensor_manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        this.listener = listener;
    }

    public boolean isAvailable(){
        return rotation_sensor != null;
    }

    public void start(){
        if(rotation_sensor != null) sensor_manager.registerListener(this, rotation_sensor, SensorManager.SENSOR_DELAY_UI); //about 16 values per second
    }

    public void stop(){
        sensor_manager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event){
        float x = event.values[0], y = event.values[1], z = event.values[2];
        double w = event.values.length > 3 ? event.values[3] : Math.sqrt(Math.max(0, 1 - x * x - y * y - z * z)); //some old devices leave out w
        listener.onRotation(Rotation.fromQuaternion(x, y, z, w), event.accuracy);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy){} //accuracy comes with every event
}