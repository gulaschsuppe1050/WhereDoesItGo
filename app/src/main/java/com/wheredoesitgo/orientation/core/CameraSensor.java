package com.wheredoesitgo.orientation.core;

import java.util.Locale;

/** Lens and sensor data of a camera, in millimeters. */
public final class CameraSensor{
    public final double focal_mm;    //focal length of the lens
    public final double active_w_mm; //size of the active pixel area, in sensor orientation (usually landscape)
    public final double active_h_mm;
    public final int orientation_deg; //how the sensor is turned against the screen in portrait (usually 90)

    public CameraSensor(double focal_mm, double active_w_mm, double active_h_mm, int orientation_deg){
        this.focal_mm = focal_mm;
        this.active_w_mm = active_w_mm;
        this.active_h_mm = active_h_mm;
        this.orientation_deg = orientation_deg;
    }

    @Override
    public String toString(){
        return String.format(Locale.US, "f %.2f mm, sensor %.2f x %.2f mm, %d°", focal_mm, active_w_mm, active_h_mm, orientation_deg);
    }
}