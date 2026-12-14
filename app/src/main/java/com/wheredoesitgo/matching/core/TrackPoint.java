package com.wheredoesitgo.matching.core;

/** One known position of an aircraft in the past. */
public final class TrackPoint{
    public final long time_s;       //unix seconds
    public final double lat_deg;
    public final double lon_deg;
    public final double altitude_m; //NaN if unknown
    public final double track_deg;  //direction over ground, NaN if unknown

    public TrackPoint(long time_s, double lat_deg, double lon_deg, double altitude_m, double track_deg){
        this.time_s = time_s;
        this.lat_deg = lat_deg;
        this.lon_deg = lon_deg;
        this.altitude_m = altitude_m;
        this.track_deg = track_deg;
    }
}