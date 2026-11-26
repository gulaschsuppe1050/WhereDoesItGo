package com.wheredoesitgo.orientation.core;

import java.util.Locale;

/** Direction in the sky in degrees: azimuth 0 = north, 90 = east; elevation 0 = horizon, 90 = zenith. */
public final class SkyDirection{
    public final double azimuth_deg;
    public final double elevation_deg;

    public SkyDirection(double azimuth_deg, double elevation_deg){
        this.azimuth_deg = azimuth_deg;
        this.elevation_deg = elevation_deg;
    }

    /** From a direction in world coordinates (x = east, y = north, z = up). */
    public static SkyDirection fromVector(Vec3 world_dir){
        Vec3 d = world_dir.normalized();
        double azimuth = Math.toDegrees(Math.atan2(d.x, d.y)); //atan2(east, north) counts clockwise from north
        if(azimuth < 0) azimuth += 360;
        double elevation = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, d.z)))); //clamp against rounding errors
        return new SkyDirection(azimuth, elevation);
    }

    @Override
    public String toString(){
        return String.format(Locale.US, "az %.1f°, el %.1f°", azimuth_deg, elevation_deg);
    }
}