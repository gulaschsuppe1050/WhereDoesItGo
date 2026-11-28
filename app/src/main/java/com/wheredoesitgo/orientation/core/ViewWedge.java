package com.wheredoesitgo.orientation.core;

import java.util.Locale;

/** Azimuth range of the visible camera image, for the wedge on the map. */
public final class ViewWedge{
    public final double left_deg;    //azimuth of the left border, as seen by the observer
    public final double right_deg;   //azimuth of the right border, clockwise from left_deg
    public final boolean all_around; //zenith is inside the image, so every azimuth is visible

    //corners and middles of the image border, as (u, v)
    private static final double[][] BORDER = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};

    private ViewWedge(double left_deg, double right_deg, boolean all_around){
        this.left_deg = left_deg;
        this.right_deg = right_deg;
        this.all_around = all_around;
    }

    public static ViewWedge compute(DeviceOrientation orientation, CameraFov fov){
        if(containsZenith(orientation, fov)) return new ViewWedge(0, 360, true);

        double center = orientation.cameraDirection().azimuth_deg;
        double min = 0, max = 0;
        for(double[] p : BORDER){
            double az = SkyDirection.fromVector(orientation.toWorld(fov.deviceRay(p[0], p[1]))).azimuth_deg;
            double diff = ((az - center) % 360 + 540) % 360 - 180; //-180..180 relative to the center, so north is no problem
            min = Math.min(min, diff);
            max = Math.max(max, diff);
        }
        return new ViewWedge(normalize(center + min), normalize(center + max), false);
    }

    /** Checks if the point straight above lies inside the image. */
    private static boolean containsZenith(DeviceOrientation orientation, CameraFov fov){
        Vec3 up = orientation.toDevice(new Vec3(0, 0, 1));
        if(up.z >= 0) return false; //zenith is behind the camera
        return Math.abs(up.x / -up.z) <= fov.tan_half_x && Math.abs(up.y / -up.z) <= fov.tan_half_y;
    }

    private static double normalize(double deg){
        return (deg % 360 + 360) % 360;
    }

    public double widthDeg(){
        return all_around ? 360 : normalize(right_deg - left_deg);
    }

    @Override
    public String toString(){
        if(all_around) return "all around (zenith in view)";
        return String.format(Locale.US, "%.1f° .. %.1f° (%.1f° wide)", left_deg, right_deg, widthDeg());
    }
}