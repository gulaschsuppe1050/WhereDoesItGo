package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.SkyDirection;

/** Directions from the observer to points in the air. */
public final class SkyGeometry{

    private SkyGeometry(){
        //only static methods
    }

    /** Direction from the observer to a point in the air. The elevation ignores the curvature of the earth (fine up to about 100 km). */
    public static SkyDirection directionTo(GeoPosition observer, double observer_alt_m, double lat_deg, double lon_deg, double alt_m){
        double azimuth = bearing(observer, lat_deg, lon_deg);
        double distance_m = observer.distanceTo(new GeoPosition(lat_deg, lon_deg));
        double elevation = Math.toDegrees(Math.atan2(alt_m - observer_alt_m, distance_m));
        return new SkyDirection(azimuth, elevation);
    }

    /** Direction over ground from one point to another, 0 = north, clockwise. */
    public static double bearing(GeoPosition from, double lat_deg, double lon_deg){
        double lat1 = Math.toRadians(from.lat_deg), lat2 = Math.toRadians(lat_deg);
        double d_lon = Math.toRadians(lon_deg - from.lon_deg);
        double y = Math.sin(d_lon) * Math.cos(lat2);
        double x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(d_lon);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** Smallest difference a - b between two angles in degrees, in -180..180. */
    public static double angleDiff(double a_deg, double b_deg){
        return ((a_deg - b_deg) % 360 + 540) % 360 - 180;
    }

    /** Angle between two directions in the sky, in degrees (0 = same direction). */
    public static double angularDistance(SkyDirection a, SkyDirection b){
        double el_a = Math.toRadians(a.elevation_deg), el_b = Math.toRadians(b.elevation_deg);
        double d_az = Math.toRadians(a.azimuth_deg - b.azimuth_deg);
        double cos_angle = Math.sin(el_a) * Math.sin(el_b) + Math.cos(el_a) * Math.cos(el_b) * Math.cos(d_az);
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos_angle)))); //clamp against rounding errors
    }
}