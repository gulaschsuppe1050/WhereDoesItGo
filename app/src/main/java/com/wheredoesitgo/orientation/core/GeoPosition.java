package com.wheredoesitgo.orientation.core;

import java.util.Locale;

/** Point on the earth in degrees (WGS84 latitude and longitude). */
public final class GeoPosition{
    public static final double EARTH_RADIUS_M = 6_371_000; //mean radius, the earth is treated as a sphere

    public final double lat_deg;
    public final double lon_deg;

    public GeoPosition(double lat_deg, double lon_deg){
        this.lat_deg = lat_deg;
        this.lon_deg = lon_deg;
    }

    /** Point at the given distance in the given direction, along a great circle. */
    public GeoPosition destination(double azimuth_deg, double distance_m){
        double lat1 = Math.toRadians(lat_deg), lon1 = Math.toRadians(lon_deg);
        double az = Math.toRadians(azimuth_deg);
        double d = distance_m / EARTH_RADIUS_M; //distance as angle at the center of the earth

        double lat2 = Math.asin(Math.sin(lat1) * Math.cos(d) + Math.cos(lat1) * Math.sin(d) * Math.cos(az));
        double lon2 = lon1 + Math.atan2(Math.sin(az) * Math.sin(d) * Math.cos(lat1), Math.cos(d) - Math.sin(lat1) * Math.sin(lat2));
        return new GeoPosition(Math.toDegrees(lat2), Math.toDegrees(lon2));
    }

    /** Distance along the earth surface to another point (haversine formula). */
    public double distanceTo(GeoPosition other){
        double lat1 = Math.toRadians(lat_deg), lat2 = Math.toRadians(other.lat_deg);
        double d_lat = lat2 - lat1;
        double d_lon = Math.toRadians(other.lon_deg - lon_deg);
        double a = Math.sin(d_lat / 2) * Math.sin(d_lat / 2) + Math.cos(lat1) * Math.cos(lat2) * Math.sin(d_lon / 2) * Math.sin(d_lon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
    }

    @Override
    public String toString(){
        return String.format(Locale.US, "%.5f, %.5f", lat_deg, lon_deg);
    }
}