package com.wheredoesitgo.orientation.core;

/** Field of view of the visible camera image (upright, as on the screen). Pinhole model, no lens distortion. */
public final class CameraFov{
    public final double tan_half_x; //tan of half the horizontal angle
    public final double tan_half_y; //tan of half the vertical angle

    private CameraFov(double tan_half_x, double tan_half_y){
        this.tan_half_x = tan_half_x;
        this.tan_half_y = tan_half_y;
    }

    /**
     * @param stream_aspect long side / short side of the camera stream (4:3 = 1.333)
     * @param zoom_ratio    CameraX zoom ratio, 1 = no zoom
     * @param view_aspect   width / height of the preview view, fillCenter crops the image to this
     */
    public static CameraFov compute(CameraSensor sensor, double stream_aspect, double zoom_ratio, double view_aspect){
        double w = Math.max(sensor.active_w_mm, sensor.active_h_mm); //long sensor side
        double h = Math.min(sensor.active_w_mm, sensor.active_h_mm);

        //1. the stream uses a centered part of the sensor with its own aspect ratio
        if(w / h > stream_aspect){
            w = h * stream_aspect;
        }else{
            h = w / stream_aspect;
        }

        //2. zoom uses a smaller centered part
        w /= zoom_ratio;
        h /= zoom_ratio;

        //3. upright image: at 90 or 270 degrees the long sensor side is vertical on the screen
        if(sensor.orientation_deg % 180 != 0){
            double tmp = w;
            w = h;
            h = tmp;
        }

        //4. fillCenter cuts off what does not fit into the view
        if(w / h > view_aspect){
            w = h * view_aspect;
        }else{
            h = w / view_aspect;
        }

        return new CameraFov(w / 2 / sensor.focal_mm, h / 2 / sensor.focal_mm);
    }

    public double horizontalDeg(){
        return Math.toDegrees(2 * Math.atan(tan_half_x));
    }

    public double verticalDeg(){
        return Math.toDegrees(2 * Math.atan(tan_half_y));
    }

    /** Direction in device coordinates to a point of the image: u = -1 left border .. 1 right border, v = -1 bottom .. 1 top. */
    public Vec3 deviceRay(double u, double v){
        return new Vec3(u * tan_half_x, v * tan_half_y, -1);
    }
}